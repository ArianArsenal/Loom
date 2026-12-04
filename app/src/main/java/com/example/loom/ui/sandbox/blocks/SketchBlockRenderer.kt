package com.example.loom.ui.sandbox.blocks

import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import com.example.loom.data.models.SandboxBlock
import com.example.loom.data.models.SketchPoint
import com.example.loom.data.models.SketchStroke

@Composable
fun SketchBlockRenderer(
    block: SandboxBlock,
    textState: TextFieldValue,
    handleTextChange: (TextFieldValue) -> Unit,
    modifier: Modifier,
    placeholderUI: @Composable (@Composable () -> Unit) -> Unit,
    onUpdate: (SandboxBlock) -> Unit,
    onDeleteBlock: (String, Boolean) -> Unit,
    isReadOnly: Boolean = false
) {
    var showBlockMenu by remember { mutableStateOf(false) }
    // Read as state so the cached paths redraw after undo, sync or another device's change
    val localStrokes by rememberUpdatedState(block.sketchStrokes)
    var recentColors by rememberSaveable { mutableStateOf(listOf("#000000")) }
    var currentColor by rememberSaveable { mutableStateOf("#000000") }
    var currentWidth by rememberSaveable { mutableFloatStateOf(8f) }
    var showColorWheel by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val tall = block.secondaryContent == SKETCH_TALL

    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        color = Color.Transparent
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {

            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = textState, onValueChange = handleTextChange,
                    textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface),
                    modifier = modifier.weight(1f),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = placeholderUI,
                    readOnly = isReadOnly
                )
                if (!isReadOnly) Row(verticalAlignment = Alignment.CenterVertically) {
                    recentColors.take(4).forEach { hex ->
                        val colorVal = try { Color(hex.toColorInt()) } catch (_: Exception) { Color.Black }
                        Box(modifier = Modifier.size(24.dp).padding(2.dp).background(colorVal, CircleShape).border(if (currentColor == hex) 2.dp else 0.dp, MaterialTheme.colorScheme.primary, CircleShape).clickable { currentColor = hex })
                    }
                    IconButton(onClick = { showColorWheel = true }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.Palette, "Custom Color", tint = Color.Gray, modifier = Modifier.size(20.dp)) }

                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClickLabel = "Eraser") { currentColor = ERASER }
                            .border(if (currentColor == ERASER) 2.dp else 0.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            shape = RoundedCornerShape(4.dp),
                            border = BorderStroke(1.dp, Color.Gray)
                        ) {}
                    }

                    IconButton(
                        onClick = { onUpdate(block.copy(sketchStrokes = localStrokes.dropLast(1))) },
                        enabled = localStrokes.isNotEmpty(), modifier = Modifier.size(32.dp)
                    ) { Icon(Icons.AutoMirrored.Filled.Undo, "Undo last stroke", modifier = Modifier.size(20.dp)) }

                    TextButton(onClick = { confirmClear = true }, enabled = localStrokes.isNotEmpty()) { Text("Clear", color = MaterialTheme.colorScheme.error) }

                    // --- FIX: Anchored Box + Removed Purple Tint ---
                    Box {
                        IconButton(onClick = { showBlockMenu = true }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.MoreVert, "Options", tint = Color.Gray) }
                        MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(surfaceTint = Color.Transparent, surface = MaterialTheme.colorScheme.background)) {
                            DropdownMenu(
                                expanded = showBlockMenu,
                                onDismissRequest = { showBlockMenu = false },
                                modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (tall) "Shorter canvas" else "Taller canvas") },
                                    onClick = { showBlockMenu = false; onUpdate(block.copy(secondaryContent = if (tall) "" else SKETCH_TALL)) }
                                )
                                DropdownMenuItem(text = { Text("Delete Canvas", color = MaterialTheme.colorScheme.error) }, onClick = { showBlockMenu = false; onDeleteBlock("", true) })
                            }
                        }
                    }
                }
            }

            if (!isReadOnly) Row(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Brush Size", style = MaterialTheme.typography.labelSmall, color = Color.Gray)

                val displayColor = try { Color(currentColor.toColorInt()) } catch (_: Exception) { Color.Black }
                val safeDisplayColor = if (currentColor == ERASER || currentColor == "#FAFAFA") Color.LightGray else displayColor

                Slider(
                    value = currentWidth,
                    onValueChange = { currentWidth = it },
                    valueRange = 2f..40f,
                    modifier = Modifier.padding(horizontal = 12.dp).weight(1f).height(24.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = safeDisplayColor,
                        activeTrackColor = safeDisplayColor.copy(alpha = 0.7f),
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            }

            // Points of the stroke being drawn (appended in place, not copied per drag event)
            val currentPoints = remember { mutableStateListOf<Offset>() }
            var currentStyle by remember { mutableStateOf(currentColor to currentWidth) }
            // The drag handler lives across recompositions: always copy the newest block
            val latestBlock by rememberUpdatedState(block)

            fun addStroke(points: List<Offset>, w: Float, h: Float) {
                // Stored as fractions of the canvas so drawings survive rotation/other screens
                val stroke = SketchStroke(
                    color = currentStyle.first, width = currentStyle.second,
                    points = points.map { SketchPoint(it.x / w.coerceAtLeast(1f), it.y / h.coerceAtLeast(1f)) }
                )
                onUpdate(latestBlock.copy(sketchStrokes = latestBlock.sketchStrokes + stroke))
            }

            Surface(modifier = Modifier.fillMaxWidth().height(if (tall) 520.dp else 300.dp), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), color = Color(0xFFFAFAFA)) {
                Canvas(modifier = Modifier.fillMaxSize()
                    // Own layer, so the eraser can clear ink without punching through the paper
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    // Finished strokes become Paths once per change/size, not on every frame
                    .drawWithCache {
                        val finished = localStrokes.filter { it.points.isNotEmpty() }.map { stroke ->
                            Triple(stroke, if (stroke.points.size > 1) sketchPath(stroke.points, size) else null, parseStrokeColor(stroke.color))
                        }
                        onDrawBehind {
                            finished.forEach { (stroke, path, color) ->
                                val blend = if (stroke.color == ERASER) BlendMode.Clear else BlendMode.SrcOver
                                if (path != null) drawPath(path, color, style = Stroke(width = stroke.width, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = blend)
                                else drawCircle(color, stroke.width / 2, sketchPoint(stroke.points[0], size), blendMode = blend)
                            }
                        }
                    }
                    .then(if (isReadOnly) Modifier else Modifier.pointerInput(Unit) {
                        // A tap leaves a dot
                        detectTapGestures { offset ->
                            currentStyle = currentColor to currentWidth
                            addStroke(listOf(offset), size.width.toFloat(), size.height.toFloat())
                        }
                    })
                    .then(if (isReadOnly) Modifier else Modifier.pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                currentPoints.clear()
                                currentPoints.add(offset)
                                currentStyle = currentColor to currentWidth
                            },
                            onDrag = { change, _ -> currentPoints.add(change.position) },
                            onDragEnd = {
                                if (currentPoints.isNotEmpty()) {
                                    addStroke(currentPoints.toList(), size.width.toFloat(), size.height.toFloat())
                                    currentPoints.clear()
                                }
                            }
                        )
                    })
                ) {
                    if (currentPoints.size > 1) {
                        val path = Path().apply {
                            moveTo(currentPoints[0].x, currentPoints[0].y)
                            for (i in 1 until currentPoints.size) lineTo(currentPoints[i].x, currentPoints[i].y)
                        }
                        val blend = if (currentStyle.first == ERASER) BlendMode.Clear else BlendMode.SrcOver
                        drawPath(path, parseStrokeColor(currentStyle.first), style = Stroke(width = currentStyle.second, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = blend)
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { com.example.loom.ui.home.components.DialogTitle("Clear the drawing?") },
            text = { Text("Every stroke on this canvas is removed. The page's Undo button brings it back.") },
            confirmButton = {
                com.example.loom.ui.home.components.DialogActions(onCancel = { confirmClear = false }) {
                    com.example.loom.ui.home.components.DialogButton(onClick = { confirmClear = false; onUpdate(block.copy(sketchStrokes = emptyList())) }, destructive = true) { Text("Clear") }
                }
            }
        )
    }

    if (showColorWheel) {
        var hue by remember { mutableFloatStateOf(210f) }
        var saturation by remember { mutableFloatStateOf(0.9f) }
        var value by remember { mutableFloatStateOf(0.9f) }

        AlertDialog(
            onDismissRequest = { showColorWheel = false },
            title = { Text("Custom Color") },
            text = {
                Column {
                    Box(modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(8.dp)).background(Color.hsv(hue, 1f, 1f))
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                saturation = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                value = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                            }
                        }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRect(Brush.horizontalGradient(listOf(Color.White, Color.Transparent)))
                            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                            drawCircle(Color.White, 6.dp.toPx(), Offset(saturation * size.width, (1f - value) * size.height), style = Stroke(2.dp.toPx()))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Canvas(modifier = Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(50))
                        .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume(); hue = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f } }
                    ) {
                        drawRect(Brush.horizontalGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                        drawCircle(Color.White, 12.dp.toPx(), Offset((hue / 360f) * size.width, size.height / 2), style = Stroke(3.dp.toPx()))
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(modifier = Modifier.fillMaxWidth(), onClick = {
                        val hex = String.format("#%06X", (0xFFFFFF and Color.hsv(hue, saturation, value).toArgb()))
                        recentColors = (listOf(hex) + recentColors).distinct().take(4)
                        currentColor = hex
                        showColorWheel = false
                    }) { Text("Use Color") }
                }
            },
            confirmButton = { TextButton(onClick = { showColorWheel = false }) { Text("Cancel") } }
        )
    }
}

/**
 * Builds a stroke path. New strokes store points as 0..1 fractions of the canvas; strokes saved
 * by older versions used raw pixels (values well above 1) and are drawn as they were.
 */
private fun sketchPath(points: List<SketchPoint>, size: androidx.compose.ui.geometry.Size): Path {
    val legacyPixels = points.any { it.x > 1.5f || it.y > 1.5f }
    val sx = if (legacyPixels) 1f else size.width
    val sy = if (legacyPixels) 1f else size.height
    return Path().apply {
        moveTo(points[0].x * sx, points[0].y * sy)
        for (i in 1 until points.size) lineTo(points[i].x * sx, points[i].y * sy)
    }
}

private fun sketchPoint(point: SketchPoint, size: androidx.compose.ui.geometry.Size): Offset {
    val legacyPixels = point.x > 1.5f || point.y > 1.5f
    return if (legacyPixels) Offset(point.x, point.y) else Offset(point.x * size.width, point.y * size.height)
}

/** Stroke colour of the eraser: drawn with BlendMode.Clear. */
private const val ERASER = "ERASER"
private const val SKETCH_TALL = "tall"

private fun parseStrokeColor(hex: String): Color = try { Color(hex.toColorInt()) } catch (_: Exception) { Color.Black }
