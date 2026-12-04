package com.example.loom.data.food

import com.example.loom.data.local.dao.TrackerDao
import com.example.loom.data.local.entity.ConsumedFoodLog
import com.example.loom.data.local.entity.FoodItem
import com.example.loom.data.repository.TrackerRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** The one way meals get logged, shared by Home and Health so both behave the same. */
@Singleton
class FoodLogger @Inject constructor(
    private val repository: TrackerRepository,
    private val dao: TrackerDao,
    private val shortcuts: FoodShortcuts
) {
    /** Results paired with the query they answer, so "No foods found" never shows for a query still loading. */
    fun search(query: String): Flow<Pair<String, List<FoodItem>>> =
        (if (query.isBlank()) shortcuts.quickFoods() else repository.searchFoodItems(query)).map { query to it }

    suspend fun variants(name: String): List<FoodItem> = dao.getFoodVariantsSync(name)

    suspend fun logFood(food: FoodItem, servings: Float) {
        val now = System.currentTimeMillis()
        repository.addConsumedFood(
            ConsumedFoodLog(
                id = UUID.randomUUID().toString(), foodName = food.name, emoji = mealEmoji(now),
                servings = servings, servingUnit = food.servingUnit,
                calories = (food.calories * servings).roundToInt(), protein = (food.protein * servings).roundToInt(),
                carbs = (food.carbs * servings).roundToInt(), fats = (food.fats * servings).roundToInt(),
                timestamp = now
            )
        )
    }

    suspend fun logManual(name: String, cals: Int, pro: Int, carbs: Int, fats: Int) {
        repository.addConsumedFood(
            ConsumedFoodLog(
                id = UUID.randomUUID().toString(), foodName = name.trim().ifBlank { "Manual Entry" }, emoji = "✍️",
                servings = 1f, servingUnit = "serving", calories = cals, protein = pro, carbs = carbs, fats = fats,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun changeServings(log: ConsumedFoodLog, servings: Float) = repository.replaceConsumedFood(withServings(log, servings))

    suspend fun remove(log: ConsumedFoodLog) = repository.removeConsumedFood(log.id)
    suspend fun restore(log: ConsumedFoodLog) = repository.addConsumedFood(log)

    suspend fun addToPantry(food: FoodItem) = repository.insertFoodItem(food.copy(name = food.name.trim(), servingUnit = food.servingUnit.trim(), isUserCreated = true))
    suspend fun deleteFromPantry(food: FoodItem) = repository.deleteFoodItem(food)

    companion object {
        /** A logged meal with a new number of servings; macros scale from what one serving was. */
        fun withServings(log: ConsumedFoodLog, servings: Float): ConsumedFoodLog {
            val old = log.servings.takeIf { it > 0f } ?: 1f
            fun scale(v: Int) = (v.toFloat() / old * servings).roundToInt()
            return log.copy(servings = servings, calories = scale(log.calories), protein = scale(log.protein), carbs = scale(log.carbs), fats = scale(log.fats))
        }

        fun mealEmoji(timestamp: Long): String = when (Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).hour) {
            in 5..9 -> "🍳"
            in 10..12 -> "🍎"
            in 13..15 -> "🍛"
            in 16..19 -> "☕"
            in 20..23 -> "🍲"
            else -> "🌙"
        }
    }
}
