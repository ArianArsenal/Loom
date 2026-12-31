@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.example.loom.ui.habits

import com.example.loom.ui.home.components.loomChipColors
import com.example.loom.ui.home.components.LoomFieldShape
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.DialogButton
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.data.local.entity.Habit

/** Manage habits: add/edit/reorder/archive, with streaks and a 12-week history per habit. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HabitsScreen(viewModel: HabitsViewModel, onNavigateBack: () -> Unit) {
    val weekSetup by viewModel.weekSetup.collectAsStateWithLifecycle()
    val stats by viewModel.habitStats.collectAsStateWithLifecycle()
    val links by viewModel.habitLinks.collectAsStateWithLifecycle()
    val areas by viewModel.areas.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Habit?>(null) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var habitToDelete by remember { mutableStateOf<Habit?>(null) }

    val active = stats.filter { !it.habit.archived }
    val archived = stats.filter { it.habit.archived }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Habits", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = Habit(name = "") }, containerColor = MaterialTheme.colorScheme.primary) {
                Icon(Icons.Default.Add, "Add habit", tint = MaterialTheme.colorScheme.onPrimary)
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (active.isNotEmpty()) {
                item {
                    val done = active.sumOf { it.doneThisWeek }
                    val scheduled = active.sumOf { it.scheduledThisWeek }
                    val pct = if (scheduled > 0) done * 100 / scheduled else 0
                    Text("This week: $done of $scheduled done ($pct%)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                item {
                    Text(
                        "No habits yet. Tap + to add one: e.g. \"Sleep by 23:30\", \"Stretch 10 min\", \"Study 2 h\", \"Read 20 min\".",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
            }

            items(active, key = { it.habit.id }) { s ->
                HabitStatsCard(
                    s = s,
                    weekStart = weekSetup.first,
                    onEdit = { editing = s.habit },
                    onMoveUp = { viewModel.move(s.habit, -1) },
                    onMoveDown = { viewModel.move(s.habit, 1) },
                    onArchive = { viewModel.setArchived(s.habit, true) },
                    onDelete = { habitToDelete = s.habit },
                    onToggleDay = { day -> viewModel.toggleHabitOn(s.habit.id, day) },
                    auto = links[s.habit.id]
                )
            }

            if (archived.isNotEmpty()) {
                item {
                    TextButton(onClick = { showArchived = !showArchived }) {
                        Text(if (showArchived) "Hide archived (${archived.size})" else "Show archived (${archived.size})")
                    }
                }
                if (showArchived) {
                    items(archived, key = { it.habit.id }) { s ->
                        ElevatedCard(shape = RoundedCornerShape(16.dp), colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                com.example.loom.ui.components.LoomIcon(s.habit.emoji, 20.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(s.habit.name, modifier = Modifier.weight(1f))
                                TextButton(onClick = { viewModel.setArchived(s.habit, false) }) { Text("Restore") }
                                TextButton(onClick = { habitToDelete = s.habit }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
    }

    habitToDelete?.let { habit ->
        AlertDialog(
            onDismissRequest = { habitToDelete = null },
            title = { DialogTitle("Delete habit?") },
            text = { Text("\"${habit.name}\" and all its history and streaks will be deleted. Archive keeps them instead.") },
            confirmButton = { DialogButton(onClick = { viewModel.deleteHabit(habit); habitToDelete = null }, destructive = true) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { habitToDelete = null }) { Text("Cancel") } }
        )
    }

    editing?.let { habit ->
        HabitEditDialog(
            initial = habit,
            initialLink = links[habit.id],
            areas = areas,
            onDismiss = { editing = null },
            onSave = { h, link -> viewModel.saveHabit(h, link); editing = null },
            onAddArea = viewModel::addArea, onRenameArea = viewModel::renameArea, onDeleteArea = viewModel::deleteArea,
            weekStart = weekSetup.first, persian = weekSetup.second
        )
    }
}

@Composable
private fun HabitStatsCard(s: HabitStats, weekStart: java.time.DayOfWeek, onEdit: () -> Unit, onMoveUp: () -> Unit, onMoveDown: () -> Unit, onArchive: () -> Unit, onDelete: () -> Unit, auto: com.example.loom.data.habits.HabitLinks.Kind?, onToggleDay: (java.time.LocalDate) -> Unit = {}) {
    var menu by remember { mutableStateOf(false) }
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).combinedClickable(onClickLabel = "Edit", onLongClickLabel = "Options", onLongClick = { menu = true }, onClick = onEdit),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.example.loom.ui.components.LoomIcon(s.habit.emoji, 26.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.habit.name, fontWeight = FontWeight.Bold)
                    val days = if (s.habit.daysOfWeek.isBlank()) "Every day" else s.habit.daysOfWeek.split(",").joinToString(" ") { it.trim().lowercase().replaceFirstChar(Char::uppercase) }
                    Text(listOf(s.habit.area, s.habit.timeOfDay, days).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (auto != null) Text("Completes automatically when " + auto.label.replaceFirstChar(Char::lowercase), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Options") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text("Move up") }, onClick = { menu = false; onMoveUp() })
                        DropdownMenuItem(text = { Text("Move down") }, onClick = { menu = false; onMoveDown() })
                        DropdownMenuItem(text = { Text("Archive") }, onClick = { menu = false; onArchive() })
                        DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "🔥 ${s.streak.current} day streak · best ${s.streak.best} · this week ${s.doneThisWeek}/${s.scheduledThisWeek}",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(10.dp))
            HabitHeatmap(s.history, weekStart) { day -> onToggleDay(day) }
        }
    }
}

/** 12 weeks as columns of 7 days (oldest left): filled = done, faint = missed, empty = not scheduled. */
@Composable
private fun HabitHeatmap(history: List<Boolean?>, weekStart: java.time.DayOfWeek, onToggle: (java.time.LocalDate) -> Unit = {}) {
    val done = MaterialTheme.colorScheme.primary
    val missed = MaterialTheme.colorScheme.surfaceVariant
    // Each row is one weekday: blank cells before the first day line the columns up with the week
    val firstDay = com.example.loom.util.DateUtils.getLogicalToday().minusDays((history.size - 1).toLong())
    val lead = (firstDay.dayOfWeek.value - weekStart.value + 7) % 7
    val cells: List<Int> = List(lead) { -2 } + history.map { when (it) { true -> 1; false -> 0; null -> -1 } }
    // A scheduled day can be ticked or unticked here (a forgotten day), as on the laptop
    fun dateOf(index: Int) = firstDay.plusDays((index - lead).toLong())
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        cells.chunked(7).forEachIndexed { w, week ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                week.forEachIndexed { d, day ->
                    val index = w * 7 + d
                    Box(
                        modifier = Modifier.size(14.dp).clip(RoundedCornerShape(3.dp))
                            .then(if (day >= 0) Modifier.clickable(onClickLabel = if (day == 1) "Untick" else "Tick") { onToggle(dateOf(index)) } else Modifier)
                            .background(when (day) { 1 -> done; 0 -> missed; -1 -> missed.copy(alpha = 0.25f); else -> androidx.compose.ui.graphics.Color.Transparent })
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HabitEditDialog(
    initial: Habit,
    initialLink: com.example.loom.data.habits.HabitLinks.Kind?,
    areas: List<String>,
    onDismiss: () -> Unit,
    onSave: (Habit, com.example.loom.data.habits.HabitLinks.Kind?) -> Unit,
    onAddArea: (String) -> Unit,
    onRenameArea: (String, String) -> Unit,
    onDeleteArea: (String) -> Unit,
    weekStart: java.time.DayOfWeek = java.time.DayOfWeek.SATURDAY,
    persian: Boolean = false
) {
    var name by rememberSaveable { mutableStateOf(initial.name) }
    // A new habit starts with a gold star (as on the laptop)
    var emoji by rememberSaveable { mutableStateOf(if (initial.id == 0 && initial.emoji == "✅") NEW_HABIT_ICON else initial.emoji) }
    var area by rememberSaveable { mutableStateOf(initial.area) }
    var time by rememberSaveable { mutableStateOf(initial.timeOfDay) }
    var days by rememberSaveable { mutableStateOf(initial.daysOfWeek) }
    var link by remember { mutableStateOf(initialLink) }
    var picking by remember { mutableStateOf(false) }
    var linkMenu by remember { mutableStateOf(false) }
    var areaDialog by remember { mutableStateOf<String?>(null) } // "" = new area, else the area being edited
    // Stored as SAT…FRI; shown from the chosen first day, in Persian letters with the Persian calendar
    val weekdays = (0L until 7L).map { weekStart.plus(it).name.take(3) }
    val selectedDays = days.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle(if (initial.id == 0) "New habit" else "Edit habit") },
        text = {
            // Scrollable so Save stays reachable with the keyboard open
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(onClick = { picking = true }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(56.dp)) {
                        Box(contentAlignment = Alignment.Center) { com.example.loom.ui.components.LoomIcon(emoji, 28.dp) }
                    }
                    OutlinedTextField(shape = LoomFieldShape, value = name, onValueChange = { name = it }, label = { Text("Habit") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text("Area (hold one to rename or delete it)", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    areas.forEach { a ->
                        Box {
                            FilterChip(selected = area == a, onClick = { area = if (area == a) "" else a }, label = { Text(a) }, colors = loomChipColors())
                            // Long-press opens the area's own dialog
                            Box(Modifier.matchParentSize().combinedClickable(onClick = { area = if (area == a) "" else a }, onLongClick = { areaDialog = a }))
                        }
                    }
                    AssistChip(onClick = { areaDialog = "" }, label = { Text("+ Area") })
                }
                Text("Time of day", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Habit.TIMES.forEach { t -> FilterChip(selected = time == t, onClick = { time = t }, label = { Text(t) }, colors = loomChipColors()) }
                }
                Text("Days", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(selected = selectedDays.isEmpty(), onClick = { days = "" }, label = { Text("Every day") }, colors = loomChipColors())
                    weekdays.forEach { d ->
                        FilterChip(
                            selected = d in selectedDays,
                            onClick = {
                                val next = if (d in selectedDays) selectedDays - d else selectedDays + d
                                // All seven picked is the same as every day
                                days = if (next.size == 7) "" else weekdays.filter { it in next }.joinToString(",")
                            },
                            label = { Text(if (persian) persianDayLetter(d) else d.lowercase().replaceFirstChar(Char::uppercase)) },
                            colors = loomChipColors()
                        )
                    }
                }
                Text("Complete automatically", style = MaterialTheme.typography.labelMedium)
                ExposedDropdownMenuBox(expanded = linkMenu, onExpandedChange = { linkMenu = it }) {
                    OutlinedTextField(
                        value = link?.let { "When " + it.label.replaceFirstChar(Char::lowercase) } ?: "Never", onValueChange = {}, readOnly = true, shape = LoomFieldShape,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = linkMenu) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = linkMenu, onDismissRequest = { linkMenu = false }) {
                        DropdownMenuItem(text = { Text("Never") }, onClick = { link = null; linkMenu = false })
                        com.example.loom.data.habits.HabitLinks.Kind.entries.forEach { k ->
                            DropdownMenuItem(text = { Text("When " + k.label.replaceFirstChar(Char::lowercase)) }, onClick = { link = k; linkMenu = false })
                        }
                    }
                }
            }
        },
        confirmButton = {
            DialogButton(enabled = name.isNotBlank(), onClick = {
                onSave(initial.copy(name = name.trim(), emoji = emoji.ifBlank { NEW_HABIT_ICON }, area = area, timeOfDay = time, daysOfWeek = days), link)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (picking) com.example.loom.ui.components.LoomIconPicker(current = emoji, onPick = { emoji = it }, onDismiss = { picking = false })

    areaDialog?.let { editingArea ->
        var text by remember(editingArea) { mutableStateOf(editingArea) }
        AlertDialog(
            onDismissRequest = { areaDialog = null },
            title = { DialogTitle(if (editingArea.isEmpty()) "New area" else "Area") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, shape = LoomFieldShape, label = { Text("Name") }) },
            confirmButton = {
                DialogButton(enabled = text.isNotBlank(), onClick = {
                    if (editingArea.isEmpty()) { onAddArea(text); area = text.trim() }
                    else { onRenameArea(editingArea, text); if (area == editingArea) area = text.trim() }
                    areaDialog = null
                }) { Text(if (editingArea.isEmpty()) "Add" else "Rename") }
            },
            dismissButton = {
                Row {
                    if (editingArea.isNotEmpty()) TextButton(onClick = { onDeleteArea(editingArea); if (area == editingArea) area = ""; areaDialog = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { areaDialog = null }) { Text("Cancel") }
                }
            }
        )
    }
}

/** A new habit's icon: a gold star from the icon pack (as on the laptop) */
const val NEW_HABIT_ICON = "mdi:star|#E5A50A"

private fun persianDayLetter(day: String): String = when (day) {
    "SAT" -> "ش"; "SUN" -> "ی"; "MON" -> "د"; "TUE" -> "س"; "WED" -> "چ"; "THU" -> "پ"; else -> "ج"
}
