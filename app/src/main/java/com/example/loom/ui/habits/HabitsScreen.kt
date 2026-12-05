package com.example.loom.ui.habits

import com.example.loom.ui.home.components.loomChipColors
import com.example.loom.ui.home.components.LoomFieldShape
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.DialogButton
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitsScreen(viewModel: HabitsViewModel, onNavigateBack: () -> Unit) {
    val weekSetup by viewModel.weekSetup.collectAsStateWithLifecycle()
    val stats by viewModel.habitStats.collectAsStateWithLifecycle()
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
                    onArchive = { viewModel.setArchived(s.habit, true) }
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
                                Text("${s.habit.emoji}  ${s.habit.name}", modifier = Modifier.weight(1f))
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
            onDismiss = { editing = null },
            onSave = { viewModel.saveHabit(it); editing = null },
            weekStart = weekSetup.first, persian = weekSetup.second
        )
    }
}

@Composable
private fun HabitStatsCard(s: HabitStats, weekStart: java.time.DayOfWeek, onEdit: () -> Unit, onMoveUp: () -> Unit, onMoveDown: () -> Unit, onArchive: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        onClick = onEdit
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.habit.emoji, fontSize = 24.sp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.habit.name, fontWeight = FontWeight.Bold)
                    val days = if (s.habit.daysOfWeek.isBlank()) "Every day" else s.habit.daysOfWeek.split(",").joinToString(" ") { it.trim().lowercase().replaceFirstChar(Char::uppercase) }
                    Text("${s.habit.area} · ${s.habit.timeOfDay} · $days", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Options") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text("Move up") }, onClick = { menu = false; onMoveUp() })
                        DropdownMenuItem(text = { Text("Move down") }, onClick = { menu = false; onMoveDown() })
                        DropdownMenuItem(text = { Text("Archive") }, onClick = { menu = false; onArchive() })
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "🔥 ${s.streak.current} day streak · best ${s.streak.best} · this week ${s.doneThisWeek}/${s.scheduledThisWeek}",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(10.dp))
            HabitHeatmap(s.history, weekStart)
        }
    }
}

/** 12 weeks as columns of 7 days (oldest left): filled = done, faint = missed, empty = not scheduled. */
@Composable
private fun HabitHeatmap(history: List<Boolean?>, weekStart: java.time.DayOfWeek) {
    val done = MaterialTheme.colorScheme.primary
    val missed = MaterialTheme.colorScheme.surfaceVariant
    // Each row is one weekday: blank cells before the first day line the columns up with the week
    val firstDay = com.example.loom.util.DateUtils.getLogicalToday().minusDays((history.size - 1).toLong())
    val lead = (firstDay.dayOfWeek.value - weekStart.value + 7) % 7
    val cells: List<Int> = List(lead) { -2 } + history.map { when (it) { true -> 1; false -> 0; null -> -1 } }
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        cells.chunked(7).forEach { week ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                week.forEach { day ->
                    Box(
                        modifier = Modifier.size(14.dp).clip(RoundedCornerShape(3.dp))
                            .background(when (day) { 1 -> done; 0 -> missed; -1 -> missed.copy(alpha = 0.25f); else -> androidx.compose.ui.graphics.Color.Transparent })
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HabitEditDialog(initial: Habit, onDismiss: () -> Unit, onSave: (Habit) -> Unit, weekStart: java.time.DayOfWeek = java.time.DayOfWeek.SATURDAY, persian: Boolean = false) {
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var emoji by rememberSaveable { mutableStateOf(initial.emoji) }
    var area by rememberSaveable { mutableStateOf(initial.area) }
    var time by rememberSaveable { mutableStateOf(initial.timeOfDay) }
    var days by rememberSaveable { mutableStateOf(initial.daysOfWeek) }
    // Stored as SAT…FRI; shown from the chosen first day, in Persian letters with the Persian calendar
    val weekdays = (0L until 7L).map { weekStart.plus(it).name.take(3) }
    val selectedDays = days.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle(if (initial.id == 0) "New Habit" else "Edit Habit") },
        text = {
            // Scrollable so Save stays reachable with the keyboard open
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(shape = LoomFieldShape, value = emoji, onValueChange = { emoji = it.take(4) }, label = { Text("Icon") }, singleLine = true, modifier = Modifier.width(80.dp))
                    OutlinedTextField(shape = LoomFieldShape, value = name, onValueChange = { name = it }, label = { Text("Habit") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text("Area", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Habit.AREAS.forEach { a -> FilterChip(selected = area == a, onClick = { area = a }, label = { Text(a) }, colors = loomChipColors()) }
                }
                Text("Time of day", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Habit.TIMES.forEach { t -> FilterChip(selected = time == t, onClick = { time = t }, label = { Text(t) }, colors = loomChipColors()) }
                }
                Text("Days (none selected = every day)", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    weekdays.forEach { d ->
                        FilterChip(
                            selected = d in selectedDays,
                            onClick = {
                                val next = if (d in selectedDays) selectedDays - d else selectedDays + d
                                days = weekdays.filter { it in next }.joinToString(",")
                            },
                            label = { Text(if (persian) persianDayLetter(d) else d.lowercase().replaceFirstChar(Char::uppercase)) },
                            colors = loomChipColors()
                        )
                    }
                }
            }
        },
        confirmButton = {
            DialogButton(enabled = name.isNotBlank(), onClick = {
                onSave(initial.copy(name = name.trim(), emoji = emoji.ifBlank { "✅" }, area = area, timeOfDay = time, daysOfWeek = days))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun persianDayLetter(day: String): String = when (day) {
    "SAT" -> "ش"; "SUN" -> "ی"; "MON" -> "د"; "TUE" -> "س"; "WED" -> "چ"; "THU" -> "پ"; else -> "ج"
}
