package com.example.loom.ui.home

import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt
import android.content.Context
import android.net.Uri
import androidx.annotation.Keep
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.loom.data.local.dao.SandboxDao
import com.example.loom.data.local.dao.TrackerDao
import com.example.loom.data.local.entity.*
import com.example.loom.data.local.preferences.UserPreferences
import com.example.loom.data.models.SandboxBlock
import com.example.loom.data.models.SandboxSpace
import com.example.loom.data.repository.TrackerRepository
import com.example.loom.data.repository.addJsonIds
import com.example.loom.data.repository.removeJsonIds
import com.example.loom.data.repository.toggleJsonId
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@Keep
data class SpaceBackupDto(
    val id: String,
    val title: String,
    val icon: String,
    val bannerUrl: String = "",
    val updatedAt: Long = 0L,
    val isPinned: Boolean = false,
    val tagsJson: String = "[]",
    val isPrivate: Boolean = false,
    val isDeleted: Boolean = false,
    val deletedAt: Long = 0L,
    val blocksJson: String? = null,
    val blocks: List<SandboxBlock>? = null
) {
    fun toDomainModel(): SandboxSpace {
        val finalBlocks = if (!blocks.isNullOrEmpty()) {
            blocks
        } else if (!blocksJson.isNullOrBlank()) {
            try { Json.decodeFromString<List<SandboxBlock>>(blocksJson) } catch (_: Exception) { emptyList() }
        } else {
            emptyList()
        }

        return SandboxSpace(
            id = id, title = title, icon = icon, bannerUrl = bannerUrl,
            updatedAt = updatedAt, isPinned = isPinned,
            tags = try { Json.decodeFromString(tagsJson) } catch (_: Exception) { emptyList() },
            isPrivate = isPrivate, isDeleted = isDeleted, blocks = finalBlocks,
            // Older backups have no deletion time: trashed spaces count from the import
            deletedAt = if (isDeleted && deletedAt == 0L) System.currentTimeMillis() else deletedAt
        )
    }
}

@Keep
data class LoomBackup(
    val backupVersion: Int = 1,
    val dailyRecords: List<DailyRecord> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val taskSections: List<TaskSection> = emptyList(),
    val exercises: List<Exercise> = emptyList(),
    val workoutPresets: List<WorkoutPreset> = emptyList(),
    val exerciseTemplates: List<ExerciseTemplate> = emptyList(),
    val diaryNotes: List<DiaryNote> = emptyList(),
    val noteTags: List<NoteTag> = emptyList(),
    val skincareProducts: List<SkincareProduct> = emptyList(),
    val skincareRoutines: List<SkincareRoutine> = emptyList(),
    val foodItems: List<FoodItem> = emptyList(),
    val notionSpaces: List<SpaceBackupDto> = emptyList(),
    val targetCalories: Int = 2800,
    val targetProtein: Int = 140,
    val targetCarbs: Int = 350,
    val targetFats: Int = 75,
    val defaultWaterIncrement: Int = 250,
    val appTheme: String = "System",
    val isBiometricEnabled: Boolean = true,
    val dayRolloverHour: Int = 2, // --- NEW: Added to Backup ---
    // v2+: every DataStore setting and the template store, restored verbatim
    val preferences: List<com.example.loom.data.backup.PrefBackup>? = null,
    val templatePrefs: List<com.example.loom.data.backup.PrefBackup>? = null,
    val reminderPrefs: List<com.example.loom.data.backup.PrefBackup>? = null,
    val habits: List<com.example.loom.data.local.entity.Habit> = emptyList(),
    val habitChecks: List<com.example.loom.data.local.entity.HabitCheck> = emptyList(),
    val fastingSessions: List<com.example.loom.data.local.entity.FastingSession> = emptyList(),
    val birthdays: List<com.example.loom.data.local.entity.Birthday> = emptyList()
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: Context,
    private val repository: TrackerRepository,
    private val userPreferences: UserPreferences,
    private val trackerDao: TrackerDao,
    private val sandboxDao: SandboxDao,
    private val backupManager: com.example.loom.data.backup.BackupManager,
    private val habitDao: com.example.loom.data.local.dao.HabitDao,
    private val birthdayDao: com.example.loom.data.local.dao.BirthdayDao,
    private val foodShortcuts: com.example.loom.data.food.FoodShortcuts,
    private val foodLogger: com.example.loom.data.food.FoodLogger
) : ViewModel(), com.example.loom.ui.food.MealLogging {

    // --- User Name State ---
    val userName: StateFlow<String> = userPreferences.userNameFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    /** The profile picture's address (setting "profile_photo", as on the laptop) */
    val profilePhoto: StateFlow<String> = userPreferences.stringFlow(com.example.loom.ui.components.ProfilePhoto.KEY)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    fun setProfilePhoto(url: String?) = viewModelScope.launch { userPreferences.setString(com.example.loom.ui.components.ProfilePhoto.KEY, url) }

    /** Today's birthdays for Home: yours (with the age you turn) and everyone else's */
    val todayBirthdays: StateFlow<com.example.loom.data.birthdays.TodayBirthdays> = kotlinx.coroutines.flow.combine(
        birthdayDao.observeAll(), userPreferences.intFlow(com.example.loom.data.birthdays.BirthdayMath.MY_BIRTHDAY_KEY), com.example.loom.util.DateUtils.todayDateIdFlow
    ) { list, myId, todayId -> com.example.loom.data.birthdays.BirthdayMath.today(list, myId, java.time.LocalDate.parse(todayId), userPreferences.getString("birth_date")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.example.loom.data.birthdays.TodayBirthdays())

    /** null until the saved name has loaded, so the welcome dialog never flashes for returning users. */
    val loadedUserName: StateFlow<String?> = userPreferences.userNameFlow.map<String, String?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun saveUserName(name: String) = viewModelScope.launch {
        userPreferences.saveUserName(name)
    }

    // --- Dashboard State ---
    val hiddenHomeCards: StateFlow<Set<String>> = userPreferences.hiddenHomeCardsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun toggleHomeCardVisibility(cardName: String, isVisible: Boolean) = viewModelScope.launch {
        userPreferences.toggleHomeCardVisibility(cardName, isVisible)
    }

    val isBiometricEnabled: StateFlow<Boolean> = userPreferences.biometricEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    /** null while loading, so Settings doesn't flash the switch on before the real value arrives. */
    val biometricSetting: StateFlow<Boolean?> = userPreferences.biometricEnabledFlow.map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setBiometricEnabled(enabled: Boolean) = viewModelScope.launch {
        userPreferences.setBiometricEnabled(enabled)
    }

    val appTheme: StateFlow<String> = userPreferences.appThemeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "System")

    val dynamicColor: StateFlow<Boolean> = userPreferences.dynamicColorFlow.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val amoled: StateFlow<Boolean> = userPreferences.amoledFlow.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val accentColor: StateFlow<Int> = userPreferences.accentColorFlow.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val calendarSystem: StateFlow<String> = userPreferences.calendarSystemFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Gregorian")
    val weekStart: StateFlow<String> = userPreferences.weekStartFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "SUNDAY")
    fun setDynamicColor(on: Boolean) = viewModelScope.launch { userPreferences.setDynamicColor(on) }
    fun setAmoled(on: Boolean) = viewModelScope.launch { userPreferences.setAmoled(on) }

    /** The festive look and its snow (this phone's choice, as on the laptop) */
    val festive: StateFlow<Boolean> = userPreferences.boolFlow("festive").stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val festiveSnow: StateFlow<Boolean> = userPreferences.boolFlow("festive_snow", true).stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val festiveKeepAccent: StateFlow<Boolean> = userPreferences.boolFlow("festive_keep_accent").stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val birthDate: StateFlow<String> = userPreferences.stringFlow("birth_date").stateIn(viewModelScope, SharingStarted.Eagerly, "")
    fun setBirthDate(value: String) = viewModelScope.launch { userPreferences.setString("birth_date", value.ifBlank { null }) }
    suspend fun setUnits(imperial: Boolean) = userPreferences.setString("units", if (imperial) "imperial" else "metric")
    fun setFestive(key: String, on: Boolean) = viewModelScope.launch { userPreferences.setBool(key, on) }
    val homeCardOrder: StateFlow<List<String>> = userPreferences.homeCardOrderFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun saveHomeCardOrder(order: List<String>) = viewModelScope.launch { userPreferences.saveHomeCardOrder(order) }
    val tasksKanban: StateFlow<Boolean> = userPreferences.tasksKanbanFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    fun setTasksKanban(on: Boolean) = viewModelScope.launch { userPreferences.setTasksKanban(on) }
    fun setAccentColor(argb: Int) = viewModelScope.launch { userPreferences.setAccentColor(argb) }
    fun setCalendarSystem(system: String) = viewModelScope.launch { userPreferences.setCalendarSystem(system) }
    fun setWeekStart(day: String) = viewModelScope.launch { userPreferences.setWeekStart(day) }

    fun setAppTheme(theme: String) = viewModelScope.launch {
        userPreferences.saveAppTheme(theme)
    }

    // --- NEW: Night Owl Mode State ---
    val dayRolloverHour: StateFlow<Int> = userPreferences.dayRolloverHourFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 2)

    fun setDayRolloverHour(hour: Int) = viewModelScope.launch {
        userPreferences.saveDayRolloverHour(hour)
        com.example.loom.util.DateUtils.rolloverOffsetHours = hour
    }

    val todayRecord: StateFlow<DailyRecord?> = repository.getTodayRecord()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val consumedFoods: StateFlow<List<ConsumedFoodLog>> = todayRecord
        .map { try { Json.decodeFromString<List<ConsumedFoodLog>>(it?.consumedFoodsJson ?: "[]") } catch (_: Exception) { emptyList() } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Decoding every space is costly, so it only happens while some card is pinned to Home
    @OptIn(ExperimentalCoroutinesApi::class)
    val allSpaces: StateFlow<List<SandboxSpace>> = sandboxDao.observeHasPinned("Home").distinctUntilChanged()
        .flatMapLatest { hasPinned ->
            if (hasPinned) sandboxDao.getActiveSpaces().map { entities -> entities.map { it.toDomainModel() } } else flowOf(emptyList())
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pinnedHomeCards: StateFlow<List<Pair<SandboxSpace, SandboxBlock>>> = allSpaces.map { spaces ->
        val cards = mutableListOf<Pair<SandboxSpace, SandboxBlock>>()
        spaces.filter { !it.isDeleted && !it.isPrivate }.forEach { space ->
            val foundCards = com.example.loom.ui.sandbox.findPinnedCards(space.blocks, "Home")
            foundCards.forEach { card -> cards.add(Pair(space, card)) }
        }
        cards
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveWidgetCard(spaceId: String, card: SandboxBlock) = com.example.loom.ui.sandbox.PinnedCardSaver.save(sandboxDao, spaceId, card)
    fun deleteWidgetCard(spaceId: String, cardId: String) = com.example.loom.ui.sandbox.PinnedCardSaver.delete(sandboxDao, spaceId, cardId)

    val completedSkincareRoutines: StateFlow<List<String>> = todayRecord
        .map { try { Json.decodeFromString<List<String>>(it?.completedSkincareRoutinesJson ?: "[]") } catch (_: Exception) { emptyList() } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val completedSkincareSteps: StateFlow<List<String>> = todayRecord
        .map { try { Json.decodeFromString<List<String>>(it?.completedSkincareStepsJson ?: "[]") } catch (_: Exception) { emptyList() } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTasks: StateFlow<List<Task>> = repository.getAllTasks().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allTaskSections: StateFlow<List<TaskSection>> = repository.getAllTaskSections().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val targetCalories: StateFlow<Int> = userPreferences.targetCaloriesFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 2800)
    val targetProtein: StateFlow<Int> = userPreferences.targetProteinFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 140)
    val targetCarbs: StateFlow<Int> = userPreferences.targetCarbsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 350)
    val targetFats: StateFlow<Int> = userPreferences.targetFatsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 75)
    val defaultWaterIncrement: StateFlow<Int> = userPreferences.defaultWaterIncrementFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 250)

    // Tasks' own tags (kept apart from the Journal's, as on the laptop)
    private val tagScopeVersion = MutableStateFlow(0)
    val allNoteTags: StateFlow<List<NoteTag>> = kotlinx.coroutines.flow.combine(repository.getAllNoteTags(), repository.getAllTasks(), repository.getAllDiaryNotes(), tagScopeVersion) { rows, tasks, notes, _ ->
        com.example.loom.data.tags.TagScopes.place(appContext, rows, tasks.flatMap { com.example.loom.data.repository.decodeList<String>(it.tagsJson) }.toSet(), notes.mapTo(HashSet()) { it.tag })
        com.example.loom.data.tags.TagScopes.scoped(appContext, rows, com.example.loom.data.tags.TagScopes.TASK)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pinnedSkincareRoutines: StateFlow<List<SkincareRoutine>> = repository.getPinnedSkincareRoutines().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())


    private val _foodSearchQuery = MutableStateFlow("")

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    val waterDailyGoal: StateFlow<Int> = userPreferences.waterDailyGoalFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 3000)

    private val _selectedFoodVariants = MutableStateFlow<List<FoodItem>>(emptyList())
    override val selectedFoodVariants: StateFlow<List<FoodItem>> = _selectedFoodVariants.asStateFlow()

    override fun fetchFoodVariants(foodName: String) { viewModelScope.launch(Dispatchers.IO) { _selectedFoodVariants.value = foodLogger.variants(foodName) } }
    override fun clearFoodVariants() { _selectedFoodVariants.value = emptyList() }

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    override val foodSearch: StateFlow<Pair<String, List<FoodItem>>> = _foodSearchQuery
        .debounce(300.milliseconds)
        .flatMapLatest { foodLogger.search(it) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "" to emptyList())

    override val favoriteFoods: StateFlow<Set<String>> = foodShortcuts.favorites.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())
    override fun toggleFavoriteFood(name: String) { viewModelScope.launch { foodShortcuts.toggleFavorite(name) } }
    override fun deleteFoodFromPantry(food: FoodItem) { viewModelScope.launch(Dispatchers.IO) { foodLogger.deleteFromPantry(food) } }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            // --- NEW: Instantly sync the Rollover hour to DateUtils on launch ---
            userPreferences.dayRolloverHourFlow.collect { hour ->
                com.example.loom.util.DateUtils.rolloverOffsetHours = hour
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.initializeTodayRecord()
            repository.prepopulateTemplatesIfEmpty()
            repository.prepopulateTagsIfEmpty()
            repository.prepopulateTaskSectionsIfEmpty()
            repository.prepopulateSkincareProductsIfEmpty()

            // The Daily Agenda card became quick tasks: today's agenda lines move over once
            val agenda = userPreferences.takeAgendaForToday()
            if (agenda.isNotBlank()) {
                val section = defaultSectionId()
                val now = System.currentTimeMillis()
                AgendaMigration.parse(agenda).forEach { (title, done) ->
                    repository.insertTask(Task(
                        title = title, targetDate = com.example.loom.util.DateUtils.getTodayDateId(), sectionId = section,
                        isCompleted = done, status = if (done) "DONE" else "TO DO", completionDateMillis = if (done) now else 0L
                    ))
                }
            }
        }
    }

    private suspend fun defaultSectionId(): Int = repository.getAllTaskSections().first().firstOrNull()?.id ?: 1

    /** Quick-add from the Tasks card: a task due today in the first section. */
    fun addQuickTask(title: String) = viewModelScope.launch(Dispatchers.IO) {
        repository.insertTask(Task(title = title, targetDate = com.example.loom.util.DateUtils.getTodayDateId(), sectionId = defaultSectionId()))
    }

    fun exportDatabase(context: Context, uri: Uri, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val out = context.contentResolver.openOutputStream(uri) ?: error("Could not open file")
                out.use { backupManager.writeZip(it) }
                launch(Dispatchers.Main) { onSuccess() }
            } catch (e: Exception) {
                android.util.Log.e("BackupManager", "Export failed", e)
                launch(Dispatchers.Main) { onError(e.message ?: "Unknown Error") }
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Daily records (calories, macros, water, sleep, weight) as a CSV file for spreadsheets. */
    fun exportCsv(context: Context, uri: Uri, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val csv = com.example.loom.data.backup.DailyCsv.build(trackerDao.getAllDailyRecords().first())
                (context.contentResolver.openOutputStream(uri) ?: error("Could not open file")).use { it.write(csv.toByteArray()) }
                launch(Dispatchers.Main) { onSuccess() }
            } catch (e: Exception) {
                android.util.Log.e("BackupManager", "CSV export failed", e)
                launch(Dispatchers.Main) { onError(e.message ?: "Unknown error") }
            }
        }
    }

    fun importDatabase(context: Context, uri: Uri, onSuccess: (skippedItems: Int) -> Unit, onError: (String) -> Unit) =
        restoreWith({ context.contentResolver.openInputStream(uri) ?: error("Could not open file") }, onSuccess, onError)

    /** A copy Loom saved by itself before an import or an erase (filesDir/backups). */
    data class SafetyCopy(val path: String, val label: String, val createdAt: Long)

    fun listSafetyCopies(context: Context): List<SafetyCopy> =
        java.io.File(context.filesDir, "backups").listFiles { f -> f.isFile && f.name.endsWith(".json") }.orEmpty()
            .map { f ->
                val label = when {
                    f.name.startsWith("pre-import") -> "Before an import"
                    f.name.startsWith("pre-wipe") -> "Before erasing data"
                    else -> "Safety copy"
                }
                SafetyCopy(f.absolutePath, label, f.lastModified())
            }
            .sortedByDescending { it.createdAt }

    fun restoreSafetyCopy(path: String, onSuccess: (skippedItems: Int) -> Unit, onError: (String) -> Unit) =
        restoreWith({ java.io.File(path).inputStream() }, onSuccess, onError)

    private fun restoreWith(open: () -> java.io.InputStream, onSuccess: (Int) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val skipped = open().use { backupManager.restoreFrom(it) }

                repository.initializeTodayRecord()
                repository.prepopulateTemplatesIfEmpty()
                repository.prepopulateTagsIfEmpty()
                repository.prepopulateTaskSectionsIfEmpty()
                repository.prepopulateSkincareProductsIfEmpty()

                launch(Dispatchers.Main) { onSuccess(skipped) }
            } catch (e: Exception) {
                android.util.Log.e("BackupManager", "Import failed", e)
                launch(Dispatchers.Main) { onError("${e.javaClass.simpleName}: ${e.message ?: "Invalid Backup File"}") }
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun wipeAllData(context: Context, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                // Last-resort copy in app storage in case the wipe was a mistake: no copy, no wipe
                backupManager.writeSafetyCopy("pre-wipe") ?: throw IllegalStateException("Couldn't save a safety copy first, so nothing was erased")
                backupManager.wipeDatabase()

                // "Wipe database and preferences" must also clear bio data, supplements, name and PIN
                userPreferences.clearAll()
                com.example.loom.util.SecurityManager.clearPin(context)
                // ...and everything kept outside the database: reminders, weekly backups (which would
                // otherwise keep running and rotate out the real backups), Health Connect, photos
                com.example.loom.reminders.ReminderSettings.clear(context)
                com.example.loom.reminders.ReminderScheduler.rescheduleAll(context, userPreferences)
                com.example.loom.data.backup.AutoBackup.reset(context)
                com.example.loom.data.health.HealthConnectSync.setEnabled(context, false)
                context.filesDir.listFiles { f -> f.name.startsWith("media_") }?.forEach { it.delete() }
                // Small stores outside the database, timers, unlocks and caches
                listOf("loom_templates", "spaces_hub", "loom_rest_timer", "loom_prefs", "loom_focus_timers").forEach { name ->
                    context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().apply()
                }
                com.example.loom.reminders.RestTimer.stop(context)
                com.example.loom.reminders.FocusTimer.cancelAll(context)
                com.example.loom.util.SecurityManager.diaryUnlocked = false
                com.example.loom.util.SecurityManager.spacesUnlocked = false
                com.example.loom.util.SecurityManager.unlockedSpaceIds.clear()
                java.io.File(context.cacheDir, "emergency_backup.json").delete()
                java.io.File(context.cacheDir, "image_cache").deleteRecursively()

                repository.initializeTodayRecord()
                repository.prepopulateTemplatesIfEmpty()
                repository.prepopulateTagsIfEmpty()
                repository.prepopulateTaskSectionsIfEmpty()
                repository.prepopulateSkincareProductsIfEmpty()

                launch(Dispatchers.Main) { onSuccess() }
            } catch (e: Exception) {
                launch(Dispatchers.Main) { onError(e.message ?: "Failed to wipe data") }
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun syncHealthConnect(context: Context, onResult: (String) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        val msg = try {
            com.example.loom.data.health.HealthConnectSync.sync(context.applicationContext, repository)
        } catch (e: Exception) {
            android.util.Log.e("HealthConnect", "Sync failed", e)
            "Health Connect sync failed: ${e.message ?: e.javaClass.simpleName}"
        }
        launch(Dispatchers.Main) { onResult(msg) }
    }

    fun rescheduleReminders(context: Context) = viewModelScope.launch(Dispatchers.IO) {
        com.example.loom.reminders.ReminderScheduler.rescheduleAll(context.applicationContext, userPreferences)
    }

    fun addWater() = viewModelScope.launch(Dispatchers.IO) { repository.addWater(userPreferences.defaultWaterIncrementFlow.first()) }
    fun removeWater() = viewModelScope.launch(Dispatchers.IO) { repository.removeWater(userPreferences.defaultWaterIncrementFlow.first()) }

    override val foodLang: StateFlow<String> = foodLogger.lang.stateIn(viewModelScope, SharingStarted.Eagerly, "all")
    override fun setFoodLang(lang: String) { viewModelScope.launch { foodLogger.setLang(lang) } }
    override fun updateFoodSearchQuery(query: String) {
        _foodSearchQuery.value = query
    }

    override fun addFoodItemToPantry(food: FoodItem) { viewModelScope.launch(Dispatchers.IO) { foodLogger.addToPantry(food) } }

    override fun logFoodItem(food: FoodItem, servings: Float) { viewModelScope.launch(Dispatchers.IO) { foodLogger.logFood(food, servings) } }

    // Ticking a step also logs the routine for today, so Health and the Today card agree
    // Same rules as Health: a ticked step logs the routine, the last unticked step clears it
    fun toggleSkincareStep(routineName: String, productName: String, products: List<String>) = viewModelScope.launch(Dispatchers.IO) {
        repository.toggleSkincareStep(routineName, productName, products)
    }

    fun toggleAllSkincareSteps(routineName: String, products: List<String>, isCompleted: Boolean) = viewModelScope.launch(Dispatchers.IO) {
        repository.setSkincareRoutineDone(routineName, products, isCompleted)
    }

    fun saveSkincareRoutine(routine: SkincareRoutine) = viewModelScope.launch(Dispatchers.IO) { repository.saveSkincareRoutine(routine) }

    fun addTask(task: Task, reminder: com.example.loom.data.tasks.TaskExtras.Reminder? = null, rule: com.example.loom.data.tasks.TaskExtras.Rule? = null) = viewModelScope.launch(Dispatchers.IO) {
        val id = repository.insertTask(task).toInt()
        if (reminder != null || rule != null) setTaskExtras(id, reminder, rule)
    }
    fun updateTask(task: Task) = viewModelScope.launch(Dispatchers.IO) { repository.updateTask(task) }

    /** Saves the task editor; marking a recurring task done there must still spawn the next one. */
    fun saveEditedTask(previous: Task, edited: Task, reminder: com.example.loom.data.tasks.TaskExtras.Reminder?, rule: com.example.loom.data.tasks.TaskExtras.Rule?) = viewModelScope.launch(Dispatchers.IO) {
        setTaskExtras(edited.id, reminder, rule)
        if (edited.isCompleted && !previous.isCompleted && edited.isRecurring && edited.recurringInterval != "NONE") {
            spawnNextRecurringTask(edited)
            repository.updateTask(edited.copy(isRecurring = false))
        } else {
            repository.updateTask(edited)
        }
    }

    fun updateTaskStatus(task: Task, newStatus: String) = viewModelScope.launch(Dispatchers.IO) {
        val isNowDone = newStatus == "DONE"
        val wasDone = task.isCompleted

        val completionTime = if (isNowDone && !wasDone) {
            System.currentTimeMillis()
        } else if (isNowDone) {
            task.completionDateMillis
        } else {
            0L
        }

        if (isNowDone && !wasDone && task.isRecurring && task.recurringInterval != "NONE") {
            spawnNextRecurringTask(task)
            repository.updateTask(task.copy(status = newStatus, isCompleted = true, isRecurring = false, completionDateMillis = completionTime))
        } else {
            repository.updateTask(task.copy(status = newStatus, isCompleted = isNowDone, completionDateMillis = completionTime))
        }
    }

    fun toggleTaskCompletion(task: Task) {
        val newStatus = if (task.isCompleted) "TO DO" else "DONE"
        updateTaskStatus(task, newStatus)
    }

    // Quick taps on two subtasks each start from the latest saved task, one after the other
    private val subtaskLock = kotlinx.coroutines.sync.Mutex()
    fun toggleSubtaskCompletion(task: Task, subtaskId: String) = viewModelScope.launch(Dispatchers.IO) {
        subtaskLock.withLock {
            try {
                val latest = repository.getTaskById(task.id) ?: task
                val subtasks = Json.decodeFromString<List<SubTask>>(latest.subtasksJson).toMutableList()
                val index = subtasks.indexOfFirst { it.id == subtaskId }
                if (index != -1) {
                    subtasks[index] = subtasks[index].copy(isCompleted = !subtasks[index].isCompleted)
                    repository.updateTask(latest.copy(subtasksJson = Json.encodeToString(subtasks)))
                }
            } catch (_: Exception) { }
        }
    }

    private suspend fun spawnNextRecurringTask(task: Task) {
        val currentDate = try { LocalDate.parse(task.targetDate) } catch (_: Exception) { com.example.loom.util.DateUtils.getLogicalToday() }
        // The task's own repeat rule (nth weekday, from when finished, until), kept on this phone as on the laptop
        val rule = com.example.loom.data.tasks.TaskExtras.ruleOf(appContext, task.id)
        val nextDate = if (rule != null) com.example.loom.data.tasks.TaskExtras.nextWithRule(task, rule, com.example.loom.util.DateUtils.getLogicalToday())
            else com.example.loom.util.Recurrence.next(currentDate, task.recurringInterval)
        val nextDateStr = nextDate?.toString() ?: return // past its end date: no more repeats

        val subtasks = try { Json.decodeFromString<List<SubTask>>(task.subtasksJson) } catch (_: Exception) { emptyList() }
        val resetSubtasks = subtasks.map { it.copy(isCompleted = false) }

        val nextTask = task.copy(
            id = 0,
            targetDate = nextDateStr,
            isCompleted = false,
            status = "TO DO",
            completionDateMillis = 0L,
            subtasksJson = Json.encodeToString(resetSubtasks)
        )
        val newId = repository.insertTask(nextTask).toInt()
        // The next copy keeps the same rule and reminder
        rule?.let { com.example.loom.data.tasks.TaskExtras.setRule(appContext, newId, it) }
        com.example.loom.data.tasks.TaskExtras.reminderOf(appContext, task.id)?.let { com.example.loom.data.tasks.TaskExtras.setReminder(appContext, newId, it) }
        rearmReminders()
    }

    /** A task's due time and reminder, and its extra repeat rule (this phone's own, by task id) */
    fun taskReminder(id: Int) = com.example.loom.data.tasks.TaskExtras.reminderOf(appContext, id)
    fun taskRule(id: Int) = com.example.loom.data.tasks.TaskExtras.ruleOf(appContext, id)
    fun setTaskExtras(id: Int, reminder: com.example.loom.data.tasks.TaskExtras.Reminder?, rule: com.example.loom.data.tasks.TaskExtras.Rule?) {
        if (id <= 0) return
        com.example.loom.data.tasks.TaskExtras.setReminder(appContext, id, reminder)
        com.example.loom.data.tasks.TaskExtras.setRule(appContext, id, rule)
        rearmReminders()
    }
    private fun rearmReminders() = viewModelScope.launch(Dispatchers.IO) { com.example.loom.reminders.ReminderScheduler.rescheduleAll(appContext, userPreferences) }

    // A deleted task's reminder and rule, kept for its Undo (its id can be given to a new task)
    private val deletedExtras = mutableMapOf<Int, Pair<com.example.loom.data.tasks.TaskExtras.Reminder?, com.example.loom.data.tasks.TaskExtras.Rule?>>()
    fun deleteTask(task: Task) = viewModelScope.launch(Dispatchers.IO) {
        deletedExtras[task.id] = taskReminder(task.id) to taskRule(task.id)
        com.example.loom.data.tasks.TaskExtras.forget(appContext, task.id)
        repository.deleteTask(task)
        rearmReminders()
    }
    /** Undo for [deleteTask]: puts the task back with its original id. */
    fun restoreTask(task: Task) = viewModelScope.launch(Dispatchers.IO) {
        repository.insertTask(task)
        deletedExtras.remove(task.id)?.let { (r, rule) -> if (r != null || rule != null) setTaskExtras(task.id, r, rule) }
    }
    fun addTaskSection(name: String, order: Int = 0) = viewModelScope.launch(Dispatchers.IO) { repository.insertTaskSection(TaskSection(name = name, orderIndex = order)) }
    fun deleteTaskSection(section: TaskSection) = viewModelScope.launch(Dispatchers.IO) { repository.deleteTaskSection(section) }

    fun addNoteTag(name: String, colorHex: String) = viewModelScope.launch(Dispatchers.IO) {
        com.example.loom.data.tags.TagScopes.add(appContext, name.trim(), com.example.loom.data.tags.TagScopes.TASK); repository.insertNoteTag(name.trim(), colorHex); tagScopeVersion.value++
    }
    /** Takes a tag off Tasks (and off every task); the tag itself goes only when the Journal doesn't use it either */
    fun deleteNoteTag(tag: NoteTag) = viewModelScope.launch(Dispatchers.IO) {
        repository.getAllTasks().first().filter { tag.name in com.example.loom.data.repository.decodeList<String>(it.tagsJson) }.forEach { t ->
            repository.updateTask(t.copy(tagsJson = Json.encodeToString(com.example.loom.data.repository.decodeList<String>(t.tagsJson) - tag.name)))
        }
        if (com.example.loom.data.tags.TagScopes.remove(appContext, tag.name, com.example.loom.data.tags.TagScopes.TASK)) repository.deleteNoteTag(tag)
        tagScopeVersion.value++
    }

    override fun logManualMeal(name: String, cals: Int, pro: Int, carbs: Int, fats: Int) { viewModelScope.launch(Dispatchers.IO) { foodLogger.logManual(name, cals, pro, carbs, fats) } }

    fun removeConsumedFoodLog(log: ConsumedFoodLog) = viewModelScope.launch(Dispatchers.IO) {
        repository.removeConsumedFood(log.id)
    }

    /** Undo for [removeConsumedFoodLog]. */
    fun restoreConsumedFoodLog(log: ConsumedFoodLog) = viewModelScope.launch(Dispatchers.IO) {
        repository.addConsumedFood(log)
    }

    private val _shortcutAction = MutableStateFlow<String?>(null)
    val shortcutAction: StateFlow<String?> = _shortcutAction.asStateFlow()

    fun setShortcutAction(action: String) {
        _shortcutAction.value = action
    }

    fun clearShortcutAction() {
        _shortcutAction.value = null
    }
}