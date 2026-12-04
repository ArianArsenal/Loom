package com.example.loom

import com.example.loom.ui.sandbox.blocks.parseChartData
import com.example.loom.ui.sandbox.isRtlText
import com.example.loom.util.NumberInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class SpacesTest {
    @Test
    fun numbersAcceptCommasAndPersianDigits() {
        assertEquals(1.5f, NumberInput.number("1,5"))
        assertEquals(1.5f, NumberInput.number("۱٫۵"))
        assertEquals(12f, NumberInput.number("١٢"))
        assertEquals(-3f, NumberInput.number(" -3 "))
        assertNull(NumberInput.number("abc"))
        assertEquals(7, NumberInput.whole("۷"))
    }

    @Test
    fun chartValueIsAfterTheLastColon() {
        val rows = parseChartData("Q1, 2024: 12,5\nTime 10:30: 4\nOld style, 7\nno value here")
        assertEquals(listOf("Q1, 2024" to 12.5f, "Time 10:30" to 4f, "Old style" to 7f), rows)
    }

    @Test
    fun paragraphDirectionFollowsTheFirstLetter() {
        assertTrue(isRtlText("​۱۲ سلام world"))
        assertFalse(isRtlText("​hello سلام"))
        assertFalse(isRtlText("​123"))
    }
}
