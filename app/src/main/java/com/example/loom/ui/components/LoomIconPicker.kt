package com.example.loom.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.loom.ui.sandbox.DoodleLibrary

/** Every emoji with its name and group (assets/emoji.tsv, the same list as the laptop). */
object EmojiData {
    data class Emoji(val group: String, val char: String, val name: String)
    @Volatile private var all: List<Emoji>? = null
    fun all(context: Context): List<Emoji> = all ?: synchronized(this) {
        all ?: runCatching {
            context.assets.open("emoji.tsv").bufferedReader().readLines().mapNotNull { l ->
                val p = l.split('\t'); if (p.size == 3) Emoji(p[0], p[1], p[2]) else null
            }
        }.getOrDefault(emptyList()).also { all = it }
    }
}

/** The laptop's icon colours */
val IconColors = listOf("#6B8E76", "#D2791F", "#E53935", "#8E24AA", "#1E88E5", "#00897B", "#F9A825", "#6D4C41", "#546E7A", "#000000")

private fun hex(c: Color) = String.format("#%06X", 0xFFFFFF and c.toArgb())

/**
 * One picker for habit, space and callout icons, as on the laptop: Emojis · Doodles · Icons, each with search.
 * Values: an emoji, "doodle|#RRGGBB" or "mdi:name|#RRGGBB". The current icon is shown at the top; a colour
 * tap recolours the current doodle or icon at once.
 */
@Composable
fun LoomIconPicker(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit, onRemove: (() -> Unit)? = null) {
    val context = LocalContext.current
    val parsed = remember(current) { LoomIcons.parse(current) }
    var tab by remember { mutableIntStateOf(when (parsed.kind) { LoomIcons.Kind.EMOJI -> 0; LoomIcons.Kind.DOODLE -> 1; LoomIcons.Kind.MDI -> 2 }) }
    var query by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(parsed.color?.let(::hex) ?: IconColors[0]) }
    var value by remember { mutableStateOf(current) }
    val tint = runCatching { Color(android.graphics.Color.parseColor(color)) }.getOrDefault(Color.Gray)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 640.dp)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        LoomIcon(value, 26.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("Icon", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (onRemove != null) TextButton(onClick = onRemove) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Emojis", "Doodles", "Icons").forEachIndexed { i, label ->
                        FilterChip(selected = tab == i, onClick = { tab = i; query = "" }, label = { Text(label) })
                    }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text("Search") },
                    leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                )
                if (tab != 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        IconColors.forEach { c ->
                            val col = Color(android.graphics.Color.parseColor(c))
                            Box(
                                Modifier.size(24.dp).clip(CircleShape).background(col)
                                    .border(if (c.equals(color, true)) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    .clickable {
                                        color = c
                                        // Recolours the current doodle or icon right away
                                        if (value.contains("|")) { value = value.substringBefore("|") + "|" + c; onPick(value) }
                                    }
                            )
                        }
                    }
                }
                val q = query.trim().lowercase()
                Box(Modifier.weight(1f, fill = false)) {
                    when (tab) {
                        0 -> {
                            val emojis = remember(q) { EmojiData.all(context).filter { q.isEmpty() || it.name.contains(q) } }
                            val groups = remember(emojis) { emojis.groupBy { it.group } }
                            LazyVerticalGrid(GridCells.Adaptive(44.dp), modifier = Modifier.heightIn(max = 420.dp)) {
                                groups.forEach { (group, list) ->
                                    if (q.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text(group, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp)) }
                                    items(list, key = { it.char }) { e ->
                                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).clickable { value = e.char; onPick(e.char) }, contentAlignment = Alignment.Center) { Text(e.char, fontSize = 24.sp) }
                                    }
                                }
                            }
                        }
                        1 -> {
                            val doodles = remember(q) { DoodleLibrary.values.flatten().distinct().filter { q.isEmpty() || it.replace('_', ' ').contains(q) } }
                            LazyVerticalGrid(GridCells.Adaptive(48.dp), modifier = Modifier.heightIn(max = 420.dp)) {
                                items(doodles, key = { it }) { name ->
                                    val v = "$name|$color"
                                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).clickable { value = v; onPick(v) }, contentAlignment = Alignment.Center) { LoomIcon(v, 28.dp) }
                                }
                            }
                        }
                        else -> {
                            val names = remember(q) { LoomIcons.names(context).filter { q.isEmpty() || it.replace('-', ' ').contains(q) }.take(if (q.isEmpty()) 600 else 2000) }
                            LazyVerticalGrid(GridCells.Adaptive(48.dp), modifier = Modifier.heightIn(max = 420.dp)) {
                                items(names, key = { it }) { name ->
                                    val v = "mdi:$name|$color"
                                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).clickable { value = v; onPick(v) }, contentAlignment = Alignment.Center) { LoomIcon(v, 26.dp, tint = tint) }
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = onDismiss) { Text("Done") } }
            }
        }
    }
}
