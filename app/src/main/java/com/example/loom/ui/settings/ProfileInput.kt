package com.example.loom.ui.settings

import java.util.Locale
import kotlin.math.roundToInt

/** Checks the Edit Profile numbers: decimals with "." or ",", sensible ranges, a message per field. */
object ProfileInput {
    data class Checked(
        val age: Int?, val height: Int?, val weight: Float?,
        val ageError: String?, val heightError: String?, val weightError: String?
    ) {
        val valid: Boolean get() = ageError == null && heightError == null && weightError == null
    }

    fun number(text: String): Float? = text.trim().replace(',', '.').toFloatOrNull()

    fun check(age: String, height: String, weight: String): Checked {
        val a = number(age)
        val h = number(height)
        val w = number(weight)
        return Checked(
            age = a?.roundToInt(),
            height = h?.roundToInt(),
            weight = w?.let { (it * 10).roundToInt() / 10f },
            ageError = if (a == null || a !in 10f..100f) "Enter an age from 10 to 100" else null,
            heightError = if (h == null || h !in 100f..250f) "Enter a height from 100 to 250 cm" else null,
            weightError = if (w == null || w !in 30f..300f) "Enter a weight from 30 to 300 kg" else null
        )
    }

    /** 70 → "70", 70.5 → "70.5" */
    fun format(weight: Float): String =
        if (weight % 1f == 0f) weight.toInt().toString() else String.format(Locale.US, "%.1f", weight)
}
