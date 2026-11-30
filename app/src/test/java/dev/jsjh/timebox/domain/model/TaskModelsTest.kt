package dev.jsjh.timebox.domain.model

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskModelsTest {
    @Test
    fun endTimeOrNullHandlesEndOfDayWithoutThrowing() {
        val task = DailyTask(
            id = "late-night",
            date = LocalDate.of(2026, 10, 25),
            title = "Wrap up",
            schedule = ScheduleBlock(startMinute = 23 * 60, endMinute = 24 * 60)
        )

        assertEquals(LocalTime.of(23, 0), task.startTimeOrNull)
        assertEquals(LocalTime.MAX, task.endTimeOrNull)
    }

    @Test
    fun startAndEndTimeOrNullReturnExpectedTimesOrNull() {
        val scheduled = DailyTask(
            id = "midday",
            date = LocalDate.of(2026, 10, 25),
            title = "Focus",
            schedule = ScheduleBlock(startMinute = 9 * 60 + 30, endMinute = 11 * 60 + 15)
        )
        val unscheduled = scheduled.copy(schedule = null)

        assertEquals(LocalTime.of(9, 30), scheduled.startTimeOrNull)
        assertEquals(LocalTime.of(11, 15), scheduled.endTimeOrNull)
        assertNull(unscheduled.startTimeOrNull)
        assertNull(unscheduled.endTimeOrNull)
    }
}
