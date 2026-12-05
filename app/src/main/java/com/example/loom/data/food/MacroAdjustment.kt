package com.example.loom.data.food

import com.example.loom.data.local.entity.ConsumedFoodLog

/** Editing a day's totals by hand: the gap to the logged meals becomes one "Adjustment" entry. */
object MacroAdjustment {
    const val ID = "adjustment"
    const val NAME = "Adjustment"

    data class Totals(val calories: Int, val protein: Int, val carbs: Int, val fats: Int)

    fun isAdjustment(log: ConsumedFoodLog) = log.id == ID

    /** The meals with the adjustment entry set so they add up to [target] (no entry when they already do). */
    fun apply(meals: List<ConsumedFoodLog>, target: Totals, timestamp: Long): List<ConsumedFoodLog> {
        val real = meals.filterNot(::isAdjustment)
        val diff = Totals(
            target.calories - real.sumOf { it.calories }, target.protein - real.sumOf { it.protein },
            target.carbs - real.sumOf { it.carbs }, target.fats - real.sumOf { it.fats }
        )
        if (diff == Totals(0, 0, 0, 0)) return real
        val old = meals.firstOrNull(::isAdjustment)
        return real + ConsumedFoodLog(
            id = ID, foodName = NAME, emoji = "✏️", servings = 1f, servingUnit = "serving",
            calories = diff.calories, protein = diff.protein, carbs = diff.carbs, fats = diff.fats,
            timestamp = old?.timestamp ?: timestamp
        )
    }
}
