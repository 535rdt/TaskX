package com.example.moderntodo.viewmodel

import com.example.moderntodo.data.local.TaskEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TaskVisibilityRuleTest {

    private fun dayAt(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long {
        return Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private val now = dayAt(2026, Calendar.DECEMBER, 1, 16, 0)

    @Test
    fun `repeat task with future dueDate is hidden until due date arrives`() {
        val tomorrowTask = TaskEntity(
            title = "Daily standup",
            repeatMode = "Daily",
            dueDate = dayAt(2026, Calendar.DECEMBER, 2, 0, 0)
        )
        assertFalse(TaskViewModel.isTaskVisibleByDueRule(tomorrowTask, showThreeDaysEarly = false, nowMs = now))
    }

    @Test
    fun `repeat task due today or overdue is shown`() {
        val todayEveningTask = TaskEntity(
            title = "Evening stretch",
            repeatMode = "Daily",
            dueDate = dayAt(2026, Calendar.DECEMBER, 1, 0, 0),
            dueTime = dayAt(2026, Calendar.DECEMBER, 1, 21, 0)
        )
        val overdueTask = TaskEntity(
            title = "Missed repeat",
            repeatMode = "Weekly",
            dueDate = dayAt(2026, Calendar.NOVEMBER, 30, 0, 0)
        )
        assertTrue(TaskViewModel.isTaskVisibleByDueRule(todayEveningTask, showThreeDaysEarly = false, nowMs = now))
        assertTrue(TaskViewModel.isTaskVisibleByDueRule(overdueTask, showThreeDaysEarly = false, nowMs = now))
    }

    @Test
    fun `repeat task with future repeatStarts and no dueDate is hidden until start date`() {
        val futureRepeat = TaskEntity(
            title = "Future habit",
            repeatMode = "Daily",
            repeatStarts = dayAt(2026, Calendar.DECEMBER, 5, 9, 0)
        )
        assertFalse(TaskViewModel.isTaskVisibleByDueRule(futureRepeat, showThreeDaysEarly = false, nowMs = now))
    }

    @Test
    fun `repeat task respects three day early toggle when enabled`() {
        val inTwoDays = TaskEntity(
            title = "Two days ahead",
            repeatMode = "Daily",
            dueDate = dayAt(2026, Calendar.DECEMBER, 3, 0, 0)
        )
        val inFiveDays = TaskEntity(
            title = "Five days ahead",
            repeatMode = "Weekly",
            dueDate = dayAt(2026, Calendar.DECEMBER, 6, 0, 0)
        )
        assertTrue(TaskViewModel.isTaskVisibleByDueRule(inTwoDays, showThreeDaysEarly = true, nowMs = now))
        assertFalse(TaskViewModel.isTaskVisibleByDueRule(inFiveDays, showThreeDaysEarly = true, nowMs = now))
    }

    @Test
    fun `non-repeat task always shows until completed regardless of due date`() {
        val futureSingle = TaskEntity(
            title = "Buy flight ticket",
            repeatMode = null,
            dueDate = dayAt(2026, Calendar.DECEMBER, 20, 0, 0)
        )
        val noneModeSingle = TaskEntity(
            title = "Submit tax form",
            repeatMode = "None",
            dueDate = dayAt(2026, Calendar.DECEMBER, 25, 0, 0)
        )
        val undatedSingle = TaskEntity(
            title = "Clean desk",
            repeatMode = "Off"
        )
        assertTrue(TaskViewModel.isTaskVisibleByDueRule(futureSingle, showThreeDaysEarly = false, nowMs = now))
        assertTrue(TaskViewModel.isTaskVisibleByDueRule(noneModeSingle, showThreeDaysEarly = false, nowMs = now))
        assertTrue(TaskViewModel.isTaskVisibleByDueRule(undatedSingle, showThreeDaysEarly = false, nowMs = now))
    }
}
