package com.example.loom

import com.example.loom.data.models.BlockType
import com.example.loom.data.models.KanbanCard
import com.example.loom.data.models.KanbanColumn
import com.example.loom.data.models.SandboxBlock
import com.example.loom.ui.sandbox.blocks.DatabaseFormula
import com.example.loom.ui.sandbox.lockedChangeAllowed
import com.example.loom.ui.sandbox.matchingChoices
import com.example.loom.ui.sandbox.numberedIndices
import com.example.loom.util.CodeSyntax
import com.example.loom.util.TemplateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Android 2.0, Spaces: the laptop's formulas, numbering, locked cards, layouts and code colours. */
class SpacesCatchUpTest {
    private fun eval(f: String, cols: Map<String, String> = emptyMap()) = DatabaseFormula.evaluate(f, cols)

    @Test
    fun formulaFunctionsMatchTheLaptop() {
        assertEquals(3.14, eval("round(3.14159, 2)")!!, 1e-9)
        assertEquals(2.0, eval("min(4, 2, 9)")!!, 0.0)
        assertEquals(9.0, eval("max(4; 2; 9)")!!, 0.0)
        assertEquals(15.0, eval("sum({A}, {B})", mapOf("A" to "5", "B" to "10"))!!, 0.0)
        assertEquals(7.5, eval("avg({A}, {B})", mapOf("A" to "5", "B" to "10"))!!, 0.0)
        assertEquals(3.0, eval("abs(-3)")!!, 0.0)
        assertEquals(1.0, eval("if({Score} >= 50, 1, 0)", mapOf("Score" to "72"))!!, 0.0)
        assertEquals(0.0, eval("if({Score} >= 50, 1, 0)", mapOf("Score" to "12"))!!, 0.0)
        assertEquals(5.0, eval("len({Name})", mapOf("Name" to "Arash"))!!, 0.0)
        assertEquals(10.0, eval("days({From}, {To})", mapOf("From" to "2026-12-01", "To" to "2026-12-11"))!!, 0.0)
        assertEquals(10.0, eval("days({From}, {To})", mapOf("From" to "Dec 1, 2026", "To" to "Dec 11, 2026"))!!, 0.0)
        assertEquals(2.5, eval("1,5 + 1")!!, 0.0) // a decimal comma outside a function
        assertNull(eval("nope(1)"))
        assertNull(eval("{Missing} + 1"))
    }

    @Test
    fun numberedListsCountPerIndent() {
        val n = { indent: Int -> SandboxBlock(type = BlockType.NUMBER, indent = indent) }
        val blocks = listOf(n(0), n(0), n(1), n(1), n(0), SandboxBlock(type = BlockType.TEXT), n(0))
        assertEquals(listOf(1, 2, 1, 2, 3, 1, 1), numberedIndices(blocks))
    }

    @Test
    fun lockedCardsStayUsable() {
        val todo = SandboxBlock(id = "t", type = BlockType.TODO, content = "Buy milk")
        assertTrue(lockedChangeAllowed(todo, todo.copy(isChecked = true)))
        assertFalse(lockedChangeAllowed(todo, todo.copy(content = "Buy bread")))
        val board = SandboxBlock(id = "k", type = BlockType.KANBAN, kanbanColumns = listOf(
            KanbanColumn("a", "To do", listOf(KanbanCard("c1", "Card"))), KanbanColumn("b", "Done", emptyList())
        ))
        val moved = board.copy(kanbanColumns = listOf(KanbanColumn("a", "To do", emptyList()), KanbanColumn("b", "Done", listOf(KanbanCard("c1", "Card")))))
        assertTrue(lockedChangeAllowed(board, moved))
        assertFalse(lockedChangeAllowed(board, board.copy(kanbanColumns = board.kanbanColumns + KanbanColumn("c", "New"))))
        val table = SandboxBlock(id = "x", type = BlockType.TABLE, tableData = listOf(listOf("a", "b")))
        assertTrue(lockedChangeAllowed(table, table.copy(tableData = listOf(listOf("a", "c")))))
        assertFalse(lockedChangeAllowed(table, table.copy(tableData = listOf(listOf("a", "b"), listOf("c", "d")))))
        val card = SandboxBlock(id = "card", type = BlockType.CARD, children = listOf(todo))
        assertTrue(lockedChangeAllowed(card, card.copy(children = listOf(todo.copy(isChecked = true)))))
        assertFalse(lockedChangeAllowed(card, card.copy(children = emptyList())))
    }

    @Test
    fun layoutDatesMoveToToday() {
        val json = """[{"calendarEvents":{"2000-01-03":[]},"tableData":[["Jan 5, 2000"]],"secondaryContent":"{\"targetTimeMillis\":946900800000}"}]"""
        val out = TemplateManager.dated(json, LocalDate.of(2026, 12, 31))
        assertTrue(out, out.contains("2027-01-02"))
        assertTrue(out, out.contains("Jan 4, 2027"))
        // 946900800000 = 2000-01-03 12:00 UTC: two days after the base, moved by the same days
        val shift = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.of(2000, 1, 1), LocalDate.of(2026, 12, 31))
        assertTrue(out.contains((946900800000L + shift * 86_400_000L).toString()))
    }

    @Test
    fun slashMenuAndCodeColours() {
        assertEquals(BlockType.HEADING_2, matchingChoices("heading 2").first().type)
        assertTrue(matchingChoices("pomodoro").any { it.type == BlockType.TIMER })
        val py = CodeSyntax.highlight("x = 1  # note\nprint(\"if\")", "Python")
        assertTrue(py.spanStyles.any { it.item.color == CodeSyntax.comment })
        // "if" inside a string keeps the string's colour
        val kw = py.spanStyles.filter { it.item.color == CodeSyntax.keyword }.map { py.text.substring(it.start, it.end) }
        assertEquals(listOf("print"), kw)
        val sql = CodeSyntax.highlight("SELECT * FROM t -- all", "SQL")
        assertTrue(sql.spanStyles.any { it.item.color == CodeSyntax.comment })
        assertTrue(sql.spanStyles.any { it.item.color == CodeSyntax.keyword })
    }
}
