package com.example.loom.ui.health

import kotlinx.coroutines.launch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.ui.home.components.DialogActions
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.HomeCard
import com.example.loom.ui.home.components.HomeCardAction
import com.example.loom.ui.home.components.LoomFieldShape
import com.example.loom.ui.home.components.MacroColors
import com.example.loom.ui.home.components.loomChipColors
import com.example.loom.ui.settings.ProfileInput
import com.example.loom.util.DateUtils
import com.example.loom.util.NumberInput
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Pill-style single choice, used by Calendar's supplement editor too. */
@Composable
fun SegmentedControl(options: List<String>, selectedOption: String, onOptionSelected: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(4.dp)) {
        options.forEach { opt ->
            val selected = selectedOption == opt
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onOptionSelected(opt) }).heightIn(min = 40.dp),
                contentAlignment = Alignment.Center
            ) { Text(opt, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

@Composable
fun MacroBadge(emoji: String, amount: String, label: String) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), modifier = Modifier.padding(4.dp).semantics(mergeDescendants = true) { }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            com.example.loom.ui.components.LoomIcon(emoji, 20.dp)
            Spacer(Modifier.height(4.dp))
            Text(amount, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val GOALS = listOf("Lose Weight", "Maintain", "Build Muscle")
private val DIETS = listOf("Balanced", "High Protein", "Low Carb", "Keto")
private val ACTIVITIES = listOf("Sedentary", "Light", "Moderate", "Active", "Very Active")

/** Profile, phase, daily targets and today's weight. */
@Composable
fun HealthBio(viewModel: HealthViewModel) {
    val weight by viewModel.weight.collectAsStateWithLifecycle()
    val height by viewModel.height.collectAsStateWithLifecycle()
    val age by viewModel.age.collectAsStateWithLifecycle()
    val gender by viewModel.gender.collectAsStateWithLifecycle()
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    val goal by viewModel.goal.collectAsStateWithLifecycle()
    val bodyFat by viewModel.bodyFat.collectAsStateWithLifecycle()
    val phaseWeeks by viewModel.phaseWeeks.collectAsStateWithLifecycle()
    val phaseStart by viewModel.phaseStartTime.collectAsStateWithLifecycle()
    val phaseStartWeight by viewModel.phaseStartWeight.collectAsStateWithLifecycle()
    val isCycling by viewModel.calorieCycling.collectAsStateWithLifecycle()
    val targetCalories by viewModel.targetCalories.collectAsStateWithLifecycle()
    val targetProtein by viewModel.targetProtein.collectAsStateWithLifecycle()
    val targetCarbs by viewModel.targetCarbs.collectAsStateWithLifecycle()
    val targetFats by viewModel.targetFats.collectAsStateWithLifecycle()
    val todayRecord by viewModel.todayRecord.collectAsStateWithLifecycle()
    val profileSet by viewModel.profileSet.collectAsStateWithLifecycle()
    val todayExercises by viewModel.todayExercises.collectAsStateWithLifecycle()
    val todayId by DateUtils.todayDateIdFlow.collectAsStateWithLifecycle(DateUtils.getTodayDateId())
    val messenger = LocalHealthMessenger.current

    var showEdit by rememberSaveable { mutableStateOf(false) }
    var showWeight by rememberSaveable { mutableStateOf(false) }
    var showEnergyInfo by rememberSaveable { mutableStateOf(false) }
    // Training day if a workout is logged today; the user can flip it to compare
    var cyclingTab by rememberSaveable(todayExercises.isNotEmpty()) { mutableStateOf(if (todayExercises.isNotEmpty()) "Train" else "Rest") }

    if (showEdit) BioEditDialog(viewModel) { showEdit = false }
    val loggedWeight = todayRecord?.weightLogKg ?: 0f
    if (showWeight) WeightDialog(if (loggedWeight > 0f) loggedWeight else weight, onSave = { viewModel.logDailyWeight(it); showWeight = false }, onDismiss = { showWeight = false })
    if (showEnergyInfo) {
        AlertDialog(
            onDismissRequest = { showEnergyInfo = false },
            title = { DialogTitle("How targets are worked out") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("BMR (resting)", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text("Calories your body uses at rest: Mifflin-St Jeor, or Katch-McArdle when body fat is set.")
                    Spacer(Modifier.height(12.dp))
                    Text("TDEE (whole day)", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text("BMR times your activity level. Your goal then adds or removes calories, and the diet split shares them between protein, carbs and fats.")
                }
            },
            confirmButton = { DialogButton(onClick = { showEnergyInfo = false }) { Text("Got it") } }
        )
    }

    val scope = rememberCoroutineScope()
    val byHand by viewModel.userPreferences.targetsByHandFlow.collectAsStateWithLifecycle(false)
    var editTargets by remember { mutableStateOf(false) }
    if (editTargets) TargetsDialog(listOf(targetCalories, targetProtein, targetCarbs, targetFats), byHand,
        onSave = { t -> scope.launch { viewModel.userPreferences.setTargetsByHand(t) }.let { }; editTargets = false },
        onDismiss = { editTargets = false })

    HomeCard(title = "Body & Goals", action = { HomeCardAction("Edit") { showEdit = true } }) {
        Spacer(Modifier.height(8.dp))
        // Phase progress by logical days, so it moves with the day rollover and never passes the end
        val startDay = Instant.ofEpochMilli(phaseStart).atZone(ZoneId.systemDefault()).toLocalDate()
        val days = ChronoUnit.DAYS.between(startDay, LocalDate.parse(todayId)).coerceAtLeast(0)
        val totalDays = (phaseWeeks * 7L).coerceAtLeast(1)
        val finished = days >= totalDays
        Row(Modifier.fillMaxWidth()) {
            Text(goal, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(
                if (finished) "Phase complete" else "Week ${(days / 7 + 1).coerceAtMost(phaseWeeks.toLong())} of $phaseWeeks",
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(6.dp))
        GaplessProgressBar(progress = (days.toFloat() / totalDays).coerceIn(0f, 1f), color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth().height(6.dp))
        if (finished) Text("Set a new phase length or goal in Edit to start the next one.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))

        Spacer(Modifier.height(16.dp))
        if (!profileSet) {
            Text(
                "Add your height, weight and age so the targets below fit you.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = { showEdit = true }, contentPadding = PaddingValues(0.dp)) { Text("Set up my profile") }
        } else
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${com.example.loom.util.Units.weight(weight)} · ${com.example.loom.util.Units.height(height.toFloat())} · $age yrs", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (height > 0) {
                val bmi = weight / ((height / 100f) * (height / 100f))
                val (label, color) = when {
                    bmi < 18.5f -> "Underweight" to MaterialTheme.colorScheme.tertiary
                    bmi < 25f -> "Healthy" to MaterialTheme.colorScheme.primary
                    bmi < 30f -> "Overweight" to MacroColors.carbs
                    else -> "Obese" to MaterialTheme.colorScheme.error
                }
                Surface(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
                    Text("BMI ${String.format(Locale.US, "%.1f", bmi)} · $label", color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Daily targets" + if (byHand) " · set by hand" else "", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = { editTargets = true }) { Text("Set") }
            if (isCycling && !byHand) {
                SingleChoiceSegmentedButtonRow {
                    listOf("Train", "Rest").forEachIndexed { i, t ->
                        SegmentedButton(
                            selected = cyclingTab == t, onClick = { cyclingTab = t }, shape = SegmentedButtonDefaults.itemShape(i, 2),
                            colors = SegmentedButtonDefaults.colors(activeContainerColor = MaterialTheme.colorScheme.primary, activeContentColor = MaterialTheme.colorScheme.onPrimary),
                            icon = {}
                        ) { Text("$t day") }
                    }
                }
            }
        }
        // Cycling moves 10 % of calories between days through carbs only, so the macros still add up
        // Targets typed by hand stay exactly as typed
        val shift = if (isCycling && !byHand) (targetCalories * 0.1f).roundToInt() * (if (cyclingTab == "Train") 1 else -1) else 0
        val cals = targetCalories + shift
        val carbs = (targetCarbs + shift / 4).coerceAtLeast(0)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MacroBadge("ui:fire", "$cals", "kcal")
            MacroBadge("ui:food-steak", "${targetProtein}g", "Protein")
            MacroBadge("ui:bread-slice-outline", "${carbs}g", "Carbs")
            MacroBadge("ui:oil", "${targetFats}g", "Fats")
        }

        val bmr = when {
            bodyFat > 0f -> 370f + 21.6f * (weight * (1f - bodyFat / 100f))
            gender == "Male" -> 10f * weight + 6.25f * height - 5f * age + 5f
            else -> 10f * weight + 6.25f * height - 5f * age - 161f
        }
        val factor = when (activity) { "Sedentary" -> 1.2f; "Light" -> 1.375f; "Moderate" -> 1.55f; "Active" -> 1.725f; "Very Active" -> 1.9f; else -> 1.2f }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Explain") { showEnergyInfo = true }.heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Text("Resting ${bmr.roundToInt()} kcal · whole day ${(bmr * factor).roundToInt()} kcal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(8.dp))
        if (loggedWeight > 0f) {
            val base = phaseStartWeight.takeIf { it > 0f }
            Surface(onClick = { showWeight = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Scale, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Today ${com.example.loom.util.Units.weight(loggedWeight)}", color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
                        if (base != null) {
                            val diff = loggedWeight - base
                            val good = (diff < 0f && goal == "Lose Weight") || (diff > 0f && goal == "Build Muscle") || (abs(diff) < 0.05f)
                            Text(
                                when {
                                    abs(diff) < 0.05f -> "Same as at the start of this phase"
                                    diff < 0f -> "${String.format(Locale.US, "%.1f", -diff)} kg down since the phase started"
                                    else -> "${String.format(Locale.US, "%.1f", diff)} kg up since the phase started"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (good) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    IconButton(onClick = {
                        val day = com.example.loom.util.DateUtils.getTodayDateId()
                        viewModel.deleteDailyWeight()
                        messenger.show("Removed today's weight") { viewModel.restoreDailyWeight(loggedWeight, day) }
                    }) { Icon(Icons.Default.Close, contentDescription = "Remove today's weight", tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                }
            }
        } else {
            OutlinedButton(onClick = { showWeight = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Outlined.Scale, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Log today's weight")
            }
        }
    }
}

@Composable
private fun WeightDialog(initial: Float, onSave: (Float) -> Unit, onDismiss: () -> Unit) {
    // Typed in the chosen unit, kept in kg
    var text by rememberSaveable { mutableStateOf(String.format(Locale.US, "%.1f", com.example.loom.util.Units.toWeight(initial))) }
    val value = NumberInput.positive(text)?.let { com.example.loom.util.Units.fromWeight(it) }?.takeIf { it in 30f..300f }
    fun step(by: Float) { val base = NumberInput.positive(text) ?: com.example.loom.util.Units.toWeight(initial); text = String.format(Locale.US, "%.1f", base + by) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("Today's weight") },
        text = {
            Column {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, suffix = { Text(com.example.loom.util.Units.weightUnit) }, singleLine = true, shape = LoomFieldShape,
                    textStyle = MaterialTheme.typography.headlineSmall,
                    isError = value == null, supportingText = if (value == null) { { Text(if (com.example.loom.util.Units.imperial) "Between 66 and 661 lb" else "Between 30 and 300 kg") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(-1f, -0.1f, 0.1f, 1f).forEach { by ->
                        FilledTonalButton(onClick = { step(by) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp), shape = RoundedCornerShape(12.dp)) {
                            Text((if (by > 0) "+" else "−") + abs(by).formatWeight())
                        }
                    }
                }
            }
        },
        confirmButton = { DialogActions(onCancel = onDismiss) { DialogButton(onClick = { value?.let { onSave((it * 10).roundToInt() / 10f) } }, enabled = value != null) { Text("Save") } } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BioEditDialog(viewModel: HealthViewModel, onDismiss: () -> Unit) {
    val weight by viewModel.weight.collectAsStateWithLifecycle()
    val height by viewModel.height.collectAsStateWithLifecycle()
    val age by viewModel.age.collectAsStateWithLifecycle()
    var editWeight by rememberSaveable { mutableStateOf(ProfileInput.format(weight)) }
    var editHeight by rememberSaveable { mutableStateOf(height.toString()) }
    var editAge by rememberSaveable { mutableStateOf(age.toString()) }
    var gender by rememberSaveable { mutableStateOf(viewModel.gender.value) }
    var activity by rememberSaveable { mutableStateOf(viewModel.activity.value) }
    var goal by rememberSaveable { mutableStateOf(viewModel.goal.value) }
    var bodyFat by rememberSaveable { mutableStateOf(viewModel.bodyFat.value.takeIf { it > 0f }?.formatWeight() ?: "") }
    var diet by rememberSaveable { mutableStateOf(viewModel.dietType.value) }
    var weeks by rememberSaveable { mutableStateOf(viewModel.phaseWeeks.value.toString()) }
    var cycling by rememberSaveable { mutableStateOf(viewModel.calorieCycling.value) }
    var activityMenu by remember { mutableStateOf(false) }

    val checked = ProfileInput.check(editAge, editHeight, editWeight)
    val fat = if (bodyFat.isBlank()) 0f else NumberInput.positive(bodyFat)?.takeIf { it in 3f..60f }
    val phase = NumberInput.whole(weeks, 1, 52)
    val valid = checked.valid && fat != null && phase != null
    val phaseRestarts = phase != null && (phase != viewModel.phaseWeeks.value || goal != viewModel.goal.value)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("Body & goals") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(editWeight, { editWeight = it }, label = { Text("Weight") }, suffix = { Text("kg") }, isError = checked.weightError != null, singleLine = true, shape = LoomFieldShape, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(editHeight, { editHeight = it }, label = { Text("Height") }, suffix = { Text("cm") }, isError = checked.heightError != null, singleLine = true, shape = LoomFieldShape, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(editAge, { editAge = it }, label = { Text("Age") }, isError = checked.ageError != null, singleLine = true, shape = LoomFieldShape, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                listOfNotNull(checked.weightError, checked.heightError, checked.ageError).firstOrNull()?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(bodyFat, { bodyFat = it }, label = { Text("Body fat (optional)") }, suffix = { Text("%") }, isError = fat == null, singleLine = true, shape = LoomFieldShape, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(weeks, { weeks = it }, label = { Text("Phase length") }, suffix = { Text("weeks") }, isError = phase == null, singleLine = true, shape = LoomFieldShape, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                Text("Sex", style = MaterialTheme.typography.labelMedium)
                SegmentedControl(listOf("Male", "Female"), gender) { gender = it }
                Box {
                    OutlinedButton(onClick = { activityMenu = true }, shape = LoomFieldShape, modifier = Modifier.fillMaxWidth()) { Text("Activity: $activity", modifier = Modifier.weight(1f)) }
                    DropdownMenu(expanded = activityMenu, onDismissRequest = { activityMenu = false }) {
                        ACTIVITIES.forEach { a -> DropdownMenuItem(text = { Text(a) }, onClick = { activity = a; activityMenu = false }) }
                    }
                }
                Text("Goal", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { GOALS.forEach { g -> FilterChip(goal == g, { goal = g }, label = { Text(g) }, colors = loomChipColors()) } }
                Text("Diet split", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { DIETS.forEach { d -> FilterChip(diet == d, { diet = d }, label = { Text(d) }, colors = loomChipColors()) } }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).toggleable(value = cycling, role = Role.Switch, onValueChange = { cycling = it }).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Calorie cycling")
                        Text("More carbs on training days, fewer on rest days", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = cycling, onCheckedChange = null)
                }
                if (phaseRestarts) Text("Saving starts a new phase from today.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = {
            DialogActions(onCancel = onDismiss) {
                DialogButton(onClick = {
                    viewModel.saveBioMetrics(checked.weight ?: return@DialogButton, checked.height ?: return@DialogButton, checked.age ?: return@DialogButton, gender, activity, goal, fat ?: 0f, diet, phase ?: return@DialogButton, cycling)
                    onDismiss()
                }, enabled = valid) { Text("Save") }
            }
        }
    )
}

/** Daily targets typed by hand (as on the laptop), or back to the ones worked out from your profile */
@Composable
private fun TargetsDialog(current: List<Int>, byHand: Boolean, onSave: (List<Int>?) -> Unit, onDismiss: () -> Unit) {
    val labels = listOf("Calories (kcal)", "Protein (g)", "Carbs (g)", "Fats (g)")
    val texts = remember { mutableStateListOf(*current.map { it.toString() }.toTypedArray()) }
    val values = texts.map { it.trim().toIntOrNull()?.takeIf { v -> v in 0..20000 } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("Daily targets") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Typed targets stay exactly as you set them: weigh-ins and profile changes leave them alone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                labels.forEachIndexed { i, l ->
                    OutlinedTextField(
                        value = texts[i], onValueChange = { texts[i] = it }, label = { Text(l) }, singleLine = true, isError = values[i] == null,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        shape = com.example.loom.ui.home.components.LoomFieldShape, modifier = Modifier.fillMaxWidth()
                    )
                }
                if (byHand) TextButton(onClick = { onSave(null) }, contentPadding = PaddingValues(0.dp)) { Text("Use automatic targets") }
            }
        },
        confirmButton = { DialogButton(enabled = values.all { it != null }, onClick = { onSave(values.map { it!! }) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
