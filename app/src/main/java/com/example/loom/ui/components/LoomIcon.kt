package com.example.loom.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt

/**
 * Icons as the laptop stores them (habits, spaces, callouts):
 *  - an emoji ("💪"),
 *  - a doodle, "name|#RRGGBB" (one of the app's drawables, tinted),
 *  - a Material Design icon, "mdi:name|#RRGGBB" (the same pack as the laptop, assets/mdi_icons.tsv).
 */
object LoomIcons {
    data class Parsed(val kind: Kind, val name: String, val color: Color?)
    enum class Kind { EMOJI, DOODLE, MDI }

    fun parse(value: String): Parsed {
        if (!value.contains("|")) return Parsed(Kind.EMOJI, value, null)
        val name = value.substringBefore("|")
        val color = runCatching { Color(value.substringAfter("|").toColorInt()) }.getOrNull()
        return if (name.startsWith("mdi:")) Parsed(Kind.MDI, name.removePrefix("mdi:"), color) else Parsed(Kind.DOODLE, name, color)
    }

    @Volatile private var paths: Map<String, String>? = null
    private val vectors = LruCache<String, ImageVector>(256)

    /** Every icon's path, read once from the asset (about 7,000 lines). */
    fun paths(context: Context): Map<String, String> = paths ?: synchronized(this) {
        paths ?: runCatching {
            context.assets.open("mdi_icons.tsv").bufferedReader().useLines { lines ->
                lines.mapNotNull { l -> l.indexOf('\t').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap(HashMap())
            }
        }.getOrDefault(emptyMap<String, String>()).also { paths = it }
    }

    fun names(context: Context): List<String> = paths(context).keys.sorted()

    fun vector(context: Context, name: String): ImageVector? {
        vectors.get(name)?.let { return it }
        val d = paths(context)[name] ?: return null
        val v = runCatching {
            ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
                .addPath(PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black))
                .build()
        }.getOrNull() ?: return null
        vectors.put(name, v)
        return v
    }

    @SuppressLint("DiscouragedApi")
    fun doodle(context: Context, name: String): Int = if (name.isBlank()) 0 else context.resources.getIdentifier(name, "drawable", context.packageName)
}

/** Draws [value] (emoji, doodle or icon) at [size]; [fallback] is shown for an icon this phone can't draw. */
@Composable
fun LoomIcon(value: String, size: Dp, modifier: Modifier = Modifier, tint: Color = Color.Unspecified, fallback: String = "⭐") {
    val context = LocalContext.current
    if (value.startsWith("ui:")) { UiIcon(value.removePrefix("ui:"), size, modifier); return }
    val p = remember(value) { LoomIcons.parse(value) }
    val color = p.color ?: tint.takeIf { it != Color.Unspecified } ?: Color.Gray
    when (p.kind) {
        LoomIcons.Kind.EMOJI -> Text(value.ifEmpty { fallback }, fontSize = (size.value * 0.86f).sp, textAlign = TextAlign.Center, modifier = modifier)
        LoomIcons.Kind.DOODLE -> {
            val res = remember(p.name) { LoomIcons.doodle(context, p.name) }
            if (res != 0) Icon(painterResource(res), contentDescription = null, tint = color, modifier = modifier.size(size))
            else Text(fallback, fontSize = (size.value * 0.86f).sp, modifier = modifier)
        }
        LoomIcons.Kind.MDI -> {
            val v = remember(p.name) { LoomIcons.vector(context, p.name) }
            if (v != null) Icon(v, contentDescription = null, tint = color, modifier = modifier.size(size))
            else Text(fallback, fontSize = (size.value * 0.86f).sp, modifier = modifier)
        }
    }
}
