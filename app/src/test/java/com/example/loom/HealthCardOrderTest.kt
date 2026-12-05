package com.example.loom

import com.example.loom.ui.health.HealthCardOrder
import com.example.loom.ui.home.components.moveCard
import org.junit.Assert.assertEquals
import org.junit.Test

class HealthCardOrderTest {
    @Test
    fun oldHiddenTitlesBecomeIds() {
        val hidden = setOf("Bio Engine", "Fasting Timer", "space_card_42", "trends")
        assertEquals(setOf("bio", "fasting", "space_42", "trends"), HealthCardOrder.migrateHidden(hidden))
    }

    @Test
    fun defaultPutsSpaceCardsFirst() {
        assertEquals(listOf("space_1") + HealthCardOrder.BUILT_IN, HealthCardOrder.resolve(emptyList(), listOf("space_1")))
    }

    @Test
    fun savedOrderKeepsKnownCardsAndAddsNewOnes() {
        val order = HealthCardOrder.resolve(listOf("fasting", "space_gone", "Workout Tracker"), listOf("space_7"))
        assertEquals(listOf("fasting", "workout"), order.take(2))
        assertEquals(HealthCardOrder.BUILT_IN.size + 1, order.size) // unpinned card dropped, new one added
        assertEquals("space_7", order[2])
    }

    @Test
    fun moveStaysInBounds() {
        val l = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), moveCard(l, "a", 1))
        assertEquals(l, moveCard(l, "a", -1))
    }
}
