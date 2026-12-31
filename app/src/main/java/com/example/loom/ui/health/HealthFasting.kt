@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.example.loom.ui.health

import androidx.compose.foundation.combinedClickable

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.loom.data.local.entity.FastingSession
import com.example.loom.ui.home.components.DialogActions
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.HomeCard
import com.example.loom.ui.home.components.HomeCardAction
import com.example.loom.ui.home.components.LoomFieldShape
import com.example.loom.ui.home.components.formatClock
import com.example.loom.ui.home.components.loomChipColors
import com.example.loom.util.NumberInput
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val GOALS = listOf(12, 14, 16, 18, 20, 23)
private fun goalLabel(h: Int) = if (h == 23) "OMAD" else "${h}:${24 - h}"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FastingTimerCard(viewModel: HealthViewModel) {
    val isFasting by viewModel.isFasting.collectAsStateWithLifecycle()
    val startTime by viewModel.fastingStartTime.collectAsStateWithLifecycle()
    val goalHours by viewModel.fastingGoalHours.collectAsStateWithLifecycle()
    val sessions by viewModel.fastingSessions.collectAsStateWithLifecycle()
    val streak by viewModel.fastingStreak.collectAsStateWithLifecycle()
    val messenger = LocalHealthMessenger.current

    var confirmEnd by rememberSaveable { mutableStateOf(false) }
    var editStart by rememberSaveable { mutableStateOf(false) }
    var customGoal by rememberSaveable { mutableStateOf(false) }
    var showAllHistory by rememberSaveable { mutableStateOf(false) }

    if (confirmEnd) {
        val elapsed = System.currentTimeMillis() - startTime
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { DialogTitle("End your fast?") },
            text = { Text("You fasted ${FastingMath.formatDuration(elapsed)} of your ${goalHours} h goal. It is saved to your history.") },
            confirmButton = {
                DialogActions(onCancel = { confirmEnd = false }, onDelete = { viewModel.discardFast(); confirmEnd = false }, deleteText = "Discard") {
                    DialogButton(onClick = { viewModel.endFast(); confirmEnd = false }) { Text("End fast") }
                }
            }
        )
    }
    if (editStart) FastStartDialog(startTime, onSave = { viewModel.setFastingStart(it); editStart = false }, onDismiss = { editStart = false })
    if (customGoal) CustomGoalDialog(goalHours, onSave = { viewModel.setFastingGoal(it); customGoal = false }, onDismiss = { customGoal = false })

    HomeCard(
        title = "Fasting",
        action = { if (!isFasting) HomeCardAction("Start") { viewModel.toggleFasting(true, goalHours) } }
    ) {
        if (streak.best > 0) {
            Text(
                "Streak ${streak.current} day${if (streak.current == 1) "" else "s"} · best ${streak.best}",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(16.dp))
        FastingRing(isFasting, startTime, goalHours, Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(16.dp))

        if (isFasting) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Started ${startLabel(startTime)}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { editStart = true }) { Text("Change") }
            }
        }
        Text("Goal", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GOALS.forEach { h ->
                FilterChip(selected = goalHours == h, onClick = { viewModel.setFastingGoal(h) }, label = { Text(goalLabel(h)) }, colors = loomChipColors())
            }
            FilterChip(
                selected = goalHours !in GOALS, onClick = { customGoal = true },
                label = { Text(if (goalHours in GOALS) "Custom" else "${goalHours} h") }, colors = loomChipColors()
            )
        }
        if (isFasting) {
            Spacer(Modifier.height(8.dp))
            DialogButton(onClick = { confirmEnd = true }) { Text("End fast") }
        }

        if (sessions.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("Recent fasts", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.surfaceVariant)
            val shown = if (showAllHistory) sessions.take(30) else sessions.take(5)
            shown.forEach { s ->
                key(s.id) {
                    FastRow(s) {
                        viewModel.deleteFastingSession(s)
                        messenger.show("Removed fast") { viewModel.restoreFastingSession(s) }
                    }
                }
            }
            if (sessions.size > 5) {
                TextButton(onClick = { showAllHistory = !showAllHistory }) { Text(if (showAllHistory) "Show less" else "Show more") }
            }
        }
    }
}

/** Progress ring with its own one-second ticker, so only this part redraws while fasting. */
@Composable
private fun FastingRing(isFasting: Boolean, startTime: Long, goalHours: Int, modifier: Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(isFasting) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isFasting) { now = System.currentTimeMillis(); delay(1000) }
        }
    }
    // A clock moved backwards must never show a negative fast
    val elapsed = if (isFasting) (now - startTime).coerceAtLeast(0L) else 0L
    val goalMillis = goalHours * 3_600_000L
    val progress = if (goalMillis > 0) (elapsed.toFloat() / goalMillis).coerceIn(0f, 1f) else 0f
    val reached = isFasting && elapsed >= goalMillis
    val track = MaterialTheme.colorScheme.surfaceVariant
    val color = if (reached) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    val h = elapsed / 3_600_000L; val m = (elapsed / 60_000L) % 60; val s = (elapsed / 1000L) % 60
    val status = when {
        !isFasting -> "Not fasting"
        reached -> "Goal reached · +${FastingMath.formatDuration(elapsed - goalMillis)}"
        else -> "${FastingMath.formatDuration(goalMillis - elapsed)} left"
    }
    Box(modifier.size(170.dp).semantics(mergeDescendants = true) { contentDescription = if (isFasting) "Fasting ${FastingMath.formatDuration(elapsed)}, $status" else "Not fasting" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
            drawArc(track, 0f, 360f, false, style = stroke)
            if (progress > 0f) drawArc(color, -90f, 360f * progress, false, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics { }) {
            Text("%02d:%02d:%02d".format(h, m, s), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(status, style = MaterialTheme.typography.labelSmall, color = if (reached) color else MaterialTheme.colorScheme.onSurfaceVariant)
            // Rough stage of the fast (as on the laptop; it differs from person to person)
            if (isFasting) Text(FAST_STAGES.last { elapsed >= it.first * 3_600_000L }.second, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun FastRow(s: FastingSession, onDelete: () -> Unit) {
    // Hold a past fast for its menu (as right-click on the laptop)
    var menu by remember { mutableStateOf(false) }
    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().combinedClickable(onLongClickLabel = "Options", onLongClick = { menu = true }) { menu = true }) {
        Icon(
            if (s.reachedGoal) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
            contentDescription = if (s.reachedGoal) "Goal reached" else "Goal not reached",
            tint = if (s.reachedGoal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(FastingMath.formatDuration(s.endMillis - s.startMillis), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text("${startLabel(s.startMillis)} → ${formatClock(s.endMillis)} · goal ${s.goalHours} h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onDelete) { Icon(Icons.Default.Close, contentDescription = "Remove this fast", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** "20:15" today, "Tue 20:15" on other days. */
private fun startLabel(millis: Long): String {
    val dt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val today = java.time.LocalDate.now()
    return if (dt.toLocalDate() == today) formatClock(millis) else dt.format(DateTimeFormatter.ofPattern("EEE")) + " " + formatClock(millis)
}

/** Pick when the fast began; a time later than now means yesterday. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FastStartDialog(startMillis: Long, onSave: (Long) -> Unit, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val start = Instant.ofEpochMilli(startMillis).atZone(ZoneId.systemDefault())
    val state = rememberTimePickerState(start.hour, start.minute, android.text.format.DateFormat.is24HourFormat(context))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("When did the fast start?") },
        text = { TimePicker(state = state) },
        confirmButton = {
            DialogActions(onCancel = onDismiss) {
                DialogButton(onClick = {
                    val now = LocalDateTime.now()
                    var chosen = now.withHour(state.hour).withMinute(state.minute).withSecond(0).withNano(0)
                    if (chosen.isAfter(now)) chosen = chosen.minusDays(1)
                    onSave(chosen.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                }) { Text("Save") }
            }
        }
    )
}

@Composable
private fun CustomGoalDialog(current: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(current.toString()) }
    val hours = NumberInput.whole(text, 1, 72)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("Fasting goal") },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it }, label = { Text("Hours") }, suffix = { Text("h") }, singleLine = true, shape = LoomFieldShape,
                isError = hours == null, supportingText = if (hours == null) { { Text("Between 1 and 72 hours") } } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = { DialogActions(onCancel = onDismiss) { DialogButton(onClick = { hours?.let(onSave) }, enabled = hours != null) { Text("Save") } } }
    )
}

/** Rough stages of a fast, by hours (as on the laptop) */
private val FAST_STAGES = listOf(0 to "Digesting", 4 to "Blood sugar settling", 12 to "Fat burning starts", 18 to "Ketosis", 24 to "Deep ketosis")
