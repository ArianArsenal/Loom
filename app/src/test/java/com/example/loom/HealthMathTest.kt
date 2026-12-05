package com.example.loom

import com.example.loom.data.local.entity.FastingSession
import com.example.loom.ui.health.FastingMath
import com.example.loom.ui.health.MeasurementMath
import com.example.loom.ui.health.SupplementInterval
import com.example.loom.ui.health.supplementTimeRank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class HealthMathTest {
    @Test
    fun supplementsSortByTimeOfDay() {
        val order = listOf("Anytime", "Before Bed", "Morning", "Evening", "Afternoon").sortedBy { supplementTimeRank(it) }
        assertEquals(listOf("Morning", "Afternoon", "Evening", "Before Bed", "Anytime"), order)
    }

    @Test
    fun intervalCountsFromItsStartDate() {
        val v = SupplementInterval.encode(3, LocalDate.of(2026, 12, 4))
        assertTrue(SupplementInterval.isDue(v, LocalDate.of(2026, 12, 4)))
        assertFalse(SupplementInterval.isDue(v, LocalDate.of(2026, 12, 5)))
        assertTrue(SupplementInterval.isDue(v, LocalDate.of(2026, 12, 7)))
        assertFalse(SupplementInterval.isDue(v, LocalDate.of(2026, 12, 1))) // before the start
        assertEquals(3, SupplementInterval.days(v))
    }

    @Test
    fun oldIntervalValuesStillWork() {
        assertEquals(2, SupplementInterval.days("2"))
        assertNull(SupplementInterval.start("2"))
        assertEquals(1, SupplementInterval.days("0")) // never divide by zero
    }

    private fun fast(day: Int, hours: Long, goal: Int): FastingSession {
        val end = LocalDate.of(2026, 12, day).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        return FastingSession(startMillis = end - hours * 3_600_000L, endMillis = end, goalHours = goal)
    }

    @Test
    fun fastingStreakCountsDaysThatReachedTheGoal() {
        val sessions = listOf(fast(1, 16, 16), fast(2, 17, 16), fast(3, 10, 16), fast(4, 16, 16), fast(5, 18, 16))
        val s = FastingMath.streak(sessions, LocalDate.of(2026, 12, 5), ZoneOffset.UTC)
        assertEquals(2, s.current) // the 3rd missed its goal
        assertEquals(2, s.best)
    }

    @Test
    fun measurementsShowLatestAndChange() {
        val history = listOf(
            LocalDate.of(2026, 11, 1) to mapOf("Waist" to 84f, "Chest" to 100f),
            LocalDate.of(2026, 12, 1) to mapOf("Waist" to 82.5f)
        )
        val latest = MeasurementMath.latest(history)
        val waist = latest.first { it.field == "Waist" }
        assertEquals(82.5f, waist.value)
        assertEquals(-1.5f, waist.change!!, 0.001f)
        val chest = latest.first { it.field == "Chest" }
        assertNull(chest.change) // only one entry
        assertEquals(listOf("Waist", "Chest"), latest.map { it.field }) // fixed field order
    }
}
