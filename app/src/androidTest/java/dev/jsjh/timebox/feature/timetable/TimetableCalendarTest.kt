package dev.jsjh.timebox.feature.timetable

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.jsjh.timebox.R
import dev.jsjh.timebox.domain.model.DailyTask
import dev.jsjh.timebox.domain.model.ScheduleBlock
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TimetableCalendarTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 9, 23)
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val addLabel get() = context.getString(R.string.calendar_add_for_date)

    @Test
    fun unscheduledShowsUnfinishedFirstPreservingEachGroupsOrderAndClickTargets() {
        val tasks = listOf(
            trayTask("done-first", true),
            trayTask("pending-first"),
            trayTask("done-second", true),
            trayTask("pending-second")
        )
        var openedId: String? = null
        setScreen(date = today, tasks = { tasks }, onOpen = { openedId = it })
        compose.onNodeWithText(context.getString(R.string.timetable_unscheduled)).performClick()

        assertTrayOrder("pending-first", "pending-second", "done-first", "done-second")
        compose.onNodeWithText("done-first").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("done-first", openedId) }
        assertEquals(listOf("done-first", "pending-first", "done-second", "pending-second"), tasks.map { it.id })
    }

    @Test
    fun unscheduledUpdatesOrderWhenCompletionIsChangedOrUndone() {
        val tasks = mutableStateOf(listOf(
            trayTask("done-first", true),
            trayTask("pending-first"),
            trayTask("done-second", true),
            trayTask("pending-second")
        ))
        setScreen(date = today, tasks = { tasks.value })
        compose.onNodeWithText(context.getString(R.string.timetable_unscheduled)).performClick()
        assertTrayOrder("pending-first", "pending-second", "done-first", "done-second")

        compose.runOnIdle {
            tasks.value = tasks.value.map { if (it.id == "pending-first") it.copy(isCompleted = true) else it }
        }
        assertTrayOrder("pending-second", "done-first", "pending-first", "done-second")

        compose.runOnIdle {
            tasks.value = tasks.value.map { if (it.id == "done-first") it.copy(isCompleted = false) else it }
        }
        assertTrayOrder("done-first", "pending-second", "pending-first", "done-second")
    }

    private fun trayTask(id: String, completed: Boolean = false) =
        DailyTask(id = id, date = today, title = id, isCompleted = completed)

    private fun assertTrayOrder(vararg titles: String) {
        val tops = titles.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertTrue("Unexpected tray order: $titles at $tops", tops.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun todayKeepsExistingTimelineButDateHeaderOpensCalendarWithAddButton() {
        setScreen(date = today)

        compose.onNodeWithText(addLabel).assertDoesNotExist()
        compose.onNodeWithTag("timetable_date_picker").performClick()
        compose.onNodeWithText(addLabel).assertIsDisplayed()
    }

    @Test
    fun futureTimelineAndCalendarAddToTheirSelectedDate() {
        val future = LocalDate.of(2026, 10, 4)
        var addedDate: LocalDate? = null
        var selectedDate: LocalDate? = null
        setScreen(date = future, onAdd = { addedDate = it }, onSelect = { selectedDate = it })

        compose.onNodeWithText(addLabel).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(future, addedDate) }

        compose.onNodeWithTag("timetable_date_picker").performClick()
        compose.onNodeWithText("8").performScrollTo().performClick()
        compose.onNodeWithText(addLabel).assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(LocalDate.of(2026, 10, 8), addedDate)
            assertEquals(addedDate, selectedDate)
        }
    }

    @Test
    fun futureUnscheduledTaskCanBeOpenedAndDraggedIntoTimeline() {
        val future = today.plusDays(1)
        val task = trayTask("future-unscheduled").copy(date = future)
        var openedId: String? = null
        var placed: Pair<String, ScheduleBlock>? = null
        setScreen(
            date = future,
            tasks = { listOf(task) },
            onOpen = { openedId = it },
            onSchedule = { id, schedule -> placed = id to schedule }
        )

        compose.onNodeWithText(context.getString(R.string.calendar_readonly)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.timetable_unscheduled)).performClick()
        compose.onNodeWithText(task.title).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(task.id, openedId) }

        dragTrayTask(task.title)
        compose.runOnIdle {
            assertEquals(task.id, placed?.first)
            val schedule = requireNotNull(placed).second
            assertEquals(60, schedule.endMinute - schedule.startMinute)
            assertEquals(0, schedule.startMinute % 15)
            assertTrue(schedule.startMinute in 0..(24 * 60 - 60))
        }
    }

    @Test
    fun futureScheduledTaskCanBeOpenedForEditing() {
        val future = today.plusDays(1)
        val task = trayTask("future-scheduled").copy(
            date = future,
            schedule = ScheduleBlock(14 * 60, 15 * 60)
        )
        var openedId: String? = null
        var completedId: String? = null
        setScreen(
            date = future, tasks = { listOf(task) }, onOpen = { openedId = it },
            onComplete = { completedId = it }
        )

        compose.onNodeWithTag("timetable_completion").performScrollTo().assertIsNotEnabled()
            .performTouchInput { click() }
        compose.runOnIdle { assertNull(completedId) }

        compose.onNodeWithText(task.title).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(task.id, openedId) }
    }

    @Test
    fun todayScheduledTaskCanStillBeCompleted() {
        val task = trayTask("today-scheduled").copy(schedule = ScheduleBlock(14 * 60, 15 * 60))
        var completedId: String? = null
        setScreen(date = today, tasks = { listOf(task) }, onComplete = { completedId = it })

        compose.onNodeWithTag("timetable_completion").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(task.id, completedId) }
    }

    @Test
    fun civilTodayBeforeAppDayStartIsEditableButNotCompletable() {
        val task = trayTask("early-morning-plan").copy(schedule = ScheduleBlock(14 * 60, 15 * 60))
        var openedId: String? = null
        setScreen(
            date = today, appToday = today.minusDays(1), calendarToday = today,
            tasks = { listOf(task) }, onOpen = { openedId = it }
        )

        compose.onNodeWithText(context.getString(R.string.calendar_readonly)).assertDoesNotExist()
        compose.onNodeWithText(task.title).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(task.id, openedId) }
        compose.onNodeWithTag("timetable_completion").assertIsNotEnabled()
    }

    @Test
    fun cancellingFutureUnscheduledDragDoesNotPlaceTask() {
        val future = today.plusDays(1)
        val task = trayTask("cancel-future-tray").copy(date = future)
        var placed: ScheduleBlock? = null
        setScreen(date = future, tasks = { listOf(task) }, onSchedule = { _, schedule -> placed = schedule })
        compose.onNodeWithText(context.getString(R.string.timetable_unscheduled)).performClick()

        dragTrayTask(task.title, cancelled = true)

        compose.runOnIdle { assertNull(placed) }
        compose.onNodeWithText(task.title).assertIsDisplayed()
    }

    @Test
    fun futureScheduledDragKeepsDurationAndReminder() {
        val task = futureScheduledTask("move-future")
        var moved: ScheduleBlock? = null
        setScreen(date = task.date, tasks = { listOf(task) }, onSchedule = { _, schedule -> moved = schedule })

        dragScheduledTask(task.title)

        compose.runOnIdle {
            val schedule = requireNotNull(moved)
            // Edge auto-scroll can change the move direction while the long press is held.
            assertTrue(schedule.startMinute != requireNotNull(task.schedule).startMinute)
            assertEquals(requireNotNull(task.schedule).durationMinutes, schedule.durationMinutes)
            assertEquals(0, schedule.startMinute % 15)
            assertTrue(schedule.startMinute in 0..(24 * 60 - schedule.durationMinutes))
            assertTrue(schedule.reminderEnabled)
        }
    }

    @Test
    fun cancellingFutureScheduledDragDoesNotMoveTask() {
        val task = futureScheduledTask("cancel-future-scheduled")
        var moved: ScheduleBlock? = null
        setScreen(date = task.date, tasks = { listOf(task) }, onSchedule = { _, schedule -> moved = schedule })

        dragScheduledTask(task.title, cancelled = true)

        compose.runOnIdle { assertNull(moved) }
        compose.onNodeWithText(task.title).assertIsDisplayed()
    }

    @Test
    fun futureScheduledTaskCanChangeDurationAndReturnToUnscheduled() {
        val task = futureScheduledTask("resize-future")
        var changed: ScheduleBlock? = null
        var unscheduledId: String? = null
        setScreen(
            date = task.date, tasks = { listOf(task) },
            onSchedule = { _, schedule -> changed = schedule }, onUnschedule = { unscheduledId = it }
        )

        compose.onNodeWithText("60m").performScrollTo().performClick()
        compose.onNodeWithText("90m").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(task.schedule?.copy(endMinute = 15 * 60 + 30), changed) }
        compose.onNodeWithTag("timetable_unschedule").performClick()
        compose.runOnIdle { assertEquals(task.id, unscheduledId) }
    }

    private fun futureScheduledTask(id: String) = trayTask(id).copy(
        date = today.plusDays(1), schedule = ScheduleBlock(14 * 60, 15 * 60, reminderEnabled = true)
    )

    private fun dragTrayTask(title: String, cancelled: Boolean = false) {
        val taskBounds = compose.onNodeWithText(title).getUnclippedBoundsInRoot()
        val dropY = compose.onNodeWithText(addLabel).getUnclippedBoundsInRoot().bottom + 36.dp
        val dragDelta = with(compose.density) { (dropY - (taskBounds.top + taskBounds.bottom) / 2).toPx() }
        compose.onNodeWithText(title).performTouchInput {
            down(center)
            advanceEventTime(700)
            moveTo(center + Offset(0f, dragDelta), delayMillis = 100)
            if (cancelled) cancel() else up()
        }
    }

    private fun dragScheduledTask(title: String, cancelled: Boolean = false) {
        val node = compose.onNodeWithText(title).performScrollTo()
        val dragDelta = with(compose.density) { 40.dp.toPx() }
        node.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(700)
        node.performTouchInput {
            repeat(4) { step ->
                moveTo(center + Offset(0f, dragDelta * (step + 1) / 4), delayMillis = 100)
            }
            if (cancelled) cancel() else up()
        }
    }

    @Test
    fun pastScheduledAndUnscheduledTasksRemainReadOnly() {
        val past = today.minusDays(1)
        val scheduled = trayTask("past-scheduled").copy(
            date = past,
            schedule = ScheduleBlock(14 * 60, 15 * 60)
        )
        val unscheduled = trayTask("past-unscheduled").copy(date = past)
        setScreen(date = past, tasks = { listOf(scheduled, unscheduled) })

        compose.onNodeWithText(context.getString(R.string.calendar_readonly)).assertIsDisplayed()
        compose.onNodeWithText(scheduled.title).assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.timetable_unscheduled)).performClick()
        compose.onNodeWithText(unscheduled.title).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun pastDatesHaveNoAddButtonInTimelineOrCalendar() {
        setScreen(date = today.minusDays(1))

        compose.onNodeWithText(addLabel).assertDoesNotExist()
        compose.onNodeWithTag("timetable_date_picker").performClick()
        compose.onNodeWithText(addLabel).assertDoesNotExist()
    }

    @Test
    fun calendarAddButtonStaysVisibleAndStationaryWhenContentScrolls() {
        setScreen(date = today)
        compose.onNodeWithTag("timetable_date_picker").performClick()
        val before = compose.onNodeWithText(addLabel).getUnclippedBoundsInRoot()

        compose.onNodeWithTag("calendar_content").performTouchInput { swipeUp() }

        compose.onNodeWithText(addLabel).assertIsDisplayed()
        assertEquals(before, compose.onNodeWithText(addLabel).getUnclippedBoundsInRoot())
    }

    @Test
    fun weeklySummaryUsesCivilDateEvenBeforeDayStartAndWhileViewingAnotherMonth() {
        val sunday = LocalDate.of(2026, 9, 27)
        val requestedDates = mutableSetOf<LocalDate>()
        setScreen(
            date = LocalDate.of(2026, 12, 25),
            appToday = sunday.minusDays(1),
            calendarToday = sunday,
            stats = { dates ->
                requestedDates.addAll(dates)
                dates.associateWith { date -> if (date == sunday) 1 to 2 else 0 to 0 }
            }
        )

        compose.onNodeWithTag("timetable_date_picker").performClick()
        compose.onNodeWithText(context.getString(R.string.calendar_week_summary, 1, 2)).assertIsDisplayed()
        compose.runOnIdle {
            assertTrue((0L..6L).all { sunday.plusDays(it) in requestedDates })
        }
    }

    @Test
    fun refreshedDataUpdatesSummaryEvenWhenVisibleTasksDoNotChange() {
        val revision = mutableStateOf(0)
        setScreen(
            date = today,
            refreshKey = { revision.value },
            stats = { dates -> dates.associateWith { if (it == today) (revision.value + 1) to 2 else 0 to 0 } }
        )
        compose.onNodeWithTag("timetable_date_picker").performClick()
        compose.onNodeWithText(context.getString(R.string.calendar_week_summary, 1, 2)).assertIsDisplayed()

        compose.runOnIdle { revision.value++ }

        compose.onNodeWithText(context.getString(R.string.calendar_week_summary, 2, 2)).assertIsDisplayed()
    }

    @Test
    fun slowStatsShowLoadingInsteadOfAnEmptyWeek() {
        val result = CompletableDeferred<Map<LocalDate, Pair<Int, Int>>>()
        setScreen(date = today, stats = { result.await() })
        compose.onNodeWithTag("timetable_date_picker").performClick()
        compose.onNodeWithText(context.getString(R.string.calendar_week_loading)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.calendar_week_summary, 0, 0)).assertDoesNotExist()

        compose.runOnIdle { result.complete(calendarWeekDates(today).associateWith { 1 to 2 }) }

        compose.onNodeWithText(context.getString(R.string.calendar_week_summary, 7, 14)).assertIsDisplayed()
    }

    @Test
    fun failedStatsRecoverOnRefreshWithoutClosingCalendar() {
        val revision = mutableStateOf(0)
        setScreen(date = today, refreshKey = { revision.value }, stats = { dates ->
            if (revision.value == 0) error("Simulated read failure")
            dates.associateWith { 0 to 0 }
        })
        compose.onNodeWithTag("timetable_date_picker").performClick()
        compose.onNodeWithText(context.getString(R.string.calendar_week_unavailable)).assertIsDisplayed()
        compose.onNodeWithText(addLabel).assertIsDisplayed()

        compose.runOnIdle { revision.value++ }

        compose.onNodeWithText(context.getString(R.string.calendar_week_summary, 0, 0)).assertIsDisplayed()
    }

    @Test
    fun staleStatsCannotOverwriteNewRepositoryResults() {
        val revision = mutableStateOf(0)
        val oldResult = CompletableDeferred<Map<LocalDate, Pair<Int, Int>>>()
        setScreen(date = today, refreshKey = { revision.value }, stats = { dates ->
            if (revision.value == 0) oldResult.await() else dates.associateWith { 1 to 2 }
        })
        compose.onNodeWithTag("timetable_date_picker").performClick()
        compose.onNodeWithText(context.getString(R.string.calendar_week_loading)).assertIsDisplayed()

        compose.runOnIdle { revision.value++ }
        compose.onNodeWithText(context.getString(R.string.calendar_week_summary, 7, 14)).assertIsDisplayed()
        compose.runOnIdle { oldResult.complete(calendarWeekDates(today).associateWith { 0 to 0 }) }

        compose.onNodeWithText(context.getString(R.string.calendar_week_summary, 7, 14)).assertIsDisplayed()
    }

    @Test
    fun calendarClosePreservesTimelineScroll() {
        setScreen(date = today)
        compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
        val before = compose.onNode(hasScrollAction()).fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue(before > 0f)

        compose.onNodeWithTag("timetable_date_picker").performClick()
        compose.onNodeWithText("\u00D7").performClick()

        val after = compose.onNode(hasScrollAction()).fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertEquals(before, after, 1f)
    }

    @Test
    fun selectedDateAndAddActionSurviveStateRestoration() {
        val restoration = StateRestorationTester(compose)
        var addedDate: LocalDate? = null
        setScreen(date = LocalDate.of(2026, 10, 4), onAdd = { addedDate = it }, restoration = restoration)
        compose.onNodeWithTag("timetable_date_picker").performClick()
        compose.onNodeWithText("8").performScrollTo().performClick()

        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(addLabel).assertIsDisplayed().performClick()

        compose.runOnIdle { assertEquals(LocalDate.of(2026, 10, 8), addedDate) }
    }

    @Test
    fun newLabelsFitSmallScreensWithLargeFontsInEverySupportedLanguage() {
        val language = mutableStateOf("en")
        setScreen(date = today, width = 320.dp, fontScale = 2f, language = { language.value })
        compose.onNodeWithTag("timetable_date_picker").performClick()

        listOf("en", "ko", "es", "hi", "fil", "zu", "fa", "sn", "fr", "de").forEach { tag ->
            compose.runOnIdle { language.value = tag }
            val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(tag))
            })
            listOf(
                localized.getString(R.string.calendar_add_for_date),
                localized.getString(R.string.calendar_week_summary, 0, 0)
            ).forEach { text ->
                val layouts = mutableListOf<TextLayoutResult>()
                compose.onNodeWithText(text, useUnmergedTree = true)
                    .assertIsDisplayed()
                    .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                assertTrue("Missing text layout for $tag: $text", layouts.isNotEmpty())
                layouts.forEach {
                    assertFalse(
                        "Clipped text for $tag: $text; size=${it.size}, lines=${it.lineCount}, " +
                            "width=${it.didOverflowWidth}, height=${it.didOverflowHeight}, " +
                            "constraints=${it.layoutInput.constraints}, paragraph=${it.multiParagraph.width} x ${it.multiParagraph.height}",
                        it.hasVisualOverflow
                    )
                }
            }
        }
    }

    private fun setScreen(
        date: LocalDate,
        appToday: LocalDate = today,
        calendarToday: LocalDate = today,
        onAdd: (LocalDate) -> Unit = {},
        onSelect: (LocalDate) -> Unit = {},
        refreshKey: () -> Any? = { Unit },
        stats: suspend (List<LocalDate>) -> Map<LocalDate, Pair<Int, Int>> = { dates -> dates.associateWith { 0 to 0 } },
        width: Dp = 360.dp,
        fontScale: Float = 1f,
        language: () -> String = { "en" },
        restoration: StateRestorationTester? = null,
        tasks: () -> List<DailyTask> = { emptyList() },
        onOpen: (String) -> Unit = {},
        onSchedule: (String, ScheduleBlock) -> Unit = { _, _ -> },
        onComplete: (String) -> Unit = {},
        onUnschedule: (String) -> Unit = {}
    ) {
        val content: @androidx.compose.runtime.Composable () -> Unit = {
            val configuration = Configuration(LocalConfiguration.current).apply {
                setLocale(Locale.forLanguageTag(language()))
                this.fontScale = fontScale
            }
            val localized = LocalContext.current.createConfigurationContext(configuration)
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides configuration,
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
                LocalLayoutDirection provides if (language() == "fa") LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Box(Modifier.size(width = width, height = 600.dp)) {
                    TimetableScreen(
                        modifier = Modifier.fillMaxSize(),
                        tasks = tasks(),
                        date = date,
                        currentTime = LocalTime.of(1, 30),
                        showCurrentTime = date == appToday,
                        onPreviousDay = {},
                        onNextDay = {},
                        onToday = {},
                        today = appToday,
                        calendarToday = calendarToday,
                        calendarStatsRefreshKey = refreshKey(),
                        calendarStatsForDates = { stats(it) },
                        onSelectDate = onSelect,
                        onAddTaskForDate = onAdd,
                        onOpenTask = onOpen,
                        onToggleComplete = onComplete,
                        onMoveToUnscheduled = onUnschedule,
                        onUpdateSchedule = onSchedule,
                        onAddTask = {}
                    )
                }
            }
        }
        if (restoration != null) restoration.setContent(content) else compose.setContent(content)
    }
}
