package com.example.loom.data.birthdays

import com.example.loom.data.local.entity.Birthday
import com.example.loom.util.Jalali
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** A birthday's next date, how far away it is and the age the person turns (when the year is known). */
data class UpcomingBirthday(val birthday: Birthday, val date: LocalDate, val daysLeft: Int, val turns: Int?)

object BirthdayMath {
    const val RTL_ISOLATE = "\u2067"
    const val POP_ISOLATE = "\u2069"

    /** Days a month can have in that calendar (Feb 29 and Esfand 30 allowed; moved in short years). */
    fun maxDay(calendar: String, month: Int): Int =
        if (calendar == Birthday.JALALI) (if (month <= 6) 31 else 30) else Month.of(month).maxLength()

    /** The birthday on or after [from] (Gregorian). Feb 29 is Feb 28, Esfand 30 is Esfand 29 in short years. */
    fun nextOccurrence(b: Birthday, from: LocalDate): LocalDate {
        if (b.isJalali) {
            val jy = Jalali.fromGregorian(from).year
            for (y in jy..jy + 1) {
                val date = Jalali.toGregorian(y, b.month, b.day.coerceAtMost(Jalali.monthLength(y, b.month)))
                if (!date.isBefore(from)) return date
            }
            return Jalali.toGregorian(jy + 2, b.month, b.day.coerceAtMost(Jalali.monthLength(jy + 2, b.month)))
        }
        for (y in from.year..from.year + 1) {
            val month = Month.of(b.month)
            val date = LocalDate.of(y, month, b.day.coerceAtMost(month.length(java.time.Year.isLeap(y.toLong()))))
            if (!date.isBefore(from)) return date
        }
        return LocalDate.of(from.year + 2, b.month, b.day.coerceAtMost(28))
    }

    /** The age reached on [occurrence], counted in the birthday's own calendar; null without a year. */
    fun turns(b: Birthday, occurrence: LocalDate): Int? {
        val y = b.year ?: return null
        val age = (if (b.isJalali) Jalali.fromGregorian(occurrence).year else occurrence.year) - y
        return age.takeIf { it > 0 }
    }

    fun upcoming(b: Birthday, today: LocalDate): UpcomingBirthday {
        val next = nextOccurrence(b, today)
        return UpcomingBirthday(b, next, ChronoUnit.DAYS.between(today, next).toInt(), turns(b, next))
    }

    /** Everyone sorted by how soon their birthday comes (today first), then by name. */
    fun sorted(list: List<Birthday>, today: LocalDate): List<UpcomingBirthday> =
        list.map { upcoming(it, today) }.sortedWith(compareBy<UpcomingBirthday> { it.daysLeft }.thenBy { it.birthday.name.lowercase() })

    /** Birthdays falling on each day from [from] to [to] (both included), for the month grid. */
    fun occurrencesBetween(list: List<Birthday>, from: LocalDate, to: LocalDate): Map<LocalDate, List<Birthday>> {
        val result = mutableMapOf<LocalDate, MutableList<Birthday>>()
        list.forEach { b ->
            var date = nextOccurrence(b, from)
            while (!date.isAfter(to)) {
                result.getOrPut(date) { mutableListOf() } += b
                date = nextOccurrence(b, date.plusDays(1))
            }
        }
        return result
    }

    /**
     * "12 March 1999" / "۱۲ آذر ۱۳۷۸" in the birthday's own calendar. The Persian date is wrapped in a
     * right-to-left isolate so it keeps its order inside English text ("· turns 27").
     */
    fun dateLabel(b: Birthday): String =
        if (b.isJalali) RTL_ISOLATE + Jalali.persianDigits("${b.day} ${Jalali.monthNames[b.month - 1]}" + (b.year?.let { " $it" } ?: "")) + POP_ISOLATE
        else "${b.day} ${Month.of(b.month).getDisplayName(TextStyle.FULL, Locale.getDefault())}" + (b.year?.let { " $it" } ?: "")

    /** "Today", "Tomorrow", "in 12 days". */
    fun daysLeftLabel(days: Int): String = when (days) {
        0 -> "Today"
        1 -> "Tomorrow"
        else -> "in $days days"
    }

    /**
     * A contact's birthday as stored by Android contacts: "1999-03-12", "--03-12" (no year) or
     * "19990312". Returns (month, day, year?) or null when it can't be read.
     */
    fun parseContactDate(text: String): Triple<Int, Int, Int?>? {
        val s = text.trim().substringBefore('T')
        val (year, month, day) = when {
            s.startsWith("--") -> s.removePrefix("--").split("-").let { if (it.size == 2) Triple(null, it[0], it[1]) else return null }
            Regex("""\d{8}""").matches(s) -> Triple(s.substring(0, 4), s.substring(4, 6), s.substring(6, 8))
            else -> s.split("-").let { if (it.size == 3) Triple(it[0], it[1], it[2]) else return null }
        }
        val m = month.toIntOrNull() ?: return null
        val d = day.toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..maxDay(Birthday.GREGORIAN, m)) return null
        val y = year?.toIntOrNull()?.takeIf { it in 1900..2100 }
        return Triple(m, d, y)
    }
}
