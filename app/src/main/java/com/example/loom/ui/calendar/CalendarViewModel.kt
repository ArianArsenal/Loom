package com.example.loom.ui.calendar

import com.example.loom.ui.health.isScheduledOn
import com.example.loom.util.TextPatterns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.loom.data.local.entity.*
import com.example.loom.data.local.preferences.UserPreferences
import com.example.loom.data.repository.TrackerRepository
import com.example.loom.data.repository.toggleJsonId
import com.example.loom.ui.health.SupplementItem
import com.example.loom.ui.health.WorkoutSets
import com.example.loom.util.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview // --- FIX: Added FlowPreview import ---
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds // --- FIX: Added duration extension ---
import javax.inject.Inject

data class DailySnapshot(
    val record: DailyRecord?,
    val tasks: List<Task>,
    val exercises: List<Exercise>
)

data class MonthlyAnalytics(
    val averageSleep: Float = 0f,
    val workoutDays: Int = 0,
    val averageCalories: Int = 0,
    val tasksCompleted: Int = 0,
    val totalTasks: Int = 0
)

@HiltViewModel
class CalendarViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val birthdayDao: com.example.loom.data.local.dao.BirthdayDao,
    private val foodShortcuts: com.example.loom.data.food.FoodShortcuts,
    private val foodLogger: com.example.loom.data.food.FoodLogger,
    private val repository: TrackerRepository,
    private val userPreferences: UserPreferences
) : ViewModel() {

    // --- Visible month: Gregorian or Jalali (a Jalali month spans two Gregorian months) ---
    private val monthOffset = MutableStateFlow(0)
    val calendarSystem: StateFlow<String> = userPreferences.calendarSystemFlow.stateIn(viewModelScope, SharingStarted.Eagerly, "Gregorian")
    val weekStart: StateFlow<java.time.DayOfWeek> = userPreferences.weekStartFlow
        .map { runCatching { java.time.DayOfWeek.valueOf(it) }.getOrDefault(java.time.DayOfWeek.SUNDAY) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, java.time.DayOfWeek.SUNDAY)

    val visibleMonth: StateFlow<VisibleMonth> = combine(monthOffset, calendarSystem) { offset, system ->
        VisibleMonth.of(DateUtils.getLogicalToday(), offset, system == "Jalali")
    }.stateIn(viewModelScope, SharingStarted.Eagerly, VisibleMonth.of(DateUtils.getLogicalToday(), 0, false))

    /** Moves the grid to the month that contains [date] (a day opened from Home, or week view paging). */
    fun showMonthOf(date: LocalDate) {
        // Wait for the saved calendar system: on a cold start the first value is only the default
        viewModelScope.launch {
            val jalali = userPreferences.calendarSystemFlow.first() == "Jalali"
            monthOffset.value = VisibleMonth.offsetOf(DateUtils.getLogicalToday(), date, jalali)
        }
    }

    private val _selectedDateId = MutableStateFlow<String?>(null)
    val selectedDateId: StateFlow<String?> = _selectedDateId.asStateFlow()

    private val _selectedDateSnapshot = MutableStateFlow<DailySnapshot?>(null)
    val selectedDateSnapshot: StateFlow<DailySnapshot?> = _selectedDateSnapshot.asStateFlow()
    val exerciseTemplates: StateFlow<List<ExerciseTemplate>> = repository.getAllTemplates().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSkincareRoutines: StateFlow<List<SkincareRoutine>> = repository.getAllSkincareRoutines().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allSkincareProducts: StateFlow<List<SkincareProduct>> = repository.getAllSkincareProducts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val weightFlow: StateFlow<Float> = userPreferences.weightFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 70f)

    val supplementsRoster: StateFlow<List<SupplementItem>> = userPreferences.supplementsRosterFlow
        .map { try { Json.decodeFromString<List<SupplementItem>>(it) } catch (_: Exception) { emptyList() } } // --- FIX: Unused 'e' ---
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val supplementCategories: StateFlow<List<String>> = userPreferences.supplementCategoriesFlow
        .map { try { Json.decodeFromString<List<String>>(it) } catch (_: Exception) { listOf("Supplement", "Medication", "Pre-workout") } } // --- FIX: Unused 'e' ---
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf("Supplement", "Medication", "Pre-workout"))

    val selectedDateScheduledSupplements: StateFlow<List<SupplementItem>> = combine(
        supplementsRoster,
        selectedDateId
    ) { roster, dateId ->
        if (dateId == null) return@combine emptyList()
        val date = LocalDate.parse(dateId)
        roster.filter { it.isScheduledOn(date) }.sortedWith(compareBy<SupplementItem> { com.example.loom.ui.health.supplementTimeRank(it.timeOfUse) }.thenBy { it.name.lowercase() })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    /** Activity level per day (number of things logged) for the month heat-map. */
    val activeDays: StateFlow<Map<String, Int>> = visibleMonth
        .flatMapLatest { month ->
            val fromId = month.from.toString()
            val toId = month.to.toString()
            fun inMonth(dateId: String) = dateId in fromId..toId
            combine(
                repository.getRecordsBetween(month.from, month.to),
                repository.getExercisesBetween(month.from, month.to),
                repository.getTasksBetween(month.from, month.to),
                repository.getDiaryNotesBetween(month.from, month.to)
            ) { records, exercises, tasks, journal ->
                val activity = mutableMapOf<String, Int>()
                fun bump(dateId: String, by: Int = 1) { if (by > 0) activity[dateId] = (activity[dateId] ?: 0) + by }
                journal.map { it.dateId }.distinct().forEach { bump(it) }

                records.forEach { record ->
                    val cleanFoods = record.consumedFoodsJson.replace(TextPatterns.WHITESPACE, "")
                    val hasFood = cleanFoods != "" && cleanFoods != "[]" && cleanFoods != "null"

                    val cleanRoutines = record.completedSkincareRoutinesJson.replace(TextPatterns.WHITESPACE, "")
                    val hasRoutine = cleanRoutines != "" && cleanRoutines != "[]" && cleanRoutines != "null"

                    val cleanSteps = record.completedSkincareStepsJson.replace(TextPatterns.WHITESPACE, "")
                    val hasSteps = cleanSteps != "" && cleanSteps != "[]" && cleanSteps != "null"

                    val cleanSupplements = record.completedSupplementsJson.replace(TextPatterns.WHITESPACE, "")
                    val hasSupplements = cleanSupplements != "" && cleanSupplements != "[]" && cleanSupplements != "null"

                    val hasMacros = record.calories > 0 || record.protein > 0 || record.carbs > 0 || record.fats > 0

                    bump(record.dateId, listOf(hasMacros || hasFood, record.waterIntakeMl > 0, hasRoutine || hasSteps, hasSupplements).count { it })
                }

                exercises.filter { WorkoutSets.doneSets(it).isNotEmpty() }.map { it.dateId }.distinct().forEach { bump(it) }

                tasks.forEach { task ->
                    if (task.isCompleted) {
                        val dateStr = if (task.completionDateMillis > 0) {
                            com.example.loom.util.DateUtils.logicalDateId(task.completionDateMillis)
                        } else {
                            task.targetDate
                        }
                        if (inMonth(dateStr)) bump(dateStr)
                    } else {
                        if (inMonth(task.targetDate)) bump(task.targetDate)
                    }
                }

                activity
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    @OptIn(ExperimentalCoroutinesApi::class)
    val monthlyAnalytics: StateFlow<MonthlyAnalytics> = visibleMonth
        .flatMapLatest { month ->
            val fromId = month.from.toString()
            val toId = month.to.toString()
            fun inMonth(dateId: String) = dateId in fromId..toId
            combine(
                repository.getRecordsBetween(month.from, month.to),
                repository.getExercisesBetween(month.from, month.to),
                repository.getTasksBetween(month.from, month.to)
            ) { records, exercises, allTasks ->

                val sleepDays = records.filter { it.sleepHours > 0f }
                val avgSleep = if (sleepDays.isNotEmpty()) sleepDays.map { it.sleepHours }.average().toFloat() else 0f

                val calDays = records.filter { it.calories > 0 }
                val avgCals = if (calDays.isNotEmpty()) calDays.map { it.calories }.average().toInt() else 0

                val workoutDays = exercises.filter { WorkoutSets.doneSets(it).isNotEmpty() }.map { it.dateId }.distinct().count()

                val monthTasks = allTasks.filter {
                    inMonth(it.targetDate) ||
                            (it.isCompleted && it.completionDateMillis > 0 && inMonth(com.example.loom.util.DateUtils.logicalDateId(it.completionDateMillis)))
                }
                val tasksCompleted = monthTasks.count { it.isCompleted }

                MonthlyAnalytics(avgSleep, workoutDays, avgCals, tasksCompleted, monthTasks.size)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MonthlyAnalytics())

    // --- BIRTHDAYS ---
    val birthdays: StateFlow<List<Birthday>> = birthdayDao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Everyone, soonest birthday first (counted from the logical today). */
    val upcomingBirthdays: StateFlow<List<com.example.loom.data.birthdays.UpcomingBirthday>> = combine(birthdays, DateUtils.todayDateIdFlow) { list, t ->
        com.example.loom.data.birthdays.BirthdayMath.sorted(list, LocalDate.parse(t))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Birthdays on each day of the visible month, for the small cake on the day circles. */
    val birthdaysInMonth: StateFlow<Map<LocalDate, List<Birthday>>> = combine(birthdays, visibleMonth) { list, month ->
        com.example.loom.data.birthdays.BirthdayMath.occurrencesBetween(list, month.from.minusDays(7), month.to.plusDays(7))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Which birthday is yours (setting "my_birthday_id", as on the laptop) */
    val myBirthdayId: StateFlow<Int> = userPreferences.intFlow(com.example.loom.data.birthdays.BirthdayMath.MY_BIRTHDAY_KEY)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun saveBirthday(b: Birthday, isMe: Boolean? = null) = viewModelScope.launch {
        val row = birthdayDao.upsert(b.copy(name = b.name.trim(), note = b.note.trim()))
        val id = if (b.id != 0) b.id else row.toInt()
        val key = com.example.loom.data.birthdays.BirthdayMath.MY_BIRTHDAY_KEY
        if (isMe == true && id > 0) userPreferences.setInt(key, id)
        // No longer yours: nobody is (a name with "(Me)" isn't taken as yours either)
        if (isMe == false && com.example.loom.data.birthdays.BirthdayMath.mine(birthdays.value, myBirthdayId.value)?.id == id) userPreferences.setInt(key, -1)
    }
    fun deleteBirthday(b: Birthday) = viewModelScope.launch { birthdayDao.delete(b) }
    fun restoreBirthday(b: Birthday) = viewModelScope.launch { birthdayDao.upsert(b) }
    fun addBirthdays(list: List<Birthday>) = viewModelScope.launch { list.forEach { birthdayDao.upsert(it) } }

    /** Contacts that have a birthday saved (needs READ_CONTACTS; empty when it can't be read). */
    suspend fun contactBirthdays(): List<Birthday> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val event = android.provider.ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE
        val result = mutableListOf<Birthday>()
        runCatching {
            appContext.contentResolver.query(
                android.provider.ContactsContract.Data.CONTENT_URI,
                arrayOf(android.provider.ContactsContract.Data.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Event.START_DATE),
                "${android.provider.ContactsContract.Data.MIMETYPE} = ? AND ${android.provider.ContactsContract.CommonDataKinds.Event.TYPE} = ?",
                arrayOf(event, android.provider.ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()),
                null
            )?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0)?.trim().orEmpty()
                    val parsed = c.getString(1)?.let { com.example.loom.data.birthdays.BirthdayMath.parseContactDate(it) } ?: continue
                    if (name.isNotEmpty()) result += Birthday(name = name, month = parsed.first, day = parsed.second, year = parsed.third)
                }
            }
        }
        result.distinctBy { it.name.lowercase() }.sortedBy { it.name.lowercase() }
    }

    /** The selected day's journal entry (only mood and whether it's private are needed here). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val journalEntry: StateFlow<DiaryNote?> = selectedDateId
        .flatMapLatest { id ->
            if (id == null) flowOf(null)
            else LocalDate.parse(id).let { d -> repository.getDiaryNotesBetween(d, d).map { list -> list.maxByOrNull { it.timestamp }?.let(com.example.loom.util.NoteCrypto::open) } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun nextMonth() { monthOffset.value += 1 }
    fun previousMonth() { monthOffset.value -= 1 }

    init {
        // Switching calendar systems jumps back to the current month
        // (only real switches: the saved value arriving at start must not undo a month opened from Home)
        viewModelScope.launch { userPreferences.calendarSystemFlow.distinctUntilChanged().drop(1).collect { monthOffset.value = 0 } }
    }

    private var snapshotJob: Job? = null

    fun selectDate(dateId: String) {
        _selectedDateId.value = dateId

        snapshotJob?.cancel()
        snapshotJob = viewModelScope.launch {
            combine(
                repository.getDailyRecordFlow(dateId),
                repository.getTasksBetween(java.time.LocalDate.parse(dateId), java.time.LocalDate.parse(dateId)),
                repository.getExercisesForDate(dateId)
            ) { record, allTasks, exercises ->

                val rollover = userPreferences.dayRolloverHourFlow.first()
                val dateMillis = LocalDate.parse(dateId).atTime(rollover, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                val endOfDay = LocalDate.parse(dateId).plusDays(1).atTime(rollover, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

                val tasksForDay = allTasks.filter { task ->
                    if (task.isCompleted) {
                        if (task.completionDateMillis > 0) {
                            task.completionDateMillis in dateMillis until endOfDay
                        } else {
                            task.targetDate == dateId
                        }
                    } else {
                        task.targetDate == dateId
                    }
                }.sortedWith(compareBy({ it.isCompleted }, { -it.priority }))

                DailySnapshot(record, tasksForDay, exercises)
            }.collect { snapshot ->
                _selectedDateSnapshot.value = snapshot
            }
        }
    }

    fun clearSelectedDate() {
        _selectedDateId.value = null
        _selectedDateSnapshot.value = null
        snapshotJob?.cancel()
    }

    // --- FOOD SEARCH & PANTRY ---
    private val _foodSearchQuery = MutableStateFlow("")
    val foodSearchQuery: StateFlow<String> = _foodSearchQuery.asStateFlow()

    // --- FIX: Added FlowPreview OptIn and used milliseconds duration ---
    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val searchedFoodItems: StateFlow<List<FoodItem>> = _foodSearchQuery
        .debounce(300.milliseconds)
        .flatMapLatest { query ->
            if (query.isBlank()) foodShortcuts.quickFoods()
            else repository.searchFoodItems(query)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun updateFoodSearchQuery(query: String) { _foodSearchQuery.value = query }
    fun addFoodItem(food: FoodItem) = viewModelScope.launch { foodLogger.addToPantry(food) }
    fun deleteFoodItem(food: FoodItem) = viewModelScope.launch { foodLogger.deleteFromPantry(food) }

    /** Dialog subjects kept here so they survive rotation (FoodItem isn't saveable). */
    var foodToLog by androidx.compose.runtime.mutableStateOf<FoodItem?>(null)
    var foodToDelete by androidx.compose.runtime.mutableStateOf<FoodItem?>(null)

    private fun day(): String? = _selectedDateId.value

    fun logFoodItemToPast(food: FoodItem, servings: Float) = viewModelScope.launch {
        foodLogger.logFood(food, servings, day() ?: return@launch)
    }

    fun removeConsumedFoodLog(log: ConsumedFoodLog) = viewModelScope.launch { foodLogger.remove(log, day() ?: return@launch) }
    fun restoreConsumedFoodLog(log: ConsumedFoodLog, dateId: String) = viewModelScope.launch { foodLogger.restore(log, dateId) }

    /** Hand-edited totals; the meal list gets an "Adjustment" entry so it still adds up. */
    fun setPastTotals(cals: Int, pro: Int, carbs: Int, fats: Int) = viewModelScope.launch {
        foodLogger.setTotals(com.example.loom.data.food.MacroAdjustment.Totals(cals, pro, carbs, fats), day() ?: return@launch)
    }

    // --- WEIGHT & SLEEP ---
    fun logDailyWeight(weightKg: Float) = viewModelScope.launch {
        val dateId = _selectedDateId.value ?: return@launch
        repository.editRecord(dateId) { it.copy(weightLogKg = weightKg) }
        if (weightKg > 0f && dateId == com.example.loom.util.DateUtils.getTodayDateId()) userPreferences.updateProfileWeight(weightKg)
    }

    val targetCalories: StateFlow<Int> = userPreferences.targetCaloriesFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 2500)

    fun deleteDailyWeight() = viewModelScope.launch {
        val dateId = _selectedDateId.value ?: return@launch
        repository.editRecord(dateId) { it.copy(weightLogKg = 0f) }
    }

    /** Undo of a delete: only the day's value comes back (the profile kept its weight). */
    fun restoreDailyWeight(kg: Float, dateId: String) = viewModelScope.launch { repository.editRecord(dateId) { it.copy(weightLogKg = kg) } }
    fun restoreSleep(hours: Float, rating: Int, dateId: String) = viewModelScope.launch { repository.editRecord(dateId) { it.copy(sleepHours = hours, sleepRating = rating) } }

    fun logSleep(hours: Float, rating: Int) = viewModelScope.launch {
        val dateId = _selectedDateId.value ?: return@launch
        repository.editRecord(dateId) { it.copy(sleepHours = hours, sleepRating = rating) }
    }

    fun deleteSleep() = viewModelScope.launch {
        val dateId = _selectedDateId.value ?: return@launch
        repository.editRecord(dateId) { it.copy(sleepHours = 0f, sleepRating = 0) }
    }

    // --- SUPPLEMENTS (roster edits: HealthViewModel, so both screens write the same way) ---
    fun toggleSupplement(id: String) = viewModelScope.launch {
        val dateId = _selectedDateId.value ?: return@launch
        repository.editRecord(dateId) { it.copy(completedSupplementsJson = toggleJsonId(it.completedSupplementsJson, id)) }
    }

    // --- SKINCARE (same rules as Home and Health, on the selected day) ---
    /** Saves a routine; [onSaved] gets its id so saving again updates it instead of adding a copy. */
    fun saveSkincareRoutine(routine: SkincareRoutine, previous: SkincareRoutine?, renamedProducts: Map<String, String>, onSaved: (Int) -> Unit = {}) = viewModelScope.launch {
        com.example.loom.data.repository.skincareProducts(routine.productsJson).forEach { repository.ensureSkincareProduct(it) }
        val id = repository.saveSkincareRoutine(routine, previous, renamedProducts)
        onSaved(id)
    }
    fun deleteSkincareRoutine(routine: SkincareRoutine) = viewModelScope.launch { repository.deleteSkincareRoutine(routine) }
    suspend fun skincareProduct(name: String): SkincareProduct = repository.ensureSkincareProduct(SkincareProduct(name = name))
    fun updateLibraryProduct(oldName: String, updated: SkincareProduct) = viewModelScope.launch { repository.updateSkincareProductByName(oldName, updated) }

    fun setSkincareRoutineDone(routine: SkincareRoutine, done: Boolean) = viewModelScope.launch {
        val dateId = day() ?: return@launch
        repository.setSkincareRoutineDone(routine.name, com.example.loom.data.repository.skincareProductNames(routine.productsJson), done, dateId)
    }

    fun toggleSkincareStep(routine: SkincareRoutine, productName: String) = viewModelScope.launch {
        val dateId = day() ?: return@launch
        repository.toggleSkincareStep(routine.name, productName, com.example.loom.data.repository.skincareProductNames(routine.productsJson), dateId)
    }

    // --- WORKOUTS (logging uses Health's dialog with this day's date) ---
    /** The round check: ticks every set (or clears them all), as in Health. */
    fun toggleExerciseCompletion(exercise: Exercise) = viewModelScope.launch {
        val done = !exercise.isCompleted
        repository.updateExercise(WorkoutSets.apply(exercise, WorkoutSets.of(exercise).map { it.copy(done = done) }))
    }

    fun deletePastExercise(exercise: Exercise) = viewModelScope.launch { repository.deleteExercise(exercise) }
    fun restorePastExercise(exercise: Exercise) = viewModelScope.launch { repository.restoreExercise(exercise) }

    // --- WATER: the default container, logged on the selected day ---
    private val waterContainers = userPreferences.customWaterContainersFlow
        .map { try { Json.decodeFromString<List<WaterContainer>>(it) } catch (_: Exception) { emptyList() } }
    val waterStep: StateFlow<Int> = combine(waterContainers, userPreferences.defaultContainerIdFlow, userPreferences.defaultWaterIncrementFlow) { list, id, ml ->
        list.firstOrNull { it.id == id }?.volumeMl ?: ml
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 250)

    fun addPastWater() = viewModelScope.launch {
        val dateId = day() ?: return@launch
        val container = waterContainers.first().firstOrNull { it.id == userPreferences.defaultContainerIdFlow.first() }
        val log = WaterLog(
            id = java.util.UUID.randomUUID().toString(),
            containerName = container?.name ?: "Glass", emoji = container?.iconEmoji ?: "LocalDrink",
            amountMl = container?.volumeMl ?: userPreferences.defaultWaterIncrementFlow.first(),
            hydrationFactor = container?.hydrationFactor ?: 1f,
            timestamp = com.example.loom.data.food.FoodLogger.stamp(dateId)
        )
        repository.editWaterLogs(dateId) { it + log }
    }

    /** Removes the day's last drink; water added without a log entry goes down by one step. */
    fun removePastWater() = viewModelScope.launch {
        val dateId = day() ?: return@launch
        val record = repository.getDailyRecordFlow(dateId).first()
        if (com.example.loom.data.repository.decodeList<WaterLog>(record?.waterLogsJson).isNotEmpty()) repository.editWaterLogs(dateId) { it.dropLast(1) }
        else repository.removeWater(waterStep.value, dateId)
    }
}

/** The month shown in the Calendar tab as a Gregorian date range plus its display title. */
data class VisibleMonth(val from: LocalDate, val to: LocalDate, val title: String, val isJalali: Boolean) {
    /** Day-of-month label for a date in the active calendar system. */
    fun dayLabel(date: LocalDate): String =
        if (isJalali) com.example.loom.util.Jalali.persianDigits(com.example.loom.util.Jalali.fromGregorian(date).day.toString())
        else date.dayOfMonth.toString()

    companion object {
        /** How many months [date] is from [today]'s month, in the active calendar system. */
        fun offsetOf(today: LocalDate, date: LocalDate, jalali: Boolean): Int {
            if (!jalali) return (YearMonth.from(date).let { it.year * 12 + it.monthValue } - YearMonth.from(today).let { it.year * 12 + it.monthValue })
            val a = com.example.loom.util.Jalali.fromGregorian(today)
            val b = com.example.loom.util.Jalali.fromGregorian(date)
            return (b.year * 12 + b.month) - (a.year * 12 + a.month)
        }

        fun of(today: LocalDate, offset: Int, jalali: Boolean): VisibleMonth {
            if (!jalali) {
                val ym = YearMonth.from(today).plusMonths(offset.toLong())
                return VisibleMonth(ym.atDay(1), ym.atEndOfMonth(), ym.format(DateTimeFormatter.ofPattern("MMMM yyyy")), false)
            }
            val now = com.example.loom.util.Jalali.fromGregorian(today)
            val index = now.year * 12 + (now.month - 1) + offset
            val year = Math.floorDiv(index, 12)
            val month = Math.floorMod(index, 12) + 1
            val from = com.example.loom.util.Jalali.toGregorian(year, month, 1)
            val to = com.example.loom.util.Jalali.toGregorian(year, month, com.example.loom.util.Jalali.monthLength(year, month))
            val title = com.example.loom.util.Jalali.monthNames[month - 1] + " " + com.example.loom.util.Jalali.persianDigits(year.toString())
            return VisibleMonth(from, to, title, true)
        }
    }
}
