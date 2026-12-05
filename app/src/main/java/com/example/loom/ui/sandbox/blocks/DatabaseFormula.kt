package com.example.loom.ui.sandbox.blocks

import com.example.loom.util.NumberInput

/**
 * Database formulas: + - * / and brackets over numbers and other columns written as {Column name},
 * e.g. "{Price} * {Qty}" or "({Done} / {Total}) * 100". Empty cells count as 0.
 */
object DatabaseFormula {
    /** Stored in the FORMULA property's options under this key. */
    const val KEY = "__formula"

    /** The result, or null when the formula can't be read (shown as "Error"). */
    fun evaluate(formula: String, columns: Map<String, String>): Double? {
        val names = columns.keys.associateBy { it.trim().lowercase() }
        var unknown = false
        val text = Regex("\\{([^}]*)\\}").replace(formula) { m ->
            val value = names[m.groupValues[1].trim().lowercase()]?.let { columns[it].orEmpty() }
            val number = when {
                value == null -> null
                value.isBlank() -> 0f
                else -> NumberInput.number(value)
            }
            if (number == null) { unknown = true; "0" } else "(" + number.toDouble().toBigDecimal().toPlainString() + ")"
        }
        if (unknown) return null
        return try {
            Parser(NumberInput.latinDigits(text)).parse()?.takeIf { it.isFinite() }
        } catch (_: Exception) { null }
    }

    /** Old formula columns (no formula written) added up every number in the row; kept for them. */
    fun legacySum(rowValues: List<String>): Double = rowValues.mapNotNull { NumberInput.number(it)?.toDouble() }.sum()

    private class Parser(private val s: String) {
        private var i = 0

        fun parse(): Double? {
            val v = expr()
            skip()
            return if (i == s.length) v else null
        }

        private fun skip() { while (i < s.length && s[i].isWhitespace()) i++ }

        private fun expr(): Double {
            var v = term()
            while (true) {
                skip()
                when (s.getOrNull(i)) {
                    '+' -> { i++; v += term() }
                    '-', '−' -> { i++; v -= term() }
                    else -> return v
                }
            }
        }

        private fun term(): Double {
            var v = factor()
            while (true) {
                skip()
                when (s.getOrNull(i)) {
                    '*', '×' -> { i++; v *= factor() }
                    '/', '÷' -> { i++; v /= factor() }
                    else -> return v
                }
            }
        }

        private fun factor(): Double {
            skip()
            return when (val c = s.getOrNull(i)) {
                '(' -> { i++; val v = expr(); skip(); require(s.getOrNull(i) == ')'); i++; v }
                '-', '−' -> { i++; -factor() }
                '+' -> { i++; factor() }
                else -> {
                    require(c != null && (c.isDigit() || c == '.' || c == ','))
                    val start = i
                    while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == ',')) i++
                    s.substring(start, i).replace(',', '.').toDouble()
                }
            }
        }
    }
}
