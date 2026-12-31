package com.example.loom.data.local.preferences

import kotlin.math.roundToInt
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import javax.inject.Inject

private val Context.dataStore by preferencesDataStore(name = "user_settings")

class UserPreferences @Inject constructor(private val context: Context) {

    companion object {
        val USER_NAME = stringPreferencesKey("user_name")

        val WEIGHT = floatPreferencesKey("bio_weight")
        val HEIGHT = intPreferencesKey("bio_height")
        val AGE = intPreferencesKey("bio_age")
        val GENDER = stringPreferencesKey("bio_gender")
        val ACTIVITY_LEVEL = stringPreferencesKey("bio_activity")
        val FITNESS_GOAL = stringPreferencesKey("bio_goal")

        val BODY_FAT = floatPreferencesKey("bio_body_fat")
        val DIET_TYPE = stringPreferencesKey("bio_diet_type")
        val PHASE_START_TIME = longPreferencesKey("bio_phase_start")
        val PHASE_WEEKS = intPreferencesKey("bio_phase_weeks")
        val PHASE_START_WEIGHT = floatPreferencesKey("bio_phase_start_weight")
        val CALORIE_CYCLING = booleanPreferencesKey("bio_calorie_cycling")

        val TARGET_CALORIES = intPreferencesKey("target_calories")
        val TARGET_PROTEIN = intPreferencesKey("target_protein")
        val TARGET_CARBS = intPreferencesKey("target_carbs")
        val TARGET_FATS = intPreferencesKey("target_fats")

        val DEFAULT_WATER_ML = intPreferencesKey("default_water_ml")
        val DEFAULT_CONTAINER_ID = stringPreferencesKey("default_container_id")
        val WATER_DAILY_GOAL = intPreferencesKey("water_daily_goal")
        val AUTO_WATER_GOAL = booleanPreferencesKey("auto_water_goal")
        val CUSTOM_WATER_CONTAINERS = stringPreferencesKey("custom_water_containers")

        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val APP_THEME = stringPreferencesKey("app_theme")

        val DAY_ROLLOVER_HOUR = intPreferencesKey("day_rollover_hour")

        val FASTING_START_TIME = longPreferencesKey("fasting_start_time")
        val FASTING_GOAL_HOURS = intPreferencesKey("fasting_goal_hours")
        val IS_FASTING = booleanPreferencesKey("is_fasting")

        val HIDDEN_HEALTH_CARDS = stringPreferencesKey("hidden_health_cards")

        val HIDDEN_HOME_CARDS = stringPreferencesKey("hidden_home_cards")
        val AGENDA_TEXT = stringPreferencesKey("agenda_text")
        val AGENDA_DATE = stringPreferencesKey("agenda_date")

        val SUPPLEMENTS_ROSTER = stringPreferencesKey("supplements_roster")
        val SUPPLEMENT_CATEGORIES = stringPreferencesKey("supplement_categories")

        val FAVORITE_FOODS = stringSetPreferencesKey("favorite_foods")

        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AMOLED = booleanPreferencesKey("amoled_black")
        val ACCENT_COLOR = intPreferencesKey("accent_color") // ARGB; 0 = default sage
        val CALENDAR_SYSTEM = stringPreferencesKey("calendar_system") // "Gregorian" or "Jalali"
        val WEEK_START = stringPreferencesKey("week_start") // "SUNDAY", "MONDAY" or "SATURDAY"
        val MEAL_TEMPLATES = stringPreferencesKey("meal_templates")
        val TASKS_KANBAN = booleanPreferencesKey("tasks_kanban")
        val HOME_CARD_ORDER = stringPreferencesKey("home_card_order")
        val HEALTH_CARD_ORDER = stringPreferencesKey("health_card_order")
        val EXERCISE_LIBRARY_VERSION = intPreferencesKey("exercise_library_version")
        val ACHIEVEMENTS_SINCE = stringPreferencesKey("achievements_since")
        val ACHIEVEMENTS_SHOW_LOCKED = booleanPreferencesKey("achievements_show_locked")
    }

    val userNameFlow: Flow<String> = context.dataStore.data.map { it[USER_NAME] ?: "" }

    val hiddenHealthCardsFlow: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        try {
            val json = preferences[HIDDEN_HEALTH_CARDS] ?: "[]"
            kotlinx.serialization.json.Json.decodeFromString<Set<String>>(json)
        } catch (_: Exception) {
            emptySet()
        }
    }

    val hiddenHomeCardsFlow: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        try {
            val json = preferences[HIDDEN_HOME_CARDS] ?: "[]"
            kotlinx.serialization.json.Json.decodeFromString<Set<String>>(json)
        } catch (_: Exception) {
            emptySet()
        }
    }

    val fastingStartTimeFlow: Flow<Long> = context.dataStore.data.map { it[FASTING_START_TIME] ?: 0L }
    val fastingGoalHoursFlow: Flow<Int> = context.dataStore.data.map { it[FASTING_GOAL_HOURS] ?: 16 }
    val isFastingFlow: Flow<Boolean> = context.dataStore.data.map { it[IS_FASTING] ?: false }

    val appThemeFlow: Flow<String> = context.dataStore.data.map { it[APP_THEME] ?: "System" }

    val dayRolloverHourFlow: Flow<Int> = context.dataStore.data.map { it[DAY_ROLLOVER_HOUR] ?: 2 }

    val weightFlow: Flow<Float> = context.dataStore.data.map { it[WEIGHT] ?: 70f }
    val heightFlow: Flow<Int> = context.dataStore.data.map { it[HEIGHT] ?: 175 }
    val ageFlow: Flow<Int> = context.dataStore.data.map { it[AGE] ?: 21 }
    /** False until the user saves a profile (or logs a weight); the flows above fall back to defaults. */
    val profileSetFlow: Flow<Boolean> = context.dataStore.data.map { it[AGE] != null || it[HEIGHT] != null || it[WEIGHT] != null }
    val genderFlow: Flow<String> = context.dataStore.data.map { it[GENDER] ?: "Male" }
    val activityFlow: Flow<String> = context.dataStore.data.map { it[ACTIVITY_LEVEL] ?: "Moderate" }
    val goalFlow: Flow<String> = context.dataStore.data.map { it[FITNESS_GOAL] ?: "Maintain" }

    val bodyFatFlow: Flow<Float> = context.dataStore.data.map { it[BODY_FAT] ?: 0f }
    val dietTypeFlow: Flow<String> = context.dataStore.data.map { it[DIET_TYPE] ?: "Balanced" }
    val phaseStartTimeFlow: Flow<Long> = context.dataStore.data.map { it[PHASE_START_TIME] ?: System.currentTimeMillis() }
    val phaseWeeksFlow: Flow<Int> = context.dataStore.data.map { it[PHASE_WEEKS] ?: 12 }
    /** Weight when the current phase began (0 = unknown); "change" on the Body & Goals card is measured from it. */
    val phaseStartWeightFlow: Flow<Float> = context.dataStore.data.map { it[PHASE_START_WEIGHT] ?: 0f }
    val calorieCyclingFlow: Flow<Boolean> = context.dataStore.data.map { it[CALORIE_CYCLING] ?: false }

    val targetCaloriesFlow: Flow<Int> = context.dataStore.data.map { it[TARGET_CALORIES] ?: 2800 }
    val targetProteinFlow: Flow<Int> = context.dataStore.data.map { it[TARGET_PROTEIN] ?: 140 }
    val targetCarbsFlow: Flow<Int> = context.dataStore.data.map { it[TARGET_CARBS] ?: 350 }
    val targetFatsFlow: Flow<Int> = context.dataStore.data.map { it[TARGET_FATS] ?: 75 }

    val defaultWaterIncrementFlow: Flow<Int> = context.dataStore.data.map { it[DEFAULT_WATER_ML] ?: 250 }
    val waterDailyGoalFlow: Flow<Int> = context.dataStore.data.map { it[WATER_DAILY_GOAL] ?: 3000 }
    val autoWaterGoalFlow: Flow<Boolean> = context.dataStore.data.map { it[AUTO_WATER_GOAL] ?: true }

    val customWaterContainersFlow: Flow<String> = context.dataStore.data.map {
        it[CUSTOM_WATER_CONTAINERS] ?: """[{"id":"1","name":"Glass","iconEmoji":"LocalDrink","volumeMl":250,"hydrationFactor":1.0},{"id":"2","name":"Shaker","iconEmoji":"LocalCafe","volumeMl":600,"hydrationFactor":1.0},{"id":"3","name":"Bottle","iconEmoji":"WaterDrop","volumeMl":1500,"hydrationFactor":1.0}]"""
    }

    // --- FIX: Cleared out the default pre-populated vitamins! ---
    private val defaultSupplements = "[]"
    val supplementsRosterFlow: Flow<String> = context.dataStore.data.map { it[SUPPLEMENTS_ROSTER] ?: defaultSupplements }

    private val defaultCategories = """["Supplement", "Medication", "Pre-workout"]"""
    val supplementCategoriesFlow: Flow<String> = context.dataStore.data.map { it[SUPPLEMENT_CATEGORIES] ?: defaultCategories }
    val biometricEnabledFlow: Flow<Boolean> = context.dataStore.data.map { it[BIOMETRIC_ENABLED] ?: true }

    suspend fun saveUserName(name: String) {
        context.dataStore.edit { it[USER_NAME] = name }
    }

    suspend fun saveDayRolloverHour(hour: Int) {
        context.dataStore.edit { it[DAY_ROLLOVER_HOUR] = hour }
    }

    /** One-time move of the old Daily Agenda: returns today's agenda text (if any) and removes the agenda. */
    suspend fun takeAgendaForToday(): String {
        var text = ""
        context.dataStore.edit { prefs ->
            val date = prefs[AGENDA_DATE]
            if (date == java.time.LocalDate.now().toString() || date == com.example.loom.util.DateUtils.getTodayDateId()) text = prefs[AGENDA_TEXT].orEmpty()
            prefs.remove(AGENDA_TEXT)
            prefs.remove(AGENDA_DATE)
        }
        return text
    }

    suspend fun toggleHomeCardVisibility(cardName: String, isVisible: Boolean) {
        context.dataStore.edit { preferences ->
            val currentJson = preferences[HIDDEN_HOME_CARDS] ?: "[]"
            val currentSet = try {
                kotlinx.serialization.json.Json.decodeFromString<Set<String>>(currentJson).toMutableSet()
            } catch (_: Exception) { mutableSetOf() }

            if (isVisible) currentSet.remove(cardName) else currentSet.add(cardName)
            preferences[HIDDEN_HOME_CARDS] = kotlinx.serialization.json.Json.encodeToString(currentSet)
        }
    }

    suspend fun saveSupplementsRoster(json: String) {
        context.dataStore.edit { it[SUPPLEMENTS_ROSTER] = json }
    }
    suspend fun saveSupplementCategories(json: String) { context.dataStore.edit { it[SUPPLEMENT_CATEGORIES] = json } }

    /** Read-modify-write of the supplement list and categories in one step, so quick taps never lose a change. */
    suspend fun editSupplements(transform: (roster: String, categories: String) -> Pair<String, String>) {
        context.dataStore.edit { prefs ->
            val (roster, categories) = transform(prefs[SUPPLEMENTS_ROSTER] ?: defaultSupplements, prefs[SUPPLEMENT_CATEGORIES] ?: defaultCategories)
            prefs[SUPPLEMENTS_ROSTER] = roster
            prefs[SUPPLEMENT_CATEGORIES] = categories
        }
    }

    suspend fun toggleHealthCardVisibility(cardName: String, isVisible: Boolean) {
        context.dataStore.edit { preferences ->
            val currentJson = preferences[HIDDEN_HEALTH_CARDS] ?: "[]"
            val currentSet = try {
                kotlinx.serialization.json.Json.decodeFromString<Set<String>>(currentJson).toMutableSet()
            } catch (_: Exception) {
                mutableSetOf()
            }

            if (isVisible) {
                currentSet.remove(cardName)
            } else {
                currentSet.add(cardName)
            }

            preferences[HIDDEN_HEALTH_CARDS] = kotlinx.serialization.json.Json.encodeToString(currentSet)
        }
    }

    suspend fun saveAppTheme(theme: String) { context.dataStore.edit { it[APP_THEME] = theme } }

    /** With a birth date saved ("YYYY-MM-DD", as on the laptop), the profile's age follows it, and so do the targets */
    suspend fun syncAgeFromBirthDate(today: java.time.LocalDate = java.time.LocalDate.now()) = context.dataStore.edit { p ->
        val birth = p[stringPreferencesKey("birth_date")]?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() } ?: return@edit
        val age = java.time.Period.between(birth, today).years.takeIf { it in 0..129 } ?: return@edit
        if (p[WEIGHT] == null || p[AGE] == age) return@edit
        p[AGE] = age
        p.recalculateTargets()
    }

    private val TARGETS_MANUAL = booleanPreferencesKey("targets_manual")
    /** Whether the daily targets were typed by hand (as on the laptop) */
    val targetsByHandFlow: Flow<Boolean> = context.dataStore.data.map { it[TARGETS_MANUAL] == true }
    /** Typed targets (calories, protein, carbs, fats), or null to go back to the automatic ones */
    suspend fun setTargetsByHand(t: List<Int>?) = context.dataStore.edit { p ->
        if (t != null) {
            p[TARGETS_MANUAL] = true
            p[TARGET_CALORIES] = t[0]; p[TARGET_PROTEIN] = t[1]; p[TARGET_CARBS] = t[2]; p[TARGET_FATS] = t[3]
        } else {
            p[TARGETS_MANUAL] = false
            p.recalculateTargets()
        }
    }

    /** Calorie and macro targets from the stored profile; run after any profile or weight change. */
    private fun androidx.datastore.preferences.core.MutablePreferences.recalculateTargets() {
            val weight = this[WEIGHT] ?: 70f
            val height = this[HEIGHT] ?: 175
            val age = this[AGE] ?: 21
            val gender = this[GENDER] ?: "Male"
            val activity = this[ACTIVITY_LEVEL] ?: "Moderate"
            val goal = this[FITNESS_GOAL] ?: "Maintain"
            val bodyFat = this[BODY_FAT] ?: 0f
            val dietType = this[DIET_TYPE] ?: "Balanced"
            val bmr = if (bodyFat > 0f) {
                val leanMass = weight * (1f - (bodyFat / 100f))
                370f + (21.6f * leanMass)
            } else {
                if (gender == "Male") {
                    (10f * weight) + (6.25f * height) - (5f * age) + 5f
                } else {
                    (10f * weight) + (6.25f * height) - (5f * age) - 161f
                }
            }

            val multiplier = when (activity) { "Sedentary" -> 1.2f; "Light" -> 1.375f; "Moderate" -> 1.55f; "Active" -> 1.725f; "Very Active" -> 1.9f; else -> 1.2f }
            var tdee = bmr * multiplier

            tdee += when (goal) { "Lose Weight" -> -500f; "Build Muscle" -> 300f; else -> 0f }
            val cals = tdee.toInt()

            val protein: Int
            val fats: Int
            val carbs: Int

            when (dietType) {
                "High Protein" -> {
                    protein = (weight * 2.6f).toInt()
                    fats = (weight * 0.8f).toInt()
                    carbs = ((cals - (protein * 4) - (fats * 9)) / 4).coerceAtLeast(0)
                }
                "Low Carb" -> {
                    protein = (weight * 2.2f).toInt()
                    carbs = (weight * 1.0f).toInt()
                    fats = ((cals - (protein * 4) - (carbs * 4)) / 9).coerceAtLeast(0)
                }
                "Keto" -> {
                    carbs = ((cals * 0.05f) / 4).toInt()
                    protein = ((cals * 0.25f) / 4).toInt()
                    fats = ((cals - (protein * 4) - (carbs * 4)) / 9).coerceAtLeast(0)
                }
                else -> {
                    protein = (weight * 2.2f).toInt()
                    fats = (weight * 0.8f).toInt()
                    carbs = ((cals - (protein * 4) - (fats * 9)) / 4).coerceAtLeast(0)
                }
            }

            // Targets typed by hand stay exactly as typed (weigh-ins and profile changes leave them alone)
            if (this[TARGETS_MANUAL] != true) {
                this[TARGET_CALORIES] = cals
                this[TARGET_PROTEIN] = protein
                this[TARGET_FATS] = fats
                this[TARGET_CARBS] = carbs
            }

            if (this[AUTO_WATER_GOAL] ?: true) this[WATER_DAILY_GOAL] = (((weight * 35f) / 50f).roundToInt() * 50)
    }

    suspend fun saveBioMetrics(
        weight: Float, height: Int, age: Int, gender: String, activity: String, goal: String,
        bodyFat: Float, dietType: String, phaseWeeks: Int, isCycling: Boolean
    ) {
        context.dataStore.edit { preferences ->
            val previousWeight = preferences[WEIGHT]
            preferences[WEIGHT] = weight
            preferences[HEIGHT] = height
            preferences[AGE] = age
            preferences[GENDER] = gender
            preferences[ACTIVITY_LEVEL] = activity
            preferences[BODY_FAT] = bodyFat
            preferences[DIET_TYPE] = dietType
            preferences[CALORIE_CYCLING] = isCycling

            val currentWeeks = preferences[PHASE_WEEKS] ?: 12
            val goalChanged = preferences[FITNESS_GOAL] != null && preferences[FITNESS_GOAL] != goal
            if (currentWeeks != phaseWeeks || goalChanged) {
                preferences[PHASE_WEEKS] = phaseWeeks
                preferences[PHASE_START_TIME] = System.currentTimeMillis()
                preferences[PHASE_START_WEIGHT] = weight
            } else if (preferences[PHASE_START_WEIGHT] == null) {
                // Older installs never stored it: start measuring change from the weight they had
                preferences[PHASE_START_WEIGHT] = previousWeight ?: weight
            }
            preferences[FITNESS_GOAL] = goal

            preferences.recalculateTargets()
        }
    }

    suspend fun setFastingState(isFasting: Boolean, startTime: Long, goalHours: Int) {
        context.dataStore.edit { prefs ->
            prefs[IS_FASTING] = isFasting
            prefs[FASTING_START_TIME] = startTime
            prefs[FASTING_GOAL_HOURS] = goalHours
        }
    }

    suspend fun saveDefaultWaterIncrement(ml: Int) { context.dataStore.edit { it[DEFAULT_WATER_ML] = ml } }

    val defaultContainerIdFlow: Flow<String> = context.dataStore.data.map { it[DEFAULT_CONTAINER_ID] ?: "" }

    /** Remember the chosen container itself: two containers can share a volume. */
    suspend fun saveDefaultContainer(id: String, ml: Int) {
        context.dataStore.edit { it[DEFAULT_CONTAINER_ID] = id; it[DEFAULT_WATER_ML] = ml }
    }

    /** A weight logged today becomes the profile weight (and drives the automatic water goal). */
    /** A logged weight becomes the profile weight; targets follow it. */
    suspend fun updateProfileWeight(weight: Float) {
        context.dataStore.edit { prefs ->
            if (prefs[PHASE_START_WEIGHT] == null) prefs[PHASE_START_WEIGHT] = prefs[WEIGHT] ?: weight
            prefs[WEIGHT] = weight
            prefs.recalculateTargets()
        }
    }

    /** The diet phase start was never stored unless the phase length changed, so it stayed at "Week 1". */
    suspend fun ensurePhaseStart() {
        context.dataStore.edit { if (it[PHASE_START_TIME] == null) it[PHASE_START_TIME] = System.currentTimeMillis() }
    }
    suspend fun saveWaterDailyGoal(goalMl: Int, isAuto: Boolean) { context.dataStore.edit { it[WATER_DAILY_GOAL] = goalMl; it[AUTO_WATER_GOAL] = isAuto } }
    suspend fun saveCustomWaterContainers(json: String) { context.dataStore.edit { it[CUSTOM_WATER_CONTAINERS] = json } }
    suspend fun saveTargets(calories: Int, protein: Int, carbs: Int, fats: Int) { context.dataStore.edit { prefs -> prefs[TARGET_CALORIES] = calories; prefs[TARGET_PROTEIN] = protein; prefs[TARGET_CARBS] = carbs; prefs[TARGET_FATS] = fats } }
    suspend fun setBiometricEnabled(enabled: Boolean) { context.dataStore.edit { it[BIOMETRIC_ENABLED] = enabled } }

    val dynamicColorFlow: Flow<Boolean> = context.dataStore.data.map { it[DYNAMIC_COLOR] ?: false }
    val amoledFlow: Flow<Boolean> = context.dataStore.data.map { it[AMOLED] ?: false }
    val accentColorFlow: Flow<Int> = context.dataStore.data.map { it[ACCENT_COLOR] ?: 0 }
    val calendarSystemFlow: Flow<String> = context.dataStore.data.map { it[CALENDAR_SYSTEM] ?: "Gregorian" }
    val weekStartFlow: Flow<String> = context.dataStore.data.map { it[WEEK_START] ?: "SUNDAY" }

    suspend fun setDynamicColor(on: Boolean) { context.dataStore.edit { it[DYNAMIC_COLOR] = on } }
    val homeCardOrderFlow: Flow<List<String>> = context.dataStore.data.map { prefs ->
        runCatching { kotlinx.serialization.json.Json.decodeFromString<List<String>>(prefs[HOME_CARD_ORDER] ?: "[]") }.getOrDefault(emptyList())
    }

    val healthCardOrderFlow: Flow<List<String>> = context.dataStore.data.map { prefs ->
        runCatching { kotlinx.serialization.json.Json.decodeFromString<List<String>>(prefs[HEALTH_CARD_ORDER] ?: "[]") }.getOrDefault(emptyList())
    }

    /** "Reset achievements": workouts before this date don't count for medals (empty = all). */
    val achievementsSinceFlow: Flow<String> = context.dataStore.data.map { it[ACHIEVEMENTS_SINCE] ?: "" }
    suspend fun setAchievementsSince(dateId: String) { context.dataStore.edit { it[ACHIEVEMENTS_SINCE] = dateId } }
    val achievementsShowLockedFlow: Flow<Boolean> = context.dataStore.data.map { it[ACHIEVEMENTS_SHOW_LOCKED] ?: false }
    suspend fun setAchievementsShowLocked(show: Boolean) { context.dataStore.edit { it[ACHIEVEMENTS_SHOW_LOCKED] = show } }

    suspend fun exerciseLibraryVersion(): Int = context.dataStore.data.first()[EXERCISE_LIBRARY_VERSION] ?: 1
    suspend fun setExerciseLibraryVersion(v: Int) { context.dataStore.edit { it[EXERCISE_LIBRARY_VERSION] = v } }

    suspend fun saveHealthCardOrder(order: List<String>) {
        context.dataStore.edit { it[HEALTH_CARD_ORDER] = kotlinx.serialization.json.Json.encodeToString(order) }
    }

    /** Replaces the hidden Health cards (stable ids). */
    suspend fun saveHiddenHealthCards(hidden: Set<String>) {
        context.dataStore.edit { it[HIDDEN_HEALTH_CARDS] = kotlinx.serialization.json.Json.encodeToString(hidden) }
    }

    /** Saves the Home card order and forgets hidden flags of Space cards that are no longer pinned. */
    suspend fun saveHomeCardOrder(order: List<String>) {
        context.dataStore.edit { prefs ->
            prefs[HOME_CARD_ORDER] = kotlinx.serialization.json.Json.encodeToString(order)
            val hidden = runCatching { kotlinx.serialization.json.Json.decodeFromString<Set<String>>(prefs[HIDDEN_HOME_CARDS] ?: "[]") }.getOrDefault(emptySet())
            prefs[HIDDEN_HOME_CARDS] = kotlinx.serialization.json.Json.encodeToString(hidden.filter { !it.startsWith("pinned_") || it in order }.toSet())
        }
    }

    val tasksKanbanFlow: Flow<Boolean> = context.dataStore.data.map { it[TASKS_KANBAN] ?: false }
    suspend fun setTasksKanban(on: Boolean) { context.dataStore.edit { it[TASKS_KANBAN] = on } }
    suspend fun setAmoled(on: Boolean) { context.dataStore.edit { it[AMOLED] = on } }
    suspend fun setAccentColor(argb: Int) { context.dataStore.edit { it[ACCENT_COLOR] = argb } }
    suspend fun setCalendarSystem(system: String) { context.dataStore.edit { it[CALENDAR_SYSTEM] = system } }
    suspend fun setWeekStart(day: String) { context.dataStore.edit { it[WEEK_START] = day } }

    val favoriteFoodsFlow: Flow<Set<String>> = context.dataStore.data.map { it[FAVORITE_FOODS] ?: emptySet() }
    val mealTemplatesFlow: Flow<String> = context.dataStore.data.map { it[MEAL_TEMPLATES] ?: "[]" }

    suspend fun toggleFavoriteFood(name: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[FAVORITE_FOODS] ?: emptySet()
            prefs[FAVORITE_FOODS] = if (name in current) current - name else current + name
        }
    }

    suspend fun saveMealTemplates(json: String) {
        context.dataStore.edit { it[MEAL_TEMPLATES] = json }
    }

    // --- Settings by name, as the laptop keeps them (JSON values; they travel in backups and sync) ---
    fun stringFlow(key: String, fallback: String = ""): Flow<String> = context.dataStore.data.map { it[stringPreferencesKey(key)] ?: fallback }
    suspend fun getString(key: String, fallback: String = ""): String = context.dataStore.data.first()[stringPreferencesKey(key)] ?: fallback
    /** Writes a string setting, or removes it with null */
    suspend fun setString(key: String, value: String?) = context.dataStore.edit { if (value == null) it.remove(stringPreferencesKey(key)) else it[stringPreferencesKey(key)] = value }
    fun intFlow(key: String, fallback: Int = 0): Flow<Int> = context.dataStore.data.map { it[intPreferencesKey(key)] ?: fallback }
    suspend fun getInt(key: String, fallback: Int = 0): Int = context.dataStore.data.first()[intPreferencesKey(key)] ?: fallback
    suspend fun setInt(key: String, value: Int?) = context.dataStore.edit { if (value == null) it.remove(intPreferencesKey(key)) else it[intPreferencesKey(key)] = value }
    fun boolFlow(key: String, fallback: Boolean = false): Flow<Boolean> = context.dataStore.data.map { it[booleanPreferencesKey(key)] ?: fallback }
    suspend fun setBool(key: String, value: Boolean) = context.dataStore.edit { it[booleanPreferencesKey(key)] = value }

    // --- Backup support: every stored setting as (key, type, value) so restores are lossless ---
    suspend fun snapshot(): List<com.example.loom.data.backup.PrefBackup> =
        context.dataStore.data.first().asMap().mapNotNull { (key, value) ->
            com.example.loom.data.backup.PrefBackup.of(key.name, value)
        }

    /** One setting written or removed by a sync with the laptop (only the synced keys come this way). */
    suspend fun putSynced(key: String, type: String, value: String?) {
        context.dataStore.edit { prefs ->
            if (value == null) {
                prefs.asMap().keys.filter { it.name == key }.forEach { prefs.remove(it) }
                return@edit
            }
            when (type) {
                "int" -> value.toIntOrNull()?.let { prefs[intPreferencesKey(key)] = it }
                "long" -> value.toLongOrNull()?.let { prefs[longPreferencesKey(key)] = it }
                "float" -> value.toFloatOrNull()?.let { prefs[floatPreferencesKey(key)] = it }
                "double" -> value.toDoubleOrNull()?.let { prefs[doublePreferencesKey(key)] = it }
                "bool" -> prefs[booleanPreferencesKey(key)] = value.toBoolean()
                else -> prefs[stringPreferencesKey(key)] = value
            }
        }
    }

    suspend fun restoreSnapshot(entries: List<com.example.loom.data.backup.PrefBackup>) {
        context.dataStore.edit { prefs ->
            prefs.clear()
            entries.forEach { e ->
                when (e.type) {
                    "int" -> e.value.toIntOrNull()?.let { prefs[intPreferencesKey(e.key)] = it }
                    "long" -> e.value.toLongOrNull()?.let { prefs[longPreferencesKey(e.key)] = it }
                    "float" -> e.value.toFloatOrNull()?.let { prefs[floatPreferencesKey(e.key)] = it }
                    "double" -> e.value.toDoubleOrNull()?.let { prefs[doublePreferencesKey(e.key)] = it }
                    "bool" -> prefs[booleanPreferencesKey(e.key)] = e.value.toBoolean()
                    "string" -> prefs[stringPreferencesKey(e.key)] = e.value
                    "stringSet" -> prefs[stringSetPreferencesKey(e.key)] = e.decodeSet()
                }
            }
        }
    }

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }
}
