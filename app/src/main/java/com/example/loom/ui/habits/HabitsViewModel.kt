package com.example.loom.ui.habits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.loom.data.local.dao.HabitDao
import com.example.loom.data.local.dao.TrackerDao
import com.example.loom.data.local.entity.Habit
import com.example.loom.data.local.entity.SkincareRoutine
import com.example.loom.data.local.entity.Task
import com.example.loom.data.local.preferences.UserPreferences
import com.example.loom.data.repository.TrackerRepository
import com.example.loom.data.repository.addJsonIds
import com.example.loom.data.repository.decodeList
import com.example.loom.data.repository.removeJsonIds
import com.example.loom.data.repository.toggleJsonId
import com.example.loom.ui.health.SupplementItem
import com.example.loom.ui.health.isScheduledOn
import com.example.loom.util.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/** One day of the Home week strip: habits done out of those scheduled. */
data class DayProgress(val date: LocalDate, val done: Int, val total: Int, val isToday: Boolean)

/** Time-of-day sections of the Today timeline, in order. */
enum class DaySlot(val label: String) { MORNING("Morning"), AFTERNOON("Afternoon"), EVENING("Evening"), ANYTIME("Anytime") }

sealed interface TimelineAction {
    data class ToggleHabit(val habitId: Int) : TimelineAction
    data class ToggleTask(val task: Task) : TimelineAction
    data class ToggleSupplement(val id: String) : TimelineAction
    data class ToggleSkincare(val routineName: String, val products: List<String>) : TimelineAction
    data object None : TimelineAction
}

data class TimelineItem(
    val key: String,
    val slot: DaySlot,
    val emoji: String,
    val title: String,
    val subtitle: String = "",
    val done: Boolean = false,
    val action: TimelineAction = TimelineAction.None
)

@HiltViewModel
class HabitsViewModel @Inject constructor(
    private val habitDao: HabitDao,
    private val trackerDao: TrackerDao,
    private val repository: TrackerRepository,
    private val userPreferences: UserPreferences
) : ViewModel() {

    /** First day of the week and whether Persian names are used (Settings ▸ Date & Time). */
    val weekSetup: kotlinx.coroutines.flow.StateFlow<Pair<java.time.DayOfWeek, Boolean>> = kotlinx.coroutines.flow.combine(
        userPreferences.weekStartFlow, userPreferences.calendarSystemFlow
    ) { start, system -> (runCatching { java.time.DayOfWeek.valueOf(start) }.getOrDefault(java.time.DayOfWeek.SATURDAY)) to (system == "Jalali") }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000), java.time.DayOfWeek.SATURDAY to false)

    private val todayFlow = DateUtils.todayDateIdFlow.map { LocalDate.parse(it) }

    private val minuteTicker = flow { while (true) { emit(Unit); delay(60_000) } }

    // Checks for the last year are enough for streaks (capped at 365 days) and the 12-week heat-map
    @OptIn(ExperimentalCoroutinesApi::class)
    private val recentChecks = todayFlow.flatMapLatest { today ->
        habitDao.observeChecksBetween(today.minusDays(366).toString(), today.toString())
    }.map { checks -> checks.groupBy({ it.habitId }, { it.dateId }).mapValues { it.value.toSet() } }

    val habits: StateFlow<List<Habit>> = habitDao.observeHabits()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val todayHabits: StateFlow<List<HabitToday>> = combine(habits, recentChecks, todayFlow) { list, checks, today ->
        HabitMath.today(list, checks, today)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val weekStart = userPreferences.weekStartFlow.map { runCatching { DayOfWeek.valueOf(it) }.getOrDefault(DayOfWeek.MONDAY) }

    val habitStats: StateFlow<List<HabitStats>> = combine(habits, recentChecks, todayFlow, weekStart) { list, checks, today, start ->
        list.map { HabitMath.stats(it, checks[it.id].orEmpty(), today, start) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The current week (from the week-start setting) with each day's habit completion. */
    val week: StateFlow<List<DayProgress>> = combine(habits, recentChecks, todayFlow, weekStart) { list, checks, today, start ->
        val first = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(start))
        val active = list.filter { !it.archived }
        (0L..6L).map { offset ->
            val day = first.plusDays(offset)
            val statuses = active.mapNotNull { HabitMath.status(it, day, checks[it.id].orEmpty()) }
            DayProgress(day, statuses.count { it }, statuses.size, day == today)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Everything for today in one list: habits, due tasks, supplements, skincare and fasting. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val timeline: StateFlow<List<TimelineItem>> = combine(
        todayHabits,
        DateUtils.todayDateIdFlow.flatMapLatest { trackerDao.observeTodayTasks(it, DateUtils.logicalDayStartMillis()) },
        repository.getTodayRecord(),
        // Same routines as the Skincare card: the ones pinned to Home
        combine(userPreferences.supplementsRosterFlow, repository.getPinnedSkincareRoutines()) { roster, routines -> roster to routines },
        // The minute ticker lets the fast show as done once its goal passes
        combine(userPreferences.isFastingFlow, userPreferences.fastingStartTimeFlow, userPreferences.fastingGoalHoursFlow, minuteTicker) { on, start, goal, _ -> Triple(on, start, goal) }
    ) { habitsToday, dueTasks, record, (rosterJson, routines), fasting ->
        val today = DateUtils.getLogicalToday()
        val items = mutableListOf<TimelineItem>()

        habitsToday.forEach { h ->
            items += TimelineItem(
                key = "habit-${h.habit.id}", slot = slotFor(h.habit.timeOfDay), emoji = h.habit.emoji, title = h.habit.name,
                subtitle = if (h.streak.current > 0) "🔥 ${h.streak.current}" else "", done = h.done,
                action = TimelineAction.ToggleHabit(h.habit.id)
            )
        }

        val completedSupplements = decodeList<String>(record?.completedSupplementsJson)
        decodeList<SupplementItem>(rosterJson).filter { it.isScheduledOn(today) }.forEach { s ->
            items += TimelineItem(
                key = "supp-${s.id}", slot = slotFor(s.timeOfUse), emoji = "ui:pill", title = s.name, subtitle = s.dosage,
                done = s.id in completedSupplements, action = TimelineAction.ToggleSupplement(s.id)
            )
        }

        val completedRoutines = decodeList<String>(record?.completedSkincareRoutinesJson)
        val completedSteps = decodeList<String>(record?.completedSkincareStepsJson).toSet()
        routines.forEach { r ->
            val products = skincareProductNames(r.productsJson)
            // Done means every step is ticked, exactly as in the Skincare card
            val done = if (products.isEmpty()) r.name in completedRoutines else products.all { "${r.name}_$it" in completedSteps }
            items += TimelineItem(
                key = "skin-${r.id}", slot = skincareSlot(r), emoji = "ui:lotion-outline", title = r.name,
                subtitle = if (products.isEmpty()) "" else "${products.count { "${r.name}_$it" in completedSteps }}/${products.size} steps",
                done = done, action = TimelineAction.ToggleSkincare(r.name, products)
            )
        }

        dueTasks.forEach { t ->
            items += TimelineItem(
                key = "task-${t.id}", slot = DaySlot.ANYTIME, emoji = "ui:pin-outline", title = t.title,
                subtitle = if (t.targetDate < today.toString()) "Overdue · ${com.example.loom.ui.home.components.shortDateLabel(t.targetDate)}" else "Due today",
                done = t.isCompleted, action = TimelineAction.ToggleTask(t)
            )
        }

        val (fastingOn, start, goal) = fasting
        if (fastingOn && start > 0) {
            val end = com.example.loom.ui.home.components.formatClock(start + goal * 3_600_000L)
            items += TimelineItem(key = "fasting", slot = DaySlot.ANYTIME, emoji = "ui:timer-sand", title = "Fasting", subtitle = "${goal}h goal · ends $end",
                done = System.currentTimeMillis() >= start + goal * 3_600_000L)
        }

        // Fixed order within each part of the day, so rows don't jump when ticked
        items.sortedBy { it.slot.ordinal }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Actions ---

    fun toggleHabit(habitId: Int) = viewModelScope.launch { habitDao.toggleCheck(habitId, DateUtils.getTodayDateId()) }
    /** Ticks or unticks a habit on any day (a forgotten one, from its 12-week grid) */
    fun toggleHabitOn(habitId: Int, day: LocalDate) = viewModelScope.launch { if (!day.isAfter(DateUtils.getLogicalToday())) habitDao.toggleCheck(habitId, day.toString()) }

    /** Tasks are completed through [onToggleTask] (HomeViewModel handles recurring tasks). */
    fun perform(action: TimelineAction, onToggleTask: (Task) -> Unit) {
        when (action) {
            is TimelineAction.ToggleHabit -> toggleHabit(action.habitId)
            is TimelineAction.ToggleTask -> onToggleTask(action.task)
            is TimelineAction.ToggleSupplement -> viewModelScope.launch {
                repository.editRecord { it.copy(completedSupplementsJson = toggleJsonId(it.completedSupplementsJson, action.id)) }
            }
            is TimelineAction.ToggleSkincare -> viewModelScope.launch {
                // Ticks (or clears) the routine and all of its steps together, like Health's log/remove
                val name = listOf(action.routineName)
                val steps = action.products.map { "${action.routineName}_$it" }
                repository.editRecord {
                    val doneSteps = decodeList<String>(it.completedSkincareStepsJson)
                    val done = if (steps.isEmpty()) action.routineName in decodeList<String>(it.completedSkincareRoutinesJson) else steps.all { s -> s in doneSteps }
                    if (done) it.copy(completedSkincareRoutinesJson = removeJsonIds(it.completedSkincareRoutinesJson, name), completedSkincareStepsJson = removeJsonIds(it.completedSkincareStepsJson, steps))
                    else it.copy(completedSkincareRoutinesJson = addJsonIds(it.completedSkincareRoutinesJson, name), completedSkincareStepsJson = addJsonIds(it.completedSkincareStepsJson, steps))
                }
            }
            TimelineAction.None -> Unit
        }
    }

    private val links get() = repository.habitLinks

    /** Habit id -> what completes it automatically */
    val habitLinks: StateFlow<Map<Int, com.example.loom.data.habits.HabitLinks.Kind>> = (links?.linksFlow ?: kotlinx.coroutines.flow.flowOf(emptyMap()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Your own areas (prefs "habit_areas", at first Sleep/Body/Work/Mind), plus any a habit still uses */
    val areas: StateFlow<List<String>> = combine(userPreferences.stringFlow(AREAS_KEY, ""), habits) { json, list ->
        val mine = HabitAreas.parse(json)
        mine + list.map { it.area }.filter { it.isNotBlank() && it !in mine }.distinct()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Habit.AREAS)

    fun saveHabit(habit: Habit, link: com.example.loom.data.habits.HabitLinks.Kind? = habitLinks.value[habit.id]) = viewModelScope.launch {
        val toSave = if (habit.id == 0) habit.copy(orderIndex = habitDao.nextOrderIndex(), createdAt = System.currentTimeMillis()) else habit
        val rowId = habitDao.upsertHabit(toSave)
        val id = if (toSave.id != 0) toSave.id else rowId.toInt()
        if (id > 0) links?.setLink(id, link, DateUtils.getTodayDateId())
    }

    fun addArea(name: String) = viewModelScope.launch {
        val clean = name.trim(); if (clean.isEmpty()) return@launch
        val now = areas.value
        if (clean !in now) userPreferences.setString(AREAS_KEY, HabitAreas.encode(now + clean))
    }
    /** Renames an area in the list and on every habit in it */
    fun renameArea(from: String, to: String) = viewModelScope.launch {
        val clean = to.trim(); if (clean.isEmpty() || clean == from) return@launch
        userPreferences.setString(AREAS_KEY, HabitAreas.encode(areas.value.map { if (it == from) clean else it }.distinct()))
        habits.value.filter { it.area == from }.takeIf { it.isNotEmpty() }?.let { habitDao.updateHabits(it.map { h -> h.copy(area = clean) }) }
    }
    /** Takes an area off the list and off its habits (they keep everything else) */
    fun deleteArea(name: String) = viewModelScope.launch {
        userPreferences.setString(AREAS_KEY, HabitAreas.encode(areas.value - name))
        habits.value.filter { it.area == name }.takeIf { it.isNotEmpty() }?.let { habitDao.updateHabits(it.map { h -> h.copy(area = "") }) }
    }

    fun setArchived(habit: Habit, archived: Boolean) = viewModelScope.launch { habitDao.upsertHabit(habit.copy(archived = archived)) }

    fun deleteHabit(habit: Habit) = viewModelScope.launch { habitDao.deleteHabit(habit); links?.forget(habit.id) }

    /** Moves a habit up (-1) or down (+1) among the active habits. */
    fun move(habit: Habit, direction: Int) = viewModelScope.launch {
        val active = habits.value.filter { !it.archived }.toMutableList()
        val index = active.indexOfFirst { it.id == habit.id }
        val target = index + direction
        if (index == -1 || target !in active.indices) return@launch
        active.add(target, active.removeAt(index))
        habitDao.updateHabits(active.mapIndexed { i, h -> h.copy(orderIndex = i) })
    }

    private fun slotFor(timeOfDay: String) = when (timeOfDay) {
        Habit.TIME_MORNING -> DaySlot.MORNING
        Habit.TIME_AFTERNOON -> DaySlot.AFTERNOON
        Habit.TIME_EVENING, "Before Bed" -> DaySlot.EVENING
        else -> DaySlot.ANYTIME
    }

    private fun skincareProductNames(json: String): List<String> =
        runCatching { kotlinx.serialization.json.Json.decodeFromString<List<com.example.loom.data.local.entity.SkincareProduct>>(json).map { it.name } }
            .recoverCatching { kotlinx.serialization.json.Json.decodeFromString<List<String>>(json) } // older routines stored plain names
            .getOrDefault(emptyList())

    private fun skincareSlot(routine: SkincareRoutine): DaySlot {
        // Same naming hints as the skincare reminder: "AM"/"Morning"/☀ vs "PM"/"Night"/"Evening"/🌙
        val name = routine.name.lowercase()
        val words = name.split(Regex("[^\\p{L}\\p{N}]+"))
        return when {
            "am" in words || "morning" in name || "☀" in name -> DaySlot.MORNING
            "pm" in words || "night" in name || "evening" in name || "🌙" in name -> DaySlot.EVENING
            else -> DaySlot.ANYTIME
        }
    }
}

private const val AREAS_KEY = "habit_areas"

/** The habit areas list as the laptop stores it: a JSON list of names */
object HabitAreas {
    fun parse(json: String): List<String> = if (json.isBlank()) Habit.AREAS else runCatching {
        kotlinx.serialization.json.Json.decodeFromString<List<String>>(json)
    }.getOrDefault(Habit.AREAS)
    fun encode(list: List<String>): String = kotlinx.serialization.json.Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(kotlinx.serialization.serializer<String>()), list)
}
