package com.example.loom.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Loom's own icons, as on the laptop (uiIcons.ts): line icons from the same pack, each in the colour of what it
 * means (water light blue, sleep lavender…), a deeper shade on light and a lighter one on dark.
 * Generated from the laptop's uiIcons.ts and app.css.
 */
object UiTones {
    val TONES: Map<String, String> = mapOf(
        "alarm" to "task",
        "arm-flex" to "workout",
        "bed-outline" to "sleep",
        "book-open-variant" to "journal",
        "bread-slice-outline" to "carbs",
        "cake-variant-outline" to "birthday",
        "calendar-blank-outline" to "plain",
        "calendar-month-outline" to "calendar",
        "calendar-week" to "gold",
        "cellphone" to "page",
        "check" to "done",
        "check-circle" to "done",
        "check-circle-outline" to "done",
        "checkbox-marked-outline" to "done",
        "chevron-down-circle-outline" to "plain",
        "clipboard-text-outline" to "page",
        "close" to "plain",
        "coffee" to "coffee",
        "coffee-outline" to "coffee",
        "crane" to "gold",
        "creation" to "gold",
        "crown" to "gold",
        "cup-water" to "water",
        "delete-outline" to "plain",
        "download" to "link",
        "dumbbell" to "workout",
        "egg-fried" to "food",
        "elephant" to "gold",
        "emoticon-cry-outline" to "mood1",
        "emoticon-excited-outline" to "mood5",
        "emoticon-happy-outline" to "mood4",
        "emoticon-neutral-outline" to "mood3",
        "emoticon-sad-outline" to "mood2",
        "eraser" to "plain",
        "file-document-outline" to "page",
        "file-pdf-box" to "pdf",
        "fire" to "fire",
        "flag-checkered" to "gold",
        "folder-outline" to "food",
        "food-apple-outline" to "apple",
        "food-steak" to "protein",
        "format-list-bulleted" to "plain",
        "format-text" to "plain",
        "function-variant" to "plain",
        "glass-mug" to "drink",
        "glass-mug-variant" to "drink",
        "glass-wine" to "wine",
        "image-outline" to "plain",
        "keyboard-outline" to "page",
        "laptop" to "page",
        "lightning-bolt-outline" to "fire",
        "link-variant" to "link",
        "lock-outline" to "plain",
        "lotion-outline" to "skin",
        "microphone" to "record",
        "mouse" to "page",
        "newspaper-variant-outline" to "page",
        "oil" to "fats",
        "package-variant-closed" to "food",
        "palette-outline" to "habit",
        "paperclip" to "plain",
        "party-popper" to "birthday",
        "pencil-outline" to "plain",
        "pill" to "supplement",
        "pin-outline" to "task",
        "pine-tree" to "done",
        "pot-steam-outline" to "food",
        "pound" to "plain",
        "progress-check" to "plain",
        "progress-helper" to "plain",
        "repeat" to "habit",
        "rice" to "food",
        "run" to "workout",
        "scale-bathroom" to "body",
        "shaker-outline" to "water",
        "silverware-fork-knife" to "food",
        "sleep" to "sleep",
        "sprout-outline" to "done",
        "star" to "gold",
        "star-outline" to "gold",
        "star-shooting-outline" to "gold",
        "sync" to "link",
        "tape-measure" to "body",
        "tea-outline" to "drink",
        "theme-light-dark" to "sun",
        "timer-outline" to "workout",
        "timer-sand" to "fast",
        "view-grid-outline" to "plain",
        "water" to "water",
        "water-outline" to "water",
        "weather-night" to "sleep",
        "web" to "link",
        "weight" to "gold",
        "weight-lifter" to "workout",
        "white-balance-sunny" to "sun"
    )
    private val LIGHT: Map<String, Long> = mapOf("water" to 0xFF2B9FD6, "drink" to 0xFFC08A3E, "coffee" to 0xFF8D6648, "wine" to 0xFFB0475E, "sleep" to 0xFF7C6BC4, "body" to 0xFF1F9A8A, "journal" to 0xFFA0724F, "workout" to 0xFFE0663A, "food" to 0xFFD48A1E, "apple" to 0xFFD4534A, "done" to 0xFF3C9A56, "birthday" to 0xFFD6588A, "mood1" to 0xFFDA5546, "mood2" to 0xFFE38A35, "mood3" to 0xFFC9A41E, "mood4" to 0xFF7FAF3E, "mood5" to 0xFF2FA866, "supplement" to 0xFFC9557A, "skin" to 0xFFCF7462, "task" to 0xFF4E7FD1, "fast" to 0xFFB7791F, "link" to 0xFF3E86CF, "gold" to 0xFFD19A0E, "fire" to 0xFFE3622C, "protein" to 0xFFC8574B, "carbs" to 0xFFC08A3E, "fats" to 0xFFC9A227, "sun" to 0xFFE09A12, "calendar" to 0xFF4E7FD1, "record" to 0xFFD64545, "pdf" to 0xFFD04A3C, "page" to 0xFF5F7A8A, "habit" to 0xFF8A5CC2)
    private val DARK: Map<String, Long> = mapOf("water" to 0xFF74C9F2, "drink" to 0xFFE2B577, "coffee" to 0xFFC49A78, "wine" to 0xFFE08499, "sleep" to 0xFFB4A6F0, "body" to 0xFF62D0C1, "journal" to 0xFFD6AB86, "workout" to 0xFFF59C76, "food" to 0xFFF2BA5C, "apple" to 0xFFF08A80, "done" to 0xFF7DCB90, "birthday" to 0xFFF29BBE, "mood1" to 0xFFF28B80, "mood2" to 0xFFF4AE70, "mood3" to 0xFFE8CC5C, "mood4" to 0xFFA9D46E, "mood5" to 0xFF6FD69A, "supplement" to 0xFFEF8FAE, "skin" to 0xFFF2A898, "task" to 0xFF8FB2EE, "fast" to 0xFFE2B25E, "link" to 0xFF82B6EC, "gold" to 0xFFF2C94C, "fire" to 0xFFF79A6B, "protein" to 0xFFEE8B80, "carbs" to 0xFFE6BC7A, "fats" to 0xFFEAD06A, "sun" to 0xFFF5C451, "calendar" to 0xFF8FB2EE, "record" to 0xFFF28383, "pdf" to 0xFFF08476, "page" to 0xFFA2B8C4, "habit" to 0xFFBE9BEA)
    fun color(tone: String, dark: Boolean): Color? = (if (dark) DARK[tone] else LIGHT[tone])?.let { Color(it) }
}

/**
 * One of Loom's icons by its name (e.g. "cup-water"), in the colour of what it means, or in [tone]
 * ("muted": greyed, e.g. a locked medal; "plain": the text colour).
 */
@Composable
fun UiIcon(name: String, size: Dp = 18.dp, modifier: Modifier = Modifier, tone: String? = null, contentDescription: String? = null) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val t = tone ?: UiTones.TONES[name] ?: "plain"
    val color = when (t) {
        "plain" -> LocalContentColor.current
        "muted" -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> UiTones.color(t, dark) ?: LocalContentColor.current
    }
    val v = remember(name) { LoomIcons.vector(context, name) }
    if (v != null) Icon(v, contentDescription = contentDescription, tint = color, modifier = modifier.size(size))
}

/** Emojis Loom stores in shared data, shown as its own icons (as on the laptop); anything else stays as it is */
object EmojiIcons {
    val MOODS = listOf("emoticon-cry-outline", "emoticon-sad-outline", "emoticon-neutral-outline", "emoticon-happy-outline", "emoticon-excited-outline")
    fun mood(mood: Int): String? = MOODS.getOrNull(mood - 1)
    val MEALS = mapOf("🍳" to "egg-fried", "🍎" to "food-apple-outline", "🍛" to "rice", "☕" to "coffee", "🍲" to "pot-steam-outline", "🌙" to "weather-night", "✍️" to "pencil-outline", "✏️" to "pencil-outline")
    val TIMES = mapOf("☀️" to "white-balance-sunny", "🌙" to "weather-night", "☀️/🌙" to "theme-light-dark", "💧" to "water-outline")
    val CONTAINERS = mapOf("LocalDrink" to "cup-water", "WaterDrop" to "water-outline", "LocalCafe" to "glass-mug-variant", "Coffee" to "coffee-outline", "EmojiFoodBeverage" to "tea-outline", "SportsBar" to "glass-mug", "WineBar" to "glass-wine", "Sanitizer" to "shaker-outline")
    fun container(key: String) = CONTAINERS[key] ?: "cup-water"
}

/** A stored emoji drawn as Loom's icon when it has one ([map]), else the emoji itself */
@Composable
fun EmojiOrIcon(emoji: String, map: Map<String, String>, size: Dp, modifier: Modifier = Modifier) {
    val name = map[emoji]
    if (name != null) UiIcon(name, size, modifier) else androidx.compose.material3.Text(emoji, fontSize = androidx.compose.ui.unit.TextUnit(size.value * 0.86f, androidx.compose.ui.unit.TextUnitType.Sp), modifier = modifier)
}
