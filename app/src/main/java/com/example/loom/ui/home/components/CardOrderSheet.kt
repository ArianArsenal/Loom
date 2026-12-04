package com.example.loom.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/** Moves [id] by [by] places in [order]; unchanged when it would leave the list. */
fun moveCard(order: List<String>, id: String, by: Int): List<String> {
    val from = order.indexOf(id)
    val to = from + by
    if (from == -1 || to !in order.indices) return order
    return order.toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * Bottom sheet to show/hide cards and drag them into order (Home and Health). Dragging works on a
 * copy and saves when the finger lifts; TalkBack users get "Move up / Move down" actions instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardOrderSheet(
    title: String,
    order: List<String>,
    hidden: Set<String>,
    label: (String) -> String,
    onToggle: (id: String, visible: Boolean) -> Unit,
    onSaveOrder: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var working by remember(order) { mutableStateOf(order) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableIntStateOf(1) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        LazyColumn(modifier = Modifier.padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            item {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Show or hide cards, and drag the handle to reorder them.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(24.dp))
            }
            items(working, key = { "sheet_$it" }) { id ->
                val isVisible = id !in hidden
                val name = label(id)
                val dragging = id == draggingId
                val moveBy: (Int) -> Boolean = { by ->
                    val next = moveCard(working, id, by)
                    if (next != working) { working = next; onSaveOrder(next) }
                    true
                }
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .onSizeChanged { rowHeight = it.height }
                        .then(
                            if (dragging) Modifier.zIndex(1f).graphicsLayer {
                                translationY = dragOffset
                                shadowElevation = 8.dp.toPx()
                                scaleX = 1.02f; scaleY = 1.02f
                                shape = RoundedCornerShape(12.dp); clip = true
                            } else Modifier.animateItem()
                        )
                        .background(if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent, RoundedCornerShape(12.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).toggleable(value = isVisible, role = Role.Switch, onValueChange = { onToggle(id, it) }).padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(checked = isVisible, onCheckedChange = null)
                        Spacer(Modifier.width(12.dp))
                        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (isVisible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(
                        Icons.Default.DragHandle, contentDescription = "Reorder $name", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp).padding(12.dp)
                            .semantics { customActions = listOf(CustomAccessibilityAction("Move up") { moveBy(-1) }, CustomAccessibilityAction("Move down") { moveBy(1) }) }
                            .pointerInput(id) {
                                detectDragGestures(
                                    onDragStart = { draggingId = id; dragOffset = 0f },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                        val half = rowHeight / 2f
                                        val index = working.indexOf(id)
                                        if (dragOffset > half && index < working.lastIndex) { working = moveCard(working, id, 1); dragOffset -= rowHeight }
                                        else if (dragOffset < -half && index > 0) { working = moveCard(working, id, -1); dragOffset += rowHeight }
                                    },
                                    onDragEnd = { draggingId = null; dragOffset = 0f; onSaveOrder(working) },
                                    onDragCancel = { draggingId = null; dragOffset = 0f; onSaveOrder(working) }
                                )
                            }
                    )
                }
            }
        }
    }
}
