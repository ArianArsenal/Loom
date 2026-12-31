package com.example.loom.ui.sandbox.blocks

import com.example.loom.util.NumberInput

/**
 * Database formulas: + - * / and brackets over numbers and other columns written as {Column name},
 * e.g. "{Price} * {Qty}" or "({Done} / {Total}) * 100". Empty cells count as 0.
 */
object DatabaseFormula {
    /** Stored in the FORMULA property's options under this key. */
    const val KEY = "__formula"

    /**
     * The result, or null when the formula can't be read (shown as "Error"). As on the laptop: functions
     * round(x, digits), min, max, sum, avg, abs, if(test, then, else) with < > <= >= = != tests,
     * len({Text}) and days({From}, {To}) / today.
     */
    fun evaluate(formula: String, columns: Map<String, String>): Double? {
        val names = columns.keys.associateBy { it.trim().lowercase() }
        fun raw(n: String): String? = names[n.trim().lowercase()]?.let { columns[it].orEmpty() }
        var unknown = false
        // Text and date functions read the cells as they are, before the numbers go in
        fun dayOf(ref: String): Long? {
            val v = if (ref.trim().equals("today", true)) java.time.LocalDate.now().toString() else raw(ref.trim().removePrefix("{").removeSuffix("}")) ?: return null
            val t = v.trim()
            val d = Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(t)?.let { m -> runCatching { java.time.LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull() }
                ?: runCatching { java.time.LocalDate.parse(t, java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", java.util.Locale.ENGLISH)) }.getOrNull()
            return d?.toEpochDay()
        }
        var pre = Regex("len\\(\\s*\\{([^}]*)\\}\\s*\\)", RegexOption.IGNORE_CASE).replace(formula) { m ->
            raw(m.groupValues[1])?.let { it.trim().codePointCount(0, it.trim().length).toString() } ?: run { unknown = true; "0" }
        }
        pre = Regex("days\\(\\s*(\\{[^}]*\\}|today)\\s*,\\s*(\\{[^}]*\\}|today)\\s*\\)", RegexOption.IGNORE_CASE).replace(pre) { m ->
            val x = dayOf(m.groupValues[1]); val y = dayOf(m.groupValues[2])
            if (x == null || y == null) { unknown = true; "0" } else "(" + (y - x) + ")"
        }
        pre = Regex("today\\(\\s*\\)", RegexOption.IGNORE_CASE).replace(pre) { java.time.LocalDate.now().toEpochDay().toString() }
        val text = Regex("\\{([^}]*)\\}").replace(pre) { m ->
            val value = raw(m.groupValues[1])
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
        private var depth = 0

        fun parse(): Double? {
            val v = test()
            skip()
            return if (i == s.length) v else null
        }

        private fun skip() { while (i < s.length && s[i].isWhitespace()) i++ }

        /** A comparison: 1 when true, 0 when false */
        private fun test(): Double {
            val v = expr()
            skip()
            val op = listOf("<=", ">=", "!=", "<>", "==", "=", "<", ">").firstOrNull { s.startsWith(it, i) } ?: return v
            i += op.length
            val w = expr()
            val r = when (op) { "<" -> v < w; ">" -> v > w; "<=" -> v <= w; ">=" -> v >= w; "!=", "<>" -> v != w; else -> v == w }
            return if (r) 1.0 else 0.0
        }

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

        private fun call(name: String, a: List<Double>): Double = when (name) {
            "round" -> { val d = (a.getOrNull(1) ?: 0.0).toInt().coerceIn(0, 10); val m = Math.pow(10.0, d.toDouble()); Math.round(a[0] * m) / m }
            "min" -> a.min()
            "max" -> a.max()
            "sum" -> a.sum()
            "avg" -> a.sum() / a.size
            "abs" -> Math.abs(a[0])
            "if" -> if (a[0] != 0.0) a.getOrElse(1) { 0.0 } else a.getOrElse(2) { 0.0 }
            else -> throw IllegalArgumentException(name)
        }

        private fun factor(): Double {
            skip()
            val c = s.getOrNull(i)
            return when {
                c == '(' -> { i++; val v = test(); skip(); require(s.getOrNull(i) == ')'); i++; v }
                c != null && c.isLetter() -> {
                    val start = i
                    while (i < s.length && s[i].isLetter()) i++
                    val name = s.substring(start, i).lowercase()
                    skip(); require(s.getOrNull(i) == '('); i++
                    depth++
                    val args = mutableListOf<Double>()
                    skip()
                    if (s.getOrNull(i) != ')') {
                        while (true) {
                            args.add(test()); skip()
                            if (s.getOrNull(i) == ';' || s.getOrNull(i) == ',') i++ else break
                        }
                    }
                    skip(); require(s.getOrNull(i) == ')' && args.isNotEmpty()); i++
                    depth--
                    call(name, args)
                }
                c == '-' || c == '−' -> { i++; -factor() }
                c == '+' -> { i++; factor() }
                else -> {
                    require(c != null && (c.isDigit() || c == '.' || c == ','))
                    val start = i
                    // Inside a function's brackets a comma separates its values
                    while (i < s.length && (s[i].isDigit() || s[i] == '.' || (depth == 0 && s[i] == ','))) i++
                    s.substring(start, i).replace(',', '.').toDouble()
                }
            }
        }
    }
}
