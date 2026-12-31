package com.example.loom.ui.sandbox

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.loom.data.models.BlockType
import com.example.loom.data.models.SandboxBlock

/** The callout's colour: the laptop's swatches (default green) */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CalloutColorPicker(currentBlock: SandboxBlock, onUpdate: (SandboxBlock) -> Unit, onDismiss: () -> Unit) {
    val colors = listOf("Green" to "#4CAF50", "Red" to "#E53935", "Orange" to "#FB8C00", "Yellow" to "#F9A825", "Blue" to "#1E88E5", "Purple" to "#8E24AA", "Teal" to "#00897B", "Grey" to "#757575")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Callout colour") },
        text = {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                colors.forEach { (name, hex) ->
                    val c = Color(android.graphics.Color.parseColor(hex))
                    val on = currentBlock.secondaryContent.equals(hex, ignoreCase = true) || (currentBlock.secondaryContent.isBlank() && hex == "#4CAF50")
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(c)
                            .border(if (on) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            .clickable(onClickLabel = name) { onUpdate(currentBlock.copy(secondaryContent = hex)); onDismiss() }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun TextFormatToolbar(isFocused: Boolean, textState: TextFieldValue, currentBlock: SandboxBlock, recentTableColors: MutableList<Color>, onUpdate: (SandboxBlock) -> Unit, applyFormat: (String, String) -> Unit) {
    if (isFocused && textState.selection.length > 0) {
        var showTextColorPicker by remember { mutableStateOf(false) }
        var showHighlightColorPicker by remember { mutableStateOf(false) }

        Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, -220)) {
            Surface(shape = RoundedCornerShape(8.dp), shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { applyFormat("BOLD", "") }, modifier = Modifier.size(32.dp)) { Text("B", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface) }
                    IconButton(onClick = { applyFormat("ITALIC", "") }, modifier = Modifier.size(32.dp)) { Text("I", fontStyle = FontStyle.Italic, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface) }
                    IconButton(onClick = { applyFormat("STRIKE", "") }, modifier = Modifier.size(32.dp)) { Text("S", textDecoration = TextDecoration.LineThrough, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface) }
                    IconButton(onClick = { applyFormat("UNDERLINE", "") }, modifier = Modifier.size(32.dp)) { Text("U", textDecoration = TextDecoration.Underline, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface) }
                    Spacer(Modifier.width(8.dp)); Box(modifier = Modifier.width(1.dp).height(24.dp).background(Color.LightGray)); Spacer(Modifier.width(8.dp))
                    IconButton(onClick = { showTextColorPicker = true }, modifier = Modifier.size(32.dp)) { Text("A", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface, textDecoration = TextDecoration.Underline) }
                    IconButton(onClick = { showHighlightColorPicker = true }, modifier = Modifier.size(32.dp)) { Text("A", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.surface, modifier = Modifier.background(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp)) }
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = {
                        val selStart = textState.selection.min
                        val selEnd = textState.selection.max
                        val cleared = currentBlock.textFormats.filterNot { maxOf(it.start, selStart) < minOf(it.end, selEnd) }
                        onUpdate(currentBlock.copy(textFormats = cleared))
                    }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.FormatClear, "Clear Formatting", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp)) }
                }
            }
        }

        if (showTextColorPicker || showHighlightColorPicker) {
            val isHighlight = showHighlightColorPicker
            var hue by remember { mutableFloatStateOf(210f) }
            var saturation by remember { mutableFloatStateOf(0.9f) }
            var value by remember { mutableFloatStateOf(0.9f) }

            AlertDialog(
                onDismissRequest = { showTextColorPicker = false; showHighlightColorPicker = false },
                title = { Text(if (isHighlight) "Highlight Color" else "Text Color") },
                text = {
                    Column {
                        Box(modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(8.dp)).background(Color.hsv(hue, 1f, 1f)).pointerInput(Unit) { detectDragGestures { change, _ -> change.consume(); saturation = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f); value = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f) } }) {
                            Canvas(modifier = Modifier.fillMaxSize()) { drawRect(Brush.horizontalGradient(listOf(Color.White, Color.Transparent))); drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black))); drawCircle(Color.White, 6.dp.toPx(), Offset(saturation * size.width, (1f - value) * size.height), style = Stroke(2.dp.toPx())) }
                        }
                        Spacer(Modifier.height(16.dp))
                        Canvas(modifier = Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(50)).pointerInput(Unit) { detectDragGestures { change, _ -> change.consume(); hue = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f } }) {
                            drawRect(Brush.horizontalGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red))); drawCircle(Color.White, 12.dp.toPx(), Offset((hue / 360f) * size.width, size.height / 2), style = Stroke(3.dp.toPx()))
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val palette = listOf(Color.Transparent) + recentTableColors
                            palette.take(6).forEach { color ->
                                Box(modifier = Modifier.size(32.dp).background(color, CircleShape).border(1.dp, Color.LightGray, CircleShape).clickable {
                                    if (color == Color.Transparent) { applyFormat(if (isHighlight) "HIGHLIGHT" else "COLOR", "") } else {
                                        val hex = String.format("#%06X", (0xFFFFFF and color.toArgb()))
                                        applyFormat(if (isHighlight) "HIGHLIGHT" else "COLOR", hex)
                                    }
                                    showTextColorPicker = false; showHighlightColorPicker = false
                                })
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Button(modifier = Modifier.fillMaxWidth(), onClick = {
                            val pickedColor = Color.hsv(hue, saturation, value)
                            val hex = String.format("#%06X", (0xFFFFFF and pickedColor.toArgb()))
                            if (!recentTableColors.contains(pickedColor)) {
                                recentTableColors.add(0, pickedColor)
                                if (recentTableColors.size > 5) recentTableColors.removeAt(recentTableColors.size - 1)
                            }
                            applyFormat(if (isHighlight) "HIGHLIGHT" else "COLOR", hex)
                            showTextColorPicker = false; showHighlightColorPicker = false
                        }) { Text("Apply Color") }
                    }
                },
                confirmButton = { TextButton(onClick = { showTextColorPicker = false; showHighlightColorPicker = false }) { Text("Close") } }
            )
        }
    }
}

/** One "/" menu choice, as on the laptop: its group, name, sign, hint and the words that find it */
data class BlockChoice(val group: String, val type: BlockType, val label: String, val icon: String, val hint: String, val words: String)

/** Every block type, in groups (the laptop's list) */
val BLOCK_CHOICES = listOf(
    BlockChoice("Text", BlockType.TEXT, "Text", "¶", "Plain writing", "text paragraph plain"),
    BlockChoice("Text", BlockType.HEADING, "Heading", "H1", "A big section title", "heading title h1 header"),
    BlockChoice("Text", BlockType.HEADING_2, "Heading 2", "H2", "A smaller section title", "heading h2 subtitle"),
    BlockChoice("Text", BlockType.HEADING_3, "Heading 3", "H3", "A small heading", "heading h3"),
    BlockChoice("Text", BlockType.HEADING_4, "Heading 4", "H4", "The smallest heading", "heading h4"),
    BlockChoice("Text", BlockType.BULLET, "Bullet list", "•", "A simple list", "bullet list ul dot"),
    BlockChoice("Text", BlockType.NUMBER, "Numbered list", "1.", "A list that counts", "number numbered list ol"),
    BlockChoice("Text", BlockType.TODO, "To-do", "☐", "A box to tick", "todo to-do check task checkbox"),
    BlockChoice("Text", BlockType.TOGGLE, "Toggle", "▸", "Folds the lines inside it", "toggle fold collapse dropdown"),
    BlockChoice("Text", BlockType.QUOTE, "Quote", "❝", "A quoted line", "quote citation"),
    BlockChoice("Text", BlockType.CALLOUT, "Callout", "💡", "A coloured box with an icon", "callout note tip info box"),
    BlockChoice("Text", BlockType.DIVIDER, "Divider", "—", "A line between parts", "divider line separator hr rule"),
    BlockChoice("Layout", BlockType.CARD, "Card", "▢", "A box of blocks, can be pinned to Home or Health", "card box container pin"),
    BlockChoice("Layout", BlockType.SPACE, "Link to a space", "↗", "Opens another space", "space link page sub subpage"),
    BlockChoice("Layout", BlockType.TOC, "Table of contents", "≡", "The page's headings, to jump to", "toc table of contents outline headings"),
    BlockChoice("Media", BlockType.IMAGE, "Image", "🖼", "A photo", "image photo picture"),
    BlockChoice("Media", BlockType.GALLERY, "Gallery", "▦", "Photos and colours in a grid", "gallery photos images grid"),
    BlockChoice("Media", BlockType.VIDEO, "Video", "🎬", "A video to play", "video movie clip"),
    BlockChoice("Media", BlockType.AUDIO, "Audio", "🎙", "Record or add a sound", "audio sound voice record music"),
    BlockChoice("Media", BlockType.FILE, "File", "📎", "Any file, opened in its own app", "file attachment pdf document"),
    BlockChoice("Media", BlockType.LINK, "Link", "🔗", "A web address", "link url web"),
    BlockChoice("Media", BlockType.BOOKMARK, "Web bookmark", "🔖", "A website card", "bookmark website web"),
    BlockChoice("Data", BlockType.TABLE, "Table", "▤", "Rows and columns", "table grid rows columns"),
    BlockChoice("Data", BlockType.DATABASE, "Database", "🗃", "Rows with typed columns, sort, filter and totals", "database db rows properties"),
    BlockChoice("Data", BlockType.KANBAN, "Kanban board", "▥", "Cards in columns", "kanban board columns cards"),
    BlockChoice("Data", BlockType.CHART, "Chart", "📊", "Bars, lines or a pie from your numbers", "chart graph bar line pie"),
    BlockChoice("Data", BlockType.PROGRESS, "Progress", "▰", "How far along, as a bar", "progress bar goal percent"),
    BlockChoice("Time", BlockType.CALENDAR, "Calendar", "📅", "A month with cards on its days", "calendar month date days"),
    BlockChoice("Time", BlockType.TIMELINE, "Timeline", "🗓", "A week of events by the hour", "timeline schedule week events"),
    BlockChoice("Time", BlockType.TIMER, "Pomodoro timer", "⏲", "Focus and break sessions", "timer pomodoro focus"),
    BlockChoice("Time", BlockType.COUNTDOWN, "Countdown", "⏳", "Days, hours and minutes to a moment", "countdown until deadline"),
    BlockChoice("More", BlockType.CODE, "Code", "</>", "Code with its language", "code snippet program"),
    BlockChoice("More", BlockType.MATH, "Math", "∑", "An equation, with ^ and _ for powers", "math equation formula latex"),
    BlockChoice("More", BlockType.SKETCH, "Sketch", "✎", "Draw with your finger or a pen", "sketch draw drawing paint")
)

/** What the typed words match ("/heading 2" keeps matching) */
fun matchingChoices(q: String): List<BlockChoice> {
    val s = q.trim().lowercase()
    return if (s.isEmpty()) BLOCK_CHOICES else BLOCK_CHOICES.filter { it.label.lowercase().contains(s) || it.words.contains(s) }
}

@Composable
fun SlashCommandMenu(expanded: Boolean, onDismiss: () -> Unit, commandQuery: String, onApplyType: (BlockType) -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.width(280.dp).heightIn(max = 380.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)), properties = PopupProperties(focusable = false)) {
        val found = matchingChoices(commandQuery)
        if (found.isEmpty()) DropdownMenuItem(text = { Text("No block called that", color = Color.Gray, style = MaterialTheme.typography.bodySmall) }, onClick = {})
        else found.groupBy { it.group }.forEach { (group, list) ->
            // Group names only when nothing is typed (as on the laptop)
            if (commandQuery.isBlank()) Text(group.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp))
            list.forEach { c ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BlockIcon(c.type)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(c.label, style = MaterialTheme.typography.bodyMedium)
                                Text(c.hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    },
                    onClick = { onApplyType(c.type) }, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)
                )
            }
        }
    }
}
