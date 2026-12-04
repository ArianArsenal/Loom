package com.example.loom

import com.example.loom.data.food.MacroAdjustment
import com.example.loom.data.local.entity.ConsumedFoodLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MacroAdjustmentTest {
    private fun meal(id: String, cals: Int, pro: Int = 0) =
        ConsumedFoodLog(id = id, foodName = id, emoji = "", servings = 1f, servingUnit = "", calories = cals, protein = pro, carbs = 0, fats = 0, timestamp = 1L)

    @Test
    fun differenceBecomesOneEntry() {
        val result = MacroAdjustment.apply(listOf(meal("a", 500, 30)), MacroAdjustment.Totals(800, 40, 0, 0), 5L)
        assertEquals(2, result.size)
        val adj = result.single(MacroAdjustment::isAdjustment)
        assertEquals(300, adj.calories)
        assertEquals(10, adj.protein)
        assertEquals(800, result.sumOf { it.calories })
    }

    @Test
    fun lowerTotalGivesNegativeEntryAndEditingReplacesIt() {
        val first = MacroAdjustment.apply(listOf(meal("a", 500)), MacroAdjustment.Totals(400, 0, 0, 0), 5L)
        assertEquals(-100, first.single(MacroAdjustment::isAdjustment).calories)
        val second = MacroAdjustment.apply(first, MacroAdjustment.Totals(650, 0, 0, 0), 9L)
        assertEquals(1, second.count(MacroAdjustment::isAdjustment))
        assertEquals(150, second.single(MacroAdjustment::isAdjustment).calories)
        assertEquals(5L, second.single(MacroAdjustment::isAdjustment).timestamp)
    }

    @Test
    fun noEntryWhenMealsAlreadyMatch() {
        val withAdj = MacroAdjustment.apply(listOf(meal("a", 500)), MacroAdjustment.Totals(600, 0, 0, 0), 5L)
        val back = MacroAdjustment.apply(withAdj, MacroAdjustment.Totals(500, 0, 0, 0), 5L)
        assertTrue(back.none(MacroAdjustment::isAdjustment))
        assertEquals(1, back.size)
    }
}
