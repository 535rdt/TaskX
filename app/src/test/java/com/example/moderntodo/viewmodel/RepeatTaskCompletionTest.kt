package com.example.moderntodo.viewmodel

import com.example.moderntodo.data.local.TaskEntity
import com.example.moderntodo.util.AlarmScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class RepeatTaskCompletionTest {

    private fun dayAt(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long {
        return Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `unmarking completed repeat task identifies only its pending spawned clone`() {
        val originalDate = dayAt(2026, Calendar.DECEMBER, 2, 0, 0)
        val nextDate = dayAt(2026, Calendar.DECEMBER, 3, 0, 0)

        val parentTask = TaskEntity(
            id = 10,
            title = "Daily Workout",
            isCompleted = true,
            dueDate = originalDate,
            repeatMode = "Daily"
        )
        val spawnedClone = TaskEntity(
            id = 11,
            syncId = "repeat_from_10_17962000_abc123",
            title = "Daily Workout",
            isCompleted = false,
            dueDate = nextDate,
            repeatMode = "Daily"
        )
        val completedOlderOccurrence = TaskEntity(
            id = 9,
            syncId = "repeat_from_8_17961000_xyz789",
            title = "Daily Workout",
            isCompleted = true,
            dueDate = dayAt(2026, Calendar.DECEMBER, 1, 0, 0),
            repeatMode = "Daily"
        )
        val unrelatedSameTitlePending = TaskEntity(
            id = 12,
            syncId = "task_999",
            title = "Daily Workout",
            isCompleted = false,
            dueDate = dayAt(2026, Calendar.DECEMBER, 10, 0, 0),
            repeatMode = "Daily"
        )

        val clones = TaskViewModel.findSpawnedRepeatClones(
            parentTask,
            listOf(parentTask, spawnedClone, completedOlderOccurrence, unrelatedSameTitlePending)
        )

        assertEquals(listOf(spawnedClone), clones)
        assertEquals(originalDate, parentTask.dueDate)
    }

    @Test
    fun `computeTriggerTime schedules next alarm without mutating original task dueDate`() {
        val originalDate = dayAt(2026, Calendar.DECEMBER, 2, 0, 0)
        val originalTime = dayAt(2026, Calendar.DECEMBER, 2, 14, 0)
        val task = TaskEntity(
            id = 20,
            title = "Drink Water",
            dueDate = originalDate,
            dueTime = originalTime,
            hasAlarm = true,
            repeatMode = "Daily",
            repeatInterval = 1,
            repeatUnit = "Days"
        )

        val trigger = AlarmScheduler.computeTriggerTime(task, fromTime = dayAt(2026, Calendar.DECEMBER, 2, 14, 1))
        assertNotNull(trigger)
        assertTrue(trigger!! > originalTime)
        assertEquals(originalDate, task.dueDate)
        assertEquals(originalTime, task.dueTime)
    }
}
