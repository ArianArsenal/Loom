package com.example.loom.ui.health

/**
 * Order and ids of the Health cards. Ids are stable (titles can change without losing settings);
 * Space cards pinned to Health are "space_<blockId>".
 */
object HealthCardOrder {
    val BUILT_IN = listOf("trends", "workout", "nutrition", "supplements", "skincare", "hydration", "sleep", "bio", "measurements", "fasting")

    fun title(id: String): String = when (id) {
        "trends" -> "Trends & Streaks"
        "workout" -> "Workouts"
        "nutrition" -> "Nutrition"
        "supplements" -> "Supplements"
        "skincare" -> "Skincare"
        "hydration" -> "Hydration"
        "sleep" -> "Sleep"
        "bio" -> "Body & Goals"
        "measurements" -> "Measurements"
        "fasting" -> "Fasting"
        else -> id
    }

    // Hidden cards used to be saved by their old titles, and Space cards as "space_card_<id>"
    private val LEGACY = mapOf(
        "Trends & Streaks" to "trends", "Workout Tracker" to "workout", "Nutrition Engine" to "nutrition",
        "Supplements & Vitamins" to "supplements", "Skincare Routine" to "skincare", "Hydration Engine" to "hydration",
        "Sleep & Recovery" to "sleep", "Bio Engine" to "bio", "Body Measurements" to "measurements", "Fasting Timer" to "fasting"
    )

    fun migrateId(id: String): String = LEGACY[id] ?: if (id.startsWith("space_card_")) "space_" + id.removePrefix("space_card_") else id

    fun migrateHidden(hidden: Set<String>): Set<String> = hidden.mapTo(HashSet()) { migrateId(it) }

    /** Space cards first (as before), then the built-in cards. */
    fun default(pinned: List<String>): List<String> = pinned + BUILT_IN

    /** The saved order without cards that no longer exist, plus new cards at the end. */
    fun resolve(saved: List<String>, pinned: List<String>): List<String> {
        val all = default(pinned)
        val kept = saved.map { migrateId(it) }.distinct().filter { it in all }
        return kept + all.filter { it !in kept }
    }
}
