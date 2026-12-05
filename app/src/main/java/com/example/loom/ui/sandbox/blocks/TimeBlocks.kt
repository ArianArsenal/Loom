package com.example.loom.ui.sandbox.blocks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.loom.data.models.SandboxBlock
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

@Suppress("unused", "DiscouragedApi")
@Composable
fun TimerBlockRenderer(
    block: SandboxBlock,
    onDeleteBlock: (String, Boolean) -> Unit,
    onUpdate: (SandboxBlock) -> Unit = {},
    isReadOnly: Boolean = false
) {
    val context = LocalContext.current
    var showBlockMenu by remember { mutableStateOf(false) }
    var showLengths by remember { mutableStateOf(false) }
    // Lengths and the running session live in the block, so the timer keeps going while the page is closed
    val latestBlock by rememberUpdatedState(block)
    val meta = remember(block.secondaryContent) { TimerMeta.parse(block.secondaryContent) }
    val isWorkMode = meta.mode != "BREAK"
    val maxTime = (if (isWorkMode) meta.workMin else meta.breakMin) * 60
    val isRunning = meta.endsAt > 0
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val timeLeft = when {
        isRunning -> ((meta.endsAt - now + 999) / 1000).toInt().coerceIn(0, maxTime)
        meta.remainingSec >= 0 -> meta.remainingSec.coerceAtMost(maxTime)
        else -> maxTime
    }
    fun save(m: TimerMeta) = onUpdate(latestBlock.copy(secondaryContent = Json.encodeToString(m)))
    fun setRunning(run: Boolean) {
        if (run) {
            val end = System.currentTimeMillis() + timeLeft * 1000L
            com.example.loom.reminders.FocusTimer.schedule(context, block.id, end, if (isWorkMode) "Focus session done, time for a break" else "Break is over")
            save(meta.copy(endsAt = end, remainingSec = -1))
            now = System.currentTimeMillis()
        } else {
            com.example.loom.reminders.FocusTimer.cancel(context, block.id)
            save(meta.copy(endsAt = 0, remainingSec = timeLeft))
        }
    }
    fun switchMode(work: Boolean) {
        com.example.loom.reminders.FocusTimer.cancel(context, block.id)
        save(meta.copy(mode = if (work) "WORK" else "BREAK", endsAt = 0, remainingSec = -1))
    }

    // --- UPDATED: Mapped to your 4 ambient tracks ---
    var selectedAmbient by remember { mutableStateOf("None") }
    val ambientSounds = listOf("None", "Lofi", "Airplane", "Rain", "Cafe")

    var mediaPlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var ambientVolume by remember { mutableFloatStateOf(0.5f) }

    // OPTIMIZATION: Safely release the ambient player memory when the timer is deleted or screen closed
    DisposableEffect(Unit) {
        onDispose {
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    // --- ENGINE 1: The Ambient Native Looper ---
    LaunchedEffect(isRunning, selectedAmbient) {
        if (isRunning && selectedAmbient != "None") {
            mediaPlayer?.release() // Clean up previous track if switching

            val rawFileName = when (selectedAmbient) {
                "Lofi" -> "lofi"
                "Airplane" -> "airplane"
                "Rain" -> "rain"
                "Cafe" -> "cafe"
                else -> ""
            }

            val resId = context.resources.getIdentifier(rawFileName, "raw", context.packageName)

            if (resId != 0) {
                try {
                    mediaPlayer = android.media.MediaPlayer.create(context, resId).apply {
                        isLooping = true // Defers looping optimization to Android's native AudioFlinger
                        setVolume(ambientVolume, ambientVolume)
                        start()
                    }
                } catch (e: Exception) {
                    // Fail gracefully if the raw file isn't loaded properly
                }
            }
        } else {
            mediaPlayer?.pause()
        }
    }

    // Dynamically update volume without restarting the track
    LaunchedEffect(ambientVolume) {
        mediaPlayer?.setVolume(ambientVolume, ambientVolume)
    }

    // --- ENGINE 2: The Countdown & Throwaway Chime Trigger ---
    LaunchedEffect(meta.endsAt) {
        while (meta.endsAt > 0 && System.currentTimeMillis() < meta.endsAt) {
            now = System.currentTimeMillis()
            delay(250.milliseconds)
        }
        now = System.currentTimeMillis()

        // When timer hits 0 naturally while the page is open (the alarm covers the rest)
        if (meta.endsAt > 0) {
            com.example.loom.reminders.FocusTimer.cancel(context, block.id)
            save(meta.copy(endsAt = 0, remainingSec = 0))

            // Fire the completion chime using your 'chimes' file (not when it ended while the page was closed)
            val chimeId = context.resources.getIdentifier("chimes", "raw", context.packageName)
            if (chimeId != 0 && System.currentTimeMillis() - meta.endsAt < 3000) {
                try {
                    val chimePlayer = android.media.MediaPlayer.create(context, chimeId)
                    // OPTIMIZATION: Instantly release the memory the millisecond the chime stops
                    chimePlayer.setOnCompletionListener { it.release() }
                    chimePlayer.start()
                } catch (e: Exception) {
                    // Fail gracefully
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha=0.3f), RoundedCornerShape(12.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Pomodoro Timer", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Box {
                if (!isReadOnly) IconButton(onClick = { showBlockMenu = true }, modifier = Modifier.size(24.dp)) { Icon(Icons.Default.MoreVert, "Options", tint = Color.Gray) }
                DropdownMenu(expanded = showBlockMenu, onDismissRequest = { showBlockMenu = false }) {
                    DropdownMenuItem(text = { Text("Set lengths") }, onClick = { showBlockMenu = false; showLengths = true })
                    DropdownMenuItem(text = { Text("Reset") }, onClick = { showBlockMenu = false; switchMode(isWorkMode) })
                    DropdownMenuItem(text = { Text("Delete Timer", color = MaterialTheme.colorScheme.error) }, onClick = {
                        showBlockMenu = false
                        com.example.loom.reminders.FocusTimer.cancel(context, block.id)
                        onDeleteBlock("", true)
                    })
                }
            }
        }

        if (showLengths) {
            var work by remember { mutableStateOf(meta.workMin.toString()) }
            var brk by remember { mutableStateOf(meta.breakMin.toString()) }
            val workMin = com.example.loom.util.NumberInput.whole(work, 1, 240)
            val breakMin = com.example.loom.util.NumberInput.whole(brk, 1, 120)
            AlertDialog(
                onDismissRequest = { showLengths = false },
                title = { com.example.loom.ui.home.components.DialogTitle("Timer lengths") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(work, { work = it }, label = { Text("Focus (minutes)") }, singleLine = true, isError = workMin == null, shape = com.example.loom.ui.home.components.LoomFieldShape,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                        OutlinedTextField(brk, { brk = it }, label = { Text("Break (minutes)") }, singleLine = true, isError = breakMin == null, shape = com.example.loom.ui.home.components.LoomFieldShape,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                    }
                },
                confirmButton = {
                    com.example.loom.ui.home.components.DialogActions(onCancel = { showLengths = false }) {
                        com.example.loom.ui.home.components.DialogButton(enabled = workMin != null && breakMin != null, onClick = {
                            com.example.loom.reminders.FocusTimer.cancel(context, block.id)
                            save(meta.copy(workMin = workMin ?: meta.workMin, breakMin = breakMin ?: meta.breakMin, endsAt = 0, remainingSec = -1))
                            showLengths = false
                        }) { Text("Save") }
                    }
                }
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(50)).padding(4.dp)) {
            TextButton(onClick = { switchMode(true) }, modifier = Modifier.background(if (isWorkMode) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(50))) { Text("Focus ${meta.workMin}m", color = if (isWorkMode) MaterialTheme.colorScheme.onPrimary else Color.Gray) }
            TextButton(onClick = { switchMode(false) }, modifier = Modifier.background(if (!isWorkMode) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(50))) { Text("Break ${meta.breakMin}m", color = if (!isWorkMode) MaterialTheme.colorScheme.onPrimary else Color.Gray) }
        }

        Spacer(Modifier.height(16.dp))

        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(120.dp)) {
            CircularProgressIndicator(progress = { timeLeft.toFloat() / maxTime.coerceAtLeast(1).toFloat() }, modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.primary, strokeWidth = 6.dp, trackColor = MaterialTheme.colorScheme.outlineVariant)
            Text(String.format(Locale.US, "%02d:%02d", timeLeft / 60, timeLeft % 60), fontSize = 32.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(16.dp))

        IconButton(onClick = { setRunning(!isRunning) }, enabled = !isReadOnly, modifier = Modifier.size(48.dp).background(MaterialTheme.colorScheme.primary, CircleShape)) {
            Icon(if (isRunning) Icons.Default.Pause else Icons.Default.PlayArrow, if (isRunning) "Pause" else "Start", tint = MaterialTheme.colorScheme.onPrimary)
        }

        Spacer(modifier = Modifier.height(24.dp))

        // --- Ambient Audio Control UI ---
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Headset, "Ambient Audio", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Ambient Sound", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }

                Spacer(Modifier.height(8.dp))

                // Allow the chips to scroll horizontally if the user adds more tracks later
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ambientSounds.forEach { ambient ->
                        @OptIn(ExperimentalMaterial3Api::class)
                        FilterChip(
                            selected = selectedAmbient == ambient,
                            onClick = { selectedAmbient = ambient },
                            label = { Text(ambient, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }

                AnimatedVisibility(
                    visible = selectedAmbient != "None",
                    enter = expandVertically(),
                    exit = shrinkVertically()
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Volume", tint = Color.Gray, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Slider(
                                value = ambientVolume,
                                onValueChange = { ambientVolume = it },
                                modifier = Modifier.fillMaxWidth(),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A Pomodoro block's settings and session; [endsAt] > 0 while running, [remainingSec] when paused. */
@Serializable
data class TimerMeta(
    val workMin: Int = 25,
    val breakMin: Int = 5,
    val mode: String = "WORK",
    val endsAt: Long = 0L,
    val remainingSec: Int = -1
) {
    companion object {
        fun parse(json: String): TimerMeta = try { com.example.loom.ui.sandbox.SpacesJson.decodeFromString<TimerMeta>(json) } catch (_: Exception) { TimerMeta() }
    }
}

@Serializable
data class CountdownMeta(
    val targetTimeMillis: Long = 0L,
    val title: String = "Countdown"
)

class ConfettiParticle {
    val xOffset = (Math.random() - 0.5).toFloat() * 1.5f
    val yOffset = (Math.random() - 0.5).toFloat() * 1.5f
    val radius = (Math.random() * 15f + 5f).toFloat()
    val color = listOf(Color.Red, Color.Green, Color.Blue, Color.Yellow, Color.Magenta).random()
}

@Composable
fun ConfettiBurst() {
    val particles = remember { List(60) { ConfettiParticle() } }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, animationSpec = androidx.compose.animation.core.tween(3000, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        particles.forEach { p ->
            val x = size.width / 2 + (p.xOffset * progress.value * size.width)
            val y = size.height / 2 + (p.yOffset * progress.value * size.height) + (progress.value * progress.value * 300f)
            val alpha = (1f - progress.value).coerceIn(0f, 1f)
            drawCircle(p.color.copy(alpha = alpha), radius = p.radius * (1f - progress.value * 0.5f), center = Offset(x, y))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountdownBlockRenderer(
    block: SandboxBlock,
    onUpdate: (SandboxBlock) -> Unit,
    onDeleteBlock: (String, Boolean) -> Unit
) {
    var showBlockMenu by remember { mutableStateOf(false) }

    val meta = remember(block.secondaryContent, block.content) {
        try {
            if (block.secondaryContent.isNotBlank()) {
                com.example.loom.ui.sandbox.SpacesJson.decodeFromString<CountdownMeta>(block.secondaryContent)
            } else {
                val legacyTime = block.content.toLongOrNull() ?: 0L
                CountdownMeta(targetTimeMillis = legacyTime)
            }
        } catch (_: Exception) { CountdownMeta() }
    }

    var timeLeft by remember { mutableLongStateOf(0L) }
    var isTimeSinceMode by remember { mutableStateOf(false) }
    var showConfetti by remember { mutableStateOf(false) }

    LaunchedEffect(meta.targetTimeMillis) {
        if (meta.targetTimeMillis > 0) {
            var hasTriggeredConfetti = false
            while (true) {
                val difference = meta.targetTimeMillis - System.currentTimeMillis()
                if (difference > 0) {
                    timeLeft = difference
                    isTimeSinceMode = false
                } else {
                    timeLeft = kotlin.math.abs(difference)
                    isTimeSinceMode = true

                    if (!hasTriggeredConfetti && timeLeft < 2000) {
                        hasTriggeredConfetti = true
                        showConfetti = true
                        delay(3500.milliseconds)
                        showConfetti = false
                    }
                }
                delay(1000.milliseconds)
            }
        }
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var tempDateMillis by remember { mutableLongStateOf(0L) }

    if (showDatePicker) {
        val dateState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { tempDateMillis = it }
                    showDatePicker = false
                    showTimePicker = true
                }) { Text("Next") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = dateState) }
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Time") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    // DatePicker returns UTC midnight: take the calendar date in UTC, then apply local time
                    val pickedDate = java.time.Instant.ofEpochMilli(tempDateMillis).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    val calendar = Calendar.getInstance()
                    calendar.clear()
                    calendar.set(pickedDate.year, pickedDate.monthValue - 1, pickedDate.dayOfMonth)
                    calendar.set(Calendar.HOUR_OF_DAY, timeState.hour)
                    calendar.set(Calendar.MINUTE, timeState.minute)
                    calendar.set(Calendar.SECOND, 0)

                    val newMeta = meta.copy(targetTimeMillis = calendar.timeInMillis)
                    onUpdate(block.copy(secondaryContent = Json.encodeToString(newMeta)))
                    showTimePicker = false
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } }
        )
    }

    var showTitleDialog by remember { mutableStateOf(false) }
    if (showTitleDialog) {
        var editTitle by remember { mutableStateOf(meta.title) }
        AlertDialog(
            onDismissRequest = { showTitleDialog = false },
            title = { Text("Countdown Name") },
            text = {
                OutlinedTextField(
                    value = editTitle, onValueChange = { editTitle = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val newMeta = meta.copy(title = editTitle)
                    onUpdate(block.copy(secondaryContent = Json.encodeToString(newMeta)))
                    showTitleDialog = false
                }) { Text("Save") }
            }
        )
    }

    Box {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(20.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    val headerText = if (meta.targetTimeMillis == 0L) "New Countdown" else if (isTimeSinceMode) "Time Since: ${meta.title}" else "Countdown: ${meta.title}"
                    val headerColor = if (isTimeSinceMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { showTitleDialog = true }) {
                        if (showConfetti) {
                            Icon(Icons.Default.Celebration, "Complete!", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(headerText, fontWeight = FontWeight.Bold, color = headerColor, maxLines = 1)
                    }

                    IconButton(onClick = { showBlockMenu = true }, modifier = Modifier.size(24.dp)) { Icon(Icons.Default.MoreVert, "Options", tint = Color.Gray) }
                }

                DropdownMenu(expanded = showBlockMenu, onDismissRequest = { showBlockMenu = false }) {
                    DropdownMenuItem(text = { Text("Rename Countdown") }, onClick = { showTitleDialog = true; showBlockMenu = false })
                    DropdownMenuItem(text = { Text("Change Target Date") }, onClick = { showDatePicker = true; showBlockMenu = false })
                    DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, onClick = { onDeleteBlock("", true) })
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (meta.targetTimeMillis == 0L) {
                    Button(onClick = { showDatePicker = true }) { Text("Set Target Date & Time") }
                } else {
                    val days = TimeUnit.MILLISECONDS.toDays(timeLeft)
                    val hours = TimeUnit.MILLISECONDS.toHours(timeLeft) % 24
                    val minutes = TimeUnit.MILLISECONDS.toMinutes(timeLeft) % 60
                    val seconds = TimeUnit.MILLISECONDS.toSeconds(timeLeft) % 60

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {

                        @Composable fun TimeBox(value: Long, label: String) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text(
                                    text = String.format(Locale.US, "%02d", value),
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(label, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                            }
                        }

                        TimeBox(days, "DAYS")
                        Text(":", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.outline)
                        TimeBox(hours, "HRS")
                        Text(":", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.outline)
                        TimeBox(minutes, "MIN")
                        Text(":", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.outline)
                        TimeBox(seconds, "SEC")
                    }
                }
            }
        }

        if (showConfetti) {
            ConfettiBurst()
        }
    }
}
