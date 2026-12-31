package com.example.loom.ui.health

import androidx.compose.foundation.combinedClickable

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.data.local.entity.ConsumedFoodLog
import com.example.loom.ui.food.LogMealDialog
import com.example.loom.ui.home.components.DialogActions
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.HomeCard
import com.example.loom.ui.home.components.HomeCardAction
import com.example.loom.ui.home.components.LoggedServingDisplay
import com.example.loom.ui.home.components.LoomFieldShape
import com.example.loom.ui.home.components.MacroColors
import com.example.loom.ui.home.components.formatClock
import com.example.loom.ui.home.components.homeCardColor
import com.example.loom.ui.home.components.proteinColor
import com.example.loom.util.NumberInput
import java.text.NumberFormat
import java.util.Locale

/**
 * Health's nutrition view: the macro split as a ring, today's calories against the target and every
 * meal, editable. Home shows a lighter summary; logging uses the same dialog on both.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthNutrition(viewModel: HealthViewModel) {
    val todayRecord by viewModel.todayRecord.collectAsStateWithLifecycle()
    val consumed by viewModel.consumedFoods.collectAsStateWithLifecycle()
    val targetCalories by viewModel.targetCalories.collectAsStateWithLifecycle()
    val targetProtein by viewModel.targetProtein.collectAsStateWithLifecycle()
    val targetCarbs by viewModel.targetCarbs.collectAsStateWithLifecycle()
    val targetFats by viewModel.targetFats.collectAsStateWithLifecycle()
    val messenger = LocalHealthMessenger.current

    var showLogMeal by rememberSaveable { mutableStateOf(false) }
    var editingMealId by rememberSaveable { mutableStateOf<String?>(null) }

    if (showLogMeal) LogMealDialog(logging = viewModel, onDismiss = { showLogMeal = false })

    fun delete(log: ConsumedFoodLog) {
        val day = com.example.loom.util.DateUtils.getTodayDateId()
        viewModel.removeConsumedFoodLog(log)
        messenger.show("Removed ${log.foodName}") { viewModel.restoreMeal(log, day) }
    }

    editingMealId?.let { id ->
        val log = consumed.firstOrNull { it.id == id }
        if (log == null) editingMealId = null
        else MealEditDialog(
            log = log,
            onSave = { servings -> viewModel.changeMealServings(log, servings); editingMealId = null },
            onDelete = { editingMealId = null; delete(log) },
            onDismiss = { editingMealId = null }
        )
    }

    val calories = todayRecord?.calories ?: 0
    val protein = todayRecord?.protein ?: 0
    val carbs = todayRecord?.carbs ?: 0
    val fats = todayRecord?.fats ?: 0

    HomeCard(
        title = "Nutrition",
        action = {
            HomeCardAction("+ Log Meal") { showLogMeal = true }
            MealShortcutsMenu(viewModel)
        }
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MacroRing(protein, carbs, fats, calories, Modifier.size(104.dp))
            Spacer(Modifier.width(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                MacroLine("Protein", protein, targetProtein, proteinColor())
                MacroLine("Carbs", carbs, targetCarbs, MacroColors.carbs)
                MacroLine("Fats", fats, targetFats, MacroColors.fats)
            }
        }
        Spacer(Modifier.height(20.dp))
        CaloriesBar(calories, targetCalories)

        Spacer(Modifier.height(20.dp))
        Text("Meals today", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.surfaceVariant)
        if (consumed.isEmpty()) {
            Text("No meals logged yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            // Meal slots, as on the laptop: by the time a meal was logged, or moved by hand (hold a meal)
            val context = androidx.compose.ui.platform.LocalContext.current
            var slotsVersion by remember { mutableIntStateOf(0) }
            val moved = remember(slotsVersion) { MealSlots.moved(context) }
            val sorted = remember(consumed) { consumed.sortedBy { it.timestamp } }
            MealSlots.SLOTS.forEach { slot ->
            val inSlot = sorted.filter { MealSlots.slotOf(it, moved) == slot }
            if (inSlot.isNotEmpty()) Text(slot, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
            inSlot.forEach { log ->
                key(log.id) {
                    val currentLog by rememberUpdatedState(log)
                    val dismissState = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
                        if (v == SwipeToDismissBoxValue.EndToStart) { delete(currentLog); true } else false
                    })
                    SwipeToDismissBox(
                        state = dismissState, enableDismissFromStartToEnd = false,
                        backgroundContent = {
                            Box(Modifier.fillMaxSize().padding(vertical = 4.dp).background(MaterialTheme.colorScheme.error, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterEnd) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onError)
                            }
                        }
                    ) {
                        MealRow(log, onMove = { to -> MealSlots.move(context, log.id, to); slotsVersion++ }) { editingMealId = log.id }
                    }
                }
            }
            }
        }
    }
}

/** The day's calories split by where they came from: protein, carbs, fats. */
@Composable
private fun MacroRing(protein: Int, carbs: Int, fats: Int, calories: Int, modifier: Modifier) {
    val proteinColor = proteinColor()
    val track = MaterialTheme.colorScheme.surfaceVariant
    val pK = protein * 4f; val cK = carbs * 4f; val fK = fats * 9f
    val total = pK + cK + fK
    Box(modifier.semantics(mergeDescendants = true) { contentDescription = "$calories kcal eaten today" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
            if (total <= 0f) {
                drawArc(track, 0f, 360f, false, style = stroke)
            } else {
                var start = -90f
                listOf(pK to proteinColor, cK to MacroColors.carbs, fK to MacroColors.fats).forEach { (k, color) ->
                    val sweep = k / total * 360f
                    if (sweep > 0f) { drawArc(color, start, sweep, false, style = stroke); start += sweep }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics { }) {
            Text(formatNumber(calories), fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text("kcal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MacroLine(label: String, grams: Int, target: Int, color: Color) {
    Column(Modifier.semantics(mergeDescendants = true) { }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(color, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("$grams / ${target} g", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { if (target > 0) (grams.toFloat() / target).coerceIn(0f, 1f) else 0f },
            color = color, trackColor = color.copy(alpha = 0.2f), strokeCap = StrokeCap.Round, drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().height(4.dp)
        )
    }
}

/** Calories eaten against the daily target, with what's left or how far over. */
@Composable
private fun CaloriesBar(calories: Int, target: Int) {
    val over = target in 1 until calories
    val color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Column(Modifier.semantics(mergeDescendants = true) { }) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(formatNumber(calories), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(" / ${formatNumber(target)} kcal", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 2.dp))
            Spacer(Modifier.weight(1f))
            Text(
                when {
                    target <= 0 -> ""
                    over -> "${formatNumber(calories - target)} over"
                    else -> "${formatNumber(target - calories)} left"
                },
                style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { if (target > 0) (calories.toFloat() / target).coerceIn(0f, 1f) else 0f },
            color = color, trackColor = MaterialTheme.colorScheme.surfaceVariant, strokeCap = StrokeCap.Round, drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().height(10.dp)
        )
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun MealRow(log: ConsumedFoodLog, onMove: (String) -> Unit = {}, onClick: () -> Unit) {
    var moveMenu by remember { mutableStateOf(false) }
    DropdownMenu(expanded = moveMenu, onDismissRequest = { moveMenu = false }) {
        MealSlots.SLOTS.forEach { s -> DropdownMenuItem(text = { Text("Move to $s") }, onClick = { moveMenu = false; onMove(s) }) }
    }
    Row(
        Modifier.fillMaxWidth().background(homeCardColor()).clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClickLabel = "Edit ${log.foodName}", onLongClickLabel = "Move to another meal", onLongClick = { moveMenu = true }, onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(44.dp).clearAndSetSemantics { }) {
            Box(contentAlignment = Alignment.Center) { com.example.loom.ui.components.EmojiOrIcon(log.emoji, com.example.loom.ui.components.EmojiIcons.MEALS, 24.dp) }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Box(Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                        LoggedServingDisplay(log.servings, log.servingUnit.ifBlank { "serving" }, MaterialTheme.typography.labelSmall, MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(log.foodName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(2.dp))
            Text("${log.calories} kcal · P ${log.protein} · C ${log.carbs} · F ${log.fats} g", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Text(formatClock(log.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Change how many servings a logged meal was, or remove it. */
@Composable
private fun MealEditDialog(log: ConsumedFoodLog, onSave: (Float) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable(log.id) { mutableStateOf(log.servings.formatWeight()) }
    val servings = NumberInput.positive(text)
    val preview = servings?.let { com.example.loom.data.food.FoodLogger.withServings(log, it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle(log.foodName) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Logged at ${formatClock(log.timestamp)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, label = { Text("Servings") }, singleLine = true, shape = LoomFieldShape,
                    suffix = { Text("× ${log.servingUnit.ifBlank { "serving" }}") },
                    isError = servings == null, supportingText = if (servings == null) { { Text("Enter an amount above 0, like 1 or 0.5") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                )
                preview?.let { p ->
                    Spacer(Modifier.height(8.dp))
                    Text("${p.calories} kcal · P ${p.protein} · C ${p.carbs} · F ${p.fats} g", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            DialogActions(onCancel = onDismiss, onDelete = onDelete) {
                DialogButton(onClick = { servings?.let(onSave) }, enabled = servings != null && servings != log.servings) { Text("Save") }
            }
        }
    )
}

private fun formatNumber(n: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(n)

/** Overflow menu on the nutrition card: copy yesterday's meals and meal templates. */
@Composable
private fun MealShortcutsMenu(viewModel: HealthViewModel) {
    val templates by viewModel.mealTemplates.collectAsStateWithLifecycle()
    val messenger = LocalHealthMessenger.current
    var menuOpen by remember { mutableStateOf(false) }
    var showTemplates by rememberSaveable { mutableStateOf(false) }
    var newTemplateName by rememberSaveable { mutableStateOf("") }
    var templateToDelete by rememberSaveable { mutableStateOf<String?>(null) }

    Box {
        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Meal shortcuts") }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(text = { Text("Copy yesterday's meals") }, onClick = {
                menuOpen = false
                viewModel.copyYesterdaysMeals { n -> messenger.show(if (n == 0) "Nothing was logged yesterday" else "Copied $n meal${if (n == 1) "" else "s"}", null) }
            })
            DropdownMenuItem(text = { Text("Meal templates") }, onClick = { menuOpen = false; showTemplates = true })
        }
    }

    templateToDelete?.let { name ->
        AlertDialog(
            onDismissRequest = { templateToDelete = null },
            title = { DialogTitle("Delete \"$name\"?") },
            text = { Text("The template is removed. Meals already logged from it stay.") },
            confirmButton = { DialogButton(onClick = { viewModel.deleteMealTemplate(name); templateToDelete = null }, destructive = true) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { templateToDelete = null }) { Text("Cancel") } }
        )
    }

    if (showTemplates) {
        AlertDialog(
            onDismissRequest = { showTemplates = false },
            title = { DialogTitle("Meal templates") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (templates.isEmpty()) {
                        Text("No templates yet. Save today's meals to log them again in one tap.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    templates.forEach { t ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(t.name, fontWeight = FontWeight.SemiBold)
                                Text("${t.logs.size} items · ${t.logs.sumOf { it.calories }} kcal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { viewModel.applyMealTemplate(t); messenger.show("Logged ${t.name}", null); showTemplates = false }) { Text("Log") }
                            IconButton(onClick = { templateToDelete = t.name }) { Icon(Icons.Default.Delete, contentDescription = "Delete ${t.name}") }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    OutlinedTextField(
                        value = newTemplateName, onValueChange = { newTemplateName = it }, label = { Text("Save today's meals as…") },
                        singleLine = true, shape = LoomFieldShape, modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                DialogActions(onCancel = { showTemplates = false }) {
                    DialogButton(enabled = newTemplateName.isNotBlank(), onClick = {
                        viewModel.saveMealTemplate(newTemplateName) { ok ->
                            messenger.show(if (ok) "Template saved" else "Log some meals today first", null)
                            if (ok) newTemplateName = ""
                        }
                    }) { Text("Save") }
                }
            }
        )
    }
}

/** Meal slots (this phone's own, as on the laptop): by the time a meal was logged, or moved by hand */
object MealSlots {
    val SLOTS = listOf("Breakfast", "Lunch", "Dinner", "Snacks")
    private fun store(c: android.content.Context) = c.getSharedPreferences("meal_slots", android.content.Context.MODE_PRIVATE)
    fun moved(c: android.content.Context): Map<String, String> = store(c).all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
    fun move(c: android.content.Context, id: String, slot: String) = store(c).edit().putString(id, slot).apply()
    fun slotOf(m: ConsumedFoodLog, moved: Map<String, String>): String {
        moved[m.id]?.let { return it }
        val h = java.time.Instant.ofEpochMilli(m.timestamp).atZone(java.time.ZoneId.systemDefault()).hour
        return when (h) { in 4..10 -> "Breakfast"; in 11..15 -> "Lunch"; in 18..22 -> "Dinner"; else -> "Snacks" }
    }
}
