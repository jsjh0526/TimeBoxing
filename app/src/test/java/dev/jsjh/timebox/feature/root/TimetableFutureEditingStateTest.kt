package dev.jsjh.timebox.feature.root

import dev.jsjh.timebox.data.local.entity.DailyTaskEntity
import dev.jsjh.timebox.data.repository.FakeDailyTaskDao
import dev.jsjh.timebox.data.repository.FakeTaskTemplateDao
import dev.jsjh.timebox.data.repository.RoomTaskRepository
import dev.jsjh.timebox.domain.model.DailyTask
import dev.jsjh.timebox.domain.model.ScheduleBlock
import dev.jsjh.timebox.domain.model.TaskEditInput
import dev.jsjh.timebox.domain.repository.TaskRepository
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TimetableFutureEditingStateTest {
    private val today = LocalDate.of(2026, 10, 25)
    private val firstDate = today.plusDays(1)
    private val secondDate = today.plusDays(2)
    private val dao = FakeDailyTaskDao()
    private val local = RoomTaskRepository(FakeTaskTemplateDao(), dao)

    @Test
    fun selectingAnotherDateHidesThePreviousCacheAndIgnoresItsLateResponse() = runBlocking {
        dao.upsertAll(listOf(task("today", today), task("first", firstDate), task("second", secondDate)))
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val returned = CompletableDeferred<Unit>()
        val delayed = object : TaskRepository by local {
            override suspend fun getTasks(date: LocalDate): List<DailyTask> {
                if (date != firstDate) return local.getTasks(date)
                val tasks = local.getTasks(date)
                started.complete(Unit)
                release.await()
                returned.complete(Unit)
                return tasks
            }
        }
        val state = ready(CoroutineScope(coroutineContext), delayed)
        state.selectDate(firstDate)
        started.await()
        assertFalse(state.selectedDateTasksLoaded)
        assertTrue(state.selectedDateTasks.isEmpty())

        selectAndWait(state, secondDate)
        assertEquals(listOf("second"), state.selectedDateTasks.map { it.id })
        release.complete(Unit)
        returned.await()
        yield()
        assertEquals(secondDate, state.selectedDate)
        assertTrue(state.selectedDateTasksLoaded)
        assertEquals(listOf("second"), state.selectedDateTasks.map { it.id })
    }

    @Test
    fun revisitingADateKeepsItsNewResponseInsteadOfAnOlderRequestForThatSameDate() = runBlocking {
        dao.upsertAll(listOf(task("first", firstDate), task("second", secondDate)))
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val returned = CompletableDeferred<Unit>()
        var delayFirstRead = true
        val delayed = object : TaskRepository by local {
            override suspend fun getTasks(date: LocalDate): List<DailyTask> {
                if (date != firstDate || !delayFirstRead) return local.getTasks(date)
                delayFirstRead = false
                val staleTasks = local.getTasks(date)
                started.complete(Unit)
                release.await()
                returned.complete(Unit)
                return staleTasks
            }
        }
        val state = ready(CoroutineScope(coroutineContext), delayed)
        state.selectDate(firstDate)
        started.await()
        selectAndWait(state, secondDate)
        dao.upsert(task("first", firstDate).copy(title = "Fresh title"))
        selectAndWait(state, firstDate)
        assertEquals("Fresh title", state.selectedDateTasks.single().title)

        release.complete(Unit)
        returned.await()
        yield()
        assertEquals("Fresh title", state.selectedDateTasks.single().title)
    }

    @Test
    fun unloadedDateCannotUseAnotherDatesEmptyCacheToBypassTheOverlapLimit() = runBlocking {
        dao.upsertAll((1..MaxConcurrentTimeBlocks).map { task("busy-$it", firstDate, ScheduleBlock(540, 600)) } +
            task("pending", firstDate))
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val delayed = object : TaskRepository by local {
            override suspend fun getTasks(date: LocalDate): List<DailyTask> {
                if (date == firstDate) {
                    started.complete(Unit)
                    release.await()
                }
                return local.getTasks(date)
            }
        }
        val state = ready(CoroutineScope(coroutineContext), delayed)
        state.selectDate(firstDate)
        started.await()

        assertFalse(state.updateSchedule("pending", firstDate, ScheduleBlock(540, 600)))
        assertFalse(state.selectedDateTasksLoaded)
        assertNull(local.getTask(firstDate, "pending")?.schedule)
        release.complete(Unit)
        await { state.selectedDateTasksLoaded }
        assertFalse(state.updateSchedule("pending", firstDate, ScheduleBlock(540, 600)))
        assertEquals(ScheduleLimitMessageToken, state.scheduleLimitMessage)
        assertNull(local.getTask(firstDate, "pending")?.schedule)
    }

    @Test
    fun futureScheduleWriteKeepsItsDateAndRefreshesRemindersAfterNavigation() = runBlocking {
        val unchanged = task("second", secondDate, ScheduleBlock(600, 630))
        dao.upsertAll(listOf(task("first", firstDate), unchanged))
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val state = ready(CoroutineScope(coroutineContext), delayedSchedules(started, release))
        selectAndWait(state, firstDate)
        val schedule = ScheduleBlock(750, 810, reminderEnabled = true)
        assertTrue(state.updateSchedule("first", firstDate, schedule))
        started.await()
        selectAndWait(state, secondDate)
        val revision = state.calendarStatsRevision
        release.complete(Unit)
        await { state.reminderScheduleRevision == 1 && state.calendarStatsRevision > revision }

        assertEquals(schedule, local.getTask(firstDate, "first")?.schedule)
        assertEquals(unchanged, dao.getById(secondDate.toString(), "second"))
        assertEquals(secondDate, state.selectedDate)
        assertEquals(listOf("second"), state.selectedDateTasks.map { it.id })
    }

    @Test
    fun futureUnscheduleRefreshesRemindersEvenIfAnotherDateIsSelectedBeforeTheWriteFinishes() = runBlocking {
        val unchanged = task("second", secondDate, ScheduleBlock(600, 630))
        dao.upsertAll(listOf(task("first", firstDate, ScheduleBlock(750, 810, true)), unchanged))
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val state = ready(CoroutineScope(coroutineContext), delayedSchedules(started, release))
        selectAndWait(state, firstDate)
        state.moveToUnscheduled("first", firstDate)
        started.await()
        selectAndWait(state, secondDate)
        val revision = state.calendarStatsRevision
        release.complete(Unit)
        await { state.reminderScheduleRevision == 1 && state.calendarStatsRevision > revision }

        assertNull(local.getTask(firstDate, "first")?.schedule)
        assertEquals(unchanged, dao.getById(secondDate.toString(), "second"))
    }

    @Test
    fun futureEditorSaveUsesTheDraftDateAndRefreshesRemindersAfterNavigation() = runBlocking {
        val unchanged = task("second", secondDate, ScheduleBlock(600, 630))
        dao.upsertAll(listOf(task("first", firstDate), unchanged))
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val delayed = object : TaskRepository by local {
            override suspend fun upsertTask(input: TaskEditInput): DailyTask {
                started.complete(Unit)
                release.await()
                return local.upsertTask(input)
            }
        }
        val state = ready(CoroutineScope(coroutineContext), delayed)
        selectAndWait(state, firstDate)
        state.openTaskEditor("first", firstDate)
        await { state.editorDraft != null }
        state.updateEditor { it.copy(title = "Edited future", timeBlockEnabled = true,
            startText = "12:30", endText = "13:15", alertEnabled = true) }
        state.saveEditor()
        started.await()
        selectAndWait(state, secondDate)
        val revision = state.calendarStatsRevision
        release.complete(Unit)
        await { state.reminderScheduleRevision == 1 && state.calendarStatsRevision > revision }

        val saved = requireNotNull(local.getTask(firstDate, "first"))
        assertEquals(firstDate, saved.date)
        assertEquals("Edited future", saved.title)
        assertEquals(ScheduleBlock(750, 795, true), saved.schedule)
        assertEquals(unchanged, dao.getById(secondDate.toString(), "second"))
        assertNull(state.editorDraft)
    }

    @Test
    fun deletingAFutureTaskRefreshesRemindersAfterLeavingItsDate() = runBlocking {
        val unchanged = task("second", secondDate, ScheduleBlock(600, 630))
        dao.upsertAll(listOf(task("first", firstDate, ScheduleBlock(750, 810, true)), unchanged))
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val delayed = object : TaskRepository by local {
            override suspend fun deleteTask(date: LocalDate, taskId: String) {
                started.complete(Unit)
                release.await()
                local.deleteTask(date, taskId)
            }
        }
        val state = ready(CoroutineScope(coroutineContext), delayed)
        selectAndWait(state, firstDate)
        state.openTaskEditor("first", firstDate)
        await { state.editorDraft != null }
        state.deleteEditingTask()
        started.await()
        selectAndWait(state, secondDate)
        val revision = state.calendarStatsRevision
        release.complete(Unit)
        await { state.reminderScheduleRevision == 1 && state.calendarStatsRevision > revision }

        assertNull(local.getStoredTask(firstDate, "first"))
        assertEquals(unchanged, dao.getById(secondDate.toString(), "second"))
    }

    private fun delayedSchedules(started: CompletableDeferred<Unit>, release: CompletableDeferred<Unit>) =
        object : TaskRepository by local {
            override suspend fun setSchedule(date: LocalDate, taskId: String, schedule: ScheduleBlock?) {
                started.complete(Unit)
                release.await()
                local.setSchedule(date, taskId, schedule)
            }
        }

    private suspend fun ready(scope: CoroutineScope, repository: TaskRepository): TimeBoxingAppState =
        TimeBoxingAppState(repository, today, scope).also { state -> await { state.selectedDateTasksLoaded } }

    private suspend fun selectAndWait(state: TimeBoxingAppState, date: LocalDate) {
        state.selectDate(date)
        await { state.selectedDate == date && state.selectedDateTasksLoaded }
    }

    private suspend fun await(condition: () -> Boolean) = withTimeout(5_000) {
        while (!condition()) delay(1)
    }

    private fun task(id: String, date: LocalDate, schedule: ScheduleBlock? = null) = DailyTaskEntity(
        id, null, date.toString(), id, null, "", false, false,
        schedule?.startMinute, schedule?.endMinute, schedule?.reminderEnabled ?: false, "ONE_OFF"
    )
}
