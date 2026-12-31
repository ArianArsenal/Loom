package com.example.loom.util

import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Metric (kg, cm) or Imperial (lb, ft/in), as on the laptop. Everything is stored in kg and cm; only what's shown
 * and typed changes. This phone's own choice (setting "units": "metric" or "imperial").
 */
object Units {
    var imperial: Boolean by androidx.compose.runtime.mutableStateOf(false)
    private const val LB = 2.2046226218f
    private const val IN = 2.54f

    val weightUnit get() = if (imperial) "lb" else "kg"
    fun toWeight(kg: Float) = if (imperial) kg * LB else kg
    fun fromWeight(v: Float) = if (imperial) v / LB else v
    private fun one(v: Float) = String.format(Locale.US, "%.1f", v).removeSuffix(".0")
    /** "66.5 kg" or "146.6 lb" */
    fun weight(kg: Float) = one(toWeight(kg)) + " " + weightUnit
    /** The number only, for fields and lists */
    fun weightNumber(kg: Float) = one(toWeight(kg))
    val lengthUnit get() = if (imperial) "in" else "cm"
    fun toLength(cm: Float) = if (imperial) cm / IN else cm
    fun fromLength(v: Float) = if (imperial) v * IN else v
    /** "175 cm" or "5 ft 9 in" */
    fun height(cm: Float): String {
        if (!imperial) return "${cm.roundToInt()} cm"
        val inches = (cm / IN).roundToInt()
        return "${inches / 12} ft ${inches % 12} in"
    }
}
