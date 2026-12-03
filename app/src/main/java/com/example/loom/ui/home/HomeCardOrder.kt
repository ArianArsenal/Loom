package com.example.loom.ui.home

/**
 * Order of the cards on Home. Ids are the built-in card names (also what the hidden-cards setting
 * stores) and "pinned_<blockId>" for Space cards pinned to Home.
 */
object HomeCardOrder {
    val BUILT_IN = listOf("Today", "Habits", "Nutrition", "Hydration", "Skincare", "Tasks")

    /** The name each card shows as its title. */
    fun title(id: String): String = when (id) {
        "Nutrition" -> "Nutrition Log"
        "Skincare" -> "Skincare Routines"
        "Tasks" -> "Tasks & Deadlines"
        else -> id
    }

    /** Original layout: the day overview first, pinned Space cards before the trackers. */
    fun default(pinned: List<String>): List<String> =
        BUILT_IN.takeWhile { it != "Nutrition" } + pinned + BUILT_IN.dropWhile { it != "Nutrition" }

    /** The saved order, without cards that no longer exist, plus new cards in their default place at the end. */
    fun resolve(saved: List<String>, pinned: List<String>): List<String> {
        val all = default(pinned)
        val kept = saved.distinct().filter { it in all }
        return kept + all.filter { it !in kept }
    }

    fun move(order: List<String>, id: String, by: Int): List<String> {
        val from = order.indexOf(id)
        val to = from + by
        if (from == -1 || to !in order.indices) return order
        return order.toMutableList().apply { add(to, removeAt(from)) }
    }
}
