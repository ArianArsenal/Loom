package com.example.loom.ui.health

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.loom.data.local.dao.SandboxDao
import com.example.loom.data.local.entity.*
import com.example.loom.data.local.preferences.UserPreferences
import com.example.loom.data.repository.TrackerRepository
import com.example.loom.data.repository.addJsonIds
import com.example.loom.data.repository.removeJsonIds
import com.example.loom.data.repository.toggleJsonId
import com.example.loom.util.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.Calendar
import java.util.UUID
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@Serializable
data class SupplementItem(
    val id: String,
    val name: String,
    val dosage: String,
    val category: String = "Supplement",
    val timeOfUse: String = "Anytime",
    val recurrenceType: String = "DAILY",
    val recurrenceValue: String = "",
    val instruction: String = "None",
    val isActive: Boolean = false // --- NEW: To hide inactive templates ---
)

/**
 * Whether this supplement should be taken on [date]. Shared by Health, Calendar and reminders
 * so the three always agree (Calendar used to show inactive supplements).
 */
fun SupplementItem.isScheduledOn(date: LocalDate): Boolean {
    if (!isActive) return false
    return when (recurrenceType) {
        "DAILY" -> true
        "SPECIFIC_DAYS" -> recurrenceValue.contains(date.dayOfWeek.name.take(3), ignoreCase = true)
        "INTERVAL" -> SupplementInterval.isDue(recurrenceValue, date)
        else -> true
    }
}

@HiltViewModel
class HealthViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val repository: TrackerRepository,
    private val foodShortcuts: com.example.loom.data.food.FoodShortcuts,
    private val foodLogger: com.example.loom.data.food.FoodLogger,
    val userPreferences: UserPreferences,
    private val sandboxDao: SandboxDao
) : ViewModel(), com.example.loom.ui.food.MealLogging {

    // --- NEW: Lenient Parser so old JSON backups don't crash when adding new fields ---
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    /** null while loading, so hidden cards never flash in and out on start. Old title-based entries are read as ids. */
    val hiddenHealthCards: StateFlow<Set<String>?> = userPreferences.hiddenHealthCardsFlow.map<Set<String>, Set<String>?> { HealthCardOrder.migrateHidden(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val isFasting: StateFlow<Boolean> = userPreferences.isFastingFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val fastingStartTime: StateFlow<Long> = userPreferences.fastingStartTimeFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)
    val fastingGoalHours: StateFlow<Int> = userPreferences.fastingGoalHoursFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 16)

    @OptIn(ExperimentalCoroutinesApi::class)
    val allSpaces: StateFlow<List<com.example.loom.data.models.SandboxSpace>> = sandboxDao.observeHasPinned("Health").distinctUntilChanged()
        .flatMapLatest { hasPinned ->
            if (hasPinned) sandboxDao.getActiveSpaces().map { entities -> entities.map { it.toDomainModel() } } else flowOf(emptyList())
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pinnedHealthCards: StateFlow<List<Pair<com.example.loom.data.models.SandboxSpace, com.example.loom.data.models.SandboxBlock>>> = allSpaces.map { spaces ->
        val cards = mutableListOf<Pair<com.example.loom.data.models.SandboxSpace, com.example.loom.data.models.SandboxBlock>>()
        // Private spaces stay behind the lock: never surface their cards on other tabs
        spaces.filter { !it.isDeleted && !it.isPrivate }.forEach { space ->
            val foundCards = com.example.loom.ui.sandbox.findPinnedCards(space.blocks, "Health")
            foundCards.forEach { card -> cards.add(Pair(space, card)) }
        }
        cards
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveWidgetCard(spaceId: String, card: com.example.loom.data.models.SandboxBlock) = com.example.loom.ui.sandbox.PinnedCardSaver.save(sandboxDao, spaceId, card)
    fun deleteWidgetCard(spaceId: String, cardId: String) = com.example.loom.ui.sandbox.PinnedCardSaver.delete(sandboxDao, spaceId, cardId)

    val todayRecord: StateFlow<DailyRecord?> = repository.getTodayRecord().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val todayExercises: StateFlow<List<Exercise>> = repository.getTodayExercises().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allPresets: StateFlow<List<WorkoutPreset>> = repository.getAllPresets().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val exerciseTemplates: StateFlow<List<ExerciseTemplate>> = repository.getAllTemplates().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSkincareRoutines: StateFlow<List<SkincareRoutine>> = repository.getAllSkincareRoutines().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allSkincareProducts: StateFlow<List<SkincareProduct>> = repository.getAllSkincareProducts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val defaultWaterIncrement: StateFlow<Int> = userPreferences.defaultWaterIncrementFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 250)
    val targetCalories: StateFlow<Int> = userPreferences.targetCaloriesFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 2800)
    val targetProtein: StateFlow<Int> = userPreferences.targetProteinFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 140)
    val targetCarbs: StateFlow<Int> = userPreferences.targetCarbsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 350)
    val targetFats: StateFlow<Int> = userPreferences.targetFatsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 75)
    val weight: StateFlow<Float> = userPreferences.weightFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 70f)
    val height: StateFlow<Int> = userPreferences.heightFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 175)
    val age: StateFlow<Int> = userPreferences.ageFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 21)
    val profileSet: StateFlow<Boolean> = userPreferences.profileSetFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val gender: StateFlow<String> = userPreferences.genderFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Male")
    val activity: StateFlow<String> = userPreferences.activityFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Moderate")
    val goal: StateFlow<String> = userPreferences.goalFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Maintain")
    fun autoWaterGoal(weightKg: Float): Int = ((weightKg * 35f) / 50f).roundToInt() * 50 // nearest 50 ml

    val waterDailyGoal: StateFlow<Int> = userPreferences.waterDailyGoalFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 3000)
    val isAutoWaterGoal: StateFlow<Boolean> = userPreferences.autoWaterGoalFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val bodyFat: StateFlow<Float> = userPreferences.bodyFatFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0f)
    val dietType: StateFlow<String> = userPreferences.dietTypeFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Balanced")
    val phaseStartTime: StateFlow<Long> = userPreferences.phaseStartTimeFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), System.currentTimeMillis())
    val phaseWeeks: StateFlow<Int> = userPreferences.phaseWeeksFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 12)
    val phaseStartWeight: StateFlow<Float> = userPreferences.phaseStartWeightFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0f)
    val calorieCycling: StateFlow<Boolean> = userPreferences.calorieCyclingFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val supplementCategories: StateFlow<List<String>> = userPreferences.supplementCategoriesFlow
        .map { try { jsonParser.decodeFromString<List<String>>(it) } catch (_: Exception) { listOf("Supplement", "Medication", "Pre-workout") } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf("Supplement", "Medication", "Pre-workout"))

    val supplementsRoster: StateFlow<List<SupplementItem>> = userPreferences.supplementsRosterFlow
        .map { try { jsonParser.decodeFromString<List<SupplementItem>>(it) } catch (_: Exception) { emptyList() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val completedSupplements: StateFlow<List<String>> = todayRecord
        .map { try { jsonParser.decodeFromString<List<String>>(it?.completedSupplementsJson ?: "[]") } catch (_: Exception) { emptyList() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- FIX: Only show ACTIVE supplements on the daily card ---
    val todayScheduledSupplements: StateFlow<List<SupplementItem>> = combine(supplementsRoster, DateUtils.todayDateIdFlow) { roster, todayId ->
        // Logical today (respects the rollover hour) and re-evaluated when the day changes
        val today = LocalDate.parse(todayId)
        // In the order they are taken through the day, not alphabetically
        roster.filter { it.isScheduledOn(today) }.sortedWith(compareBy<SupplementItem> { supplementTimeRank(it.timeOfUse) }.thenBy { it.name.lowercase() })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())


    // --- TRENDS & STREAKS ---
    private val _trendDays = MutableStateFlow(30)
    val trendDays: StateFlow<Int> = _trendDays.asStateFlow()
    fun setTrendDays(days: Int) { _trendDays.value = days }

    @OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
    val trends: StateFlow<TrendData> = combine(_trendDays, DateUtils.todayDateIdFlow) { days, todayId -> days to LocalDate.parse(todayId) }
        .flatMapLatest { (days, today) ->
            val from = today.minusDays(days - 1L)
            combine(
                repository.getRecordsBetween(from, today),
                userPreferences.targetCaloriesFlow,
                userPreferences.targetProteinFlow,
                userPreferences.waterDailyGoalFlow,
                repository.getMoodsBetween(today.minusDays(730), today)
            ) { records, calTarget, proteinTarget, waterGoal, journal ->
                val byDate = records.associateBy { it.dateId }
                val moodByDate = journal.filter { it.mood > 0 }.associate { it.dateId to it.mood.toFloat() }
                fun series(target: Float? = null, value: (DailyRecord) -> Float?) = TrendSeries(
                    (0 until days).map { i -> from.plusDays(i.toLong()).let { d -> TrendPoint(d, byDate[d.toString()]?.let(value)) } },
                    target
                )
                TrendData(
                    days = days,
                    weight = series { r -> r.weightLogKg.takeIf { it > 0f } },
                    sleep = series { r -> r.sleepHours.takeIf { it > 0f } },
                    calories = series(calTarget.toFloat()) { r -> r.calories.takeIf { it > 0 }?.toFloat() },
                    protein = series(proteinTarget.toFloat()) { r -> r.protein.takeIf { it > 0 }?.toFloat() },
                    water = series(waterGoal.toFloat()) { r -> r.waterIntakeMl.takeIf { it > 0 }?.toFloat() },
                    mood = TrendSeries((0 until days).map { i -> from.plusDays(i.toLong()).let { d -> TrendPoint(d, moodByDate[d.toString()]) } }),
                    journal = com.example.loom.ui.notes.JournalMerge.streak(journal.mapTo(HashSet()) { it.dateId }, today)
                )
            }
        }
        .flowOn(Dispatchers.Default)
        // Quick taps (water, ticks) rewrite the day several times; recompute once they settle
        .debounce(150)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TrendData())

    @OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
    val streaks: StateFlow<Streaks> = DateUtils.todayDateIdFlow
        .flatMapLatest { todayId ->
            val today = LocalDate.parse(todayId)
            val from = today.minusDays(365)
            combine(
                repository.getRecordsBetween(from, today),
                repository.getExercisesBetween(from, today),
                userPreferences.waterDailyGoalFlow,
                supplementsRoster,
                allSkincareRoutines
            ) { records, exercises, waterGoal, roster, routines ->
                val routineNames = routines.mapTo(HashSet()) { it.name }
                val byDate = records.associateBy { it.dateId }
                // Only workouts actually done count; planned routine rows don't
                val workoutDays = exercises.filter { WorkoutSets.doneSets(it).isNotEmpty() }.mapTo(HashSet()) { it.dateId }
                Streaks(
                    workout = StreakCalculator.compute({ d -> d.toString() in workoutDays }, from, today),
                    // Each day is judged against the goal it had (stamped when the goal changes)
                    water = StreakCalculator.compute({ d ->
                        val r = byDate[d.toString()]
                        val goal = r?.waterGoalMl?.takeIf { it > 0 } ?: waterGoal
                        goal > 0 && (r?.waterIntakeMl ?: 0) >= goal
                    }, from, today),
                    supplements = run {
                        // Items never taken in this period (e.g. just added) don't rewrite past days
                        val everTaken = records.flatMapTo(HashSet()) { com.example.loom.data.repository.decodeList<String>(it.completedSupplementsJson) }
                        StreakCalculator.compute({ d ->
                            val scheduled = roster.filter { it.isScheduledOn(d) }.map { it.id }.filter { d == today || it in everTaken }
                            if (scheduled.isEmpty()) null
                            else com.example.loom.data.repository.decodeList<String>(byDate[d.toString()]?.completedSupplementsJson).containsAll(scheduled)
                        }, from, today)
                    },
                    // Today only counts routines that still exist; past days keep their history
                    skincare = StreakCalculator.compute({ d ->
                        val done = com.example.loom.data.repository.decodeList<String>(byDate[d.toString()]?.completedSkincareRoutinesJson)
                        if (d == today) done.any { it in routineNames } else done.isNotEmpty()
                    }, from, today),
                    workoutsLast7Days = (0..6).count { today.minusDays(it.toLong()).toString() in workoutDays }
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .debounce(150)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Streaks())

    private fun decodeRoster(json: String): List<SupplementItem> = try { jsonParser.decodeFromString(json) } catch (_: Exception) { emptyList() }
    private fun decodeCategories(json: String): List<String> = try { jsonParser.decodeFromString(json) } catch (_: Exception) { listOf("Supplement", "Medication", "Pre-workout") }
    private fun editRoster(transform: (List<SupplementItem>) -> List<SupplementItem>) = viewModelScope.launch {
        userPreferences.editSupplements { roster, categories -> Json.encodeToString(transform(decodeRoster(roster))) to categories }
    }

    fun saveCategory(categoryName: String) = viewModelScope.launch {
        val clean = categoryName.trim()
        userPreferences.editSupplements { roster, categories ->
            val list = decodeCategories(categories)
            roster to if (clean.isEmpty() || list.any { it.equals(clean, ignoreCase = true) }) categories else Json.encodeToString(list + clean)
        }
    }

    /** Removes a category; its items move to "Other" instead of pointing at a category that no longer exists. */
    fun deleteCategory(categoryName: String) = viewModelScope.launch {
        userPreferences.editSupplements { roster, categories ->
            val items = decodeRoster(roster)
            val moved = items.map { if (it.category == categoryName) it.copy(category = "Other") else it }
            val list = decodeCategories(categories) - categoryName
            val needsOther = moved.any { it.category == "Other" } && "Other" !in list
            Json.encodeToString(moved) to Json.encodeToString(if (needsOther) list + "Other" else list)
        }
    }

    fun toggleSupplement(id: String) = viewModelScope.launch {
        repository.editRecord { it.copy(completedSupplementsJson = toggleJsonId(it.completedSupplementsJson, id)) }
    }

    /** Turns an item of the stack on or off; a suggestion from the list is added as the user's own item. */
    fun toggleSupplementActive(item: SupplementItem) = editRoster { list ->
        val index = list.indexOfFirst { it.id == item.id }
        if (index >= 0) list.toMutableList().also { it[index] = it[index].copy(isActive = !it[index].isActive) }
        else list + item.copy(id = UUID.randomUUID().toString(), isActive = true)
    }

    fun saveSupplementItem(item: SupplementItem) = editRoster { list ->
        val clean = item.copy(name = item.name.trim(), dosage = item.dosage.trim())
        if (list.any { it.id == clean.id }) list.map { if (it.id == clean.id) clean else it } else list + clean
    }

    fun deleteSupplementItem(id: String) = viewModelScope.launch {
        userPreferences.editSupplements { roster, categories -> Json.encodeToString(decodeRoster(roster).filter { it.id != id }) to categories }
        repository.editRecord { it.copy(completedSupplementsJson = removeJsonIds(it.completedSupplementsJson, listOf(id))) }
    }

    fun restoreSupplementItem(item: SupplementItem) = editRoster { list -> if (list.any { it.id == item.id }) list else list + item }

    fun toggleCardVisibility(id: String, isVisible: Boolean) = viewModelScope.launch {
        val current = HealthCardOrder.migrateHidden(userPreferences.hiddenHealthCardsFlow.first())
        userPreferences.saveHiddenHealthCards(if (isVisible) current - id else current + id)
    }

    val healthCardOrder: StateFlow<List<String>> = combine(userPreferences.healthCardOrderFlow, pinnedHealthCards) { saved, pinned ->
        HealthCardOrder.resolve(saved, pinned.map { "space_${it.second.id}" })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HealthCardOrder.BUILT_IN)
    fun saveHealthCardOrder(order: List<String>) = viewModelScope.launch { userPreferences.saveHealthCardOrder(order) }
    fun deleteDailyWeight() = viewModelScope.launch { repository.editRecord { it.copy(weightLogKg = 0f) } }
    /** Undo of [deleteDailyWeight]: puts the value back on the day only (the profile already has it). */
    fun restoreDailyWeight(kg: Float, dateId: String = DateUtils.getTodayDateId()) = viewModelScope.launch { repository.editRecord(dateId) { it.copy(weightLogKg = kg) } }

    val customWaterContainers: StateFlow<List<WaterContainer>> = userPreferences.customWaterContainersFlow.map { try { jsonParser.decodeFromString<List<WaterContainer>>(it) } catch (_: Exception) { emptyList() } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val waterLogs: StateFlow<List<WaterLog>> = todayRecord.map { try { jsonParser.decodeFromString<List<WaterLog>>(it?.waterLogsJson ?: "[]") } catch (_: Exception) { emptyList() } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** [goal] is ignored when [isAuto]: then it is the profile weight × 35 ml. Past days keep the goal they had. */
    fun saveWaterGoal(goal: Int, isAuto: Boolean) = viewModelScope.launch {
        val finalGoal = if (isAuto) autoWaterGoal(userPreferences.weightFlow.first()) else goal
        repository.stampWaterGoal(userPreferences.waterDailyGoalFlow.first())
        userPreferences.saveWaterDailyGoal(finalGoal, isAuto)
    }
    fun restoreWaterLog(log: WaterLog, dateId: String = DateUtils.getTodayDateId()) = viewModelScope.launch { repository.editWaterLogs(dateId) { it + log } }
    fun saveCustomWaterContainers(containers: List<WaterContainer>) = viewModelScope.launch { userPreferences.saveCustomWaterContainers(Json.encodeToString(containers)) }
    fun logDetailedWater(container: WaterContainer) = viewModelScope.launch { val newLog = WaterLog(id = UUID.randomUUID().toString(), containerName = container.name, emoji = container.iconEmoji, amountMl = container.volumeMl, hydrationFactor = container.hydrationFactor, timestamp = System.currentTimeMillis()); repository.editWaterLogs { it + newLog } }
    fun removeDetailedWaterLog(logId: String) = viewModelScope.launch { repository.editWaterLogs { logs -> logs.filter { it.id != logId } } }
    /** A drink edited from its hold menu: its time and amount */
    fun editWaterLog(logId: String, timestamp: Long, amountMl: Int) = viewModelScope.launch { repository.editWaterLogs { logs -> logs.map { if (it.id == logId) it.copy(timestamp = timestamp, amountMl = amountMl) else it } } }

    val consumedFoods: StateFlow<List<ConsumedFoodLog>> = todayRecord.map { try { jsonParser.decodeFromString<List<ConsumedFoodLog>>(it?.consumedFoodsJson ?: "[]") } catch (_: Exception) { emptyList() } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val completedSkincareRoutines: StateFlow<List<String>> = todayRecord.map { try { jsonParser.decodeFromString<List<String>>(it?.completedSkincareRoutinesJson ?: "[]") } catch (_: Exception) { emptyList() } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val completedSkincareSteps: StateFlow<List<String>> = todayRecord.map { try { jsonParser.decodeFromString<List<String>>(it?.completedSkincareStepsJson ?: "[]") } catch (_: Exception) { emptyList() } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Log Meal (same dialog and logging as Home) ---
    private val _foodSearchQuery = MutableStateFlow("")
    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    override val foodSearch: StateFlow<Pair<String, List<FoodItem>>> = _foodSearchQuery.debounce(300.milliseconds)
        .flatMapLatest { foodLogger.search(it) }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "" to emptyList())
    private val _selectedFoodVariants = MutableStateFlow<List<FoodItem>>(emptyList())
    override val selectedFoodVariants: StateFlow<List<FoodItem>> = _selectedFoodVariants.asStateFlow()
    override val foodLang: StateFlow<String> = foodLogger.lang.stateIn(viewModelScope, SharingStarted.Eagerly, "all")
    override fun setFoodLang(lang: String) { viewModelScope.launch { foodLogger.setLang(lang) } }
    override fun updateFoodSearchQuery(query: String) { _foodSearchQuery.value = query }
    override fun fetchFoodVariants(foodName: String) { viewModelScope.launch { _selectedFoodVariants.value = foodLogger.variants(foodName) } }
    override fun clearFoodVariants() { _selectedFoodVariants.value = emptyList() }
    override fun logFoodItem(food: FoodItem, servings: Float) { viewModelScope.launch { foodLogger.logFood(food, servings) } }
    override fun logManualMeal(name: String, cals: Int, pro: Int, carbs: Int, fats: Int) { viewModelScope.launch { foodLogger.logManual(name, cals, pro, carbs, fats) } }
    override fun addFoodItemToPantry(food: FoodItem) { viewModelScope.launch { foodLogger.addToPantry(food) } }
    override fun deleteFoodFromPantry(food: FoodItem) { viewModelScope.launch { foodLogger.deleteFromPantry(food) } }
    fun changeMealServings(log: ConsumedFoodLog, servings: Float) = viewModelScope.launch { foodLogger.changeServings(log, servings) }
    fun restoreMeal(log: ConsumedFoodLog, dateId: String = DateUtils.getTodayDateId()) = viewModelScope.launch { foodLogger.restore(log, dateId) }

    override val favoriteFoods: StateFlow<Set<String>> = foodShortcuts.favorites.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())
    val mealTemplates: StateFlow<List<com.example.loom.data.food.MealTemplate>> = foodShortcuts.templates.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    override fun toggleFavoriteFood(name: String) { viewModelScope.launch { foodShortcuts.toggleFavorite(name) } }
    fun copyYesterdaysMeals(onDone: (Int) -> Unit) = viewModelScope.launch {
        onDone(foodShortcuts.copyMeals(DateUtils.getLogicalToday().minusDays(1).toString()))
    }
    fun saveMealTemplate(name: String, onDone: (Boolean) -> Unit) = viewModelScope.launch { onDone(foodShortcuts.saveTemplate(name)) }
    fun applyMealTemplate(template: com.example.loom.data.food.MealTemplate) = viewModelScope.launch { foodShortcuts.applyTemplate(template) }
    fun deleteMealTemplate(name: String) = viewModelScope.launch { foodShortcuts.deleteTemplate(name) }

    init {
        com.example.loom.reminders.RestTimer.load(appContext)
        viewModelScope.launch {
            repository.prepopulateSkincareProductsIfEmpty()
            userPreferences.ensurePhaseStart()
            // Once per exercise library version, so exercises the user deleted don't come back
            if (userPreferences.exerciseLibraryVersion() < com.example.loom.data.local.entity.ExerciseCategory.LIBRARY_VERSION) {
                repository.addMissingBuiltInExercises()
                userPreferences.setExerciseLibraryVersion(com.example.loom.data.local.entity.ExerciseCategory.LIBRARY_VERSION)
            }
            repository.dropOrphanSkincareTicks(repository.getAllSkincareRoutines().first().mapTo(HashSet()) { it.name })
            repository.repairCompletedExercises()
        }
    }

    fun saveBioMetrics(weight: Float, height: Int, age: Int, gender: String, activity: String, goal: String, bodyFat: Float, dietType: String, phaseWeeks: Int, isCycling: Boolean) = viewModelScope.launch { userPreferences.saveBioMetrics(weight, height, age, gender, activity, goal, bodyFat, dietType, phaseWeeks, isCycling) }
    fun logDailyWeight(weightKg: Float) = viewModelScope.launch {
        repository.editRecord { it.copy(weightLogKg = weightKg) }
        if (weightKg > 0f) userPreferences.updateProfileWeight(weightKg)
    }
    fun saveDefaultWaterIncrement(ml: Int) = viewModelScope.launch { userPreferences.saveDefaultWaterIncrement(ml) }
    fun selectDefaultContainer(container: WaterContainer) = viewModelScope.launch { userPreferences.saveDefaultContainer(container.id, container.volumeMl) }
    val defaultContainerId: StateFlow<String> = userPreferences.defaultContainerIdFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    fun removeConsumedFoodLog(log: ConsumedFoodLog) = viewModelScope.launch { foodLogger.remove(log) }
    /** History and records from before today, so "Last" never shows the entry just logged. */
    suspend fun exerciseStats(name: String): ExerciseStats {
        val today = DateUtils.getTodayDateId()
        return ExerciseStats.from(repository.getExerciseHistory(name.trim()).filter { it.dateId < today })
    }
    fun createExerciseTemplate(name: String, category: String = "") = viewModelScope.launch { repository.insertTemplateIfNotExists(name, category) }
    fun setTemplateCategory(template: ExerciseTemplate, category: String) = viewModelScope.launch { repository.updateTemplate(template.copy(category = category)) }
    /** [dateId] null = today. A workout logged for an earlier day was done, so its sets are ticked. */
    fun addExercise(name: String, isTimeBased: Boolean, sets: List<SetLog>, dateId: String? = null) = viewModelScope.launch {
        val clean = name.trim()
        val day = dateId ?: DateUtils.getTodayDateId()
        val base = Exercise(dateId = day, exerciseName = clean, isTimeBased = isTimeBased)
        repository.restoreExercise(WorkoutSets.apply(base, if (isPastDay(day)) sets.map { it.copy(done = true) } else sets))
        repository.insertTemplateIfNotExists(clean)
    }
    fun updateExercise(exercise: Exercise) = viewModelScope.launch { repository.updateExercise(exercise.copy(exerciseName = exercise.exerciseName.trim())); repository.insertTemplateIfNotExists(exercise.exerciseName) }
    fun updateSets(exercise: Exercise, sets: List<SetLog>) = viewModelScope.launch {
        withPrCheck(exercise.exerciseName) { repository.updateExercise(WorkoutSets.apply(exercise, sets)) }
    }
    /** The round check: ticks every set (or clears them all). */
    fun toggleExerciseCompletion(exercise: Exercise) = viewModelScope.launch {
        val done = !exercise.isCompleted
        withPrCheck(exercise.exerciseName) { repository.updateExercise(WorkoutSets.apply(exercise, WorkoutSets.of(exercise).map { it.copy(done = done) })) }
    }

    // --- Achievements: medals and PRs, worked out from the log (see Achievements) ---
    val achievements: StateFlow<AchievementsState> = combine(
        repository.getAllExercises(), exerciseTemplates, userPreferences.achievementsSinceFlow, DateUtils.todayDateIdFlow
    ) { exercises, templates, since, today -> Achievements.compute(exercises, templates, since, LocalDate.parse(today)) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AchievementsState())

    /** A new PR (and the medal reached, when it went up a level) right after a tick. */
    data class PrCelebration(val exercise: String, val record: String, val newTier: MedalTier?)
    private val _celebrations = MutableSharedFlow<PrCelebration>(extraBufferCapacity = 4)
    val celebrations: SharedFlow<PrCelebration> = _celebrations.asSharedFlow()

    /** Runs [write] and celebrates when it gave [name] a new PR or medal (unticking never does). */
    private suspend fun withPrCheck(name: String, write: suspend () -> Unit) {
        val clean = name.trim()
        val since = userPreferences.achievementsSinceFlow.first()
        val category = exerciseTemplates.value.firstOrNull { it.name.equals(clean, ignoreCase = true) }?.category ?: ""
        val before = Achievements.forExercise(clean, category, repository.getExerciseHistory(clean), since)
        write()
        val after = Achievements.forExercise(clean, category, repository.getExerciseHistory(clean), since) ?: return
        val newPr = after.prs.size > (before?.prs?.size ?: 0)
        val tierUp = before != null && after.tier.ordinal > before.tier.ordinal
        if (newPr || tierUp) {
            _celebrations.tryEmit(PrCelebration(clean, after.prs.firstOrNull()?.records?.first() ?: "New best ${after.bestLabel}", if (tierUp) after.tier else null))
        }
    }

    /** Medals start over from today (the workout log stays); returns the old date for Undo. */
    suspend fun resetAchievements(): String {
        val old = userPreferences.achievementsSinceFlow.first()
        userPreferences.setAchievementsSince(DateUtils.getTodayDateId())
        return old
    }
    fun restoreAchievementsSince(dateId: String) = viewModelScope.launch { userPreferences.setAchievementsSince(dateId) }
    /** Trophy room also shows what isn't earned yet (greyed out); remembered. */
    val achievementsShowLocked: StateFlow<Boolean> = userPreferences.achievementsShowLockedFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    fun setAchievementsShowLocked(show: Boolean) = viewModelScope.launch { userPreferences.setAchievementsShowLocked(show) }
    fun deleteExercise(exercise: Exercise) = viewModelScope.launch { repository.deleteExercise(exercise) }
    fun restoreExercises(exercises: List<Exercise>) = viewModelScope.launch { exercises.forEach { repository.restoreExercise(it) } }
    /** Saves a routine; [onSaved] gets its id so later saves update it instead of adding a copy. */
    fun savePreset(id: Int, name: String, exercises: List<PresetExercise>, onSaved: (Int) -> Unit = {}) = viewModelScope.launch {
        val clean = exercises.map { it.copy(name = it.name.trim()) }
        val newId = repository.insertPreset(WorkoutPreset(id = id, presetName = name.trim(), exercises = clean))
        clean.forEach { repository.insertTemplateIfNotExists(it.name) }
        onSaved(if (id != 0) id else newId)
    }
    fun deletePreset(preset: WorkoutPreset) = viewModelScope.launch { repository.deletePreset(preset) }
    fun restorePreset(preset: WorkoutPreset) = viewModelScope.launch { repository.insertPreset(preset) }
    /** Logs a routine as one session: its exercises stay together even if the routine is done twice a day. */
    fun logPresetExercises(presetName: String, exercises: List<PresetExercise>, dateId: String? = null) = viewModelScope.launch {
        val session = UUID.randomUUID().toString()
        val day = dateId ?: DateUtils.getTodayDateId()
        exercises.forEach { p ->
            val planned = WorkoutSets.plan(p.sets, p.reps, p.weight, com.example.loom.data.repository.decodeList(p.weightListJson), p.isTimeBased, p.durationInSeconds)
            val sets = if (isPastDay(day)) planned.map { it.copy(done = true) } else planned
            val base = Exercise(dateId = day, exerciseName = p.name.trim(), isTimeBased = p.isTimeBased, presetName = presetName.trim(), sessionId = session)
            repository.restoreExercise(WorkoutSets.apply(base, sets))
        }
    }
    private fun isPastDay(dateId: String) = dateId < DateUtils.getTodayDateId()
    fun renameTemplate(template: ExerciseTemplate, newName: String) = viewModelScope.launch { repository.renameTemplate(template, newName) }
    fun deleteTemplate(template: ExerciseTemplate) = viewModelScope.launch { repository.deleteTemplate(template) }

    // --- Rest timer between sets ---
    val restEndsAt: StateFlow<Long> = com.example.loom.reminders.RestTimer.endsAt
    var restSeconds by androidx.compose.runtime.mutableIntStateOf(com.example.loom.reminders.RestTimer.seconds(appContext))
        private set
    fun startRest() = com.example.loom.reminders.RestTimer.start(appContext, restSeconds)
    fun stopRest() = com.example.loom.reminders.RestTimer.stop(appContext)
    fun chooseRestSeconds(seconds: Int) { restSeconds = seconds; com.example.loom.reminders.RestTimer.setSeconds(appContext, seconds) }
    /** Saves a routine (and its products into the library); today's ticks follow renames. */
    fun saveSkincareRoutine(routine: SkincareRoutine, previous: SkincareRoutine?, renamedProducts: Map<String, String>) = viewModelScope.launch {
        com.example.loom.data.repository.skincareProducts(routine.productsJson).forEach { repository.ensureSkincareProduct(it) }
        repository.saveSkincareRoutine(routine, previous, renamedProducts)
    }
    fun deleteSkincareRoutine(routine: SkincareRoutine) = viewModelScope.launch { repository.deleteSkincareRoutine(routine) }
    /** Library product for [name], created when it is new (no duplicates whatever the case). */
    suspend fun skincareProduct(name: String): SkincareProduct = repository.ensureSkincareProduct(SkincareProduct(name = name))
    fun updateLibraryProduct(oldName: String, updated: SkincareProduct) = viewModelScope.launch { repository.updateSkincareProductByName(oldName, updated) }
    fun setSkincareRoutineDone(routine: SkincareRoutine, done: Boolean) = viewModelScope.launch {
        repository.setSkincareRoutineDone(routine.name, com.example.loom.data.repository.skincareProductNames(routine.productsJson), done)
    }
    fun toggleSkincareStep(routine: SkincareRoutine, productName: String) = viewModelScope.launch {
        repository.toggleSkincareStep(routine.name, productName, com.example.loom.data.repository.skincareProductNames(routine.productsJson))
    }
    fun toggleFasting(start: Boolean, goalHours: Int) = viewModelScope.launch {
        if (start) userPreferences.setFastingState(true, System.currentTimeMillis(), goalHours) else userPreferences.setFastingState(false, 0L, goalHours)
        com.example.loom.reminders.ReminderScheduler.rescheduleAll(appContext, userPreferences)
    }
    fun logSleep(hours: Float, rating: Int, dateId: String = DateUtils.getTodayDateId()) = viewModelScope.launch { repository.editRecord(dateId) { it.copy(sleepHours = hours, sleepRating = rating) } }

    // --- Body measurements: every day that has some, newest values shown with their change ---
    @OptIn(ExperimentalCoroutinesApi::class)
    val measurementHistory: StateFlow<List<Pair<LocalDate, Map<String, Float>>>> = DateUtils.todayDateIdFlow
        .flatMapLatest { t -> val today = LocalDate.parse(t); repository.getRecordsBetween(today.minusDays(730), today) }
        .map { records ->
            records.mapNotNull { r ->
                val m = try { jsonParser.decodeFromString<Map<String, Float>>(r.measurementsJson.ifBlank { "{}" }) } catch (_: Exception) { emptyMap() }
                if (m.isEmpty()) null else LocalDate.parse(r.dateId) to m
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Updates a day's measurements (today when [dateId] is null): a value sets that field, null removes it. */
    fun logMeasurements(values: Map<String, Float?>, dateId: String? = null) = viewModelScope.launch {
        repository.editRecord(dateId ?: DateUtils.getTodayDateId()) { r ->
            val current = try { jsonParser.decodeFromString<Map<String, Float>>(r.measurementsJson.ifBlank { "{}" }) } catch (_: Exception) { emptyMap() }
            val merged = current.toMutableMap().apply { values.forEach { (k, v) -> if (v == null) remove(k) else put(k, v) } }
            r.copy(measurementsJson = Json.encodeToString(merged.toMap()))
        }
    }

    // --- Fasting history ---
    val fastingSessions: StateFlow<List<FastingSession>> = repository.getFastingSessions().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val fastingStreak: StateFlow<Streak> = combine(fastingSessions, DateUtils.todayDateIdFlow) { s, t -> FastingMath.streak(s, LocalDate.parse(t)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Streak())

    /** Ends the running fast and keeps it in the history. */
    fun endFast() = viewModelScope.launch {
        val start = userPreferences.fastingStartTimeFlow.first()
        val goal = userPreferences.fastingGoalHoursFlow.first()
        val now = System.currentTimeMillis()
        if (start in 1 until now) repository.insertFastingSession(FastingSession(startMillis = start, endMillis = now, goalHours = goal))
        userPreferences.setFastingState(false, 0L, goal)
        com.example.loom.reminders.ReminderScheduler.rescheduleAll(appContext, userPreferences)
    }

    /** Stops the running fast without keeping it (started by mistake). */
    fun discardFast() = toggleFasting(false, fastingGoalHours.value)

    fun setFastingGoal(hours: Int) = viewModelScope.launch {
        userPreferences.setFastingState(userPreferences.isFastingFlow.first(), userPreferences.fastingStartTimeFlow.first(), hours)
        com.example.loom.reminders.ReminderScheduler.rescheduleAll(appContext, userPreferences)
    }

    /** Moves the start of the running fast (e.g. "I stopped eating at 20:00"); never into the future. */
    fun setFastingStart(millis: Long) = viewModelScope.launch {
        userPreferences.setFastingState(true, millis.coerceAtMost(System.currentTimeMillis()), userPreferences.fastingGoalHoursFlow.first())
        com.example.loom.reminders.ReminderScheduler.rescheduleAll(appContext, userPreferences)
    }

    fun deleteFastingSession(session: FastingSession) = viewModelScope.launch { repository.deleteFastingSession(session) }
    fun restoreFastingSession(session: FastingSession) = viewModelScope.launch { repository.insertFastingSession(session) }
}