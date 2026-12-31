@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.example.loom.ui.health

import androidx.compose.material.icons.outlined.EmojiEvents
import com.example.loom.ui.home.components.loomChipColors
import com.example.loom.data.local.entity.ExerciseCategory
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.data.local.entity.Exercise
import com.example.loom.data.local.entity.PresetExercise
import com.example.loom.data.repository.decodeList
import com.example.loom.ui.home.components.DialogActions
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.HomeCard
import com.example.loom.ui.home.components.HomeCardAction
import com.example.loom.ui.home.components.LoomFieldShape
import com.example.loom.util.NumberInput
import kotlinx.coroutines.delay
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The fields of one exercise being written (log, routine entry); survives rotation. */
@Stable
private class ExerciseForm(
    name: String = "", isTimeBased: Boolean = false, sets: String = "3", reps: String = "10",
    seconds: String = "60", weight: String = "", varyWeight: Boolean = false, perSet: List<String> = emptyList()
) {
    var name by mutableStateOf(name)
    var isTimeBased by mutableStateOf(isTimeBased)
    var sets by mutableStateOf(sets)
    var reps by mutableStateOf(reps)
    var seconds by mutableStateOf(seconds)
    var weight by mutableStateOf(weight)
    var varyWeight by mutableStateOf(varyWeight)
    var perSet by mutableStateOf(perSet)

    val setCount: Int? get() = NumberInput.whole(sets, 1, WorkoutSets.MAX_SETS)
    val repsValue: Int? get() = NumberInput.whole(reps, 1, 1000)
    val secondsValue: Int? get() = NumberInput.whole(seconds, 1, 36_000)
    val weightValue: Float? get() = NumberInput.amount(weight)
    val perSetValues: List<Float?> get() = List(setCount ?: 0) { NumberInput.amount(perSet.getOrElse(it) { "" }) }

    val isValid: Boolean
        get() = name.isNotBlank() && setCount != null && (
            if (isTimeBased) secondsValue != null
            else repsValue != null && (if (varyWeight) perSetValues.all { it != null } else weightValue != null)
        )

    fun toSets(): List<SetLog> = WorkoutSets.plan(
        setCount ?: 0, repsValue ?: 0, weightValue ?: 0f,
        if (varyWeight) perSetValues.map { it ?: 0f } else emptyList(), isTimeBased, secondsValue ?: 0
    )

    fun toPreset(): PresetExercise = PresetExercise(
        name = name.trim(), sets = setCount ?: 0, reps = if (isTimeBased) 0 else repsValue ?: 0,
        weight = if (isTimeBased || varyWeight) 0f else weightValue ?: 0f,
        weightListJson = if (!isTimeBased && varyWeight) Json.encodeToString(perSetValues.map { it ?: 0f }) else "[]",
        isTimeBased = isTimeBased, durationInSeconds = if (isTimeBased) secondsValue ?: 0 else 0
    )

    fun fill(sets: List<SetLog>, isTimeBased: Boolean) {
        this.isTimeBased = isTimeBased
        this.sets = sets.size.coerceAtLeast(1).toString()
        sets.firstOrNull()?.let { first ->
            reps = first.reps.takeIf { it > 0 }?.toString() ?: reps
            seconds = first.seconds.takeIf { it > 0 }?.toString() ?: seconds
        }
        val weights = sets.map { it.weight }
        varyWeight = weights.distinct().size > 1
        weight = weights.firstOrNull()?.takeIf { it > 0f }?.formatWeight() ?: ""
        perSet = weights.map { it.formatWeight() }
    }

    companion object {
        fun from(p: PresetExercise) = ExerciseForm(name = p.name).apply {
            fill(WorkoutSets.plan(p.sets, p.reps, p.weight, decodeList(p.weightListJson), p.isTimeBased, p.durationInSeconds), p.isTimeBased)
        }

        val saver: Saver<ExerciseForm, Any> = Saver(
            save = { arrayListOf(it.name, it.isTimeBased, it.sets, it.reps, it.seconds, it.weight, it.varyWeight, ArrayList(it.perSet)) },
            restore = {
                val l = it as List<*>
                @Suppress("UNCHECKED_CAST")
                ExerciseForm(l[0] as String, l[1] as Boolean, l[2] as String, l[3] as String, l[4] as String, l[5] as String, l[6] as Boolean, l[7] as List<String>)
            }
        )
    }
}

/** Today's exercises, grouped into sessions: each routine run is one group, single exercises another. */
private data class WorkoutSession(val key: String, val routineName: String?, val exercises: List<Exercise>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthWorkout(viewModel: HealthViewModel) {
    val todayExercises by viewModel.todayExercises.collectAsStateWithLifecycle()
    val allPresets by viewModel.allPresets.collectAsStateWithLifecycle()
    val messenger = LocalHealthMessenger.current

    var showLogDialog by rememberSaveable { mutableStateOf(false) }
    var logTab by rememberSaveable { mutableIntStateOf(0) }
    var openRoutineName by rememberSaveable { mutableStateOf<String?>(null) }
    var sessionToDelete by rememberSaveable { mutableStateOf<String?>(null) }
    var editingExerciseId by rememberSaveable { mutableStateOf<Int?>(null) }

    // Unticked sets per exercise, parsed once per change (rows use it for the rest timer)
    val openSets = remember(todayExercises) { todayExercises.associate { e -> e.id to WorkoutSets.of(e).count { !it.done } } }
    val openSetsTotal = remember(openSets) { openSets.values.sum() }
    val sessions = remember(todayExercises) {
        todayExercises.groupBy { it.sessionId ?: it.presetName?.takeIf { n -> n.isNotBlank() }?.let { n -> "routine:$n" } ?: "single" }
            .map { (key, list) -> WorkoutSession(key, list.first().presetName?.takeIf { it.isNotBlank() }, list) }
            .sortedBy { s -> s.exercises.minOf { it.id } }
    }

    if (showLogDialog) {
        LogWorkoutDialog(
            viewModel = viewModel,
            initialTab = logTab,
            initialRoutineId = openRoutineName?.let { name -> allPresets.firstOrNull { it.presetName.equals(name, ignoreCase = true) }?.id },
            onDismiss = { showLogDialog = false; openRoutineName = null }
        )
    }

    sessionToDelete?.let { key ->
        val session = sessions.firstOrNull { it.key == key }
        if (session == null) { sessionToDelete = null } else {
            AlertDialog(
                onDismissRequest = { sessionToDelete = null },
                title = { DialogTitle("Remove today's ${session.routineName ?: "exercises"}?") },
                text = { Text("Removes the ${session.exercises.size} exercises logged from this routine today. The routine itself stays.") },
                confirmButton = {
                    DialogButton(onClick = {
                        val removed = session.exercises
                        removed.forEach { viewModel.deleteExercise(it) }
                        sessionToDelete = null
                        messenger.show("Removed ${removed.size} exercises") { viewModel.restoreExercises(removed) }
                    }, destructive = true) { Text("Remove") }
                },
                dismissButton = { TextButton(onClick = { sessionToDelete = null }) { Text("Cancel") } }
            )
        }
    }

    editingExerciseId?.let { id ->
        val exercise = todayExercises.firstOrNull { it.id == id }
        if (exercise == null) editingExerciseId = null
        else EditLoggedExerciseDialog(exercise, onSave = { viewModel.updateExercise(it); editingExerciseId = null }, onDismiss = { editingExerciseId = null })
    }

    var showTrophies by rememberSaveable { mutableStateOf(false) }
    var tierUp by remember { mutableStateOf<HealthViewModel.PrCelebration?>(null) }
    if (showTrophies) TrophyRoomSheet(viewModel) { showTrophies = false }
    tierUp?.let { c -> c.newTier?.let { TierUpDialog(c.exercise, it) { tierUp = null } } }
    // A tick that beats a best: message, plus the medal popping in when it went up a level
    LaunchedEffect(Unit) {
        viewModel.celebrations.collect { c ->
            messenger.show("🏅 New PR · ${c.exercise}: ${c.record}", null)
            if (c.newTier != null) tierUp = c
        }
    }

    HomeCard(
        title = "Workouts",
        action = {
            IconButton(onClick = { showTrophies = true }) {
                Icon(Icons.Outlined.EmojiEvents, contentDescription = "Achievements", tint = MaterialTheme.colorScheme.primary)
            }
            HomeCardAction("+ Log") { logTab = 0; openRoutineName = null; showLogDialog = true }
        }
    ) {
        if (todayExercises.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("No exercises logged today.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (allPresets.isNotEmpty()) {
                TextButton(onClick = { logTab = 1; showLogDialog = true }, contentPadding = PaddingValues(horizontal = 0.dp)) { Text("Start a routine") }
            }
        } else {
            SessionTimerBar(com.example.loom.util.DateUtils.getTodayDateId(), viewModel.userPreferences) { text, undo -> messenger.show(text, undo) }
            RestTimerBar(viewModel)
            sessions.forEach { session ->
                key(session.key) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        Text(
                            session.routineName ?: "Single exercises",
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        val done = session.exercises.count { it.isCompleted }
                        Text("$done/${session.exercises.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (session.routineName != null) {
                            var menu by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Options for ${session.routineName}") }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("Edit routine") }, onClick = { menu = false; openRoutineName = session.routineName; logTab = 1; showLogDialog = true })
                                    DropdownMenuItem(text = { Text("Remove today's logs") }, onClick = { menu = false; sessionToDelete = session.key })
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    session.exercises.forEach { exercise ->
                        key(exercise.id) {
                            val otherSetsLeft = openSetsTotal - (openSets[exercise.id] ?: 0)
                            ExerciseRow(
                                exercise = exercise,
                                viewModel = viewModel,
                                otherSetsLeft = otherSetsLeft,
                                onEdit = { editingExerciseId = exercise.id },
                                onDelete = {
                                    viewModel.deleteExercise(exercise)
                                    messenger.show("Removed ${exercise.exerciseName}") { viewModel.restoreExercises(listOf(exercise)) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Countdown between sets; when idle, a chip to pick the rest length. */
@Composable
private fun RestTimerBar(viewModel: HealthViewModel) {
    val endsAt by viewModel.restEndsAt.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAt) {
        while (endsAt > System.currentTimeMillis()) { now = System.currentTimeMillis(); delay(250) }
        now = System.currentTimeMillis()
    }
    val remaining = ((endsAt - now) / 1000L).coerceAtLeast(0L)
    Box(Modifier.fillMaxWidth().height(88.dp), contentAlignment = Alignment.CenterStart) {
    if (endsAt > now) {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Rest %d:%02d".format(remaining / 60, remaining % 60),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { viewModel.stopRest() }) { Text("Skip") }
                }
                LinearProgressIndicator(
                    progress = { (remaining.toFloat() / viewModel.restSeconds).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(end = 12.dp, top = 4.dp).clip(RoundedCornerShape(4.dp))
                )
            }
        }
    } else {
        var menu by remember { mutableStateOf(false) }
        Box {
            AssistChip(
                onClick = { menu = true },
                label = { Text("Rest ${viewModel.restSeconds} s after each set") },
                leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                com.example.loom.reminders.RestTimer.CHOICES.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(if (s % 60 == 0) "${s / 60} min" else "$s s") },
                        leadingIcon = { if (s == viewModel.restSeconds) Icon(Icons.Default.Check, contentDescription = "Selected") else Spacer(Modifier.size(24.dp)) },
                        onClick = { viewModel.chooseRestSeconds(s); menu = false }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Start rest now") }, onClick = { menu = false; viewModel.startRest() })
            }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExerciseRow(exercise: Exercise, viewModel: HealthViewModel, otherSetsLeft: Int, onEdit: () -> Unit, onDelete: () -> Unit) {
    val sets = remember(exercise.setLogJson, exercise.sets, exercise.reps, exercise.weight, exercise.weightListJson, exercise.isCompleted) { WorkoutSets.of(exercise) }
    var expanded by rememberSaveable(exercise.id) { mutableStateOf(false) }
    val prior by produceState<ExerciseStats?>(null, exercise.exerciseName) { value = viewModel.exerciseStats(exercise.exerciseName) }
    val isPr = prior?.let { p ->
        p.last != null && !exercise.isTimeBased &&
            (ExerciseStats.topWeight(exercise) > p.prWeight || ExerciseStats.oneRepMax(exercise) > p.prOneRepMax + 0.01f)
    } ?: false
    val currentDelete by rememberUpdatedState(onDelete)

    val dismissState = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (value == SwipeToDismissBoxValue.EndToStart) { currentDelete(); true } else false
    })
    SwipeToDismissBox(
        state = dismissState, enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().padding(vertical = 4.dp).background(MaterialTheme.colorScheme.error, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterEnd
            ) { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onError) }
        }
    ) {
        // Hold an exercise for its menu (as right-click on the laptop)
        var menu by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth().background(com.example.loom.ui.home.components.homeCardColor()).animateContentSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .combinedClickable(onClickLabel = if (expanded) "Hide sets" else "Show sets", onLongClickLabel = "Options", onLongClick = { menu = true }) { expanded = !expanded }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.toggleExerciseCompletion(exercise) },
                    modifier = Modifier.semantics { contentDescription = if (exercise.isCompleted) "Mark ${exercise.exerciseName} not done" else "Mark all sets of ${exercise.exerciseName} done" }
                ) {
                    Icon(
                        if (exercise.isCompleted) Icons.Outlined.CheckCircle else Icons.Outlined.Circle, contentDescription = null,
                        tint = if (exercise.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            exercise.exerciseName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                            textDecoration = if (exercise.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                        )
                        if (isPr) {
                            Spacer(Modifier.width(8.dp))
                            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                                Text("New PR", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    }
                    Text(
                        "${sets.count { it.done }}/${sets.size} sets · " + setSummary(sets, exercise.isTimeBased),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Options for ${exercise.exerciseName}") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Default.Edit, null) }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Default.Delete, null) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            if (expanded) {
                sets.forEachIndexed { i, set ->
                    key(i) {
                        SetRow(
                            index = i, set = set, isTimeBased = exercise.isTimeBased,
                            onChange = { updated -> viewModel.updateSets(exercise, sets.toMutableList().also { it[i] = updated }) },
                            onWarm = { viewModel.updateSets(exercise, sets.toMutableList().also { it[i] = set.copy(warm = !set.warm) }) },
                            onToggle = {
                                val updated = sets.toMutableList().also { it[i] = set.copy(done = !set.done) }
                                viewModel.updateSets(exercise, updated)
                                // Rest after a finished set; the last set of the workout ends any rest
                                if (!set.done) {
                                    if (updated.any { !it.done } || otherSetsLeft > 0) viewModel.startRest() else viewModel.stopRest()
                                }
                            }
                        )
                    }
                }
                ExerciseNoteField(exercise.id, viewModel.userPreferences)
                Row(Modifier.padding(start = 40.dp, bottom = 4.dp)) {
                    TextButton(onClick = { viewModel.updateSets(exercise, sets + (sets.lastOrNull()?.copy(done = false, warm = false) ?: SetLog(reps = 10))) }, enabled = sets.size < WorkoutSets.MAX_SETS) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Add set")
                    }
                    if (sets.size > 1) {
                        TextButton(onClick = { viewModel.updateSets(exercise, sets.dropLast(1)) }) { Text("Remove last") }
                    }
                }
            }
        }
    }
}

private fun setSummary(sets: List<SetLog>, isTimeBased: Boolean): String {
    if (sets.isEmpty()) return "no sets"
    if (isTimeBased) return sets.map { it.seconds }.distinct().joinToString(" / ") { "${it}s" }
    val reps = sets.map { it.reps }.distinct()
    val weights = sets.map { it.weight }.distinct()
    val repsText = reps.joinToString("/")
    return when {
        weights.size == 1 && weights[0] <= 0f -> "$repsText reps"
        weights.size == 1 -> "$repsText reps @ ${com.example.loom.util.Units.weight(weights[0])}"
        else -> "$repsText reps @ ${sets.joinToString(", ") { com.example.loom.util.Units.weightNumber(it.weight) }} ${com.example.loom.util.Units.weightUnit}"
    }
}

/** One set: tick it, change its reps/seconds and weight in place. */
@Composable
private fun SetRow(index: Int, set: SetLog, isTimeBased: Boolean, onChange: (SetLog) -> Unit, onWarm: () -> Unit, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).toggleable(value = set.done, role = Role.Checkbox, onValueChange = { onToggle() })
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = set.done, onCheckedChange = null, modifier = Modifier.padding(12.dp))
        }
        // Tap the label to make it a warm-up set (left out of records, volume and medals)
        Text(
            if (set.warm) "Warm-up" else "Set ${index + 1}",
            style = MaterialTheme.typography.bodyMedium,
            color = if (set.warm) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(64.dp).clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = if (set.warm) "Make it a working set" else "Make it a warm-up set", onClick = onWarm).padding(vertical = 10.dp)
        )
        if (isTimeBased) {
            NumberCell(set.seconds.toString(), "s", Modifier.weight(1f)) { t -> NumberInput.whole(t, 1, 36_000)?.let { onChange(set.copy(seconds = it)) } }
        } else {
            NumberCell(set.reps.toString(), "reps", Modifier.weight(1f)) { t -> NumberInput.whole(t, 1, 1000)?.let { onChange(set.copy(reps = it)) } }
            Spacer(Modifier.width(8.dp))
            NumberCell(if (set.weight > 0f) com.example.loom.util.Units.weightNumber(set.weight) else "", com.example.loom.util.Units.weightUnit, Modifier.weight(1f)) { t -> NumberInput.amount(t)?.let { onChange(set.copy(weight = Math.round(com.example.loom.util.Units.fromWeight(it) * 100) / 100f)) } }
        }
    }
}

/** A small number field that keeps what's typed and only saves values that parse. */
@Composable
private fun NumberCell(value: String, suffix: String, modifier: Modifier, onValid: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it; onValid(it) },
        suffix = { Text(suffix) },
        singleLine = true,
        isError = text.isNotBlank() && NumberInput.amount(text) == null,
        keyboardOptions = KeyboardOptions(keyboardType = if (suffix == "kg" || suffix == "lb") KeyboardType.Decimal else KeyboardType.Number),
        shape = LoomFieldShape,
        textStyle = MaterialTheme.typography.bodyMedium,
        modifier = modifier
    )
}

/** Fields shared by the log form and the routine editor. */
@Composable
private fun ExerciseFields(form: ExerciseForm, showErrors: Boolean) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .toggleable(value = form.isTimeBased, role = Role.Switch, onValueChange = { form.isTimeBased = it })
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Timed (e.g. plank)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = form.isTimeBased, onCheckedChange = null)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = form.sets, onValueChange = { form.sets = it }, label = { Text("Sets") }, singleLine = true, shape = LoomFieldShape,
            isError = showErrors && form.setCount == null, supportingText = if (showErrors && form.setCount == null) { { Text("1–${WorkoutSets.MAX_SETS}") } } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
        )
        if (form.isTimeBased) {
            OutlinedTextField(
                value = form.seconds, onValueChange = { form.seconds = it }, label = { Text("Seconds") }, singleLine = true, shape = LoomFieldShape,
                isError = showErrors && form.secondsValue == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
            )
        } else {
            OutlinedTextField(
                value = form.reps, onValueChange = { form.reps = it }, label = { Text("Reps") }, singleLine = true, shape = LoomFieldShape,
                isError = showErrors && form.repsValue == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
            )
        }
    }
    if (!form.isTimeBased) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .toggleable(value = form.varyWeight, role = Role.Switch, onValueChange = { form.varyWeight = it })
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Different weight per set", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = form.varyWeight, onCheckedChange = null)
        }
        if (form.varyWeight) {
            val count = form.setCount ?: 0
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0 until count) {
                    val value = form.perSet.getOrElse(i) { "" }
                    OutlinedTextField(
                        value = value,
                        onValueChange = { v -> form.perSet = List(maxOf(count, form.perSet.size)) { j -> if (j == i) v else form.perSet.getOrElse(j) { "" } } },
                        label = { Text("Set ${i + 1}") }, suffix = { Text("kg") }, singleLine = true, shape = LoomFieldShape,
                        isError = NumberInput.amount(value) == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = form.weight, onValueChange = { form.weight = it }, label = { Text("Weight (optional)") }, suffix = { Text("kg") },
                singleLine = true, shape = LoomFieldShape, isError = form.weightValue == null,
                supportingText = if (form.weightValue == null) { { Text("Use a number like 62.5") } } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Body-part chips: filter the list, or pick one in the edit dialog. */
@Composable
private fun CategoryChips(selected: String?, includeAll: Boolean, onSelect: (String?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (includeAll) FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text("All") }, colors = loomChipColors())
        ExerciseCategory.ALL.forEach { c ->
            FilterChip(selected = selected == c, onClick = { onSelect(c) }, label = { Text(c) }, colors = loomChipColors())
        }
    }
}

/**
 * Search field for an exercise name. Suggestions are grouped by body part, can be filtered with the
 * chips above, and are picked with a tap; holding one opens rename / body part / delete.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ExerciseNameField(viewModel: HealthViewModel, value: String, onValueChange: (String) -> Unit, onPicked: (String) -> Unit) {
    val templates by viewModel.exerciseTemplates.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var editingTemplateId by rememberSaveable { mutableStateOf<Int?>(null) }
    // Text plus cursor; a picked suggestion puts the cursor at the end instead of where the user was typing
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))) }
    if (field.text != value) field = androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))
    val query = value.trim()
    val groups = remember(templates, query, filter) {
        templates.filter { it.name.contains(query, ignoreCase = true) && (filter == null || ExerciseCategory.of(it.category) == filter) }
            .groupBy { ExerciseCategory.of(it.category) }
            .toSortedMap(compareBy { ExerciseCategory.ALL.indexOf(it) })
    }
    val exact = remember(templates, query) { templates.any { it.name.equals(query, ignoreCase = true) } }

    editingTemplateId?.let { id ->
        val template = templates.firstOrNull { it.id == id }
        if (template == null) editingTemplateId = null else {
            var name by rememberSaveable(id) { mutableStateOf(template.name) }
            var category by rememberSaveable(id) { mutableStateOf(ExerciseCategory.of(template.category)) }
            var confirmDelete by rememberSaveable(id) { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { editingTemplateId = null },
                title = { DialogTitle(if (confirmDelete) "Delete \"${template.name}\"?" else "Edit exercise") },
                text = {
                    if (confirmDelete) Text("It disappears from the suggestions. Past logs keep their name and history.")
                    else Column {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, shape = LoomFieldShape, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(12.dp))
                        Text("Body part", style = MaterialTheme.typography.labelMedium)
                        CategoryChips(category, includeAll = false) { category = it ?: ExerciseCategory.OTHER }
                        Spacer(Modifier.height(8.dp))
                        Text("Renaming also updates past logs and routines, so history and records follow.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                confirmButton = {
                    if (confirmDelete) {
                        DialogActions(onCancel = { confirmDelete = false }) {
                            DialogButton(onClick = { viewModel.deleteTemplate(template); editingTemplateId = null }, destructive = true) { Text("Delete") }
                        }
                    } else {
                        DialogActions(onCancel = { editingTemplateId = null }, onDelete = { confirmDelete = true }) {
                            DialogButton(onClick = {
                                if (category != ExerciseCategory.of(template.category)) viewModel.setTemplateCategory(template, category)
                                if (name.trim() != template.name) viewModel.renameTemplate(template.copy(category = category), name)
                                editingTemplateId = null
                            }, enabled = name.isNotBlank()) { Text("Save") }
                        }
                    }
                }
            )
        }
    }

    CategoryChips(filter, includeAll = true) { filter = it; expanded = true }
    Spacer(Modifier.height(4.dp))
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = field, onValueChange = { field = it; if (it.text != value) { onValueChange(it.text); expanded = true } },
            label = { Text("Exercise") }, leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true, shape = LoomFieldShape,
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable, true).fillMaxWidth()
        )
        if (expanded && (groups.isNotEmpty() || (query.isNotEmpty() && !exact))) {
            ExposedDropdownMenu(expanded = true, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 320.dp)) {
                if (query.isNotEmpty() && !exact) {
                    DropdownMenuItem(
                        text = { Text("Add \"$query\" as a new exercise" + (filter?.let { " ($it)" } ?: ""), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) },
                        onClick = { viewModel.createExerciseTemplate(query, filter ?: ""); onPicked(query); expanded = false }
                    )
                }
                groups.forEach { (category, items) ->
                    Text(
                        category, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp).semantics { heading() }
                    )
                    items.forEach { option ->
                        Text(
                            option.name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth()
                                .combinedClickable(
                                    onClickLabel = "Choose",
                                    onLongClickLabel = "Edit or delete",
                                    onClick = { onPicked(option.name); expanded = false },
                                    onLongClick = { expanded = false; editingTemplateId = option.id }
                                )
                                .padding(start = 28.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
                        )
                    }
                }
            }
        }
    }
}

/** Exercise / Routines dialog; [dateId] logs to another day (Calendar), null = today. */
@Composable
internal fun LogWorkoutDialog(viewModel: HealthViewModel, initialTab: Int, initialRoutineId: Int?, onDismiss: () -> Unit, dateId: String? = null) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f).imePadding().padding(vertical = 24.dp).heightIn(max = 760.dp).wrapContentHeight(),
            shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.fillMaxWidth()) {
                TabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Exercise") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Routines") })
                }
                Box(Modifier.padding(20.dp)) {
                    if (tab == 0) LogExerciseTab(viewModel, dateId, onDismiss) else RoutineTab(viewModel, initialRoutineId, dateId, onDismiss)
                }
            }
        }
    }
}

@Composable
private fun LogExerciseTab(viewModel: HealthViewModel, dateId: String?, onDone: () -> Unit) {
    val form = rememberSaveable(saver = ExerciseForm.saver) { ExerciseForm() }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    var stats by remember { mutableStateOf<ExerciseStats?>(null) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    // Picked from the list: load its history once and pre-fill the last session
    var pickedName by rememberSaveable { mutableStateOf("") }
    var prefill by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(pickedName) {
        if (pickedName.isBlank()) { stats = null; return@LaunchedEffect }
        stats = viewModel.exerciseStats(pickedName)
        val last = stats?.last
        if (prefill && last != null) form.fill(WorkoutSets.of(last), last.isTimeBased)
        prefill = false
    }

    if (showHistory) stats?.let { ExerciseHistoryDialog(pickedName, it) { showHistory = false } }

    Column {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            ExerciseNameField(
                viewModel, form.name,
                onValueChange = { form.name = it; if (!it.trim().equals(pickedName, ignoreCase = true)) pickedName = "" },
                onPicked = { name -> form.name = name; prefill = true; pickedName = name }
            )
            stats?.takeIf { it.last != null }?.let { s ->
                val last = s.last!!
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(
                        "Last: ${setSummary(WorkoutSets.of(last), last.isTimeBased)} (${last.dateId})" + (if (s.prWeight > 0f) " · PR ${s.prWeight.formatWeight()} kg" else ""),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showHistory = true }) { Text("History") }
                }
            }
            Spacer(Modifier.height(8.dp))
            ExerciseFields(form, showErrors)
        }
        Spacer(Modifier.height(16.dp))
        DialogActions(onCancel = onDone) {
            DialogButton(onClick = {
                if (form.isValid) { viewModel.addExercise(form.name, form.isTimeBased, form.toSets(), dateId); onDone() } else showErrors = true
            }, enabled = form.name.isNotBlank()) { Text("Log") }
        }
    }
}

@Composable
private fun RoutineTab(viewModel: HealthViewModel, initialRoutineId: Int?, dateId: String?, onDone: () -> Unit) {
    val presets by viewModel.allPresets.collectAsStateWithLifecycle()
    val messenger = LocalHealthMessenger.current
    var routineId by rememberSaveable { mutableIntStateOf(initialRoutineId ?: 0) }
    var routineName by rememberSaveable { mutableStateOf("") }
    var entriesJson by rememberSaveable { mutableStateOf("[]") }
    var saved by rememberSaveable { mutableStateOf(true) }
    var loadedId by rememberSaveable { mutableStateOf<Int?>(null) }
    var editingIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var askSaveBeforeLog by rememberSaveable { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    val entries: List<PresetExercise> = remember(entriesJson) { try { Json.decodeFromString(entriesJson) } catch (_: Exception) { emptyList() } }
    fun setEntries(list: List<PresetExercise>) { entriesJson = Json.encodeToString(list); saved = false }

    // Load the chosen routine once (and again when another is picked)
    LaunchedEffect(routineId, presets) {
        if (routineId != 0 && loadedId != routineId) {
            presets.firstOrNull { it.id == routineId }?.let { p ->
                routineName = p.presetName; entriesJson = Json.encodeToString(p.exercises); saved = true; loadedId = routineId
            }
        }
    }
    fun startNew() { routineId = 0; loadedId = null; routineName = ""; entriesJson = "[]"; saved = true }
    fun save(then: () -> Unit = {}) = viewModel.savePreset(routineId, routineName, entries) { id -> routineId = id; loadedId = id; saved = true; then() }
    fun log() { viewModel.logPresetExercises(routineName.ifBlank { "Workout" }, entries, dateId); onDone() }

    editingIndex?.let { idx ->
        val entry = entries.getOrNull(idx)
        if (entry == null) editingIndex = null else {
            val form = rememberSaveable(idx, saver = ExerciseForm.saver) { ExerciseForm.from(entry) }
            AlertDialog(
                onDismissRequest = { editingIndex = null },
                title = { DialogTitle(entry.name) },
                text = { Column(Modifier.verticalScroll(rememberScrollState())) { ExerciseFields(form, showErrors = true) } },
                confirmButton = {
                    DialogActions(onCancel = { editingIndex = null }) {
                        DialogButton(onClick = { setEntries(entries.toMutableList().also { it[idx] = form.toPreset().copy(name = entry.name) }); editingIndex = null }, enabled = form.isValid) { Text("Update") }
                    }
                }
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { DialogTitle("Delete \"$routineName\"?") },
            text = { Text("The routine is removed. Workouts already logged from it stay.") },
            confirmButton = {
                DialogButton(onClick = {
                    presets.firstOrNull { it.id == routineId }?.let { p -> viewModel.deletePreset(p); messenger.show("Deleted ${p.presetName}") { viewModel.restorePreset(p) } }
                    startNew(); confirmDelete = false
                }, destructive = true) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }

    if (askSaveBeforeLog) {
        AlertDialog(
            onDismissRequest = { askSaveBeforeLog = false },
            title = { DialogTitle("Save changes first?") },
            text = { Text("You changed this routine. Save it before logging, or log just this once?") },
            confirmButton = { DialogButton(onClick = { askSaveBeforeLog = false; save { log() } }, enabled = routineName.isNotBlank()) { Text("Save & log") } },
            dismissButton = { TextButton(onClick = { askSaveBeforeLog = false; log() }) { Text("Log only") } }
        )
    }

    val builder = rememberSaveable(saver = ExerciseForm.saver) { ExerciseForm() }
    var builderErrors by rememberSaveable { mutableStateOf(false) }

    Column {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Box {
                OutlinedButton(onClick = { picker = true }, shape = LoomFieldShape, modifier = Modifier.fillMaxWidth()) {
                    Text(if (routineId == 0) "New routine" else "Editing: $routineName", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                }
                DropdownMenu(expanded = picker, onDismissRequest = { picker = false }) {
                    DropdownMenuItem(text = { Text("New routine") }, leadingIcon = { Icon(Icons.Default.Add, null) }, onClick = { picker = false; startNew() })
                    presets.forEach { p -> DropdownMenuItem(text = { Text(p.presetName) }, onClick = { picker = false; routineId = p.id; loadedId = null }) }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = routineName, onValueChange = { routineName = it; saved = false }, label = { Text("Routine name (e.g. Push day)") },
                singleLine = true, shape = LoomFieldShape, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(12.dp)).padding(4.dp)) {
                if (entries.isEmpty()) Text("No exercises yet. Add them below.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                entries.forEachIndexed { idx, ex ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Edit") { editingIndex = idx }) {
                        Column(Modifier.weight(1f).padding(start = 12.dp, top = 8.dp, bottom = 8.dp)) {
                            Text(ex.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(setSummary(WorkoutSets.plan(ex.sets, ex.reps, ex.weight, decodeList(ex.weightListJson), ex.isTimeBased, ex.durationInSeconds), ex.isTimeBased).let { "${ex.sets} × $it" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { setEntries(entries.toMutableList().also { java.util.Collections.swap(it, idx, idx - 1) }) }, enabled = idx > 0) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move ${ex.name} up") }
                        IconButton(onClick = { setEntries(entries.toMutableList().also { java.util.Collections.swap(it, idx, idx + 1) }) }, enabled = idx < entries.lastIndex) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move ${ex.name} down") }
                        IconButton(onClick = { setEntries(entries.filterIndexed { i, _ -> i != idx }) }) { Icon(Icons.Default.Close, contentDescription = "Remove ${ex.name}", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Add an exercise", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            ExerciseNameField(viewModel, builder.name, onValueChange = { builder.name = it }, onPicked = { builder.name = it })
            ExerciseFields(builder, builderErrors)
            FilledTonalButton(
                onClick = {
                    if (builder.isValid) {
                        setEntries(entries + builder.toPreset())
                        builder.name = ""; builderErrors = false
                    } else builderErrors = true
                },
                enabled = builder.name.isNotBlank(), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) { Text("Add to routine") }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (routineId != 0) TextButton(onClick = { confirmDelete = true }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = { if (!saved && routineId != 0) askSaveBeforeLog = true else log() }, enabled = entries.isNotEmpty(), shape = RoundedCornerShape(12.dp)) { Text("Log") }
            Spacer(Modifier.width(8.dp))
            DialogButton(onClick = { save { messenger.show("Routine saved", null) } }, enabled = routineName.isNotBlank() && entries.isNotEmpty() && !saved) { Text("Save") }
        }
    }
}

/** Name and kind of a logged exercise; sets are edited right in the card. */
@Composable
private fun EditLoggedExerciseDialog(exercise: Exercise, onSave: (Exercise) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable(exercise.id) { mutableStateOf(exercise.exerciseName) }
    var timed by rememberSaveable(exercise.id) { mutableStateOf(exercise.isTimeBased) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("Edit exercise") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, shape = LoomFieldShape, modifier = Modifier.fillMaxWidth())
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).toggleable(value = timed, role = Role.Switch, onValueChange = { timed = it }).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Timed (e.g. plank)", modifier = Modifier.weight(1f))
                    Switch(checked = timed, onCheckedChange = null)
                }
                Text("Change reps, weights and sets by opening the exercise in the card.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            DialogActions(onCancel = onDismiss) {
                DialogButton(onClick = {
                    val sets = WorkoutSets.of(exercise).map { if (timed) it.copy(reps = 0, weight = 0f, seconds = it.seconds.takeIf { s -> s > 0 } ?: 60) else it.copy(seconds = 0, reps = it.reps.takeIf { r -> r > 0 } ?: 10) }
                    onSave(WorkoutSets.apply(exercise.copy(exerciseName = name.trim(), isTimeBased = timed), sets))
                }, enabled = name.isNotBlank()) { Text("Save") }
            }
        }
    )
}

@Composable
private fun ExerciseHistoryDialog(name: String, stats: ExerciseStats, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle(name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Best weight ${stats.prWeight.formatWeight()} kg · best volume ${stats.prVolume.toInt()} kg" +
                        (if (stats.prOneRepMax > 0f) " · est. 1RM ${stats.prOneRepMax.formatWeight()} kg" else ""),
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(12.dp))
                if (stats.sessions.size >= 2) {
                    MiniLineChart(stats.sessions.map { it.second }, MaterialTheme.colorScheme.primary, Modifier.fillMaxWidth().height(90.dp).semantics { contentDescription = "Top weight per session chart" })
                    Text("Top weight per session", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                }
                stats.sessions.takeLast(8).reversed().forEach { (date, weight) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(date, style = MaterialTheme.typography.bodySmall)
                        Text("${weight.formatWeight()} kg", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = { DialogButton(onClick = onDismiss) { Text("Close") } }
    )
}
