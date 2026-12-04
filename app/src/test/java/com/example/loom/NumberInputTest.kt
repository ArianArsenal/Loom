package com.example.loom

import com.example.loom.data.food.FoodLogger
import com.example.loom.data.local.entity.ConsumedFoodLog
import com.example.loom.util.NumberInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberInputTest {
    @Test
    fun amountsAcceptCommaAndBlank() {
        assertEquals(1.5f, NumberInput.amount("1,5"))
        assertEquals(0f, NumberInput.amount("  "))
        assertNull(NumberInput.amount("-1"))
        assertNull(NumberInput.amount("abc"))
    }

    @Test
    fun positiveRejectsZeroAndNegative() {
        assertEquals(0.5f, NumberInput.positive("0.5"))
        assertNull(NumberInput.positive("0"))
        assertNull(NumberInput.positive("-2"))
        assertNull(NumberInput.positive(""))
    }

    @Test
    fun wholeNumbersStayInRange() {
        assertEquals(3, NumberInput.whole("3", 1, 50))
        assertNull(NumberInput.whole("0", 1, 50))
        assertNull(NumberInput.whole("51", 1, 50))
        assertNull(NumberInput.whole("2.5", 1, 50))
    }

    @Test
    fun changingServingsScalesMacrosFromOneServing() {
        val log = ConsumedFoodLog(id = "a", foodName = "Rice", emoji = "", servings = 2f, servingUnit = "100 g", calories = 260, protein = 5, carbs = 57, fats = 1, timestamp = 0)
        val half = FoodLogger.withServings(log, 1f)
        assertEquals(130, half.calories)
        assertEquals(3, half.protein) // 2.5 rounds half-up to 3
        assertEquals(1f, half.servings)
    }
}
