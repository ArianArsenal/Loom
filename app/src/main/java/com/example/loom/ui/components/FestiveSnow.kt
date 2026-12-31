package com.example.loom.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.sin
import kotlin.random.Random

/** Gently falling snow over Home in the festive look (as on the laptop); it never catches taps. */
@Composable
fun FestiveSnow(modifier: Modifier = Modifier, flakes: Int = 40) {
    val seeds = remember { List(flakes) { Triple(Random.nextFloat(), Random.nextFloat(), 0.4f + Random.nextFloat() * 0.8f) } }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameMillis { now -> if (last != 0L) t += (now - last) / 1000f; last = now }
        }
    }
    Canvas(modifier.fillMaxSize()) {
        seeds.forEachIndexed { i, (x0, y0, speed) ->
            val y = ((y0 + t * 0.05f * speed) % 1f) * size.height
            val x = (x0 * size.width + sin(t * 0.6f + i) * 18f * speed)
            drawCircle(Color.White.copy(alpha = 0.55f + 0.3f * (speed - 0.4f)), radius = 2.5f + 3f * speed, center = Offset(x, y))
        }
    }
}

/** A string of twinkling lights along the top (the festive look, as on the laptop) */
@Composable
fun FestiveLights(modifier: Modifier = Modifier) {
    val colors = listOf(Color(0xFFE53935), Color(0xFFF9A825), Color(0xFF43A047), Color(0xFF1E88E5))
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameMillis { now -> if (last != 0L) t += (now - last) / 1000f; last = now }
    }
    Canvas(modifier.fillMaxWidth().height(22.dp)) {
        val n = (size.width / 46f).toInt().coerceAtLeast(6)
        val step = size.width / n
        // The wire, sagging a little between bulbs
        for (i in 0 until n) {
            val x0 = i * step; val x1 = x0 + step
            drawLine(Color(0xFF2E4A36), Offset(x0, 4f), Offset((x0 + x1) / 2, 9f), strokeWidth = 2f)
            drawLine(Color(0xFF2E4A36), Offset((x0 + x1) / 2, 9f), Offset(x1, 4f), strokeWidth = 2f)
        }
        for (i in 0 until n) {
            val c = colors[i % colors.size]
            val glow = 0.55f + 0.45f * ((sin(t * 2.2f + i * 1.7f) + 1f) / 2f)
            val center = Offset(i * step + step / 2, 15f)
            drawCircle(c.copy(alpha = 0.25f * glow), radius = 11f, center = center)
            drawCircle(c.copy(alpha = glow), radius = 6f, center = center)
        }
    }
}
