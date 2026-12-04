package com.example.loom.util

/** Numbers typed by the user. "1,5" means 1.5; negatives and garbage are invalid (null). */
object NumberInput {
    /** An optional amount: blank is 0, otherwise a number >= 0. */
    fun amount(text: String): Float? =
        if (text.isBlank()) 0f else text.trim().replace(',', '.').toFloatOrNull()?.takeIf { it >= 0f && it.isFinite() }

    /** A required amount: must be a number > 0. */
    fun positive(text: String): Float? =
        text.trim().replace(',', '.').toFloatOrNull()?.takeIf { it > 0f && it.isFinite() }

    /** A required whole number in [min, max]. */
    fun whole(text: String, min: Int = 1, max: Int = Int.MAX_VALUE): Int? =
        text.trim().toIntOrNull()?.takeIf { it in min..max }
}
