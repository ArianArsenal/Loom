package com.example.loom.util

import java.time.LocalDate

/**
 * Next due date of a recurring task. [interval] is "<n> DAYS|WEEKS|MONTHS", optionally followed by
 * the weekdays for weekly tasks as ISO numbers (1 = Monday … 7 = Sunday), e.g. "1 WEEKS 1,3,5".
 */
object Recurrence {
    fun weekdays(interval: String): Set<Int> =
        interval.trim().split(" ").getOrNull(2)?.split(",")?.mapNotNull { it.trim().toIntOrNull()?.takeIf { d -> d in 1..7 } }?.toSet().orEmpty()

    fun next(current: LocalDate, interval: String): LocalDate {
        val parts = interval.trim().split(" ")
        val amount = (parts.getOrNull(0)?.toIntOrNull() ?: 1).coerceAtLeast(1).toLong()
        return when (parts.getOrNull(1)) {
            "WEEKS" -> {
                val days = weekdays(interval).sorted()
                if (days.isEmpty()) return current.plusWeeks(amount)
                val today = current.dayOfWeek.value
                // Another selected day later this week, else the first selected day n weeks on
                days.firstOrNull { it > today }?.let { current.plusDays((it - today).toLong()) }
                    ?: current.minusDays((today - 1).toLong()).plusWeeks(amount).plusDays((days.first() - 1).toLong())
            }
            "MONTHS" -> current.plusMonths(amount)
            else -> current.plusDays(amount) // "DAYS", and "DAILY" from an old buggy default
        }
    }
}
