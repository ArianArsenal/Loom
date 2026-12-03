package com.example.loom

import com.example.loom.data.local.entity.Habit
import com.example.loom.ui.habits.HabitMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HabitMathTest {
    private val today = LocalDate.of(2026, 12, 3) // a Thursday
    private fun createdDaysAgo(days: Long) = today.minusDays(days).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun scheduledDays() {
        val weekdays = Habit(name = "Gym", daysOfWeek = "MON,WED,FRI")
        assertTrue(weekdays.isScheduledOn(LocalDate.of(2026, 12, 2)))  // Wednesday
        assertFalse(weekdays.isScheduledOn(today))                      // Thursday
        assertTrue(Habit(name = "Read").isScheduledOn(today))            // every day
    }

    @Test fun unscheduledDaysDontBreakStreaks() {
        val gym = Habit(id = 1, name = "Gym", daysOfWeek = "MON,WED,FRI", createdAt = createdDaysAgo(30))
        val checked = setOf("2026-11-27", "2026-11-30", "2026-12-02") // Fri, Mon, Wed
        val s = HabitMath.streak(gym, checked, today)
        assertEquals(3, s.current)
    }

    @Test fun todayNotDoneYetKeepsStreak() {
        val read = Habit(id = 2, name = "Read", createdAt = createdDaysAgo(10))
        val s = HabitMath.streak(read, setOf("2026-12-01", "2026-12-02"), today)
        assertEquals(2, s.current)
    }

    @Test fun daysBeforeCreationAreNotMissed() {
        val newHabit = Habit(id = 3, name = "Meditate", createdAt = createdDaysAgo(1))
        assertNull(HabitMath.status(newHabit, today.minusDays(5), emptySet()))
        assertEquals(1, HabitMath.streak(newHabit, setOf("2026-12-02"), today).current)
    }

    @Test fun habitAddedAfterMidnightCountsForTheDayStillInProgress() {
        // 00:30 on the 4th with a 2 a.m. rollover is still the 3rd for the app
        val createdAt = today.plusDays(1).atTime(0, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(today, Habit(name = "Late", createdAt = createdAt).startDate(rolloverHours = 2))
    }

    @Test fun todayListIsOrderedByTimeOfDay() {
        val habits = listOf(
            Habit(id = 1, name = "Journal", timeOfDay = Habit.TIME_EVENING),
            Habit(id = 2, name = "Stretch", timeOfDay = Habit.TIME_MORNING),
            Habit(id = 3, name = "Water plants", timeOfDay = Habit.TIME_ANYTIME),
            Habit(id = 4, name = "Old", archived = true)
        )
        val names = HabitMath.today(habits, mapOf(2 to setOf(today.toString())), today).map { it.habit.name to it.done }
        assertEquals(listOf("Stretch" to true, "Journal" to false, "Water plants" to false), names)
    }

    @Test fun weekCounts() {
        val read = Habit(id = 5, name = "Read", createdAt = createdDaysAgo(30))
        val stats = HabitMath.stats(read, setOf("2026-11-30", "2026-12-01"), today) // week starts Monday 30 Nov
        assertEquals(2, stats.doneThisWeek)
        assertEquals(4, stats.scheduledThisWeek)
        assertEquals(HabitMath.HISTORY_DAYS, stats.history.size)
    }
}
