package com.example.loom

import com.example.loom.data.food.MacroAdjustment
import com.example.loom.data.local.entity.ConsumedFoodLog
import com.example.loom.util.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class FinalCheckTest {
    @Test
    fun aMomentBeforeTheNewDayHourBelongsToTheDayBefore() {
        DateUtils.rolloverOffsetHours = 2
        val utc = ZoneOffset.UTC
        val at1am = LocalDateTime.of(2026, 12, 5, 1, 0).toInstant(utc).toEpochMilli()
        val at3am = LocalDateTime.of(2026, 12, 5, 3, 0).toInstant(utc).toEpochMilli()
        assertEquals("2026-12-04", DateUtils.logicalDateId(at1am, utc))
        assertEquals("2026-12-05", DateUtils.logicalDateId(at3am, utc))
    }

    @Test
    fun theAdjustmentRowIsRecognised() {
        val adjusted = MacroAdjustment.apply(
            listOf(ConsumedFoodLog(id = "a", foodName = "Rice", emoji = "", servings = 1f, servingUnit = "g", calories = 100, protein = 2, carbs = 20, fats = 1, timestamp = 0)),
            MacroAdjustment.Totals(150, 2, 20, 1), 0
        )
        assertTrue(adjusted.any(MacroAdjustment::isAdjustment))
        assertEquals(1, adjusted.filterNot(MacroAdjustment::isAdjustment).size)
    }
}
