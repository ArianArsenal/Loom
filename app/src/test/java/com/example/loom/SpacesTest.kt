package com.example.loom

import com.example.loom.data.models.DatabaseProperty
import com.example.loom.data.models.PropertyType
import com.example.loom.ui.sandbox.blocks.DatabaseFormula
import com.example.loom.ui.sandbox.blocks.DatabaseSchema
import com.example.loom.ui.sandbox.blocks.databaseRowOrder
import com.example.loom.ui.sandbox.blocks.TimelineCardMeta
import com.example.loom.ui.sandbox.blocks.parseChartData
import com.example.loom.ui.sandbox.blocks.timelineLanes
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

    @Test
    fun formulasUseColumnsAndBrackets() {
        val row = mapOf("Price" to "2,5", "Qty" to "4", "Note" to "")
        assertEquals(10.0, DatabaseFormula.evaluate("{Price} * {qty}", row)!!, 1e-9)
        assertEquals(-6.0, DatabaseFormula.evaluate("({Qty} + 2) * -1", row)!!, 1e-9)
        assertEquals(0.0, DatabaseFormula.evaluate("{Note} * 3", row)!!, 1e-9)
        assertNull(DatabaseFormula.evaluate("{Missing} + 1", row))
        assertNull(DatabaseFormula.evaluate("2 +", row))
        assertNull(DatabaseFormula.evaluate("1 / 0", row))
    }

    @Test
    fun databaseRowsSortAndFilterKeepingTheirIndexes() {
        val schema = DatabaseSchema(
            properties = listOf(DatabaseProperty(name = "Name"), DatabaseProperty(name = "Score", type = PropertyType.NUMBER)),
            sortColumn = 1, sortDesc = true, filterColumn = 0, filterText = "a"
        )
        val rows = listOf(listOf("Ana", "3"), listOf("Bob", "9"), listOf("Sara", "10"), listOf("Kai", ""))
        assertEquals(listOf(2, 0, 3), databaseRowOrder(schema, rows))
    }

    @Test
    fun overlappingTimelineEventsGetTheirOwnLanes() {
        val lanes = timelineLanes(mapOf(
            "a" to TimelineCardMeta(dayIndex = 0, startTimeMin = 540, durationMin = 60),
            "b" to TimelineCardMeta(dayIndex = 0, startTimeMin = 570, durationMin = 60),
            "c" to TimelineCardMeta(dayIndex = 0, startTimeMin = 600, durationMin = 30),
            "d" to TimelineCardMeta(dayIndex = 1, startTimeMin = 540, durationMin = 60)
        ))
        assertEquals(0 to 2, lanes["a"])
        assertEquals(1 to 2, lanes["b"])
        assertEquals(0 to 2, lanes["c"])
        assertEquals(0 to 1, lanes["d"])
    }
}
