package com.example.loom.ui.home

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.loom.util.TextPatterns
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.example.loom.data.local.entity.FoodItem
import com.example.loom.data.local.entity.NoteTag
import com.example.loom.data.local.entity.SubTask
import com.example.loom.data.local.entity.Task
import com.example.loom.data.local.entity.TaskSection
import com.example.loom.data.models.SandboxBlock
import com.example.loom.data.models.SandboxSpace
import com.example.loom.ui.home.components.*
import com.example.loom.ui.sandbox.BlockRenderer
import com.example.loom.ui.sandbox.cleanBlocksForDB
import com.example.loom.ui.sandbox.findPinnedCards
import com.example.loom.ui.sandbox.prepareBlocksForUI
import com.example.loom.ui.sandbox.removeBlockRecursively
import com.example.loom.ui.sandbox.replaceBlockRecursively
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

private fun Float.formatWeight(): String {
    val formatted = String.format(Locale.US, "%.3f", this)
    return formatted.trimEnd('0').trimEnd('.')
}

@Composable
fun ServingUnitDisplay(servingUnit: String, textStyle: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    val mResult = TextPatterns.NUMBER.find(servingUnit)
    val numStr = mResult?.value ?: ""
    val textStr = if (mResult != null) servingUnit.replaceFirst(numStr, "").trim() else servingUnit.trim()
    val isPersian = TextPatterns.PERSIAN.containsMatchIn(textStr)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isPersian) {
            if (textStr.isNotBlank()) Text(textStr, style = textStyle.copy(textDirection = TextDirection.Rtl))
            if (numStr.isNotBlank()) Text(numStr, style = textStyle, fontWeight = FontWeight.Bold)
        } else {
            if (numStr.isNotBlank()) Text(numStr, style = textStyle, fontWeight = FontWeight.Bold)
            if (textStr.isNotBlank()) Text(textStr, style = textStyle.copy(textDirection = TextDirection.Ltr))
        }
    }
}

/** A macro amount typed by the user: blank is 0, decimals are rounded, negatives/garbage are invalid (null). */
private fun parseAmount(text: String): Float? = com.example.loom.util.NumberInput.amount(text)

@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToSettings: () -> Unit,
    onNavigateToSpace: (String) -> Unit,
    onNavigateToHabits: () -> Unit = {},
    onOpenDay: (java.time.LocalDate) -> Unit = {},
    habitsViewModel: com.example.loom.ui.habits.HabitsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {

    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val profilePhoto by viewModel.profilePhoto.collectAsStateWithLifecycle()
    val birthdaysToday by viewModel.todayBirthdays.collectAsStateWithLifecycle()
    // null while loading, so the dialog only appears once we know no name was saved
    val loadedUserName by viewModel.loadedUserName.collectAsStateWithLifecycle()
    var welcomeDismissed by rememberSaveable { mutableStateOf(false) }
    val showWelcomeDialog = loadedUserName?.isBlank() == true && !welcomeDismissed

    val hiddenHomeCards by viewModel.hiddenHomeCards.collectAsStateWithLifecycle()

    val pinnedCards by viewModel.pinnedHomeCards.collectAsStateWithLifecycle()
    val savedCardOrder by viewModel.homeCardOrder.collectAsStateWithLifecycle()
    val cardOrder = remember(savedCardOrder, pinnedCards) { HomeCardOrder.resolve(savedCardOrder, pinnedCards.map { "pinned_${it.second.id}" }) }

    val calendarSystem by viewModel.calendarSystem.collectAsStateWithLifecycle()
    val todayId by com.example.loom.util.DateUtils.todayDateIdFlow.collectAsStateWithLifecycle(com.example.loom.util.DateUtils.getTodayDateId())
    val todayLabel = remember(todayId, calendarSystem) { homeDateLabel(java.time.LocalDate.parse(todayId), calendarSystem == "Jalali") }

    val allTasks by viewModel.allTasks.collectAsStateWithLifecycle()
    val sections by viewModel.allTaskSections.collectAsStateWithLifecycle()
    val tags by viewModel.allNoteTags.collectAsStateWithLifecycle()


    var showNutritionDialog by rememberSaveable { mutableStateOf(false) }
    var showDashboardConfig by rememberSaveable { mutableStateOf(false) }

    var showTaskDialog by rememberSaveable { mutableStateOf(false) }
    // Only the id is saved: after rotation the task is looked up again, so an edit never becomes a new task
    var taskToEditId by rememberSaveable { mutableStateOf<Int?>(null) }
    val taskToEdit = taskToEditId?.let { id -> allTasks.find { it.id == id } }
    val isKanbanView by viewModel.tasksKanban.collectAsStateWithLifecycle()
    var sectionToDelete by remember { mutableStateOf<TaskSection?>(null) }

    val shortcutAction by viewModel.shortcutAction.collectAsStateWithLifecycle()

    LaunchedEffect(shortcutAction) {
        if (shortcutAction == "com.example.loom.ACTION_QUICK_TASK") {
            taskToEditId = null
            showTaskDialog = true
            viewModel.clearShortcutAction()
        }
    }

    // Re-read every minute so the greeting follows the clock while Home stays open
    val currentHour by produceState(java.time.LocalTime.now().hour) {
        while (true) { delay(60_000); value = java.time.LocalTime.now().hour }
    }

    // When a popup closes, Android hands focus back to the screen and Compose may give it to the
    // first text field (a pinned Space card), opening the keyboard. Drop that focus instead.
    val focusManager = LocalFocusManager.current
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(windowInfo) {
        snapshotFlow { windowInfo.isWindowFocused }.collect { focused ->
            if (focused) { delay(50); focusManager.clearFocus() }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val showUndo: (String, () -> Unit) -> Unit = { message, undo ->
        snackbarScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            if (snackbarHostState.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) undo()
        }
    }
    // Recurring tasks spawn their next copy when done, so only plain tasks get an undo
    val toggleTaskWithUndo: (Task) -> Unit = { task ->
        viewModel.toggleTaskCompletion(task)
        if (!task.isCompleted && !task.isRecurring) showUndo("Completed \"${task.title}\"") { viewModel.updateTask(task) }
    }
    val greeting = remember(currentHour, userName) {
        val nameDisplay = if (userName.isNotBlank()) ", $userName" else ""
        when (currentHour) {
            in 5..11 -> "Good Morning$nameDisplay"
            in 12..17 -> "Good Afternoon$nameDisplay"
            in 18..23 -> "Good Evening$nameDisplay"
            else -> "Good Night$nameDisplay"
        }
    }

    if (showWelcomeDialog) {
        var nameInput by rememberSaveable { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { welcomeDismissed = true },
            title = { DialogTitle("Welcome to Loom 👋") },
            text = {
                Column {
                    Text(
                        "What should we call you?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(shape = LoomFieldShape, 
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Your Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                DialogButton(onClick = { viewModel.saveUserName(nameInput.trim()); welcomeDismissed = true }, enabled = nameInput.isNotBlank()) {
                    Text("Get Started")
                }
            },
            dismissButton = { TextButton(onClick = { welcomeDismissed = true }) { Text("Later") } }
        )
    }

    if (showDashboardConfig) {
        com.example.loom.ui.home.components.CardOrderSheet(
            title = "Customize Home",
            order = cardOrder,
            hidden = hiddenHomeCards,
            label = { id ->
                if (id.startsWith("pinned_")) "Space card: " + (pinnedCards.find { "pinned_${it.second.id}" == id }?.second?.content?.ifBlank { null } ?: "Untitled")
                else HomeCardOrder.title(id)
            },
            onToggle = { id, visible -> viewModel.toggleHomeCardVisibility(id, visible) },
            onSaveOrder = { viewModel.saveHomeCardOrder(it) },
            onDismiss = { showDashboardConfig = false }
        )
    }

    if (showNutritionDialog) {
        com.example.loom.ui.food.LogMealDialog(logging = viewModel, onDismiss = { showNutritionDialog = false })
    }

    if (sectionToDelete != null) {
        AlertDialog(
            onDismissRequest = { sectionToDelete = null }, title = { DialogTitle("Delete section?") },
            text = { Text("\"${sectionToDelete?.name}\" will be deleted. Its tasks stay and move to \"Unsectioned\".") },
            confirmButton = {
                DialogButton(onClick = { viewModel.deleteTaskSection(sectionToDelete!!); sectionToDelete = null }, destructive = true) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { sectionToDelete = null }) { Text("Cancel") } }
        )
    }

    // While an edited task is still loading (e.g. after process death) wait instead of opening a blank "New Task"
    if (showTaskDialog && (taskToEditId == null || taskToEdit != null)) {
        CreateTaskDialog(
            sections = sections, tags = tags, initialTask = taskToEdit,
            initialReminder = taskToEdit?.let { viewModel.taskReminder(it.id) }, initialRule = taskToEdit?.let { viewModel.taskRule(it.id) },
            onDismiss = { showTaskDialog = false; taskToEditId = null },
            onSave = { newTask, reminder, rule ->
                if (taskToEdit != null) viewModel.saveEditedTask(taskToEdit!!, newTask, reminder, rule) else viewModel.addTask(newTask, reminder, rule)
                showTaskDialog = false; taskToEditId = null
            },
            onDelete = { taskToDelete ->
                viewModel.deleteTask(taskToDelete); showTaskDialog = false; taskToEditId = null
            },
            onAddSection = { name -> viewModel.addTaskSection(name) },
            onDeleteSection = { section -> viewModel.deleteTaskSection(section) },
            onAddTag = { name, color -> viewModel.addNoteTag(name, color) },
            onDeleteTag = { tag -> viewModel.deleteNoteTag(tag) }
        )
    }

    val festiveOn by viewModel.festive.collectAsStateWithLifecycle()
    val festiveSnowOn by viewModel.festiveSnow.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { LoomSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(greeting, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        // A Persian date is one right-to-left line
                        Text(
                            todayLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(textDirection = if (calendarSystem == "Jalali") TextDirection.Rtl else TextDirection.Content),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        // Today's birthdays (as on the laptop's Today card): yours first
                        if (birthdaysToday.mine) Text(
                            "🎉 Happy birthday!" + (birthdaysToday.myAge?.let { " You turn $it today." } ?: ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (birthdaysToday.others.isNotEmpty()) Text(
                            birthdaysToday.others.joinToString(" · ") { (name, age) -> "🎂 $name" + (age?.let { " turns $it" } ?: "") },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (profilePhoto.isNotBlank()) com.example.loom.ui.components.ProfileAvatar(profilePhoto, 40.dp, Modifier.padding(start = 8.dp).clip(CircleShape).clickable(onClickLabel = "Settings", onClick = onNavigateToSettings))
                    listOf(Triple(Icons.Default.Tune, "Customize Home") { showDashboardConfig = true }, Triple(Icons.Default.Settings, "Settings", onNavigateToSettings)).forEach { (icon, label, onClick) ->
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), modifier = Modifier.padding(start = 8.dp).size(40.dp)) {
                            IconButton(onClick = onClick) { Icon(icon, label, modifier = Modifier.size(20.dp)) }
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.primary,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
    ) { paddingValues ->

        val visiblePinnedCards = remember(pinnedCards, hiddenHomeCards) {
            pinnedCards.filter { (_, card) -> !hiddenHomeCards.contains("pinned_${card.id}") }
        }

        val isDashboardEmpty = cardOrder.all { it in hiddenHomeCards }

        if (isDashboardEmpty) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Dashboard,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Your dashboard is clear",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap the tune icon above to customize",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(paddingValues)
                    .padding(horizontal = 20.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {

                item(key = "week") {
                    com.example.loom.ui.habits.WeekStrip(habitsViewModel, jalali = calendarSystem == "Jalali", onOpenDay = onOpenDay)
                }

                // Cards in the user's order (Customize Home), skipping hidden ones
                cardOrder.filter { it !in hiddenHomeCards }.forEach { id ->
                    when (id) {
                        "Today" -> item(key = "today") {
                            com.example.loom.ui.habits.TodayTimelineCard(habitsViewModel, onToggleTask = toggleTaskWithUndo)
                        }
                        "Habits" -> item(key = "habits") {
                            com.example.loom.ui.habits.HabitsCard(habitsViewModel, onOpenHabits = onNavigateToHabits)
                        }
                        "Nutrition" -> item(key = "nutrition") {
                            // Collected here, not at the top, so a new meal only redraws this card
                            val todayRecord by viewModel.todayRecord.collectAsStateWithLifecycle()
                            val consumedList by viewModel.consumedFoods.collectAsStateWithLifecycle()
                            val targetCaloriesInt by viewModel.targetCalories.collectAsStateWithLifecycle()
                            val targetProteinInt by viewModel.targetProtein.collectAsStateWithLifecycle()
                            val targetCarbsInt by viewModel.targetCarbs.collectAsStateWithLifecycle()
                            val targetFatsInt by viewModel.targetFats.collectAsStateWithLifecycle()
                            NutritionLogCard(
                                todayRecord = todayRecord,
                                targetCaloriesInt = targetCaloriesInt,
                                targetProteinInt = targetProteinInt,
                                targetCarbsInt = targetCarbsInt,
                                targetFatsInt = targetFatsInt,
                                consumedList = consumedList,
                                viewModel = viewModel,
                                onLogMealClick = { showNutritionDialog = true },
                                onDeleteLog = { log -> viewModel.removeConsumedFoodLog(log); showUndo("Removed ${log.foodName}") { viewModel.restoreConsumedFoodLog(log) } }
                            )
                        }
                        "Hydration" -> item(key = "hydration") {
                            val todayRecord by viewModel.todayRecord.collectAsStateWithLifecycle()
                            val dailyGoal by viewModel.waterDailyGoal.collectAsStateWithLifecycle()
                            val defaultWaterIncrement by viewModel.defaultWaterIncrement.collectAsStateWithLifecycle()
                            HydrationCard(todayRecord = todayRecord, dailyGoal = dailyGoal, defaultWaterIncrement = defaultWaterIncrement, viewModel = viewModel)
                        }
                        "Skincare" -> item(key = "skincare") {
                            val pinnedRoutines by viewModel.pinnedSkincareRoutines.collectAsStateWithLifecycle()
                            val completedRoutines by viewModel.completedSkincareRoutines.collectAsStateWithLifecycle()
                            val completedSteps by viewModel.completedSkincareSteps.collectAsStateWithLifecycle()
                            SkincareRoutinesCard(pinnedRoutines = pinnedRoutines, completedRoutines = completedRoutines, completedSteps = completedSteps, viewModel = viewModel)
                        }
                        "Tasks" -> item(key = "tasks") {
                            TasksAndDeadlinesCard(
                                sections = sections,
                                allTasks = allTasks,
                                tags = tags,
                                isKanbanView = isKanbanView,
                                viewModel = viewModel,
                                onToggleKanban = { viewModel.setTasksKanban(!isKanbanView) },
                                onQuickAdd = { viewModel.addQuickTask(it) },
                                onToggleTask = toggleTaskWithUndo,
                                onDeleteTask = { task -> viewModel.deleteTask(task); showUndo("Deleted \"${task.title}\"") { viewModel.restoreTask(task) } },
                                onAddTask = { taskToEditId = null; showTaskDialog = true },
                                onEditTask = { taskToEditId = it.id; showTaskDialog = true },
                                onDeleteSection = { sectionToDelete = it }
                            )
                        }
                        else -> visiblePinnedCards.find { "pinned_${it.second.id}" == id }?.let { (space, card) ->
                            item(key = card.id) {
                                val allSpaces by viewModel.allSpaces.collectAsStateWithLifecycle()
                                PinnedCardWidget(
                                    space = space,
                                    cardBlock = card,
                                    allSpaces = allSpaces,
                                    tabName = "Home",
                                    onSaveCard = { viewModel.saveWidgetCard(space.id, it) },
                                    onDeleteCard = { viewModel.deleteWidgetCard(space.id, card.id) },
                                    onNavigateToSpace = onNavigateToSpace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    // Snow over Home in the festive look
    if (festiveOn && festiveSnowOn) com.example.loom.ui.components.FestiveSnow()
    if (festiveOn) com.example.loom.ui.components.FestiveLights(Modifier.align(Alignment.TopCenter).statusBarsPadding())
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CreateTaskDialog(
    sections: List<TaskSection>, tags: List<NoteTag>, initialTask: Task?,
    initialReminder: com.example.loom.data.tasks.TaskExtras.Reminder? = null, initialRule: com.example.loom.data.tasks.TaskExtras.Rule? = null,
    onDismiss: () -> Unit, onSave: (Task, com.example.loom.data.tasks.TaskExtras.Reminder?, com.example.loom.data.tasks.TaskExtras.Rule?) -> Unit, onDelete: (Task) -> Unit,
    onAddSection: (String) -> Unit, onDeleteSection: (TaskSection) -> Unit,
    onAddTag: (String, String) -> Unit, onDeleteTag: (NoteTag) -> Unit
) {
    var title by rememberSaveable { mutableStateOf(initialTask?.title ?: "") }
    var description by rememberSaveable { mutableStateOf(initialTask?.description ?: "") }
    // Everything here survives turning the phone
    var priority by rememberSaveable { mutableIntStateOf(initialTask?.priority ?: 1) }
    var selectedSectionId by rememberSaveable { mutableIntStateOf(initialTask?.sectionId ?: sections.firstOrNull()?.id ?: -1) }
    // Sections may still be loading when the dialog opens (e.g. from the quick-task shortcut)
    LaunchedEffect(sections) {
        if (initialTask == null && sections.isNotEmpty() && sections.none { it.id == selectedSectionId }) selectedSectionId = sections.first().id
    }
    var status by rememberSaveable { mutableStateOf(initialTask?.status ?: "TO DO") }

    val initialTags = remember { try { Json.decodeFromString<List<String>>(initialTask?.tagsJson ?: "[]") } catch (_: Exception) { emptyList() } }
    var selectedTags by rememberSaveable(saver = listSaver(save = { it.value.toList() }, restore = { mutableStateOf(it.toSet()) })) { mutableStateOf(initialTags.toSet()) }

    val initialSubtasks = remember { try { Json.decodeFromString<List<SubTask>>(initialTask?.subtasksJson ?: "[]") } catch (_: Exception) { emptyList() } }
    var subtasks by rememberSaveable(saver = Saver<MutableState<List<SubTask>>, String>(
        save = { Json.encodeToString(it.value) }, restore = { mutableStateOf(Json.decodeFromString(it)) }
    )) { mutableStateOf(initialSubtasks) }
    var newSubtaskText by rememberSaveable { mutableStateOf("") }

    var isRecurring by rememberSaveable { mutableStateOf(initialTask?.isRecurring ?: false) }
    val initialRecInterval = initialTask?.recurringInterval?.split(" ")?.getOrNull(1)?.takeIf { it != "DAILY" } ?: "DAYS"
    val initialRecCount = initialTask?.recurringInterval?.split(" ")?.getOrNull(0) ?: "1"

    var recurringType by rememberSaveable { mutableStateOf(initialRecInterval) }
    var recurringCount by rememberSaveable { mutableStateOf(initialRecCount) }

    // Weekdays for weekly tasks (1 = Monday … 7 = Sunday), stored after the interval: "1 WEEKS 1,3,5"
    var selectedDays by rememberSaveable(saver = listSaver(save = { it.value.toList() }, restore = { mutableStateOf(it.toSet()) })) { mutableStateOf(com.example.loom.util.Recurrence.weekdays(initialTask?.recurringInterval ?: "")) }
    var confirmDelete by remember { mutableStateOf(false) }
    // A due time and a reminder, and extra repeat rules (kept on this phone, as on the laptop)
    var dueTime by rememberSaveable { mutableStateOf(initialReminder?.time ?: "") }
    var remindBefore by rememberSaveable { mutableIntStateOf(initialReminder?.before ?: -1) }
    var showTimePicker by remember { mutableStateOf(false) }
    var useNth by rememberSaveable { mutableStateOf(initialRule?.nth != null) }
    var nthN by rememberSaveable { mutableIntStateOf(initialRule?.nth?.getOrNull(0) ?: 1) }
    var nthDay by rememberSaveable { mutableIntStateOf(initialRule?.nth?.getOrNull(1) ?: 1) }
    var ruleAfter by rememberSaveable { mutableStateOf(initialRule?.after ?: false) }
    var ruleUntil by rememberSaveable { mutableStateOf(initialRule?.until ?: "") }
    var pickUntil by remember { mutableStateOf(false) }
    if (showTimePicker) {
        val (h0, m0) = (dueTime.ifBlank { "09:00" }).split(":").map { it.toIntOrNull() ?: 0 }.let { (it.getOrNull(0) ?: 9) to (it.getOrNull(1) ?: 0) }
        val state = rememberTimePickerState(initialHour = h0, initialMinute = m0, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            text = { TimePicker(state = state) },
            confirmButton = { TextButton(onClick = { dueTime = "%02d:%02d".format(state.hour, state.minute); if (remindBefore < 0) remindBefore = 0; showTimePicker = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { dueTime = ""; showTimePicker = false }) { Text("No time") } }
        )
    }
    if (pickUntil) {
        val state = rememberDatePickerState(initialSelectedDateMillis = runCatching { java.time.LocalDate.parse(ruleUntil).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull())
        DatePickerDialog(
            onDismissRequest = { pickUntil = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { ruleUntil = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString() }; pickUntil = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { ruleUntil = ""; pickUntil = false }) { Text("No end") } }
        ) { DatePicker(state = state) }
    }

    if (confirmDelete && initialTask != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false }, title = { DialogTitle("Delete task?") },
            text = { Text("\"${initialTask.title}\" will be deleted.") },
            confirmButton = { DialogButton(onClick = { confirmDelete = false; onDelete(initialTask) }, destructive = true) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }

    var deadlineStr by rememberSaveable { mutableStateOf(initialTask?.targetDate ?: "") }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }

    var showNewSectionDialog by rememberSaveable { mutableStateOf(false) }
    var showNewTagDialog by rememberSaveable { mutableStateOf(false) }
    var tagToDelete by remember { mutableStateOf<NoteTag?>(null) }
    var dialogSectionToDelete by remember { mutableStateOf<TaskSection?>(null) }

    if (showNewSectionDialog) {
        var newSecName by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewSectionDialog = false }, title = { DialogTitle("New Section") },
            text = { OutlinedTextField(shape = LoomFieldShape, value = newSecName, onValueChange = { newSecName = it }, label = { Text("Section name") }, singleLine = true) },
            confirmButton = { DialogButton(onClick = { onAddSection(newSecName.trim()); showNewSectionDialog = false }, enabled = newSecName.isNotBlank()) { Text("Add") } },
            dismissButton = { TextButton(onClick = { showNewSectionDialog = false }) { Text("Cancel") } }
        )
    }

    if (dialogSectionToDelete != null) {
        AlertDialog(
            onDismissRequest = { dialogSectionToDelete = null }, title = { DialogTitle("Delete section?") },
            text = { Text("\"${dialogSectionToDelete?.name}\" will be deleted. Its tasks stay and move to \"Unsectioned\".") },
            confirmButton = { DialogButton(destructive = true, onClick = {
                onDeleteSection(dialogSectionToDelete!!)
                if (selectedSectionId == dialogSectionToDelete!!.id) {
                    selectedSectionId = sections.firstOrNull { it.id != selectedSectionId }?.id ?: 1
                }
                dialogSectionToDelete = null
            }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { dialogSectionToDelete = null }) { Text("Cancel") } }
        )
    }

    if (tagToDelete != null) {
        AlertDialog(
            onDismissRequest = { tagToDelete = null }, title = { DialogTitle("Delete tag?") },
            text = { Text("\"${tagToDelete?.name}\" will be removed from the tag list.") },
            confirmButton = { DialogButton(onClick = { onDeleteTag(tagToDelete!!); selectedTags = selectedTags - tagToDelete!!.name; tagToDelete = null }, destructive = true) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { tagToDelete = null }) { Text("Cancel") } }
        )
    }

    if (showNewTagDialog) {
        var newTagName by rememberSaveable { mutableStateOf("") }
        var hue by remember { mutableFloatStateOf(210f) }
        var saturation by remember { mutableFloatStateOf(0.9f) }
        var value by remember { mutableFloatStateOf(0.9f) }

        val dynamicColor = Color.hsv(hue, saturation, value)
        val hexString = String.format("#%02X%02X%02X", (dynamicColor.red * 255).toInt(), (dynamicColor.green * 255).toInt(), (dynamicColor.blue * 255).toInt())

        AlertDialog(
            onDismissRequest = { showNewTagDialog = false }, title = { DialogTitle("New Tag") },
            text = {
                Column {
                    OutlinedTextField(shape = LoomFieldShape, value = newTagName, onValueChange = { newTagName = it }, label = { Text("Tag Name") }, singleLine = true)
                    Spacer(modifier = Modifier.height(16.dp))

                    Box(modifier = Modifier.fillMaxWidth().height(100.dp).clip(RoundedCornerShape(8.dp)).background(Color.hsv(hue, 1f, 1f))
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                saturation = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                value = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                            }
                        }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRect(brush = Brush.horizontalGradient(colors = listOf(Color.White, Color.Transparent)))
                            drawRect(brush = Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Black)))
                            drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(saturation * size.width, (1f - value) * size.height), style = Stroke(width = 2.dp.toPx()))
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Canvas(modifier = Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(50))
                        .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume(); hue = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f } }
                    ) {
                        drawRect(brush = Brush.horizontalGradient(colors = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                        drawCircle(color = Color.White, radius = 12.dp.toPx(), center = Offset((hue / 360f) * size.width, size.height / 2), style = Stroke(width = 3.dp.toPx()))
                    }
                }
            },
            confirmButton = { DialogButton(onClick = { onAddTag(newTagName.trim(), hexString); showNewTagDialog = false }, enabled = newTagName.isNotBlank()) { Text("Create") } },
            dismissButton = { TextButton(onClick = { showNewTagDialog = false }) { Text("Cancel") } }
        )
    }

    if (showDatePicker) {
        // The picker works in UTC midnights; "today" is the app's logical day, not the UTC date
        val currentUtcDateMillis = remember {
            com.example.loom.util.DateUtils.getLogicalToday().atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(
            // Open on the current deadline instead of today
            initialSelectedDateMillis = runCatching {
                java.time.LocalDate.parse(deadlineStr).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
            }.getOrNull(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis >= currentUtcDateMillis
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                DialogButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        deadlineStr = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
                    }
                    showDatePicker = false
                }, enabled = datePickerState.selectedDateMillis != null) { Text("OK") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { deadlineStr = ""; showDatePicker = false }) { Text("Clear date") }
                    TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val greenChipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
        selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimary
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle(if (initialTask == null) "New Task" else "Edit Task") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item { OutlinedTextField(shape = LoomFieldShape, value = title, onValueChange = { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                item { OutlinedTextField(shape = LoomFieldShape, value = description, onValueChange = { description = it }, label = { Text("Details (Optional)") }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 4) }

                item {
                    Text("Subtasks:", style = MaterialTheme.typography.labelMedium)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        subtasks.forEachIndexed { index, subtask ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(if (subtask.isCompleted) Icons.Outlined.CheckCircle else Icons.Outlined.Circle, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(subtask.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                IconButton(onClick = { subtasks = subtasks.filterIndexed { i, _ -> i != index } }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Close, "Remove Subtask", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(shape = LoomFieldShape, 
                                value = newSubtaskText,
                                onValueChange = { newSubtaskText = it },
                                placeholder = { Text("New subtask...") },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(onClick = {
                                if (newSubtaskText.isNotBlank()) {
                                    subtasks = subtasks + SubTask(id = UUID.randomUUID().toString(), title = newSubtaskText)
                                    newSubtaskText = ""
                                }
                            }) {
                                Icon(Icons.Default.Add, "Add Subtask", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                item {
                    Text("Deadline:", style = MaterialTheme.typography.labelMedium)
                    OutlinedButton(onClick = { showDatePicker = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.CalendarToday, null, modifier = Modifier.size(18.dp)); Spacer(modifier = Modifier.width(8.dp))
                        Text(if (deadlineStr.isBlank()) "No Deadline" else com.example.loom.ui.home.components.shortDateLabel(deadlineStr))
                    }
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Section:", style = MaterialTheme.typography.labelMedium)
                        TextButton(onClick = { showNewSectionDialog = true }) { Text("+ Add") }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(sections, key = { it.id }) { sec ->
                            Surface(
                                modifier = Modifier
                                    .combinedClickable(
                                        onClick = { selectedSectionId = sec.id },
                                        onLongClick = { dialogSectionToDelete = sec }
                                    )
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(
                                        width = if (selectedSectionId == sec.id) 2.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(8.dp)
                                    ),
                                color = if (selectedSectionId == sec.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            ) {
                                Text(
                                    text = sec.name,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selectedSectionId == sec.id) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    Text("Priority (1-5):", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        (1..5).forEach { lvl ->
                            val pColor = when(lvl) { 1->Color(0xFF4CAF50); 2->Color(0xFF8BC34A); 3->Color(0xFFFFEB3B); 4->Color(0xFFFF9800); 5->Color(0xFFF44336); else->MaterialTheme.colorScheme.onSurfaceVariant }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(pColor.copy(alpha = if (priority == lvl) 1f else 0.3f))
                                    .then(if (priority == lvl) Modifier.border(2.dp, MaterialTheme.colorScheme.onBackground, CircleShape) else Modifier)
                                    .clickable { priority = lvl },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("$lvl", color = if (priority == lvl) (if (pColor.luminance() > 0.5f) Color.Black else Color.White) else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = isRecurring, onCheckedChange = { isRecurring = it })
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Make Recurring")
                    }
                    if (isRecurring) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                            Text("Repeat every ", style = MaterialTheme.typography.bodyMedium)
                            OutlinedTextField(shape = LoomFieldShape, 
                                value = recurringCount,
                                onValueChange = { recurringCount = it.filter(Char::isDigit).take(3) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.width(60.dp).height(48.dp),
                                textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                            listOf("DAYS", "WEEKS", "MONTHS").forEach { interval ->
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { recurringType = interval },
                                    color = if (recurringType == interval) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                ) {
                                    Text(
                                        text = interval,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (recurringType == interval) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (recurringType == "MONTHS") {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                                Checkbox(checked = useNth, onCheckedChange = { useNth = it })
                                Text("On the ", style = MaterialTheme.typography.bodyMedium)
                                var nMenu by remember { mutableStateOf(false) }
                                var dMenu by remember { mutableStateOf(false) }
                                val ords = listOf(1 to "1st", 2 to "2nd", 3 to "3rd", 4 to "4th", 5 to "last")
                                val days = listOf(1 to "Monday", 2 to "Tuesday", 3 to "Wednesday", 4 to "Thursday", 5 to "Friday", 6 to "Saturday", 7 to "Sunday")
                                Box {
                                    TextButton(enabled = useNth, onClick = { nMenu = true }) { Text(ords.first { it.first == nthN }.second) }
                                    DropdownMenu(expanded = nMenu, onDismissRequest = { nMenu = false }) { ords.forEach { (n, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { nthN = n; nMenu = false }) } }
                                }
                                Box {
                                    TextButton(enabled = useNth, onClick = { dMenu = true }) { Text(days.first { it.first == nthDay }.second) }
                                    DropdownMenu(expanded = dMenu, onDismissRequest = { dMenu = false }) { days.forEach { (n, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { nthDay = n; dMenu = false }) } }
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = ruleAfter, onCheckedChange = { ruleAfter = it })
                            Text("Count from when it's finished", style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = ruleUntil.isNotBlank(), onCheckedChange = { on -> if (on) pickUntil = true else ruleUntil = "" })
                            Text(if (ruleUntil.isBlank()) "Stop repeating after a date" else "Stop repeating after ${com.example.loom.ui.home.components.shortDateLabel(ruleUntil)}", style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.clickable { pickUntil = true })
                        }
                        if (recurringType == "WEEKS") {
                            Text("On (none = same weekday)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                            val daysOfWeek = listOf("M", "T", "W", "T", "F", "S", "S")
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                daysOfWeek.forEachIndexed { index, day ->
                                    val dayId = index + 1
                                    val isSelected = selectedDays.contains(dayId)
                                    Box(
                                        modifier = Modifier.size(32.dp).clip(CircleShape).background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant).clickable {
                                            selectedDays = if (isSelected) selectedDays - dayId else selectedDays + dayId
                                        },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(day, color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    // A due time and a reminder need a deadline day
                    Text("Due time & reminder", style = MaterialTheme.typography.labelMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(enabled = deadlineStr.isNotBlank(), onClick = { showTimePicker = true }, label = { Text(if (dueTime.isBlank()) "Set time" else "Due at $dueTime") })
                        var rMenu by remember { mutableStateOf(false) }
                        Box {
                            AssistChip(enabled = deadlineStr.isNotBlank(), onClick = { rMenu = true }, label = {
                                Text(if (remindBefore < 0) "No reminder" else com.example.loom.data.tasks.TaskExtras.REMIND_CHOICES.firstOrNull { it.first == remindBefore }?.second ?: "Reminder")
                            })
                            DropdownMenu(expanded = rMenu, onDismissRequest = { rMenu = false }) {
                                DropdownMenuItem(text = { Text("No reminder") }, onClick = { remindBefore = -1; rMenu = false })
                                com.example.loom.data.tasks.TaskExtras.REMIND_CHOICES.forEach { (m, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { remindBefore = m; rMenu = false }) }
                            }
                        }
                    }
                    if (deadlineStr.isBlank()) Text("Pick a deadline first", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else if (remindBefore >= 0 && dueTime.isBlank()) Text("Reminds at 09:00 unless you set a time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                item {
                    Text("Status:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("TO DO", "IN PROGRESS", "DONE").forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) }, colors = greenChipColors)
                        }
                    }
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Tags:", style = MaterialTheme.typography.labelMedium)
                        TextButton(onClick = { showNewTagDialog = true }) { Text("+ Add") }
                    }
                    if (tags.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(tags, key = { it.name }) { tag ->
                                val tagColor = try { Color(tag.colorHex.toColorInt()) } catch (_: Exception) { MaterialTheme.colorScheme.primary }
                                Surface(
                                    modifier = Modifier.combinedClickable(
                                        onClick = { selectedTags = if (selectedTags.contains(tag.name)) selectedTags - tag.name else selectedTags + tag.name },
                                        onLongClick = { tagToDelete = tag }
                                    ).clip(RoundedCornerShape(8.dp)).border(if (selectedTags.contains(tag.name)) 2.dp else 0.dp, tagColor, RoundedCornerShape(8.dp)),
                                    color = tagColor.copy(alpha = 0.3f),
                                ) {
                                    Text(tag.name, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            DialogActions(onCancel = onDismiss, onDelete = if (initialTask != null) ({ confirmDelete = true }) else null) {
                DialogButton(enabled = title.isNotBlank(), onClick = {
                    if (title.isNotBlank()) {
                        val safeCount = recurringCount.toIntOrNull()?.coerceAtLeast(1) ?: 1
                        val weekdays = if (recurringType == "WEEKS" && selectedDays.isNotEmpty()) " " + selectedDays.sorted().joinToString(",") else ""
                        val finalIntervalString = if (isRecurring) "$safeCount $recurringType$weekdays" else "NONE"
                        // Re-saving an already-done task must keep its original completion time
                        val completionTime = if (status == "DONE") {
                            initialTask?.completionDateMillis?.takeIf { initialTask.isCompleted && it > 0 } ?: System.currentTimeMillis()
                        } else 0L

                        val task = Task(
                            id = initialTask?.id ?: 0, title = title, description = description, priority = priority,
                            sectionId = selectedSectionId, status = status, isCompleted = status == "DONE",
                            targetDate = deadlineStr,
                            tagsJson = Json.encodeToString(selectedTags.toList()),
                            subtasksJson = Json.encodeToString(subtasks),
                            isRecurring = isRecurring, recurringInterval = finalIntervalString,
                            completionDateMillis = completionTime
                        )
                        val reminder = if (remindBefore >= 0 && deadlineStr.isNotBlank()) com.example.loom.data.tasks.TaskExtras.Reminder(dueTime, remindBefore) else null
                        val rule = if (isRecurring) com.example.loom.data.tasks.TaskExtras.Rule(
                            nth = if (recurringType == "MONTHS" && useNth) listOf(nthN, nthDay) else null, after = ruleAfter, until = ruleUntil.ifBlank { null }
                        ).takeIf { !it.isEmpty } else null
                        onSave(task.copy(title = title.trim()), reminder, rule)
                    }
                }) { Text("Save") }
            }
        }
    )
}

@Composable
fun PinnedCardWidget(
    space: SandboxSpace,
    cardBlock: SandboxBlock,
    allSpaces: List<SandboxSpace>,
    tabName: String = "Home",
    onSaveCard: (SandboxBlock) -> Unit,
    onDeleteCard: () -> Unit,
    onNavigateToSpace: (String) -> Unit
) {
    val focusRequesters = remember { mutableStateMapOf<String, FocusRequester>() }
    val recentTableColors = remember { mutableStateListOf<Color>() }
    var focusedBlockId by remember { mutableStateOf<String?>(null) }

    var localCard by remember {
        mutableStateOf(prepareBlocksForUI(listOf(cardBlock)).first())
    }

    LaunchedEffect(space.updatedAt) {
        val freshCardBlock = findPinnedCards(space.blocks, tabName).find { it.id == cardBlock.id }

        if (freshCardBlock != null) {
            if (focusedBlockId == null || localCard.isLocked != freshCardBlock.isLocked) {
                localCard = prepareBlocksForUI(listOf(freshCardBlock)).first()
                if (freshCardBlock.isLocked) {
                    focusedBlockId = null
                }
            }
        }
    }

    BlockRenderer(
        block = localCard,
        numberIndex = 1,
        allSpaces = allSpaces,
        currentSpaceId = space.id,
        recentTableColors = recentTableColors,
        focusRequesters = focusRequesters,
        focusTargetId = focusedBlockId,
        allBlocks = listOf(localCard),
        isWidgetMode = true,
        isReadOnly = localCard.isLocked,
        onScrollToBlock = {},
        onMove = {},
        onFocusRequest = { focusedBlockId = it },
        onScrollToTop = {},
        onNavigateToSpace = onNavigateToSpace,
        onCreateLinkedSpace = { UUID.randomUUID().toString() },
        onUpdate = { updatedCard ->
            localCard = updatedCard
            onSaveCard(updatedCard)
        },
        onSplitBlock = { _, _, _ -> },
        onDeleteBlock = { _, deleteEntirely -> if (deleteEntirely) onDeleteCard() }
    )
}