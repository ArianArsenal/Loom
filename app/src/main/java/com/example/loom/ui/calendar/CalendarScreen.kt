package com.example.loom.ui.calendar

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.loom.util.TextPatterns
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.LocalDining
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import com.example.loom.data.repository.decodeList
import com.example.loom.data.repository.skincareProducts
import com.example.loom.ui.health.HealthMessenger
import com.example.loom.ui.health.HealthViewModel
import com.example.loom.ui.health.LocalHealthMessenger
import com.example.loom.ui.health.LogWorkoutDialog
import com.example.loom.ui.health.MeasurementMath
import com.example.loom.ui.health.MeasurementsDialog
import com.example.loom.ui.health.SupplementInterval
import com.example.loom.ui.health.WorkoutSets
import com.example.loom.ui.home.components.LoomSnackbarHost
import com.example.loom.ui.home.components.homeDateLabel
import com.example.loom.util.DateUtils
import com.example.loom.util.NumberInput
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.loom.data.local.entity.ConsumedFoodLog
import com.example.loom.data.local.entity.Exercise
import com.example.loom.data.local.entity.FoodItem
import com.example.loom.data.local.entity.SkincareProduct
import com.example.loom.data.local.entity.SkincareRoutine
import com.example.loom.ui.health.ProductProfileDialog
import com.example.loom.ui.health.ReorderableProductList
import com.example.loom.ui.health.SegmentedControl
import com.example.loom.ui.health.SupplementItem
import com.example.loom.ui.health.supplementTemplates
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private val timelineDateFormatter = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat {
        return SimpleDateFormat("h:mm a", Locale.getDefault())
    }
}
private val dayMonthYearFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
// Persian weekday initials indexed by DayOfWeek.value % 7 (Sunday = 0)
private val persianWeekdays = listOf("ی", "د", "س", "چ", "پ", "ج", "ش")
private val fullDateFormatter = DateTimeFormatter.ofPattern("EEEE, MMMM d")

private fun Float.formatWeight(): String {
    return if (this % 1f == 0f) this.toInt().toString() else this.toString()
}

private fun dayDescription(date: LocalDate, jalali: Boolean, hasData: Boolean): String =
    (if (jalali) homeDateLabel(date, true) else date.format(fullDateFormatter)) + if (hasData) ", has logs" else ""

@Composable
fun SimpleMacroRing(calories: Int, target: Int, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 5.dp.toPx()
            drawArc(
                color = Color(0xFF4CAF50).copy(alpha = 0.3f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            val fillPercentage = if (target > 0) (calories.toFloat() / target).coerceIn(0f, 1f) else 0f
            drawArc(
                color = Color(0xFF4CAF50),
                startAngle = -90f,
                sweepAngle = 360f * fillPercentage,
                useCenter = false,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$calories", fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 11.sp)
            Text("kcal", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 8.sp)
        }
    }
}

@Composable
fun AnalyticsBox(title: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel,
    openDate: LocalDate? = null,
    onOpenDateHandled: () -> Unit = {},
    onOpenJournal: (LocalDate) -> Unit = {},
    health: HealthViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // Messages and Undo, same bar as Home and Health
    fun showMessage(text: String, undo: (() -> Unit)? = null) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(text, actionLabel = if (undo != null) "Undo" else null, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }
    val messenger = remember { HealthMessenger { text, undo -> showMessage(text, undo) } }
    val visibleMonth by viewModel.visibleMonth.collectAsStateWithLifecycle()
    val weekStart by viewModel.weekStart.collectAsStateWithLifecycle()
    val targetCalories by viewModel.targetCalories.collectAsStateWithLifecycle()
    val activeDays by viewModel.activeDays.collectAsStateWithLifecycle()

    val selectedDateId by viewModel.selectedDateId.collectAsStateWithLifecycle()
    val snapshot by viewModel.selectedDateSnapshot.collectAsStateWithLifecycle()
    val record = snapshot?.record

    val analytics by viewModel.monthlyAnalytics.collectAsStateWithLifecycle()
    var isMonthView by rememberSaveable { mutableStateOf(true) }

    var showFoodDialog by rememberSaveable { mutableStateOf(false) }
    var showFoodPantryDialog by rememberSaveable { mutableStateOf(false) }
    var foodToLog by viewModel::foodToLog
    var showNewFoodDialog by rememberSaveable { mutableStateOf(false) }
    var foodToDelete by viewModel::foodToDelete
    var logDetailsId by rememberSaveable { mutableStateOf<String?>(null) }
    val dayMeals = remember(record?.consumedFoodsJson) { decodeList<ConsumedFoodLog>(record?.consumedFoodsJson) }
    val waterStep by viewModel.waterStep.collectAsStateWithLifecycle()
    val jalali = visibleMonth.isJalali

    var showMacroEditDialog by rememberSaveable { mutableStateOf(false) }
    var showDetailedExerciseDialog by rememberSaveable { mutableStateOf(false) }
    var showMeasurementsDialog by rememberSaveable { mutableStateOf(false) }

    val skincareRoutines by viewModel.allSkincareRoutines.collectAsStateWithLifecycle()
    val skincareProducts by viewModel.allSkincareProducts.collectAsStateWithLifecycle()
    var showSkincareDialog by rememberSaveable { mutableStateOf(false) }
    // Ids, not objects, so dialogs survive rotation and always show the stored routine
    var routineEditId by rememberSaveable { mutableStateOf<Int?>(null) }
    val routineToEdit = skincareRoutines.firstOrNull { it.id == routineEditId }
    var routineEditorKey by rememberSaveable { mutableIntStateOf(0) }
    var showDeleteConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var productEdit by rememberSaveable { mutableStateOf<String?>(null) } // "routineId:index"
    var skincareRoutineToRemove by rememberSaveable { mutableStateOf<Int?>(null) }

    val baseWeight by viewModel.weightFlow.collectAsStateWithLifecycle()
    var showWeightLogDialog by rememberSaveable { mutableStateOf(false) }
    var showSleepDialog by rememberSaveable { mutableStateOf(false) }

    val supplementsRoster by viewModel.supplementsRoster.collectAsStateWithLifecycle()
    val todayScheduled by viewModel.selectedDateScheduledSupplements.collectAsStateWithLifecycle()
    val categories by viewModel.supplementCategories.collectAsStateWithLifecycle()
    var showSupplementManageDialog by rememberSaveable { mutableStateOf(false) }
    var showCategoryDialog by rememberSaveable { mutableStateOf(false) }
    var editingSupplementJson by rememberSaveable { mutableStateOf<String?>(null) }
    val editingSupplementItem = remember(editingSupplementJson) { editingSupplementJson?.let { runCatching { Json.decodeFromString<SupplementItem>(it) }.getOrNull() } }
    fun editSupplement(item: SupplementItem?) { editingSupplementJson = item?.let { Json.encodeToString(it) } }
    var supplementToDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var categoryToDelete by rememberSaveable { mutableStateOf<String?>(null) }

    var selectedDate by rememberSaveable { mutableStateOf(DateUtils.getLogicalToday()) }
    // Closing the day card keeps it closed when coming back to this tab
    var dayCardClosed by rememberSaveable { mutableStateOf(false) }
    fun pick(date: LocalDate, moveMonth: Boolean = false) {
        selectedDate = date
        dayCardClosed = false
        if (moveMonth) viewModel.showMonthOf(date)
        viewModel.selectDate(date.format(dayMonthYearFormatter))
    }

    LaunchedEffect(Unit) {
        if (!dayCardClosed) viewModel.selectDate(selectedDate.format(dayMonthYearFormatter))
    }

    // A day tapped elsewhere (the week strip on Home) opens here, in its month
    LaunchedEffect(openDate) {
        if (openDate != null) {
            pick(openDate, moveMonth = true)
            onOpenDateHandled()
        }
    }

    val upcomingBirthdays by viewModel.upcomingBirthdays.collectAsStateWithLifecycle()
    val birthdaysInMonth by viewModel.birthdaysInMonth.collectAsStateWithLifecycle()
    val allBirthdays by viewModel.birthdays.collectAsStateWithLifecycle()
    val myBirthdayId by viewModel.myBirthdayId.collectAsStateWithLifecycle()
    val myBirthday = remember(allBirthdays, myBirthdayId) { com.example.loom.data.birthdays.BirthdayMath.mine(allBirthdays, myBirthdayId) }
    val todayDate = com.example.loom.util.DateUtils.getLogicalToday()
    var showBirthdays by rememberSaveable { mutableStateOf(false) }
    if (showBirthdays) BirthdaysSheet(viewModel, onDismiss = { showBirthdays = false })

    val measurementHistory by health.measurementHistory.collectAsStateWithLifecycle()
    if (showMeasurementsDialog) {
        val dayValues = remember(record?.measurementsJson) {
            try { Json.decodeFromString<Map<String, Float>>(record?.measurementsJson?.ifBlank { "{}" } ?: "{}") } catch (_: Exception) { emptyMap() }
        }
        MeasurementsDialog(
            today = dayValues,
            latest = remember(measurementHistory) { MeasurementMath.latest(measurementHistory) },
            onSave = { health.logMeasurements(it, selectedDateId); showMeasurementsDialog = false },
            onDismiss = { showMeasurementsDialog = false },
            title = "Measurements"
        )
    }

    if (showWeightLogDialog) {
        val currentLoggedWeight = record?.weightLogKg ?: 0f
        var sliderWeight by rememberSaveable { mutableFloatStateOf((if (currentLoggedWeight > 0f) currentLoggedWeight else baseWeight).coerceIn(20f, 250f)) }
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = (sliderWeight.toInt() - 20).coerceIn(0, 230))

        AlertDialog(
            onDismissRequest = { showWeightLogDialog = false },
            title = { Text("Log Weight", fontWeight = FontWeight.Bold) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = com.example.loom.util.Units.weight(sliderWeight),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    LazyRow(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(horizontal = 60.dp)
                    ) {
                        val minWeight = 20
                        val maxWeight = 250
                        items(maxWeight - minWeight + 1, key = { it }) { index ->
                            val itemWeight = minWeight + index
                            val isSelected = itemWeight == sliderWeight.toInt()
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val decimal = sliderWeight - sliderWeight.toInt()
                                        sliderWeight = itemWeight.toFloat() + decimal
                                    }
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = itemWeight.toString(),
                                    style = if (isSelected) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = { sliderWeight = (sliderWeight - 1f).coerceAtLeast(20f) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(48.dp)) { Text("-1") }
                        OutlinedButton(onClick = { sliderWeight = (sliderWeight - 0.1f).coerceAtLeast(20f) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(48.dp)) { Text("-.1") }
                        OutlinedButton(onClick = { sliderWeight = (sliderWeight + 0.1f).coerceAtMost(250f) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(48.dp)) { Text("+.1") }
                        OutlinedButton(onClick = { sliderWeight = (sliderWeight + 1f).coerceAtMost(250f) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(48.dp)) { Text("+1") }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val finalWeight = String.format(Locale.US, "%.1f", sliderWeight).toFloat()
                    viewModel.logDailyWeight(finalWeight)
                    showWeightLogDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (currentLoggedWeight > 0f) {
                        TextButton(onClick = {
                            val dateId = selectedDateId
                            viewModel.deleteDailyWeight(); showWeightLogDialog = false
                            if (dateId != null) showMessage("Weight removed") { viewModel.restoreDailyWeight(currentLoggedWeight, dateId) }
                        }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = { showWeightLogDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    if (showSleepDialog) {
        val currentSleep = record?.sleepHours ?: 0f
        val currentRating = record?.sleepRating ?: 0
        // Half-hour steps from 1 to 16 h (as in Health); other stored values snap to the nearest step
        var sliderHours by rememberSaveable { mutableFloatStateOf(((if (currentSleep > 0f) currentSleep else 7.5f) * 2).roundToInt().coerceIn(2, 32) / 2f) }
        var rating by rememberSaveable { mutableIntStateOf(if (currentRating > 0) currentRating else 3) }
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = ((sliderHours - 1f) * 2).toInt().coerceIn(0, 30))

        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text("Log Sleep & Recovery", fontWeight = FontWeight.Bold) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("${String.format(Locale.US, "%.1f", sliderHours)} Hours", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

                    LazyRow(state = listState, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(horizontal = 60.dp)) {
                        items(31, key = { it }) { index ->
                            val itemHours = 1f + (index * 0.5f)
                            val isSelected = itemHours == sliderHours
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { sliderHours = itemHours }.padding(8.dp)) {
                                Text(itemHours.toString(), style = if (isSelected) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium, color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Recovery Rating", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..5).forEach { star ->
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = "Rate $star",
                                tint = if (star <= rating) Color(0xFFFFC107) else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(36.dp).clickable { rating = star }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.logSleep(sliderHours, rating); showSleepDialog = false }) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (currentSleep > 0f) {
                        TextButton(onClick = {
                            val dateId = selectedDateId
                            viewModel.deleteSleep(); showSleepDialog = false
                            if (dateId != null) showMessage("Sleep removed") { viewModel.restoreSleep(currentSleep, currentRating, dateId) }
                        }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = { showSleepDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    if (skincareRoutineToRemove != null) {
        AlertDialog(
            onDismissRequest = { skincareRoutineToRemove = null },
            title = { Text("Remove Routine") },
            text = { Text("Remove '${skincareRoutines.firstOrNull { it.id == skincareRoutineToRemove }?.name ?: ""}' from this day's logs?") },
            confirmButton = {
                Button(onClick = {
                    skincareRoutines.firstOrNull { it.id == skincareRoutineToRemove }?.let { viewModel.setSkincareRoutineDone(it, false) }
                    skincareRoutineToRemove = null
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { skincareRoutineToRemove = null }) { Text("Cancel") } }
        )
    }

    if (categoryToDelete != null) {
        AlertDialog(
            onDismissRequest = { categoryToDelete = null },
            title = { Text("Delete Category") },
            text = { Text("Are you sure you want to delete '$categoryToDelete'?\n(Items in this category move to \"Other\")") },
            confirmButton = {
                Button(onClick = { categoryToDelete?.let(health::deleteCategory); categoryToDelete = null }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935))) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { categoryToDelete = null }) { Text("Cancel") } }
        )
    }

    if (showCategoryDialog) {
        var newCategoryName by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text("Manage Categories", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Hold a category to delete it.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                        items(categories.distinct(), key = { it }) { cat ->
                            Row(modifier = Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClickLabel = "Delete category", onLongClick = { categoryToDelete = cat }).padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(cat, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(value = newCategoryName, onValueChange = { newCategoryName = it }, label = { Text("New Category") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = { Button(onClick = { if (newCategoryName.isNotBlank()) { health.saveCategory(newCategoryName.trim()); newCategoryName = "" } }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { showCategoryDialog = false }) { Text("Close") } }
        )
    }

    supplementToDeleteId?.let { id ->
        val item = supplementsRoster.firstOrNull { it.id == id }
        AlertDialog(
            onDismissRequest = { supplementToDeleteId = null },
            title = { Text("Delete ${item?.name ?: "item"}?") },
            text = { Text("It is removed from your whole stack, not just this day.") },
            confirmButton = {
                Button(onClick = { health.deleteSupplementItem(id); supplementToDeleteId = null; editSupplement(null) }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { supplementToDeleteId = null }) { Text("Cancel") } }
        )
    }

    if (editingSupplementItem != null) {
        val editing = editingSupplementItem
        val key = editing.id.ifEmpty { "new" }
        var editName by rememberSaveable(key) { mutableStateOf(editing.name) }
        var editDosage by rememberSaveable(key) { mutableStateOf(editing.dosage) }
        var editCategory by rememberSaveable(key) { mutableStateOf(editing.category.ifBlank { categories.firstOrNull() ?: "Supplement" }) }
        var editTime by rememberSaveable(key) { mutableStateOf(editing.timeOfUse.ifBlank { "Anytime" }) }
        var editRecurrenceType by rememberSaveable(key) { mutableStateOf(editing.recurrenceType.ifBlank { "DAILY" }) }
        // Each schedule keeps its own value, so switching between them doesn't mix "MON,TUE" and "every 3 days"
        var editDays by rememberSaveable(key) { mutableStateOf(if (editing.recurrenceType == "SPECIFIC_DAYS") editing.recurrenceValue else "") }
        var editEvery by rememberSaveable(key) { mutableStateOf(if (editing.recurrenceType == "INTERVAL") SupplementInterval.days(editing.recurrenceValue).toString() else "2") }
        var editInstruction by rememberSaveable(key) { mutableStateOf(editing.instruction.ifBlank { "None" }) }
        var showSuggestions by rememberSaveable { mutableStateOf(false) }
        var catExpanded by rememberSaveable { mutableStateOf(false) }
        var timeExpanded by rememberSaveable { mutableStateOf(false) }
        var instExpanded by rememberSaveable { mutableStateOf(false) }

        val allOptions = remember(supplementsRoster) { (supplementTemplates + supplementsRoster).distinctBy { it.name.lowercase(Locale.getDefault()) } }
        val selectedDayList = editDays.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val every = NumberInput.whole(editEvery, 1, 365)
        val canSave = editName.isNotBlank() && when (editRecurrenceType) {
            "SPECIFIC_DAYS" -> selectedDayList.isNotEmpty()
            "INTERVAL" -> every != null
            else -> true
        }

        AlertDialog(
            onDismissRequest = { editSupplement(null) },
            title = { Text(if (editing.id.isEmpty()) "Add Item" else "Edit Item") },
            text = {
                Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(value = editName, onValueChange = { editName = it; showSuggestions = true }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) showSuggestions = true })
                    val filtered = remember(allOptions, editName) { if (editName.isBlank()) allOptions else allOptions.filter { it.name.contains(editName, ignoreCase = true) } }
                    if (filtered.isNotEmpty() && showSuggestions) {
                        ElevatedCard(modifier = Modifier.fillMaxWidth().height(160.dp), elevation = CardDefaults.elevatedCardElevation(defaultElevation = 4.dp)) {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(filtered, key = { it.name }) { template ->
                                    Row(modifier = Modifier.fillMaxWidth().clickable { editName = template.name; editDosage = template.dosage; editCategory = template.category; editTime = template.timeOfUse; editInstruction = template.instruction; showSuggestions = false; focusManager.clearFocus() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Text(template.name, fontWeight = FontWeight.Bold) }
                                }
                            }
                        }
                    }
                    OutlinedTextField(value = editDosage, onValueChange = { editDosage = it }, label = { Text("Dosage (e.g. 500mg)") }, modifier = Modifier.fillMaxWidth())
                    ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                        OutlinedTextField(value = editCategory, onValueChange = {}, readOnly = true, label = { Text("Category") }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth(), trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) })
                        ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                            categories.forEach { opt -> DropdownMenuItem(text = { Text(opt) }, onClick = { editCategory = opt; catExpanded = false }) }
                        }
                    }
                    ExposedDropdownMenuBox(expanded = timeExpanded, onExpandedChange = { timeExpanded = it }) {
                        OutlinedTextField(value = editTime, onValueChange = {}, readOnly = true, label = { Text("Time of Use") }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth(), trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = timeExpanded) })
                        ExposedDropdownMenu(expanded = timeExpanded, onDismissRequest = { timeExpanded = false }) {
                            listOf("Morning", "Afternoon", "Evening", "Before Bed", "Anytime").forEach { opt -> DropdownMenuItem(text = { Text(opt) }, onClick = { editTime = opt; timeExpanded = false }) }
                        }
                    }
                    ExposedDropdownMenuBox(expanded = instExpanded, onExpandedChange = { instExpanded = it }) {
                        OutlinedTextField(value = editInstruction, onValueChange = {}, readOnly = true, label = { Text("Instructions") }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth(), trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = instExpanded) })
                        ExposedDropdownMenu(expanded = instExpanded, onDismissRequest = { instExpanded = false }) {
                            listOf("None", "With Food", "Empty Stomach", "With Water").forEach { opt -> DropdownMenuItem(text = { Text(opt) }, onClick = { editInstruction = opt; instExpanded = false }) }
                        }
                    }
                    Text("Recurrence", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SegmentedControl(options = listOf("DAILY", "DAYS", "INTERVAL"), selectedOption = if(editRecurrenceType == "SPECIFIC_DAYS") "DAYS" else editRecurrenceType, onOptionSelected = { editRecurrenceType = if(it == "DAYS") "SPECIFIC_DAYS" else it })
                    if (editRecurrenceType == "SPECIFIC_DAYS") {
                        val daysOfWeek = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            daysOfWeek.forEachIndexed { i, day ->
                                val isSel = selectedDayList.contains(day)
                                val fullName = java.time.DayOfWeek.of(i + 1).getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault())
                                Box(
                                    modifier = Modifier.size(32.dp).clip(CircleShape).background(if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable(role = Role.Checkbox) { editDays = (if (isSel) selectedDayList - day else selectedDayList + day).let { sel -> daysOfWeek.filter { it in sel } }.joinToString(",") }
                                        .semantics { contentDescription = fullName; toggleableState = ToggleableState(isSel) },
                                    contentAlignment = Alignment.Center
                                ) { Text(day.take(1), color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    } else if (editRecurrenceType == "INTERVAL") {
                        OutlinedTextField(value = editEvery, onValueChange = { editEvery = it }, label = { Text("Every X Days (e.g. 2)") }, isError = every == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val value = when (editRecurrenceType) {
                        "SPECIFIC_DAYS" -> selectedDayList.joinToString(",")
                        "INTERVAL" -> {
                            // Same interval as before keeps its start day; a new one starts on the day shown
                            val oldStart = editing.takeIf { it.recurrenceType == "INTERVAL" && SupplementInterval.days(it.recurrenceValue) == every }?.let { SupplementInterval.start(it.recurrenceValue) }
                            SupplementInterval.encode(every ?: 2, oldStart ?: selectedDate)
                        }
                        else -> ""
                    }
                    health.saveSupplementItem(
                        editing.copy(
                            id = editing.id.ifEmpty { java.util.UUID.randomUUID().toString() }, name = editName, dosage = editDosage, category = editCategory,
                            timeOfUse = editTime, recurrenceType = editRecurrenceType, recurrenceValue = value, instruction = editInstruction
                        )
                    )
                    editSupplement(null)
                }, enabled = canSave) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editing.id.isNotEmpty()) {
                        TextButton(onClick = { supplementToDeleteId = editing.id }) { Text("Delete", color = Color(0xFFE53935)) }
                    }
                    TextButton(onClick = { editSupplement(null) }) { Text("Cancel") }
                }
            }
        )
    }

    if (showSupplementManageDialog && editingSupplementItem == null) {
        AlertDialog(
            onDismissRequest = { showSupplementManageDialog = false },
            title = { Text("Medication & Supplements", fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                    // --- FIX: Added Create button here! ---
                    item {
                        TextButton(
                            onClick = {
                                editSupplement(SupplementItem(id = "", name = "", dosage = "", category = categories.firstOrNull() ?: "Supplement", timeOfUse = "Anytime", recurrenceType = "DAILY", recurrenceValue = "", instruction = "None", isActive = true))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("+ Create New Supplement", fontWeight = FontWeight.Bold)
                        }
                    }

                    val groupedRoster = supplementsRoster.groupBy { it.category }
                    groupedRoster.forEach { (cat, items) ->
                        item {
                            Text(cat, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                        }
                        items(items, key = { it.id }) { item ->
                            Row(modifier = Modifier.fillMaxWidth().clickable { editSupplement(item) }.padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, fontWeight = FontWeight.Bold)
                                    Text("${item.dosage} • ${if(item.recurrenceType=="DAILY") "Daily" else "Scheduled"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showSupplementManageDialog = false }) { Text("Done") } },
            dismissButton = { TextButton(onClick = { showCategoryDialog = true }) { Text("Categories") } }
        )
    }

    if (foodToDelete != null) {
        AlertDialog(
            onDismissRequest = { foodToDelete = null },
            title = { Text("Delete Food?") },
            text = { Text("Permanently delete '${foodToDelete?.name}' from the pantry?") },
            confirmButton = { Button(onClick = { foodToDelete?.let(viewModel::deleteFoodItem); foodToDelete = null }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { foodToDelete = null }) { Text("Cancel") } }
        )
    }

    fun removeMeal(log: ConsumedFoodLog) {
        val dateId = selectedDateId ?: return
        viewModel.removeConsumedFoodLog(log)
        showMessage("${log.foodName} removed") { viewModel.restoreConsumedFoodLog(log, dateId) }
    }

    dayMeals.firstOrNull { it.id == logDetailsId }?.let { log ->
        val timeStr = timelineDateFormatter.get()?.format(Date(log.timestamp)) ?: ""
        AlertDialog(
            onDismissRequest = { logDetailsId = null },
            title = { Text("Meal Details") },
            text = {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(80.dp)) { Box(contentAlignment = Alignment.Center) { com.example.loom.ui.components.EmojiOrIcon(log.emoji, com.example.loom.ui.components.EmojiIcons.MEALS, 40.dp) } }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(log.foodName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

                    val unitDisplay = log.servingUnit.ifBlank { "serving" }
                    val uText = unitDisplay.trim()
                    val mResult = TextPatterns.NUMBER.find(uText)
                    val calculatedNumStr: String
                    val finalUnitText: String
                    val showMultiplier: Boolean

                    if (mResult != null) {
                        val baseNum = mResult.value.toFloat()
                        calculatedNumStr = (baseNum * log.servings).formatWeight()
                        finalUnitText = uText.replaceFirst(mResult.value, "").trim()
                        showMultiplier = false
                    } else {
                        calculatedNumStr = ""
                        finalUnitText = uText
                        showMultiplier = true
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        if (finalUnitText.isNotBlank()) { Text(finalUnitText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(modifier = Modifier.width(4.dp)) }
                        if (showMultiplier) Text("${log.servings.formatWeight()}x", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else Text(calculatedNumStr, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("•  $timeStr", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("${log.calories}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium); Text("kcal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("${log.protein}g", fontWeight = FontWeight.Bold, color = Color(0xFF4CAF50), style = MaterialTheme.typography.titleMedium); Text("Pro", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("${log.carbs}g", fontWeight = FontWeight.Bold, color = Color(0xFFFFA726), style = MaterialTheme.typography.titleMedium); Text("Carbs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("${log.fats}g", fontWeight = FontWeight.Bold, color = Color(0xFFE53935), style = MaterialTheme.typography.titleMedium); Text("Fats", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            },
            confirmButton = { Button(onClick = { logDetailsId = null }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { removeMeal(log); logDetailsId = null }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete Log") } }
        )
    }

    if (foodToLog != null && showFoodDialog) {
        var servingsStr by rememberSaveable { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { showFoodDialog = false; foodToLog = null },
            title = { Text("Log ${foodToLog!!.name}") },
            text = {
                Column {
                    val currentMultiplier = NumberInput.positive(servingsStr) ?: 1f
                    val dynamicCals = foodToLog!!.calories * currentMultiplier
                    val unitText = foodToLog!!.servingUnit.trim()
                    val matchResult = TextPatterns.NUMBER.find(unitText)

                    val textPart: String
                    val formattedNum: String

                    if (matchResult != null) {
                        val baseNum = matchResult.value.toFloat()
                        val calculatedNum = baseNum * currentMultiplier
                        formattedNum = if (calculatedNum % 1f == 0f) calculatedNum.toInt().toString() else String.format(Locale.US, "%.1f", calculatedNum)
                        textPart = unitText.replaceFirst(matchResult.value, "").trim()
                    } else {
                        formattedNum = if (currentMultiplier % 1f == 0f) currentMultiplier.toInt().toString() else String.format(Locale.US, "%.1f", currentMultiplier)
                        textPart = unitText
                    }

                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        if (textPart.isNotBlank()) { Text(text = textPart, style = MaterialTheme.typography.bodyLarge); Spacer(modifier = Modifier.width(6.dp)) }
                        Text(text = formattedNum, style = MaterialTheme.typography.bodyLarge)
                        Spacer(modifier = Modifier.width(12.dp)); Text(text = "=", style = MaterialTheme.typography.bodyLarge); Spacer(modifier = Modifier.width(12.dp))
                        val calsStr = if (dynamicCals % 1f == 0f) dynamicCals.toInt().toString() else String.format(Locale.US, "%.1f", dynamicCals)
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(text = "$calsStr kcal", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(value = servingsStr, onValueChange = { servingsStr = it }, label = { Text("Multiplier (e.g., 2 for double, 0.5 for half)") }, isError = NumberInput.positive(servingsStr) == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = { Button(onClick = { val food = foodToLog; NumberInput.positive(servingsStr)?.let { if (food != null) viewModel.logFoodItemToPast(food, it) }; showFoodDialog = false; foodToLog = null }, enabled = NumberInput.positive(servingsStr) != null) { Text("Log Meal") } },
            dismissButton = { TextButton(onClick = { showFoodDialog = false; foodToLog = null }) { Text("Cancel") } }
        )
    }

    if (showFoodPantryDialog) {
        val currentSearchQuery by viewModel.foodSearchQuery.collectAsStateWithLifecycle()
        val searchedFoods by viewModel.searchedFoodItems.collectAsStateWithLifecycle()

        AlertDialog(
            onDismissRequest = { showFoodPantryDialog = false },
            title = { Text("Edit Pantry & Log Meals") },
            text = {
                Column(modifier = Modifier.heightIn(max = 500.dp)) {
                    OutlinedTextField(value = currentSearchQuery, onValueChange = { viewModel.updateFoodSearchQuery(it) }, placeholder = { Text("Search foods to log/edit...") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { TextButton(onClick = { showNewFoodDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Create New Food") } }
                        items(searchedFoods, key = { it.id }) { food ->
                            Surface(
                                shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth().combinedClickable(onClickLabel = "Log", onLongClickLabel = "Delete from pantry", onClick = { foodToLog = food; showFoodDialog = true; showFoodPantryDialog = false }, onLongClick = { foodToDelete = food })
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    com.example.loom.ui.components.UiIcon("silverware-fork-knife", 24.dp); Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(food.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                        Text(text = "P: ${food.protein}g • C: ${food.carbs}g • F: ${food.fats}g", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.height(4.dp))

                                        val uText = food.servingUnit.trim()
                                        val mResult = TextPatterns.NUMBER.find(uText)
                                        val numStr = mResult?.value ?: ""
                                        val textStr = if (mResult != null) uText.replaceFirst(numStr, "").trim() else uText

                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(text = "${food.calories} kcal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                                                    if (textStr.isNotBlank()) { Text(text = textStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold); Spacer(modifier = Modifier.width(4.dp)) }
                                                    if (numStr.isNotBlank()) { Text(text = numStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showFoodPantryDialog = false }) { Text("Close") } }
        )
    }

    if (showNewFoodDialog) {
        var inputName by rememberSaveable { mutableStateOf("") }
        var inputServing by rememberSaveable { mutableStateOf("Plate") }
        var inputCals by rememberSaveable { mutableStateOf("") }
        var inputPro by rememberSaveable { mutableStateOf("") }
        var inputCarbs by rememberSaveable { mutableStateOf("") }
        var inputFats by rememberSaveable { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showNewFoodDialog = false },
            title = { Text("Add to Pantry") },
            text = {
                LazyColumn {
                    item {
                        OutlinedTextField(
                            value = inputName,
                            onValueChange = { inputName = it },
                            label = { Text("Food Name") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(value = inputServing, onValueChange = { inputServing = it }, label = { Text("Serving Unit (e.g. Plate, Scoop, 100g)") }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = inputCals, onValueChange = { inputCals = it }, label = { Text("Kcal") }, isError = NumberInput.amount(inputCals) == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                            OutlinedTextField(value = inputPro, onValueChange = { inputPro = it }, label = { Text("Pro (g)") }, isError = NumberInput.amount(inputPro) == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = inputCarbs, onValueChange = { inputCarbs = it }, label = { Text("Carb (g)") }, isError = NumberInput.amount(inputCarbs) == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                            OutlinedTextField(value = inputFats, onValueChange = { inputFats = it }, label = { Text("Fat (g)") }, isError = NumberInput.amount(inputFats) == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                val cals = NumberInput.amount(inputCals)
                val pro = NumberInput.amount(inputPro)
                val carbs = NumberInput.amount(inputCarbs)
                val fats = NumberInput.amount(inputFats)
                val valid = inputName.isNotBlank() && inputCals.isNotBlank() && cals != null && pro != null && carbs != null && fats != null
                Button(onClick = {
                    if (valid) {
                        viewModel.addFoodItem(FoodItem(name = inputName, servingUnit = inputServing, calories = cals!!, protein = pro!!, carbs = carbs!!, fats = fats!!))
                        showNewFoodDialog = false
                    }
                }, enabled = valid) { Text("Save Food") }
            },
            dismissButton = { TextButton(onClick = { showNewFoodDialog = false }) { Text("Cancel") } }
        )
    }

    if (showMacroEditDialog) {
        var editCals by rememberSaveable { mutableStateOf(record?.calories?.toString() ?: "0") }
        var editPro by rememberSaveable { mutableStateOf(record?.protein?.toString() ?: "0") }
        var editCarbs by rememberSaveable { mutableStateOf(record?.carbs?.toString() ?: "0") }
        var editFats by rememberSaveable { mutableStateOf(record?.fats?.toString() ?: "0") }
        val macroValues = listOf(editCals, editPro, editCarbs, editFats).map { NumberInput.amount(it)?.roundToInt() }

        AlertDialog(
            onDismissRequest = { showMacroEditDialog = false },
            title = { Text("Edit Macros for ${if (jalali) homeDateLabel(selectedDate, true) else selectedDate.format(DateTimeFormatter.ofPattern("MMM d"))}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editCals, onValueChange = { editCals = it }, label = { Text("Calories") }, isError = macroValues[0] == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editPro, onValueChange = { editPro = it }, label = { Text("Protein (g)") }, isError = macroValues[1] == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editCarbs, onValueChange = { editCarbs = it }, label = { Text("Carbs (g)") }, isError = macroValues[2] == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editFats, onValueChange = { editFats = it }, label = { Text("Fats (g)") }, isError = macroValues[3] == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val (c, p, cb, f) = macroValues.map { it ?: 0 }
                    viewModel.setPastTotals(c, p, cb, f)
                    showMacroEditDialog = false
                }, enabled = macroValues.all { it != null }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showMacroEditDialog = false }) { Text("Cancel") } }
        )
    }

    if (showDetailedExerciseDialog) {
        CompositionLocalProvider(LocalHealthMessenger provides messenger) {
            LogWorkoutDialog(health, initialTab = 0, initialRoutineId = null, onDismiss = { showDetailedExerciseDialog = false }, dateId = selectedDateId)
        }
    }

    productEdit?.let { ref ->
        val routine = skincareRoutines.firstOrNull { it.id == ref.substringBefore(':').toIntOrNull() }
        val index = ref.substringAfter(':').toIntOrNull() ?: -1
        val products = routine?.let { skincareProducts(it.productsJson) } ?: emptyList()
        val oldProduct = products.getOrNull(index)
        if (routine != null && oldProduct != null) {
            ProductProfileDialog(
                initialProduct = oldProduct,
                onDismiss = { productEdit = null },
                onSave = { updated ->
                    val clean = updated.copy(name = updated.name.trim())
                    val renames = if (clean.name != oldProduct.name) mapOf(oldProduct.name to clean.name) else emptyMap()
                    viewModel.updateLibraryProduct(oldProduct.name, clean)
                    viewModel.saveSkincareRoutine(routine.copy(productsJson = Json.encodeToString(products.toMutableList().also { it[index] = clean })), routine, renames)
                    productEdit = null
                },
                onDelete = {
                    viewModel.saveSkincareRoutine(routine.copy(productsJson = Json.encodeToString(products.filterIndexed { i, _ -> i != index })), routine, emptyMap())
                    productEdit = null
                }
            )
        }
    }

    if (showDeleteConfirmDialog && routineToEdit != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("Delete Preset?") },
            text = { Text("This will permanently delete the '${routineToEdit?.name}' template. If you just want to remove it from this day's list, swipe it away on the home screen instead.") },
            confirmButton = { Button(onClick = { routineToEdit?.let(viewModel::deleteSkincareRoutine); showDeleteConfirmDialog = false; showSkincareDialog = false; routineEditId = null }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Delete Template") } },
            dismissButton = { TextButton(onClick = { showDeleteConfirmDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSkincareDialog) {
        // Fields start from the routine when the editor opens (or another routine is picked), then stay as typed
        var inputRoutineName by rememberSaveable(routineEditorKey) { mutableStateOf(routineToEdit?.name ?: "") }
        var isPinnedToHome by rememberSaveable(routineEditorKey) { mutableStateOf(routineToEdit?.isPinnedToHome ?: true) }
        var selectedProductsJson by rememberSaveable(routineEditorKey) { mutableStateOf(Json.encodeToString(skincareProducts(routineToEdit?.productsJson ?: "[]"))) }
        val selectedProducts = remember(selectedProductsJson) { skincareProducts(selectedProductsJson) }
        fun setProducts(list: List<SkincareProduct>) { selectedProductsJson = Json.encodeToString(list) }
        // Old name -> new name of products renamed here, so the day's ticks follow them
        var renamesJson by rememberSaveable(routineEditorKey) { mutableStateOf("{}") }
        val renames = remember(renamesJson) { try { Json.decodeFromString<Map<String, String>>(renamesJson) } catch (_: Exception) { emptyMap() } }
        var routineDropdownExpanded by rememberSaveable { mutableStateOf(false) }
        var productSearchText by rememberSaveable { mutableStateOf("") }
        var productDropdownExpanded by rememberSaveable { mutableStateOf(false) }
        var dialogProductIndex by rememberSaveable { mutableStateOf<Int?>(null) }
        val nameClash = skincareRoutines.any { it.id != routineEditId && it.name.equals(inputRoutineName.trim(), ignoreCase = true) }
        val canSave = inputRoutineName.isNotBlank() && !nameClash

        fun addProduct(name: String) {
            val trimmed = name.trim()
            if (trimmed.isBlank() || selectedProducts.any { it.name.equals(trimmed, ignoreCase = true) }) return
            scope.launch { setProducts(selectedProducts + viewModel.skincareProduct(trimmed)) }
            productSearchText = ""; productDropdownExpanded = false
        }
        fun save(log: Boolean) {
            if (!canSave) return
            val previous = routineToEdit
            val routine = SkincareRoutine(id = previous?.id ?: 0, name = inputRoutineName.trim(), isPinnedToHome = isPinnedToHome, productsJson = selectedProductsJson)
            viewModel.saveSkincareRoutine(routine, previous, renames) { id ->
                routineEditId = id
                renamesJson = "{}"
                if (log) viewModel.setSkincareRoutineDone(routine.copy(id = id), true)
            }
            if (log) { showSkincareDialog = false; routineEditId = null } else showMessage("Routine saved")
        }

        dialogProductIndex?.let { idx ->
            selectedProducts.getOrNull(idx)?.let { product ->
                ProductProfileDialog(
                    initialProduct = product,
                    onDismiss = { dialogProductIndex = null },
                    onSave = { updated ->
                        val clean = updated.copy(name = updated.name.trim())
                        if (clean.name != product.name) {
                            // Chain renames back to the name the stored routine has
                            val original = renames.entries.firstOrNull { it.value == product.name }?.key ?: product.name
                            renamesJson = Json.encodeToString(renames + (original to clean.name))
                        }
                        setProducts(selectedProducts.toMutableList().also { it[idx] = clean })
                        dialogProductIndex = null
                    },
                    onDelete = { setProducts(selectedProducts.filterIndexed { i, _ -> i != idx }); dialogProductIndex = null }
                )
            }
        }

        AlertDialog(
            onDismissRequest = { showSkincareDialog = false; routineEditId = null },
            title = { Text(if (routineToEdit == null) "New Skincare Routine" else "Edit Routine", fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn {
                    item {
                        ExposedDropdownMenuBox(expanded = routineDropdownExpanded, onExpandedChange = { routineDropdownExpanded = it }) {
                            OutlinedTextField(
                                value = inputRoutineName, onValueChange = { inputRoutineName = it; routineDropdownExpanded = true }, label = { Text("Routine Name (e.g., Morning Wash)") },
                                isError = nameClash, supportingText = if (nameClash) { { Text("Another routine has this name. Pick it from the list to edit it.") } } else null,
                                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable, true), trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = routineDropdownExpanded) }, colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(), singleLine = true
                            )
                            val filteredRoutines = remember(skincareRoutines, inputRoutineName) { skincareRoutines.filter { it.name.contains(inputRoutineName.trim(), true) } }
                            if (filteredRoutines.isNotEmpty() && routineDropdownExpanded) {
                                ExposedDropdownMenu(expanded = true, onDismissRequest = { routineDropdownExpanded = false }, modifier = Modifier.heightIn(max = 200.dp)) {
                                    filteredRoutines.forEach { routine -> DropdownMenuItem(text = { Text(routine.name) }, onClick = { routineEditId = routine.id; routineEditorKey++; routineDropdownExpanded = false }) }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) { Switch(checked = isPinnedToHome, onCheckedChange = { isPinnedToHome = it }, modifier = Modifier.scale(0.8f)); Spacer(modifier = Modifier.width(8.dp)); Text("Pin to Home Screen", style = MaterialTheme.typography.bodyMedium) }
                        Spacer(modifier = Modifier.height(16.dp))

                        Text("Products (Application Order):", style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.height(8.dp))

                        ReorderableProductList(
                            products = selectedProducts, onReorder = { newOrder -> setProducts(newOrder) },
                            onRemove = { removed -> setProducts(selectedProducts.filter { it !== removed && it.name != removed.name }) },
                            onLongClick = { p -> dialogProductIndex = selectedProducts.indexOf(p).takeIf { it >= 0 } }
                        )

                        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            ExposedDropdownMenuBox(expanded = productDropdownExpanded, onExpandedChange = { productDropdownExpanded = it }, modifier = Modifier.weight(1f)) {
                                OutlinedTextField(value = productSearchText, onValueChange = { productSearchText = it; productDropdownExpanded = true }, placeholder = { Text("Search or add...") }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable, true).fillMaxWidth(), singleLine = true)
                                val filteredProducts = remember(skincareProducts, selectedProducts, productSearchText) { skincareProducts.filter { it.name.contains(productSearchText.trim(), true) && !selectedProducts.any { sp -> sp.name.equals(it.name, ignoreCase = true) } } }
                                val exactMatch = skincareProducts.any { it.name.equals(productSearchText.trim(), ignoreCase = true) }
                                if ((filteredProducts.isNotEmpty() || (productSearchText.isNotBlank() && !exactMatch)) && productDropdownExpanded) {
                                    ExposedDropdownMenu(expanded = true, onDismissRequest = { productDropdownExpanded = false }, modifier = Modifier.heightIn(max = 200.dp)) {
                                        filteredProducts.forEach { product -> Box(modifier = Modifier.fillMaxWidth().clickable(onClick = { setProducts(selectedProducts + product); productSearchText = ""; productDropdownExpanded = false }).padding(16.dp)) { Text(product.name) } }
                                        if (productSearchText.isNotBlank() && !exactMatch) {
                                            DropdownMenuItem(text = { Text("Create new: \"${productSearchText.trim()}\"", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }, onClick = { addProduct(productSearchText) })
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(onClick = { addProduct(productSearchText) }) { Icon(Icons.Default.Add, "Add Product", tint = MaterialTheme.colorScheme.primary) }
                        }
                    }
                }
            },
            confirmButton = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { save(log = false) }, enabled = canSave, modifier = Modifier.weight(1f)) { Text("Save Preset") }
                        Button(onClick = { save(log = true) }, enabled = canSave, modifier = Modifier.weight(1f)) { Text("Log Now") }
                    }
                    Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        if (routineToEdit != null) { TextButton(onClick = { showDeleteConfirmDialog = true }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete Preset") } } else { Spacer(modifier = Modifier.width(8.dp)) }
                        TextButton(onClick = { showSkincareDialog = false; routineEditId = null }) { Text("Cancel") }
                    }
                }
            }
        )
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(top = 16.dp, start = 16.dp, end = 16.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (isMonthView) viewModel.previousMonth() else pick(selectedDate.minusWeeks(1), moveMonth = true) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = if (isMonthView) "Previous Month" else "Previous Week")
                }
                Text(
                    text = visibleMonth.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                IconButton(onClick = { if (isMonthView) viewModel.nextMonth() else pick(selectedDate.plusWeeks(1), moveMonth = true) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = if (isMonthView) "Next Month" else "Next Week")
                }
            }

            val birthdayToday = upcomingBirthdays.firstOrNull()?.daysLeft == 0
            IconButton(
                onClick = { showBirthdays = true },
                modifier = Modifier.align(Alignment.CenterStart).semantics { contentDescription = if (birthdayToday) "Birthdays, one is today" else "Birthdays" }
            ) {
                Box {
                    Icon(Icons.Outlined.Cake, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    if (birthdayToday) Box(Modifier.align(Alignment.TopEnd).size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error))
                }
            }

            IconButton(
                onClick = { isMonthView = !isMonthView },
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                Icon(
                    imageVector = if (isMonthView) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isMonthView) "Show week" else "Show month",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            // Weekday header follows the chosen first day of the week
            (0..6).map { weekStart.plus(it.toLong()) }.map { dow ->
                if (visibleMonth.isJalali) persianWeekdays[dow.value % 7]
                else dow.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
            }.forEach { day ->
                Text(
                    text = day, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        AnimatedContent(targetState = isMonthView, label = "CalendarGridSwitch") { showMonth ->
            if (showMonth) {
                val firstDayOfMonth = visibleMonth.from
                val dayOfWeekOffset = (firstDayOfMonth.dayOfWeek.value - weekStart.value + 7) % 7
                val daysInMonth = (visibleMonth.to.toEpochDay() - visibleMonth.from.toEpochDay()).toInt() + 1

                LazyVerticalGrid(
                    columns = GridCells.Fixed(7),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(dayOfWeekOffset) { Spacer(modifier = Modifier.size(40.dp)) }

                    items(daysInMonth, key = { it }) { dayIndex ->
                        val dayNumber = dayIndex + 1
                        val date = visibleMonth.from.plusDays(dayIndex.toLong())
                        val dateIdStr = date.format(dayMonthYearFormatter)
                        val activityLevel = activeDays[dateIdStr] ?: 0
                        val hasData = activityLevel > 0
                        val isSelected = date == selectedDate

                        Box(
                            modifier = Modifier
                                .padding(4.dp)
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        hasData -> MaterialTheme.colorScheme.secondary.copy(alpha = (0.15f + 0.17f * activityLevel).coerceAtMost(0.85f))
                                        else -> MaterialTheme.colorScheme.surface
                                    }
                                )
                                .then(if (date == todayDate && !isSelected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                                .clickable(onClickLabel = "Open day") { pick(date) }
                                .semantics { contentDescription = dayDescription(date, jalali, hasData) + (birthdaysInMonth[date]?.let { b -> ", birthday: " + b.joinToString { it.name } } ?: ""); selected = isSelected },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = visibleMonth.dayLabel(date),
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isSelected || hasData) FontWeight.Bold else FontWeight.Normal
                            )
                            if (birthdaysInMonth[date] != null) {
                                // Your own birthday stands out
                                val yours = birthdaysInMonth[date]?.any { it.id == myBirthday?.id } == true
                                Icon(
                                    Icons.Outlined.Cake, contentDescription = null,
                                    tint = if (yours && !isSelected) MaterialTheme.colorScheme.primary else (if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface).copy(alpha = 0.35f),
                                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(12.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    val currentDayOfWeek = (selectedDate.dayOfWeek.value - weekStart.value + 7) % 7
                    val startOfWeek = selectedDate.minusDays(currentDayOfWeek.toLong())
                    val weekDays = (0..6).map { startOfWeek.plusDays(it.toLong()) }

                    weekDays.forEach { date ->
                        val dateIdStr = date.format(dayMonthYearFormatter)
                        val activityLevel = activeDays[dateIdStr] ?: 0
                        val hasData = activityLevel > 0
                        val isSelected = date == selectedDate

                        Box(
                            modifier = Modifier
                                .padding(4.dp)
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        hasData -> MaterialTheme.colorScheme.secondary.copy(alpha = (0.15f + 0.17f * activityLevel).coerceAtMost(0.85f))
                                        else -> MaterialTheme.colorScheme.surface
                                    }
                                )
                                .then(if (date == todayDate && !isSelected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                                .clickable(onClickLabel = "Open day") { pick(date) }
                                .semantics { contentDescription = dayDescription(date, jalali, hasData) + (birthdaysInMonth[date]?.let { b -> ", birthday: " + b.joinToString { it.name } } ?: ""); selected = isSelected },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = visibleMonth.dayLabel(date),
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isSelected || hasData) FontWeight.Bold else FontWeight.Normal
                            )
                            if (birthdaysInMonth[date] != null) {
                                // Your own birthday stands out
                                val yours = birthdaysInMonth[date]?.any { it.id == myBirthday?.id } == true
                                Icon(
                                    Icons.Outlined.Cake, contentDescription = null,
                                    tint = if (yours && !isSelected) MaterialTheme.colorScheme.primary else (if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface).copy(alpha = 0.35f),
                                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        AnimatedContent(targetState = selectedDateId != null, label = "BottomCardSwitch") { hasSelection ->
            if (!hasSelection) {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).weight(1f, fill = false),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState())) {
                        Text("${visibleMonth.title} Overview", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(16.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AnalyticsBox(title = "Avg Sleep", value = "${String.format(Locale.US, "%.1f", analytics.averageSleep)}h", icon = Icons.Outlined.Bedtime, modifier = Modifier.weight(1f))
                            AnalyticsBox(title = "Workouts", value = "${analytics.workoutDays} Days", icon = Icons.AutoMirrored.Outlined.DirectionsRun, modifier = Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AnalyticsBox(title = "Avg Cals", value = "${analytics.averageCalories} kcal", icon = Icons.Outlined.LocalDining, modifier = Modifier.weight(1f))
                            AnalyticsBox(title = "Tasks Done", value = "${analytics.tasksCompleted}/${analytics.totalTasks}", icon = Icons.Outlined.CheckCircle, modifier = Modifier.weight(1f))
                        }

                        Spacer(modifier = Modifier.height(24.dp))
                        Text("Tap any date above to view or edit daily details.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
                    }
                }
            } else {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).weight(1f, fill = false),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState())) {

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (jalali) homeDateLabel(selectedDate, true) else selectedDate.format(fullDateFormatter),
                                style = MaterialTheme.typography.titleMedium.merge(if (jalali) TextStyle(textDirection = TextDirection.Rtl) else TextStyle()),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(onClick = { viewModel.clearSelectedDate(); dayCardClosed = true }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Close day", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        birthdaysInMonth[selectedDate]?.let { people ->
                            if (people.any { it.id == myBirthday?.id }) Text(
                                "🎉 Your birthday" + (myBirthday?.let { com.example.loom.data.birthdays.BirthdayMath.turns(it, selectedDate) }?.let { ": you turn $it" } ?: ""),
                                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp)
                            )
                            val others = people.filter { it.id != myBirthday?.id }
                            if (others.isNotEmpty()) Text(
                                others.joinToString(" · ") { b -> "🎂 ${b.name}" + (com.example.loom.data.birthdays.BirthdayMath.turns(b, selectedDate)?.let { " turns $it" } ?: "") },
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SimpleMacroRing(calories = record?.calories ?: 0, target = targetCalories, modifier = Modifier.size(46.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Fuel", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        IconButton(onClick = { showMacroEditDialog = true }, modifier = Modifier.size(20.dp).padding(start = 4.dp)) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit macros", modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Text("P: ${record?.protein ?: 0}g  C: ${record?.carbs ?: 0}g  F: ${record?.fats ?: 0}g", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { viewModel.removePastWater() }, modifier = Modifier.size(20.dp)) { Icon(Icons.Default.Remove, "Remove last drink", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary) }
                                    Icon(Icons.Outlined.WaterDrop, contentDescription = "Water", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 4.dp).size(18.dp))
                                    IconButton(onClick = { viewModel.addPastWater() }, modifier = Modifier.size(20.dp)) { Icon(Icons.Default.Add, "Add $waterStep ml water", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary) }
                                }
                                val waterLiters = (record?.waterIntakeMl ?: 0) / 1000f
                                Text("${String.format(Locale.US, "%.2f", waterLiters)} L", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 2.dp))
                            }
                        }

                        val consumedList = dayMeals
                        val completedSupplements = remember(record?.completedSupplementsJson) { try { Json.decodeFromString<List<String>>(record?.completedSupplementsJson ?: "[]") } catch(_: Exception){ emptyList() } }
                        val completedRoutines = remember(record?.completedSkincareRoutinesJson) { try { Json.decodeFromString<List<String>>(record?.completedSkincareRoutinesJson ?: "[]") } catch(_: Exception){ emptyList() } }
                        val completedSteps = remember(record?.completedSkincareStepsJson) { try { Json.decodeFromString<List<String>>(record?.completedSkincareStepsJson ?: "[]") } catch(_: Exception){ emptyList() } }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Nutrition", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            TextButton(onClick = { showFoodPantryDialog = true }, contentPadding = PaddingValues(0.dp), modifier = Modifier.height(20.dp)) { Text("+ Add Food", fontSize = 12.sp) }
                        }

                        if (consumedList.isEmpty()) {
                            Text("No meals logged.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            remember(consumedList) { consumedList.sortedByDescending { it.timestamp } }.forEach { log ->
                                key(log.id) {
                                    // Deleted only once the swipe has fully settled, with Undo
                                    val dismissState = rememberSwipeToDismissBoxState()
                                    LaunchedEffect(dismissState.currentValue) {
                                        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) removeMeal(log)
                                    }
                                    SwipeToDismissBox(
                                        state = dismissState, enableDismissFromStartToEnd = false,
                                        backgroundContent = {
                                            val isSwiping = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart
                                            val color by animateColorAsState(if (isSwiping) Color(0xFFE53935) else Color.Transparent)
                                            Box(modifier = Modifier.fillMaxSize().background(color, RoundedCornerShape(4.dp)), contentAlignment = Alignment.CenterEnd) {
                                                if (isSwiping) Icon(Icons.Default.Delete, null, tint = Color.White, modifier = Modifier.size(14.dp).padding(end = 4.dp))
                                            }
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).combinedClickable(onClickLabel = "Details", onClick = { logDetailsId = log.id }, onLongClick = { logDetailsId = log.id }).padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            com.example.loom.ui.components.EmojiOrIcon(log.emoji, com.example.loom.ui.components.EmojiIcons.MEALS, 16.dp)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                                Text(log.foodName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                                Text(" · ${log.calories} kcal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            val formatT = timelineDateFormatter.get()?.format(Date(log.timestamp)) ?: ""
                                            Text(formatT, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        // --- 3. SUPPLEMENTS (FIXED: Swipe-to-delete removed to prevent global deletes) ---
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Supplements", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            TextButton(onClick = { showSupplementManageDialog = true }, contentPadding = PaddingValues(0.dp), modifier = Modifier.height(20.dp)) { Text("Manage", fontSize = 12.sp) }
                        }

                        if (todayScheduled.isEmpty() && completedSupplements.isEmpty()) {
                            Text("No supplements scheduled.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            val itemsToDisplay = remember(todayScheduled, supplementsRoster, completedSupplements) { (todayScheduled + supplementsRoster.filter { completedSupplements.contains(it.id) }).distinctBy { it.id } }
                            itemsToDisplay.forEach { item ->
                                key(item.id) {
                                    val isDone = completedSupplements.contains(item.id)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).combinedClickable(role = Role.Checkbox, onLongClickLabel = "Edit", onClick = { viewModel.toggleSupplement(item.id) }, onLongClick = { editSupplement(item) }).semantics { toggleableState = ToggleableState(isDone) }.padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(if (isDone) Icons.Outlined.CheckCircle else Icons.Outlined.Circle, contentDescription = null, modifier = Modifier.size(14.dp), tint = if (isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (item.dosage.isBlank()) item.name else "${item.name} · ${item.dosage}", style = MaterialTheme.typography.bodySmall, textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None, color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                                        if (item.timeOfUse != "Anytime") {
                                            Spacer(modifier = Modifier.weight(1f))
                                            Text(item.timeOfUse, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Workouts", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            TextButton(onClick = { showDetailedExerciseDialog = true }, contentPadding = PaddingValues(0.dp), modifier = Modifier.height(20.dp)) { Text("+ Log Exercise", fontSize = 12.sp) }
                        }

                        val exercises = snapshot?.exercises ?: emptyList()
                        if (exercises.isEmpty()) {
                            Text("Rest day.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            exercises.forEach { ex -> key(ex.id) {
                                val wList = remember(ex.weightListJson) { try { Json.decodeFromString<List<Float>>(ex.weightListJson) } catch(_:Exception){ emptyList() } }
                                val weightStr = if (wList.isNotEmpty()) wList.joinToString(",") { it.formatWeight() } else ex.weight.formatWeight()
                                val sets = remember(ex) { WorkoutSets.of(ex) }
                                val setsDone = if (sets.isNotEmpty()) " · ${sets.count { it.done }}/${sets.size} sets" else ""
                                val details = (if (ex.isTimeBased) "${ex.sets}x${ex.durationInSeconds}s" else "${ex.sets}x${ex.reps} | ${weightStr}kg") + setsDone

                                Row(
                                    modifier = Modifier.fillMaxWidth().combinedClickable(role = Role.Checkbox, onLongClickLabel = "Delete", onClick = { health.toggleExerciseCompletion(ex) }, onLongClick = {
                                        viewModel.deletePastExercise(ex)
                                        showMessage("${ex.exerciseName} removed") { viewModel.restorePastExercise(ex) }
                                    }).semantics { toggleableState = ToggleableState(ex.isCompleted) }.padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(if (ex.isCompleted) Icons.Outlined.CheckCircle else Icons.Outlined.Circle, contentDescription = null, modifier = Modifier.size(14.dp), tint = if (ex.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("${ex.exerciseName} · $details", style = MaterialTheme.typography.bodySmall, textDecoration = if (ex.isCompleted) TextDecoration.LineThrough else TextDecoration.None, color = if (ex.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                                }
                            } }
                        }

                        val visibleRoutines = remember(skincareRoutines, completedRoutines) { skincareRoutines.filter { completedRoutines.contains(it.name) } }
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Skincare", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            TextButton(onClick = { routineEditId = null; routineEditorKey++; showSkincareDialog = true }, contentPadding = PaddingValues(0.dp), modifier = Modifier.height(20.dp)) { Text("Manage", fontSize = 12.sp) }
                        }

                        if (visibleRoutines.isEmpty()) {
                            Text("No routines logged.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            visibleRoutines.forEach { routine -> key(routine.id) {
                                val products = remember(routine.productsJson) { skincareProducts(routine.productsJson) }
                                Row(modifier = Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClickLabel = "Remove from this day", onLongClick = { skincareRoutineToRemove = routine.id }).padding(top = 4.dp, bottom = 2.dp)) {
                                    Text(routine.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                products.forEachIndexed { index, product ->
                                    val stepId = com.example.loom.data.repository.stepId(routine.name, product.name)
                                    val isStepDone = completedSteps.contains(stepId)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().combinedClickable(
                                            role = Role.Checkbox, onLongClickLabel = "Edit product",
                                            onClick = { viewModel.toggleSkincareStep(routine, product.name) },
                                            onLongClick = { productEdit = "${routine.id}:$index" }
                                        ).semantics { toggleableState = ToggleableState(isStepDone) }.padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(if (isStepDone) Icons.Outlined.CheckCircle else Icons.Outlined.Circle, contentDescription = null, modifier = Modifier.size(14.dp), tint = if (isStepDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("${product.timeOfUseEmoji} ", fontSize = 12.sp)
                                        Text(product.name, style = MaterialTheme.typography.bodySmall, textDecoration = if (isStepDone) TextDecoration.LineThrough else TextDecoration.None, color = if (isStepDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            } }
                        }

                        val loggedHours = record?.sleepHours ?: 0f
                        val loggedWeight = record?.weightLogKg ?: 0f
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Daily Metrics", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }

                        Row(modifier = Modifier.fillMaxWidth().combinedClickable(onClickLabel = if (loggedHours > 0f) "Edit sleep" else "Log sleep", onClick = { showSleepDialog = true }, onLongClick = { showSleepDialog = true }).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Bedtime, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (loggedHours > 0f) "Sleep · ${String.format(Locale.US, "%.1f", loggedHours)}h" else "Log Sleep...", style = MaterialTheme.typography.bodySmall, color = if (loggedHours > 0f) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary)
                            val loggedRating = record?.sleepRating ?: 0
                            if (loggedRating > 0) {
                                Spacer(modifier = Modifier.weight(1f))
                                Row { (1..5).forEach { star -> Icon(Icons.Default.Star, null, tint = if (star <= loggedRating) Color(0xFFFFD700) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=0.3f), modifier = Modifier.size(10.dp)) } }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth().combinedClickable(onClickLabel = if (loggedWeight > 0f) "Edit weight" else "Log weight", onClick = { showWeightLogDialog = true }, onLongClick = { showWeightLogDialog = true }).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Scale, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (loggedWeight > 0f) "Weight · ${com.example.loom.util.Units.weight(loggedWeight)}" else "Log Weight...", style = MaterialTheme.typography.bodySmall, color = if (loggedWeight > 0f) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary)
                        }

                        val dayMeasurements = remember(record?.measurementsJson) {
                            try { Json.decodeFromString<Map<String, Float>>(record?.measurementsJson?.ifBlank { "{}" } ?: "{}") } catch (_: Exception) { emptyMap() }
                        }
                        Row(modifier = Modifier.fillMaxWidth().clickable(onClickLabel = if (dayMeasurements.isEmpty()) "Log measurements" else "Edit measurements") { showMeasurementsDialog = true }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Straighten, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.width(6.dp))
                            val summary = MeasurementMath.FIELDS.filter { it in dayMeasurements }.joinToString(", ") { "$it ${dayMeasurements.getValue(it).formatWeight()} ${MeasurementMath.unit(it)}" }
                            Text(
                                if (dayMeasurements.isNotEmpty()) "Measurements · $summary" else "Log Measurements...", style = MaterialTheme.typography.bodySmall,
                                color = if (dayMeasurements.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                        }

                        val tasks = snapshot?.tasks ?: emptyList()
                        val journal by viewModel.journalEntry.collectAsStateWithLifecycle()
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(8.dp))

                        Text("Tasks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 4.dp))
                        if (tasks.isEmpty()) {
                            Text("No tasks scheduled.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            tasks.forEach { task ->
                                Row(modifier = Modifier.padding(vertical = 4.dp).semantics(mergeDescendants = true) { toggleableState = ToggleableState(task.isCompleted) }, verticalAlignment = Alignment.CenterVertically) {
                                    Icon(if (task.isCompleted) Icons.Outlined.CheckCircle else Icons.Outlined.Circle, contentDescription = null, modifier = Modifier.size(14.dp), tint = if (task.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(task.title, style = MaterialTheme.typography.bodySmall, textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None, color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        // The day's journal entry (opens it in Diary; private ones stay hidden here)
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Journal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 4.dp))
                        val entry = journal
                        val firstLine = remember(entry) {
                            entry?.takeIf { !it.isPrivate }?.let { e -> e.title.ifBlank { com.example.loom.ui.notes.entryPreview(e).lineSequence().firstOrNull { it.isNotBlank() } ?: "" } } ?: ""
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = if (entry == null) "Write about this day" else "Open entry") { onOpenJournal(selectedDate) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            com.example.loom.ui.components.UiIcon(entry?.let { com.example.loom.ui.components.EmojiIcons.mood(it.mood) } ?: "book-open-variant", 16.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                when {
                                    entry == null -> "Write about this day..."
                                    entry.isPrivate -> "Private entry"
                                    firstLine.isNotBlank() -> firstLine
                                    else -> com.example.loom.ui.notes.Moods.label(entry.mood)?.let { "Feeling ${it.lowercase()}" } ?: "Entry"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                                color = if (entry == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
    Box(Modifier.align(Alignment.BottomCenter).padding(16.dp)) { LoomSnackbarHost(snackbarHostState) }
    }
}
