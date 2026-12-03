package com.example.loom.ui.home.components

import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.util.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList // FIX: Correct AutoMirrored import
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt // FIX: Using fast KTX color engine
import com.example.loom.data.local.entity.NoteTag
import com.example.loom.data.local.entity.SubTask
import com.example.loom.data.local.entity.Task
import com.example.loom.data.local.entity.TaskSection
import com.example.loom.ui.home.HomeViewModel
import kotlinx.serialization.json.Json

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TasksAndDeadlinesCard(
    sections: List<TaskSection>,
    allTasks: List<Task>,
    tags: List<NoteTag>,
    isKanbanView: Boolean,
    viewModel: HomeViewModel,
    onToggleKanban: () -> Unit,
    onAddTask: () -> Unit,
    onEditTask: (Task) -> Unit,
    onDeleteSection: (TaskSection) -> Unit,
    onToggleTask: (Task) -> Unit = { viewModel.toggleTaskCompletion(it) },
    onDeleteTask: (Task) -> Unit = { viewModel.deleteTask(it) },
    onQuickAdd: ((String) -> Unit)? = null
) {
    HomeCard(
        title = "Tasks & Deadlines",
        action = {
            IconButton(onClick = onToggleKanban) {
                Icon(
                    imageVector = if (isKanbanView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.ViewKanban,
                    contentDescription = if (isKanbanView) "Show as list" else "Show as board",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            HomeCardAction("+ Add Task", onAddTask)
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.height(12.dp))

            // Quick add replaces the old Daily Agenda: Enter adds a task due today and keeps the keyboard open
            if (onQuickAdd != null) {
                var quickText by rememberSaveable { mutableStateOf("") }
                val submit = { if (quickText.isNotBlank()) { onQuickAdd(quickText.trim()); quickText = "" } }
                OutlinedTextField(
                    value = quickText,
                    onValueChange = { quickText = it },
                    placeholder = { Text("Add a task for today…") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    trailingIcon = {
                        IconButton(onClick = submit, enabled = quickText.isNotBlank()) { Icon(Icons.Default.Add, "Add task for today") }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Done tasks stay visible (struck through, at the bottom) for the rest of the day they were
            // completed, then hide. They are never deleted, so Calendar history and stats keep them.
            var showAllCompleted by rememberSaveable { mutableStateOf(false) }
            // Follows the day change while Home stays open
            val todayId by DateUtils.todayDateIdFlow.collectAsStateWithLifecycle(DateUtils.getTodayDateId())
            val dayStart = remember(todayId) { DateUtils.logicalDayStartMillis() }
            val hiddenDoneCount = allTasks.count { it.isCompleted && it.completionDateMillis < dayStart }
            // Open first, then by deadline (undated last) and priority
            val allTasks = remember(allTasks, showAllCompleted, dayStart) {
                allTasks
                    .filter { !it.isCompleted || showAllCompleted || it.completionDateMillis >= dayStart }
                    .sortedWith(compareBy<Task> { it.isCompleted }.thenBy { it.targetDate.ifBlank { "9999" } }.thenByDescending { it.priority })
            }
            var collapsedSections by rememberSaveable { mutableStateOf(listOf<Int>()) }

            // Tasks whose section was deleted used to vanish; show them under a virtual "Unsectioned" group
            val knownSectionIds = sections.map { it.id }.toSet()
            val hasOrphans = allTasks.any { it.sectionId !in knownSectionIds }
            val activeSections = sections.filter { sec -> allTasks.any { it.sectionId == sec.id } } +
                (if (hasOrphans) listOf(TaskSection(id = UNSECTIONED_ID, name = "Unsectioned", orderIndex = Int.MAX_VALUE)) else emptyList())

            if (activeSections.isEmpty()) {
                Text("No tasks here yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                activeSections.forEach { section ->
                    val sectionTasks = if (section.id == UNSECTIONED_ID) allTasks.filter { it.sectionId !in knownSectionIds } else allTasks.filter { it.sectionId == section.id }
                    if (sectionTasks.isNotEmpty()) {
                        val collapsed = section.id in collapsedSections
                        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                            // Tap folds the section; long-press still offers to delete it
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp)).combinedClickable(
                                    onClickLabel = if (collapsed) "Expand section" else "Collapse section",
                                    onLongClickLabel = "Delete section",
                                    onClick = { collapsedSections = if (collapsed) collapsedSections - section.id else collapsedSections + section.id },
                                    onLongClick = { if (section.id != UNSECTIONED_ID) onDeleteSection(section) }
                                ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(if (collapsed) Icons.Default.ChevronRight else Icons.Default.ExpandMore, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = section.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text(text = "  ${sectionTasks.count { !it.isCompleted }}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.width(8.dp))
                                HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }

                            if (collapsed) {
                                // folded
                            } else if (isKanbanView) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(IntrinsicSize.Max),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val statuses = listOf("TO DO", "IN PROGRESS", "DONE")
                                    statuses.forEach { status ->
                                        val colTasks = sectionTasks.filter { it.status == status }
                                        Column(
                                            modifier = Modifier.width(280.dp).fillMaxHeight().defaultMinSize(minHeight = 150.dp)
                                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(12.dp)).padding(12.dp)
                                        ) {
                                            Text(status, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                                            if (colTasks.isEmpty()) {
                                                Text(text = "Empty", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                                            } else {
                                                colTasks.forEach { task -> TaskCard(task, tags, viewModel, true, sections = sections, onEdit = { onEditTask(it) }, onToggle = onToggleTask, onDelete = onDeleteTask) }
                                            }
                                        }
                                    }
                                }
                            } else {
                                sectionTasks.forEach { task -> TaskCard(task, tags, viewModel, false, sections = sections, onEdit = { onEditTask(it) }, onToggle = onToggleTask, onDelete = onDeleteTask) }
                            }
                        }
                    }
                }
            }

            if (hiddenDoneCount > 0) {
                TextButton(onClick = { showAllCompleted = !showAllCompleted }) {
                    Text(if (showAllCompleted) "Hide older completed tasks" else "Show $hiddenDoneCount older completed", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TaskCard(task: Task, allTags: List<NoteTag>, viewModel: HomeViewModel, isKanbanView: Boolean, sections: List<TaskSection> = emptyList(), onEdit: (Task) -> Unit,
             onToggle: (Task) -> Unit = { viewModel.toggleTaskCompletion(it) }, onDelete: (Task) -> Unit = { viewModel.deleteTask(it) }) {
    val priorityColor = when (task.priority) { 1 -> Color(0xFF4CAF50); 2 -> Color(0xFF8BC34A); 3 -> Color(0xFFFFEB3B); 4 -> Color(0xFFFF9800); 5 -> Color(0xFFF44336); else -> Color.Gray }
    var showMenu by remember { mutableStateOf(false) }

    val subtasks = remember(task.subtasksJson) { try { Json.decodeFromString<List<SubTask>>(task.subtasksJson) } catch (_: Exception) { emptyList() } } // FIX: Unused 'e'
    val taskTags = remember(task.tagsJson) { try { Json.decodeFromString<List<String>>(task.tagsJson) } catch (_: Exception) { emptyList() } } // FIX: Unused 'e'

    ElevatedCard(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).combinedClickable(onClick = { onEdit(task) }, onLongClick = { showMenu = true }),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.width(4.dp).height(40.dp).clip(RoundedCornerShape(50)).background(priorityColor))
                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(task.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (task.description.isNotBlank()) Text(task.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                if (!isKanbanView) StatusChip(task) { viewModel.updateTaskStatus(task, it) }
                IconButton(onClick = { onToggle(task) }) {
                    Icon(if (task.isCompleted) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, if (task.isCompleted) "Mark not done" else "Mark done", tint = if (task.isCompleted) priorityColor else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (subtasks.isNotEmpty()) {
                Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 4.dp)) {
                    subtasks.forEach { subtask ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { viewModel.toggleSubtaskCompletion(task, subtask.id) }.padding(vertical = 2.dp)
                        ) {
                            Icon(imageVector = if (subtask.isCompleted) Icons.Outlined.CheckCircle else Icons.Outlined.Circle, contentDescription = "Toggle Subtask", modifier = Modifier.size(16.dp), tint = if (subtask.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = subtask.title, style = MaterialTheme.typography.bodySmall.copy(textDecoration = if (subtask.isCompleted) TextDecoration.LineThrough else TextDecoration.None), color = if (subtask.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            val remaining = getRemainingDaysText(task.targetDate)
            // Footer only when there is something to show (tags, deadline, or board arrows)
            if (taskTags.isNotEmpty() || remaining != null || isKanbanView) Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(modifier = Modifier.weight(1f).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (taskTags.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState()).weight(1f, fill = false)) {
                            val tagColors = remember(taskTags, allTags) {
                                taskTags.associateWith { name -> allTags.find { it.name == name }?.colorHex?.let { hex -> runCatching { Color(hex.toColorInt()) }.getOrNull() } }
                            }
                            taskTags.forEach { tagName ->
                                val tagColor = tagColors[tagName] ?: MaterialTheme.colorScheme.primary
                                Surface(color = tagColor.copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp)) { Text(tagName, style = MaterialTheme.typography.labelSmall, color = tagColor, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) }
                            }
                        }
                    }

                    if (remaining != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        val isOverdue = remaining.contains("overdue")
                        Text(text = remaining, style = MaterialTheme.typography.labelSmall, color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (isKanbanView) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                    val statuses = listOf("TO DO", "IN PROGRESS", "DONE")
                    val currentIndex = statuses.indexOf(task.status)

                    if (currentIndex > 0) {
                        IconButton(onClick = { viewModel.updateTaskStatus(task, statuses[currentIndex - 1]) }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.ChevronLeft, "Move Left", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }

                    StatusChip(task) { viewModel.updateTaskStatus(task, it) }

                    if (currentIndex < statuses.size - 1) {
                        IconButton(onClick = { viewModel.updateTaskStatus(task, statuses[currentIndex + 1]) }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.ChevronRight, "Move Right", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(text = { Text("Edit Task") }, onClick = { onEdit(task); showMenu = false }, leadingIcon = { Icon(Icons.Default.Edit, null) })
            sections.filter { it.id != task.sectionId }.forEach { section ->
                DropdownMenuItem(text = { Text("Move to ${section.name}") }, onClick = { viewModel.updateTask(task.copy(sectionId = section.id)); showMenu = false }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowForward, null) })
            }
            DropdownMenuItem(text = { Text("Delete Task", color = MaterialTheme.colorScheme.error) }, onClick = { onDelete(task); showMenu = false }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) })
        }
    }
}

private const val UNSECTIONED_ID = -1


/** Task status; tap moves it to the next status. */
@Composable
private fun StatusChip(task: Task, onChange: (String) -> Unit) {
    Surface(
        onClick = { onChange(when (task.status) { "TO DO" -> "IN PROGRESS"; "IN PROGRESS" -> "DONE"; else -> "TO DO" }) },
        color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp),
        modifier = Modifier.semantics { contentDescription = "Status ${task.status}, tap for next" }
    ) { Text(task.status, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
}
