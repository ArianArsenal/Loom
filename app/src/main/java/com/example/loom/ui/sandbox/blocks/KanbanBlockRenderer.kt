package com.example.loom.ui.sandbox.blocks

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.loom.data.models.CalendarChecklistItem
import com.example.loom.data.models.KanbanCard
import com.example.loom.data.models.KanbanColumn
import com.example.loom.data.models.SandboxBlock
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun KanbanBlockRenderer(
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
    // By id: positions change when cards move, and the dialog must edit the card that was tapped
    var editingCardId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDeleteCardId by remember { mutableStateOf<String?>(null) }
    var confirmRemoveColumnId by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = textState, onValueChange = handleTextChange,
                textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface),
                modifier = modifier.weight(1f), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = placeholderUI, readOnly = isReadOnly
            )

            if (!isReadOnly) Box {
                IconButton(onClick = { showBlockMenu = true }) { Icon(Icons.Default.MoreVert, "Options", tint = Color.Gray) }
                DropdownMenu(
                    expanded = showBlockMenu,
                    onDismissRequest = { showBlockMenu = false },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                ) {
                    DropdownMenuItem(text = { Text("Delete Board", color = MaterialTheme.colorScheme.error) }, onClick = { showBlockMenu = false; onDeleteBlock("", true) })
                }
            }
        }

        val columns = remember(block.kanbanColumns) { block.kanbanColumns.ifEmpty { listOf(KanbanColumn(title = "To Do"), KanbanColumn(title = "In Progress"), KanbanColumn(title = "Done")) } }

        // Hold a card, then drag it to another column or place (the arrows still work too)
        val boardScroll = rememberScrollState()
        val columnBounds = remember { mutableStateMapOf<String, Rect>() }
        val cardBounds = remember { mutableStateMapOf<String, Rect>() }
        var boardBounds by remember { mutableStateOf(Rect.Zero) }
        var dragCardId by remember { mutableStateOf<String?>(null) }
        var dragOffset by remember { mutableStateOf(Offset.Zero) }
        val latestColumns by rememberUpdatedState(columns)
        val latestBlock by rememberUpdatedState(block)
        val edgePx = with(LocalDensity.current) { 40.dp.toPx() }
        LaunchedEffect(columns) {
            val colIds = columns.mapTo(HashSet()) { it.id }
            val cardIds = columns.flatMap { it.cards }.mapTo(HashSet()) { it.id }
            columnBounds.keys.retainAll(colIds)
            cardBounds.keys.retainAll(cardIds)
        }
        fun dragCenter(): Offset? = dragCardId?.let { id -> cardBounds[id]?.center?.plus(dragOffset) }
        val dropColumnId = dragCenter()?.let { c -> columnBounds.entries.firstOrNull { c.x >= it.value.left && c.x <= it.value.right }?.key }
        fun drop() {
            val id = dragCardId ?: return
            val center = dragCenter()
            dragCardId = null
            dragOffset = Offset.Zero
            center ?: return
            val cols = latestColumns
            val targetId = columnBounds.entries.firstOrNull { center.x >= it.value.left && center.x <= it.value.right }?.key ?: return
            val card = cols.flatMap { it.cards }.find { it.id == id } ?: return
            val target = cols.find { it.id == targetId } ?: return
            val others = target.cards.filter { it.id != id }
            val index = others.count { (cardBounds[it.id]?.center?.y ?: Float.MAX_VALUE) < center.y }
            val moved = cols.map { c ->
                val without = c.cards.filter { it.id != id }
                if (c.id == targetId) c.copy(cards = without.toMutableList().apply { add(index.coerceIn(0, without.size), card) }) else c.copy(cards = without)
            }
            if (moved != cols) onUpdate(latestBlock.copy(kanbanColumns = moved))
        }

        Row(modifier = Modifier.fillMaxWidth().onGloballyPositioned { boardBounds = it.boundsInRoot() }.horizontalScroll(boardScroll).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            columns.forEachIndexed { colIndex, col ->
                val isDropTarget = dragCardId != null && dropColumnId == col.id
                Column(
                    modifier = Modifier
                        .zIndex(if (col.cards.any { it.id == dragCardId }) 1f else 0f)
                        .onGloballyPositioned { columnBounds[col.id] = it.unclippedBounds() }
                        .width(280.dp)
                        .fillMaxHeight()
                        .defaultMinSize(minHeight = 150.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDropTarget) 0.6f else 0.2f), RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(
                            value = col.title, onValueChange = { t ->
                                val newCols = columns.toMutableList(); newCols[colIndex] = col.copy(title = t)
                                onUpdate(block.copy(kanbanColumns = newCols))
                            },
                            textStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary),
                            readOnly = isReadOnly,
                            decorationBox = { inner -> Box{ if (col.title.isEmpty()) Text("COLUMN NAME", color = Color.Gray, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)); inner() } }
                        )
                        // A column with cards, or the last column (that removes the board), asks first
                        if (!isReadOnly) IconButton(onClick = {
                            if (col.cards.isNotEmpty() || columns.size == 1) confirmRemoveColumnId = col.id
                            else onUpdate(block.copy(kanbanColumns = columns.filter { it.id != col.id }))
                        }, modifier = Modifier.size(20.dp)) { Icon(Icons.Default.Close, "Delete Column", tint = Color.Gray, modifier = Modifier.size(14.dp)) }
                    }

                    col.cards.forEachIndexed { cardIndex, card ->
                        val priorityColor = when (card.priority) { 1 -> Color(0xFF4CAF50); 2 -> Color(0xFF8BC34A); 3 -> Color(0xFFFFEB3B); 4 -> Color(0xFFFF9800); 5 -> Color(0xFFF44336); else -> Color.Gray }
                        val dragging = dragCardId == card.id
                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                                .onGloballyPositioned { cardBounds[card.id] = it.unclippedBounds() }
                                .zIndex(if (dragging) 1f else 0f)
                                .graphicsLayer {
                                    if (dragging) { translationX = dragOffset.x; translationY = dragOffset.y; scaleX = 1.03f; scaleY = 1.03f; shadowElevation = 12f }
                                }
                                // Cards move even in a locked card (as on the laptop)
                                .then(Modifier.pointerInput(card.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { dragCardId = card.id; dragOffset = Offset.Zero },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount
                                            // Near the board's edge: scroll it, keeping the card under the finger
                                            val x = (cardBounds[card.id]?.center?.x ?: 0f) + dragOffset.x
                                            val step = when {
                                                x > boardBounds.right - edgePx -> 24f
                                                x < boardBounds.left + edgePx -> -24f
                                                else -> 0f
                                            }
                                            if (step != 0f) dragOffset += Offset(boardScroll.dispatchRawDelta(step), 0f)
                                        },
                                        onDragEnd = { drop() },
                                        onDragCancel = { dragCardId = null; dragOffset = Offset.Zero }
                                    )
                                })
                                .clickable(enabled = !isReadOnly, onClickLabel = "Edit card") { editingCardId = card.id },
                            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.width(4.dp).height(40.dp).clip(RoundedCornerShape(50)).background(priorityColor)); Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(card.text.ifBlank { "New Task" }, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                                        if (card.description.isNotBlank()) Text(card.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }

                                if (card.subtasks.isNotEmpty()) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 4.dp)) {
                                        card.subtasks.forEachIndexed { sIndex, subtask ->
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable(enabled = !isReadOnly) {
                                                val newSub = card.subtasks.toMutableList().apply { set(sIndex, subtask.copy(isChecked = !subtask.isChecked)) }
                                                val newCards = col.cards.toMutableList().apply { set(cardIndex, card.copy(subtasks = newSub)) }
                                                val newCols = columns.toMutableList().apply { set(colIndex, col.copy(cards = newCards)) }
                                                onUpdate(block.copy(kanbanColumns = newCols))
                                            }.padding(vertical = 2.dp)) {
                                                Icon(if (subtask.isChecked) Icons.Outlined.CheckCircle else Icons.Outlined.Circle, null, modifier = Modifier.size(16.dp), tint = if (subtask.isChecked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                Spacer(Modifier.width(8.dp))
                                                Text(subtask.text, style = MaterialTheme.typography.bodySmall.copy(textDecoration = if (subtask.isChecked) TextDecoration.LineThrough else TextDecoration.None), color = if(subtask.isChecked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                        if (card.tags.isNotEmpty()) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState()).weight(1f, fill = false)) {
                                                card.tags.forEach { tagName ->
                                                    val tagHash = kotlin.math.abs(tagName.hashCode()) % 5
                                                    val tagColor = when(tagHash) { 0->Color(0xFF2196F3); 1->Color(0xFF9C27B0); 2->Color(0xFFFF9800); 3->Color(0xFF00BCD4); else->Color(0xFFE91E63) }
                                                    Surface(color = tagColor.copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp)) { Text(tagName, style = MaterialTheme.typography.labelSmall, color = tagColor, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) }
                                                }
                                            }
                                        }
                                    }

                                    if (!isReadOnly) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                                        if (colIndex > 0) {
                                            IconButton(onClick = {
                                                val newCols = columns.toMutableList()
                                                newCols[colIndex] = newCols[colIndex].copy(cards = newCols[colIndex].cards.toMutableList().apply { removeAt(cardIndex) })
                                                newCols[colIndex - 1] = newCols[colIndex - 1].copy(cards = newCols[colIndex - 1].cards + card)
                                                onUpdate(block.copy(kanbanColumns = newCols))
                                            }, modifier = Modifier.size(28.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBackIos, "Move Left", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                                        }
                                        if (colIndex < columns.size - 1) {
                                            IconButton(onClick = {
                                                val newCols = columns.toMutableList()
                                                newCols[colIndex] = newCols[colIndex].copy(cards = newCols[colIndex].cards.toMutableList().apply { removeAt(cardIndex) })
                                                newCols[colIndex + 1] = newCols[colIndex + 1].copy(cards = newCols[colIndex + 1].cards + card)
                                                onUpdate(block.copy(kanbanColumns = newCols))
                                            }, modifier = Modifier.size(28.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, "Move Right", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!isReadOnly) TextButton(onClick = {
                        val newCols = columns.toMutableList()
                        newCols[colIndex] = newCols[colIndex].copy(cards = newCols[colIndex].cards + KanbanCard(text = "New Card"))
                        onUpdate(block.copy(kanbanColumns = newCols))
                    }, modifier = Modifier.fillMaxWidth()) { Text("+ Add Card", color = Color.Gray) }
                }
            }

            if (!isReadOnly) Column(
                modifier = Modifier
                    .width(50.dp)
                    .fillMaxHeight()
                    .defaultMinSize(minHeight = 150.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                    .clickable { onUpdate(block.copy(kanbanColumns = columns + KanbanColumn(title = "New Column"))) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Add, "Add Column", tint = Color.Gray)
            }
        }

        val cardToEdit = editingCardId?.let { id -> columns.flatMap { it.cards }.find { it.id == id } }
        if (editingCardId != null && cardToEdit == null) editingCardId = null
        if (cardToEdit != null) {
            var editTitle by rememberSaveable(cardToEdit.id) { mutableStateOf(cardToEdit.text) }
            var editDesc by rememberSaveable(cardToEdit.id) { mutableStateOf(cardToEdit.description) }
            var editPriority by rememberSaveable(cardToEdit.id) { mutableIntStateOf(cardToEdit.priority) }

            var editTags by remember(cardToEdit.id) { mutableStateOf(cardToEdit.tags) }
            var newTagText by remember(cardToEdit.id) { mutableStateOf("") }

            var editSubtasks by remember(cardToEdit.id) { mutableStateOf(cardToEdit.subtasks) }

            AlertDialog(
                onDismissRequest = { editingCardId = null },
                title = { Text("Edit Task Card") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        OutlinedTextField(value = editTitle, onValueChange = { editTitle = it }, label = { Text("Task Name") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value = editDesc, onValueChange = { editDesc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), minLines = 2)

                        Spacer(Modifier.height(16.dp))
                        Text("Priority (1-5)", style = MaterialTheme.typography.labelMedium)
                        Slider(value = editPriority.toFloat(), onValueChange = { editPriority = it.roundToInt() }, valueRange = 1f..5f, steps = 3)

                        Spacer(Modifier.height(16.dp))
                        Text("Tags", style = MaterialTheme.typography.labelMedium)

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)) {
                            editTags.forEach { tag ->
                                InputChip(
                                    selected = true,
                                    onClick = { editTags = editTags - tag },
                                    label = { Text(tag) },
                                    trailingIcon = { Icon(Icons.Default.Close, "Remove", modifier = Modifier.size(16.dp)) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = newTagText,
                            onValueChange = { newTagText = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Type tag and press Add...") },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(onClick = {
                                    if (newTagText.isNotBlank() && !editTags.contains(newTagText.trim())) {
                                        editTags = editTags + newTagText.trim()
                                        newTagText = ""
                                    }
                                }) { Icon(Icons.Default.Add, "Add Tag") }
                            }
                        )

                        Spacer(Modifier.height(16.dp))
                        Text("Subtasks", style = MaterialTheme.typography.labelMedium)
                        editSubtasks.forEachIndexed { sIdx, sub ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Checkbox(checked = sub.isChecked, onCheckedChange = { chk -> editSubtasks = editSubtasks.toMutableList().apply { set(sIdx, sub.copy(isChecked = chk)) } })
                                OutlinedTextField(
                                    value = sub.text,
                                    onValueChange = { txt -> editSubtasks = editSubtasks.toMutableList().apply { set(sIdx, sub.copy(text = txt)) } },
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { editSubtasks = editSubtasks.toMutableList().apply { removeAt(sIdx) } }) { Icon(Icons.Default.Close, "Remove") }
                            }
                        }
                        TextButton(onClick = { editSubtasks = editSubtasks + CalendarChecklistItem(
                            text = "New Subtask"
                        )
                        }) { Text("+ Add Subtask") }
                    }
                },
                confirmButton = {
                    com.example.loom.ui.home.components.DialogActions(
                        onCancel = { editingCardId = null },
                        onDelete = { confirmDeleteCardId = cardToEdit.id }
                    ) {
                        com.example.loom.ui.home.components.DialogButton(onClick = {
                            val edited = cardToEdit.copy(text = editTitle.trim(), description = editDesc, priority = editPriority, tags = editTags, subtasks = editSubtasks)
                            onUpdate(block.copy(kanbanColumns = columns.map { c -> c.copy(cards = c.cards.map { if (it.id == edited.id) edited else it }) }))
                            editingCardId = null
                        }) { Text("Save") }
                    }
                }
            )
        }

        confirmDeleteCardId?.let { id ->
            AlertDialog(
                onDismissRequest = { confirmDeleteCardId = null },
                title = { com.example.loom.ui.home.components.DialogTitle("Delete this card?") },
                text = { Text("The page's Undo button can bring it back.") },
                confirmButton = {
                    com.example.loom.ui.home.components.DialogActions(onCancel = { confirmDeleteCardId = null }) {
                        com.example.loom.ui.home.components.DialogButton(onClick = {
                            onUpdate(block.copy(kanbanColumns = columns.map { c -> c.copy(cards = c.cards.filter { it.id != id }) }))
                            confirmDeleteCardId = null
                            editingCardId = null
                        }, destructive = true) { Text("Delete") }
                    }
                }
            )
        }

        confirmRemoveColumnId?.let { id ->
            val col = columns.find { it.id == id }
            val last = columns.size == 1
            AlertDialog(
                onDismissRequest = { confirmRemoveColumnId = null },
                title = { com.example.loom.ui.home.components.DialogTitle(if (last) "Delete the board?" else "Delete this column?") },
                text = {
                    Text(
                        if (last) "This is the last column, so the whole board is deleted."
                        else "\"${col?.title.orEmpty().ifBlank { "Column" }}\" and its ${col?.cards?.size ?: 0} cards are deleted. The page's Undo button can bring them back."
                    )
                },
                confirmButton = {
                    com.example.loom.ui.home.components.DialogActions(onCancel = { confirmRemoveColumnId = null }) {
                        com.example.loom.ui.home.components.DialogButton(onClick = {
                            confirmRemoveColumnId = null
                            if (last) onDeleteBlock("", true) else onUpdate(block.copy(kanbanColumns = columns.filter { it.id != id }))
                        }, destructive = true) { Text("Delete") }
                    }
                }
            )
        }
    }
}

/** Where a card or column really is, even when scrolled out of view (boundsInRoot clips it to the board). */
private fun androidx.compose.ui.layout.LayoutCoordinates.unclippedBounds(): Rect {
    val topLeft = positionInRoot()
    return Rect(topLeft, Size(size.width.toFloat(), size.height.toFloat()))
}
