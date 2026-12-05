package com.example.loom

import com.example.loom.ui.home.HomeCardOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeCardOrderTest {
    @Test fun defaultPutsPinnedCardsBeforeTrackers() {
        val order = HomeCardOrder.resolve(emptyList(), listOf("pinned_a"))
        assertEquals(order.indexOf("Nutrition") - 1, order.indexOf("pinned_a"))
        assertEquals("Today", order.first())
    }

    @Test fun savedOrderKeptNewCardsAppendedRemovedCardsDropped() {
        val saved = listOf("Tasks", "pinned_gone", "Today")
        val order = HomeCardOrder.resolve(saved, listOf("pinned_new"))
        assertEquals(listOf("Tasks", "Today"), order.take(2))
        assertEquals(HomeCardOrder.BUILT_IN.size + 1, order.size)
        assertEquals(false, "pinned_gone" in order)
        assertEquals(true, "pinned_new" in order)
    }

    @Test fun moveSwapsNeighboursAndIgnoresEdges() {
        val order = listOf("A", "B", "C")
        assertEquals(listOf("B", "A", "C"), HomeCardOrder.move(order, "B", -1))
        assertEquals(order, HomeCardOrder.move(order, "A", -1))
        assertEquals(order, HomeCardOrder.move(order, "C", 1))
    }
}
