package com.example.loom.ui.habits

import com.example.loom.data.local.entity.Habit
import com.example.loom.ui.health.Streak
import com.example.loom.ui.health.StreakCalculator
import java.time.LocalDate

/** A habit as shown for today: whether it's done and its streak. */
data class HabitToday(val habit: Habit, val done: Boolean, val streak: Streak)

/** A habit's history for the Habits screen. */
data class HabitStats(
    val habit: Habit,
    val streak: Streak,
    /** Last [HabitMath.HISTORY_DAYS] days, oldest first: true done, false missed, null not scheduled. */
    val history: List<Boolean?>,
    val doneThisWeek: Int,
    val scheduledThisWeek: Int
)

object HabitMath {
    const val HISTORY_DAYS = 84 // 12 weeks

    /** Done / missed / not applicable (not scheduled, before the habit existed, or today not ticked yet is still "missed" but never breaks a streak). */
    fun status(habit: Habit, date: LocalDate, checked: Set<String>): Boolean? = when {
        date.isBefore(habit.startDate()) -> null
        !habit.isScheduledOn(date) -> null
        else -> date.toString() in checked
    }

    fun streak(habit: Habit, checked: Set<String>, today: LocalDate): Streak =
        StreakCalculator.compute({ status(habit, it, checked) }, maxOf(habit.startDate(), today.minusDays(365)), today)

    fun today(habits: List<Habit>, checksByHabit: Map<Int, Set<String>>, today: LocalDate): List<HabitToday> =
        habits.filter { !it.archived && it.isScheduledOn(today) }
            .sortedWith(compareBy<Habit> { Habit.TIMES.indexOf(it.timeOfDay).let { i -> if (i < 0) Habit.TIMES.size else i } }.thenBy { it.orderIndex })
            .map { h ->
                val checked = checksByHabit[h.id].orEmpty()
                HabitToday(h, today.toString() in checked, streak(h, checked, today))
            }

    fun stats(habit: Habit, checked: Set<String>, today: LocalDate, weekStart: java.time.DayOfWeek = java.time.DayOfWeek.MONDAY): HabitStats {
        val history = (HISTORY_DAYS - 1 downTo 0).map { status(habit, today.minusDays(it.toLong()), checked) }
        val startOfWeek = today.minusDays(((today.dayOfWeek.value - weekStart.value + 7) % 7).toLong())
        val weekDays = generateSequence(startOfWeek) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList()
        val weekStatuses = weekDays.map { status(habit, it, checked) }
        return HabitStats(
            habit = habit,
            streak = streak(habit, checked, today),
            history = history,
            doneThisWeek = weekStatuses.count { it == true },
            scheduledThisWeek = weekStatuses.count { it != null }
        )
    }
}
