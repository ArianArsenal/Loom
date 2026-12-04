package com.example.loom.util

/** Numbers typed by the user. "1,5" means 1.5; negatives and garbage are invalid (null). */
object NumberInput {
    /** An optional amount: blank is 0, otherwise a number >= 0. */
    fun amount(text: String): Float? =
        if (text.isBlank()) 0f else number(text)?.takeIf { it >= 0f }

    /** A required amount: must be a number > 0. */
    fun positive(text: String): Float? = number(text)?.takeIf { it > 0f }

    /** A required whole number in [min, max]. */
    fun whole(text: String, min: Int = 1, max: Int = Int.MAX_VALUE): Int? =
        latinDigits(text).trim().toIntOrNull()?.takeIf { it in min..max }

    /** Any finite number; "1,5", "۱٫۵" and "١.٥" all read as 1.5. */
    fun number(text: String): Float? =
        latinDigits(text).trim().replace("٬", "").replace('٫', '.').replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() }

    /** Persian and Arabic-Indic digits become 0-9. */
    fun latinDigits(text: String): String = buildString(text.length) {
        text.forEach { c ->
            append(
                when (c) {
                    in '۰'..'۹' -> '0' + (c - '۰')
                    in '٠'..'٩' -> '0' + (c - '٠')
                    else -> c
                }
            )
        }
    }
}
