package com.example.loom.ui.health

import com.example.loom.data.local.entity.FastingSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Supplements of the day in the order they are taken. */
val SUPPLEMENT_TIMES = listOf("Morning", "Afternoon", "Evening", "Before Bed", "Anytime")

fun supplementTimeRank(timeOfUse: String): Int = SUPPLEMENT_TIMES.indexOf(timeOfUse).let { if (it < 0) SUPPLEMENT_TIMES.size else it }

/**
 * "Every n days" is stored as "n" (older items, counted from 1970) or "n@2026-12-04" (counted from that
 * start date, which is always a day it is taken).
 */
object SupplementInterval {
    fun encode(days: Int, start: LocalDate): String = "$days@$start"

    fun days(value: String): Int = value.substringBefore('@').trim().toIntOrNull()?.takeIf { it > 0 } ?: 1

    fun start(value: String): LocalDate? = value.substringAfter('@', "").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }

    fun isDue(value: String, date: LocalDate): Boolean {
        val n = days(value)
        val start = start(value) ?: return date.toEpochDay() % n == 0L
        val diff = date.toEpochDay() - start.toEpochDay()
        return diff >= 0 && diff % n == 0L
    }
}

object FastingMath {
    // The logical day the fast ended (a fast ending at 01:00 counts for the day before, like everything else)
    private fun endDate(s: FastingSession, zone: ZoneId): LocalDate = LocalDate.parse(com.example.loom.util.DateUtils.logicalDateId(s.endMillis, zone))

    /** Days in a row (up to [today]) that had a fast reaching its goal; today not done yet doesn't break it. */
    fun streak(sessions: List<FastingSession>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Streak {
        val reachedDays = sessions.filter { it.reachedGoal }.mapTo(HashSet()) { endDate(it, zone) }
        if (reachedDays.isEmpty()) return Streak()
        val from = reachedDays.min()
        return StreakCalculator.compute({ d -> d in reachedDays }, from, today)
    }

    /** "16 h 05 m" style. */
    fun formatDuration(millis: Long): String {
        val m = (millis.coerceAtLeast(0L) / 60_000L)
        return "%d h %02d m".format(m / 60, m % 60)
    }
}

/** The newest value of one body measurement and how it changed since the entry before. */
data class MeasurementLatest(val field: String, val value: Float, val date: LocalDate, val change: Float?, val previousDate: LocalDate?)

object MeasurementMath {
    val FIELDS = listOf("Waist", "Chest", "Arms", "Thighs", "Hips", "Neck", "Body fat")

    fun unit(field: String) = if (field == "Body fat") "%" else com.example.loom.util.Units.lengthUnit
    /** A stored value (cm) in the chosen unit, and back (body fat stays a percentage) */
    fun show(field: String, v: Float) = if (field == "Body fat") v else com.example.loom.util.Units.toLength(v)
    fun store(field: String, v: Float) = if (field == "Body fat") v else com.example.loom.util.Units.fromLength(v)

    /** [history]: each day's measurements, any order. Returns the latest per field in [FIELDS] order. */
    fun latest(history: List<Pair<LocalDate, Map<String, Float>>>): List<MeasurementLatest> {
        val sorted = history.sortedByDescending { it.first }
        val fields = FIELDS + sorted.flatMap { it.second.keys }.distinct().filter { it !in FIELDS }
        return fields.mapNotNull { field ->
            val entries = sorted.mapNotNull { (d, m) -> m[field]?.takeIf { it > 0f }?.let { d to it } }
            val newest = entries.firstOrNull() ?: return@mapNotNull null
            val previous = entries.getOrNull(1)
            MeasurementLatest(field, newest.second, newest.first, previous?.let { newest.second - it.second }, previous?.first)
        }
    }

    /** One field over time, oldest first, for its chart. */
    fun series(history: List<Pair<LocalDate, Map<String, Float>>>, field: String): List<Pair<LocalDate, Float>> =
        history.mapNotNull { (d, m) -> m[field]?.takeIf { it > 0f }?.let { d to it } }.sortedBy { it.first }
}
