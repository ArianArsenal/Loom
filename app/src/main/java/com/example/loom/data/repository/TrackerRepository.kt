package com.example.loom.data.repository

import com.example.loom.data.local.dao.TrackerDao
import com.example.loom.data.local.entity.DailyRecord
import com.example.loom.data.local.entity.DiaryNote
import com.example.loom.data.local.entity.Exercise
import com.example.loom.data.local.entity.ExerciseTemplate
import com.example.loom.data.local.entity.FastingSession
import com.example.loom.data.local.entity.FoodItem
import com.example.loom.data.local.entity.NoteTag
import com.example.loom.data.local.entity.SkincareProduct
import com.example.loom.data.local.entity.SkincareRoutine
import com.example.loom.data.local.entity.Task
import com.example.loom.data.local.entity.TaskSection
import com.example.loom.data.local.entity.WaterLog
import com.example.loom.data.local.entity.WorkoutPreset
import com.example.loom.util.DateUtils
import com.example.loom.data.local.entity.ConsumedFoodLog
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject

class TrackerRepository @Inject constructor(private val dao: TrackerDao) {

    /** Habits that complete themselves when their source (water, skincare, supplements) changes */
    var habitLinks: com.example.loom.data.habits.HabitLinks? = null

    // --- Daily Records ---
    // Every read-modify-write of a DailyRecord goes through editRecord under this lock, so two quick
    // taps (or Home + Health at once) can't overwrite each other with stale copies.
    private val recordLock = Mutex()

    suspend fun initializeTodayRecord() = ensureRecord(DateUtils.getTodayDateId())

    private suspend fun ensureRecord(dateId: String) {
        dao.insertDailyRecord(DailyRecord(dateId = dateId)) // IGNORE on conflict
    }

    /** Today's record; follows the logical day as it changes while the app stays open. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getTodayRecord(): Flow<DailyRecord?> = DateUtils.todayDateIdFlow.flatMapLatest { dateId ->
        flow {
            ensureRecord(dateId)
            emitAll(dao.getDailyRecordFlow(dateId))
        }
    }

    /** Exercises for the logical today, switching over at the rollover hour. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getTodayExercises(): Flow<List<Exercise>> = DateUtils.todayDateIdFlow.flatMapLatest { dao.getExercisesForDate(it) }

    fun getDailyRecordFlow(dateId: String): Flow<DailyRecord?> = dao.getDailyRecordFlow(dateId)
    suspend fun getExerciseHistory(name: String): List<Exercise> = dao.getExerciseHistory(name)
    fun getAllExercises(): Flow<List<Exercise>> = dao.getAllExercises()
    fun getRecordsBetween(from: java.time.LocalDate, to: java.time.LocalDate): Flow<List<DailyRecord>> = dao.getRecordsBetween(from.toString(), to.toString())
    fun getExercisesBetween(from: java.time.LocalDate, to: java.time.LocalDate): Flow<List<Exercise>> = dao.getExercisesBetween(from.toString(), to.toString())

    /** Atomically applies [transform] to the freshest copy of a day's record, creating the day if needed. */
    suspend fun editRecord(dateId: String = DateUtils.getTodayDateId(), transform: (DailyRecord) -> DailyRecord) {
        val (before, after) = recordLock.withLock {
            val current = dao.getDailyRecordSync(dateId) ?: DailyRecord(dateId = dateId).also { dao.insertDailyRecord(it) }
            val next = transform(current.copy())
            dao.updateDailyRecord(next)
            current to next
        }
        runCatching { habitLinks?.afterEdit(before, after) }
    }

    /** Detailed hydration log (Health tab): intake is recomputed from the logs and their hydration factors. */
    suspend fun editWaterLogs(dateId: String = DateUtils.getTodayDateId(), transform: (List<WaterLog>) -> List<WaterLog>) {
        editRecord(dateId) { record ->
            val before = decodeList<WaterLog>(record.waterLogsJson)
            // Water added without a log entry (older versions) is kept, not wiped by the recount
            val untracked = (record.waterIntakeMl - netMl(before)).coerceAtLeast(0)
            val logs = transform(before)
            record.copy(waterLogsJson = Json.encodeToString(logs), waterIntakeMl = untracked + netMl(logs))
        }
    }

    private fun netMl(logs: List<WaterLog>): Int = logs.sumOf { (it.amountMl * it.hydrationFactor).toDouble() }.roundToInt()

    suspend fun stampWaterGoal(goal: Int) = dao.stampWaterGoal(goal, DateUtils.getTodayDateId())

    // Keep this for backward compatibility and Home tab Quick Add
    suspend fun addWater(amountMl: Int, targetDateId: String = DateUtils.getTodayDateId()) {
        // Find matching container name/icon based on volume, or fallback nicely
        val containerName = when (amountMl) {
            250 -> "Glass"
            600 -> "Shaker"
            1500 -> "Bottle"
            else -> "${amountMl}ml Drink"
        }
        val iconKey = when (amountMl) {
            250 -> "LocalDrink"
            600 -> "LocalCafe"
            1500 -> "WaterDrop"
            else -> "LocalDrink"
        }

        val newLog = WaterLog(
            id = UUID.randomUUID().toString(),
            containerName = containerName,
            emoji = iconKey,
            amountMl = amountMl,
            hydrationFactor = 1.0f,
            timestamp = System.currentTimeMillis()
        )
        editRecord(targetDateId) { record ->
            val currentLogs = decodeList<WaterLog>(record.waterLogsJson)
            record.copy(waterLogsJson = Json.encodeToString(currentLogs + newLog), waterIntakeMl = record.waterIntakeMl + amountMl)
        }
    }

    suspend fun removeWater(amountMl: Int, targetDateId: String = DateUtils.getTodayDateId()) {
        editRecord(targetDateId) { record ->
            val currentLogs = decodeList<WaterLog>(record.waterLogsJson)
            if (currentLogs.isNotEmpty()) {
                val removedLog = currentLogs.last()
                record.copy(
                    waterLogsJson = Json.encodeToString(currentLogs.dropLast(1)),
                    waterIntakeMl = (record.waterIntakeMl - (removedLog.amountMl * removedLog.hydrationFactor).roundToInt()).coerceAtLeast(0)
                )
            } else {
                record.copy(waterIntakeMl = (record.waterIntakeMl - amountMl).coerceAtLeast(0))
            }
        }
    }

    suspend fun addConsumedFood(log: ConsumedFoodLog, dateId: String = DateUtils.getTodayDateId()) {
        editRecord(dateId) { record ->
            val logs = decodeList<ConsumedFoodLog>(record.consumedFoodsJson)
            record.copy(
                calories = record.calories + log.calories,
                protein = record.protein + log.protein,
                carbs = record.carbs + log.carbs,
                fats = record.fats + log.fats,
                consumedFoodsJson = Json.encodeToString(logs + log)
            )
        }
    }

    /** Swaps a logged meal for [updated] (same id), keeping the day's totals in step. */
    suspend fun replaceConsumedFood(updated: ConsumedFoodLog, dateId: String = DateUtils.getTodayDateId()) {
        editRecord(dateId) { record ->
            val logs = decodeList<ConsumedFoodLog>(record.consumedFoodsJson)
            val old = logs.find { it.id == updated.id } ?: return@editRecord record
            record.copy(
                calories = (record.calories - old.calories + updated.calories).coerceAtLeast(0),
                protein = (record.protein - old.protein + updated.protein).coerceAtLeast(0),
                carbs = (record.carbs - old.carbs + updated.carbs).coerceAtLeast(0),
                fats = (record.fats - old.fats + updated.fats).coerceAtLeast(0),
                consumedFoodsJson = Json.encodeToString(logs.map { if (it.id == updated.id) updated else it })
            )
        }
    }

    suspend fun removeConsumedFood(logId: String, dateId: String = DateUtils.getTodayDateId()) {
        editRecord(dateId) { record ->
            val logs = decodeList<ConsumedFoodLog>(record.consumedFoodsJson)
            val removed = logs.find { it.id == logId }
            if (removed == null) record else record.copy(
                calories = (record.calories - removed.calories).coerceAtLeast(0),
                protein = (record.protein - removed.protein).coerceAtLeast(0),
                carbs = (record.carbs - removed.carbs).coerceAtLeast(0),
                fats = (record.fats - removed.fats).coerceAtLeast(0),
                consumedFoodsJson = Json.encodeToString(logs.filter { it.id != logId })
            )
        }
    }


    // --- FOOD PANTRY ---
    /** Word-prefix matches from the full-text index first, then any substring matches. */
    fun searchFoodItems(query: String, lang: String = "all"): Flow<List<FoodItem>> {
        val R = com.example.loom.data.food.FoodRank
        val clean = R.normalize(query)
        val fts = com.example.loom.data.local.entity.FoodSearch.ftsQuery(R.words(clean).joinToString(" ")) ?: return dao.searchFoodItemsGrouped(clean).let { f -> kotlinx.coroutines.flow.flow { f.collect { l -> emit(l.filter { R.keep(it, lang) }) } } }
        // English words for a Persian dish: its Persian foods follow the English ones
        val persian = if (lang != "en") R.persianFor(clean)?.let { com.example.loom.data.local.entity.FoodSearch.ftsQuery(it) } else null
        val extra = persian?.let { dao.searchFoodItemsFtsMany(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList())
        return kotlinx.coroutines.flow.combine(dao.searchFoodItemsFtsMany(fts), extra, dao.searchFoodItemsGrouped(clean)) { indexed, dishes, substring ->
            val ranked = R.order(indexed.filter { R.keep(it, lang) }, clean).take(30)
            (ranked + dishes.sortedBy { it.name.length } + substring.filter { R.keep(it, lang) }).distinctBy { it.name }.take(30)
        }
    }
    suspend fun insertFoodItem(food: FoodItem) = dao.insertFoodItem(food)
    suspend fun deleteFoodItem(food: FoodItem) = dao.deleteFoodItem(food)


    // --- Tasks Engine ---
    fun getAllTasks(): Flow<List<Task>> = dao.getAllTasks()

    /** Tasks due on, or completed during, the given days (inclusive; days start at the "new day" hour). */
    fun getTasksBetween(from: java.time.LocalDate, to: java.time.LocalDate): Flow<List<Task>> {
        val zone = java.time.ZoneId.systemDefault()
        val rollover = DateUtils.rolloverOffsetHours
        return dao.getTasksInRange(
            from.toString(), to.toString(),
            from.atTime(rollover, 0).atZone(zone).toInstant().toEpochMilli(),
            to.plusDays(1).atTime(rollover, 0).atZone(zone).toInstant().toEpochMilli()
        )
    }
    suspend fun insertTask(task: Task): Long = dao.insertTask(task)
    suspend fun updateTask(task: Task) = dao.updateTask(task)
    suspend fun getTaskById(id: Int): Task? = dao.getTaskById(id)
    suspend fun deleteTask(task: Task) = dao.deleteTask(task)

    fun getAllTaskSections(): Flow<List<TaskSection>> = dao.getAllTaskSections()
    suspend fun insertTaskSection(section: TaskSection) = dao.insertTaskSection(section)
    suspend fun deleteTaskSection(section: TaskSection) = dao.deleteTaskSection(section)

    suspend fun prepopulateTaskSectionsIfEmpty() {
        if (dao.getTaskSectionCount() == 0) {
            val defaults = listOf(
                // The same generic start as the laptop
                TaskSection(name = "General", orderIndex = 0),
                TaskSection(name = "Work", orderIndex = 1),
                TaskSection(name = "Study", orderIndex = 2),
                TaskSection(name = "Health & Fitness", orderIndex = 3)
            )
            defaults.forEach { dao.insertTaskSection(it) }
        }
    }


    // --- Exercises ---
    fun getExercisesForDate(date: String): Flow<List<Exercise>> = dao.getExercisesForDate(date)

    suspend fun insertExercise(
        name: String, sets: Int, reps: Int, weight: Float,
        weightListJson: String = "[]", isTimeBased: Boolean, duration: Int,
        presetName: String? = null, targetDateId: String = DateUtils.getTodayDateId(),
        isCompleted: Boolean = false, setLogJson: String = "[]", sessionId: String? = null
    ) {
        dao.insertExercise(
            Exercise(
                dateId = targetDateId,
                exerciseName = name,
                sets = sets,
                reps = reps,
                weight = weight,
                weightListJson = weightListJson,
                isTimeBased = isTimeBased,
                durationInSeconds = duration,
                presetName = presetName,
                isCompleted = isCompleted,
                setLogJson = setLogJson,
                sessionId = sessionId
            )
        )
    }

    /** Puts a deleted exercise back exactly as it was (Undo). */
    suspend fun restoreExercise(exercise: Exercise) = dao.insertExercise(exercise)

    suspend fun deleteExercise(exercise: Exercise) = dao.deleteExercise(exercise)
    suspend fun updateExercise(exercise: Exercise) { dao.updateExercise(exercise) }

    /**
     * Rows Calendar once marked done without ticking their sets: tick the sets, so stats and streaks
     * count them like everywhere else. Changes nothing when the sets already agree.
     */
    suspend fun repairCompletedExercises() {
        dao.getCompletedExercises().forEach { e ->
            val sets = com.example.loom.ui.health.WorkoutSets.of(e)
            if (sets.isNotEmpty() && !sets.all { it.done }) dao.updateExercise(com.example.loom.ui.health.WorkoutSets.apply(e, sets.map { it.copy(done = true) }))
        }
    }

    // --- Presets ---
    fun getAllPresets(): Flow<List<WorkoutPreset>> = dao.getAllPresets()
    /** Saves a routine and returns its id (new routines get one from the database). */
    suspend fun insertPreset(preset: WorkoutPreset): Int = dao.insertPreset(preset).toInt()
    suspend fun deletePreset(preset: WorkoutPreset) = dao.deletePreset(preset)

    // --- Exercise Templates ---
    fun getAllTemplates(): Flow<List<ExerciseTemplate>> = dao.getAllTemplates()

    suspend fun prepopulateTemplatesIfEmpty() {
        if (dao.getTemplateCount() == 0) {
            com.example.loom.data.local.entity.ExerciseCategory.BUILT_IN.forEach { (name, category) -> dao.insertTemplate(ExerciseTemplate(name = name, category = category)) }
        }
    }

    /** Adds built-in exercises the list doesn't have yet (any case); existing ones are left alone. */
    suspend fun addMissingBuiltInExercises() {
        val have = dao.getAllTemplates().first().mapTo(HashSet()) { it.name.lowercase() }
        com.example.loom.data.local.entity.ExerciseCategory.BUILT_IN.forEach { (name, category) ->
            if (name.lowercase() !in have) dao.insertTemplate(ExerciseTemplate(name = name, category = category))
        }
    }

    /** Today's ticks of skincare routines that no longer exist (deleted before deletes cleared them). */
    suspend fun dropOrphanSkincareTicks(existingRoutines: Set<String>) {
        editRecord { r ->
            val routines = decodeList<String>(r.completedSkincareRoutinesJson)
            val orphans = routines.filter { it !in existingRoutines }
            if (orphans.isEmpty()) return@editRecord r
            val steps = decodeList<String>(r.completedSkincareStepsJson).filter { s -> orphans.any { s.startsWith(it + "_") } }
            r.copy(
                completedSkincareRoutinesJson = removeJsonIds(r.completedSkincareRoutinesJson, orphans),
                completedSkincareStepsJson = removeJsonIds(r.completedSkincareStepsJson, steps)
            )
        }
    }

    suspend fun insertTemplateIfNotExists(name: String, category: String = "") {
        val clean = name.trim()
        if (clean.isEmpty()) return
        if (dao.getTemplateByName(clean) == null) {
            val body = category.ifBlank { com.example.loom.data.local.entity.ExerciseCategory.defaultFor(clean) }
            dao.insertTemplate(ExerciseTemplate(name = clean, category = body))
        }
    }

    /** Renames an exercise everywhere: the list, past logs (so history and records follow) and routines. */
    suspend fun renameTemplate(template: ExerciseTemplate, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty() || clean == template.name) return
        dao.insertTemplate(template.copy(name = clean))
        dao.renameExercises(template.name, clean)
        dao.getAllPresets().first().forEach { preset ->
            if (preset.exercises.any { it.name.equals(template.name, ignoreCase = true) }) {
                dao.insertPreset(preset.copy(exercises = preset.exercises.map { if (it.name.equals(template.name, ignoreCase = true)) it.copy(name = clean) else it }))
            }
        }
    }

    // --- Fasting history ---
    fun getFastingSessions(): Flow<List<FastingSession>> = dao.getFastingSessions()
    suspend fun insertFastingSession(session: FastingSession) = dao.insertFastingSession(session)
    suspend fun deleteFastingSession(session: FastingSession) = dao.deleteFastingSession(session)

    suspend fun updateTemplate(template: ExerciseTemplate) = dao.insertTemplate(template)
    suspend fun deleteTemplate(template: ExerciseTemplate) = dao.deleteTemplate(template)

    // --- Diary Notes & Tags ---
    fun getAllDiaryNotes(): Flow<List<DiaryNote>> = dao.getAllDiaryNotes()
    fun getDiaryNotesBetween(from: java.time.LocalDate, to: java.time.LocalDate): Flow<List<DiaryNote>> = dao.getDiaryNotesBetween(from.toString(), to.toString())
    fun getMoodsBetween(from: java.time.LocalDate, to: java.time.LocalDate) = dao.getMoodsBetween(from.toString(), to.toString())
    suspend fun deleteDiaryNote(note: DiaryNote) = dao.deleteDiaryNote(note)
    fun getAllNoteTags(): Flow<List<NoteTag>> = dao.getAllNoteTags()
    suspend fun insertNoteTag(name: String, colorHex: String) = dao.insertNoteTag(NoteTag(name, colorHex))

    suspend fun prepopulateTagsIfEmpty() {
        if (dao.getNoteTagCount() == 0) {
            val defaultTags = listOf(
                NoteTag("Personal", "#4CAF50"), NoteTag("Work", "#2196F3"),
                NoteTag("Study", "#9C27B0"), NoteTag("Health", "#F44336")
            )
            defaultTags.forEach { dao.insertNoteTag(it) }
        }
    }
    suspend fun deleteNoteTag(tag: NoteTag) = dao.deleteNoteTag(tag)

    // --- Skincare Engine ---
    fun getAllSkincareRoutines(): Flow<List<SkincareRoutine>> = dao.getAllSkincareRoutines()
    fun getPinnedSkincareRoutines(): Flow<List<SkincareRoutine>> = dao.getPinnedSkincareRoutines()
    /**
     * Saves a routine and returns its id. When it replaces [previous], today's ticks move to the new
     * routine name and to renamed products ([renamedProducts] maps old to new product names).
     */
    suspend fun saveSkincareRoutine(routine: SkincareRoutine, previous: SkincareRoutine? = null, renamedProducts: Map<String, String> = emptyMap()): Int {
        val clean = routine.copy(name = routine.name.trim())
        val newId = dao.insertSkincareRoutine(clean).toInt()
        if (previous != null) {
            val newProducts = skincareProductNames(clean.productsJson).toSet()
            editRecord { r ->
                val done = decodeList<String>(r.completedSkincareStepsJson).toSet()
                val oldIds = skincareProductNames(previous.productsJson).map { stepId(previous.name, it) }
                val carried = skincareProductNames(previous.productsJson)
                    .filter { stepId(previous.name, it) in done }
                    .map { renamedProducts[it] ?: it }
                    .filter { it in newProducts }
                    .map { stepId(clean.name, it) }
                val routineDone = previous.name in decodeList<String>(r.completedSkincareRoutinesJson)
                r.copy(
                    completedSkincareStepsJson = addJsonIds(removeJsonIds(r.completedSkincareStepsJson, oldIds), carried),
                    completedSkincareRoutinesJson = if (routineDone) addJsonIds(removeJsonIds(r.completedSkincareRoutinesJson, listOf(previous.name)), listOf(clean.name)) else r.completedSkincareRoutinesJson
                )
            }
        }
        if (previous != null) renameSkincareHistory(previous, clean, renamedProducts)
        return if (clean.id != 0) clean.id else newId
    }

    /** Earlier days keep their ticks under the new routine and product names (nothing is removed there). */
    private suspend fun renameSkincareHistory(previous: SkincareRoutine, routine: SkincareRoutine, renamedProducts: Map<String, String>) {
        val renamed = previous.name != routine.name || renamedProducts.isNotEmpty()
        if (!renamed) return
        val today = DateUtils.getTodayDateId()
        val prefix = previous.name + "_"
        dao.getRecordsBetween("0000-01-01", today).first()
            .filter { it.dateId != today && (previous.name in decodeList<String>(it.completedSkincareRoutinesJson) || decodeList<String>(it.completedSkincareStepsJson).any { s -> s.startsWith(prefix) }) }
            .forEach { old ->
                editRecord(old.dateId) { r ->
                    val routines = decodeList<String>(r.completedSkincareRoutinesJson).map { if (it == previous.name) routine.name else it }.distinct()
                    val steps = decodeList<String>(r.completedSkincareStepsJson).map { s ->
                        if (!s.startsWith(prefix)) s else { val product = s.removePrefix(prefix); stepId(routine.name, renamedProducts[product] ?: product) }
                    }.distinct()
                    r.copy(completedSkincareRoutinesJson = Json.encodeToString(routines), completedSkincareStepsJson = Json.encodeToString(steps))
                }
            }
    }

    /** Deletes a routine and the ticks it has today, so it no longer counts for the streak. */
    suspend fun deleteSkincareRoutine(routine: SkincareRoutine) {
        dao.deleteSkincareRoutine(routine)
        setSkincareRoutineDone(routine.name, skincareProductNames(routine.productsJson), false)
    }

    /** Ticking a routine logs it and all its steps; unticking removes both (Home, Health, Today agree). */
    suspend fun setSkincareRoutineDone(routineName: String, products: List<String>, done: Boolean, dateId: String = DateUtils.getTodayDateId()) {
        val stepIds = products.map { stepId(routineName, it) }
        editRecord(dateId) {
            if (done) it.copy(completedSkincareStepsJson = addJsonIds(it.completedSkincareStepsJson, stepIds), completedSkincareRoutinesJson = addJsonIds(it.completedSkincareRoutinesJson, listOf(routineName)))
            else it.copy(completedSkincareStepsJson = removeJsonIds(it.completedSkincareStepsJson, stepIds), completedSkincareRoutinesJson = removeJsonIds(it.completedSkincareRoutinesJson, listOf(routineName)))
        }
    }

    /** One step; the routine counts as done while any of its steps is ticked. */
    suspend fun toggleSkincareStep(routineName: String, product: String, products: List<String>, dateId: String = DateUtils.getTodayDateId()) {
        editRecord(dateId) { r ->
            val steps = toggleJsonId(r.completedSkincareStepsJson, stepId(routineName, product))
            val ids = products.map { stepId(routineName, it) }.toSet()
            val anyDone = decodeList<String>(steps).any { it in ids }
            r.copy(
                completedSkincareStepsJson = steps,
                completedSkincareRoutinesJson = if (anyDone) addJsonIds(r.completedSkincareRoutinesJson, listOf(routineName)) else removeJsonIds(r.completedSkincareRoutinesJson, listOf(routineName))
            )
        }
    }

    /** Adds a product to the library unless one with that name (any case) exists; returns the stored one. */
    suspend fun ensureSkincareProduct(product: SkincareProduct): SkincareProduct {
        val clean = product.copy(id = 0, name = product.name.trim())
        dao.findSkincareProduct(clean.name)?.let { return it }
        dao.insertSkincareProduct(clean)
        return dao.findSkincareProduct(clean.name) ?: clean
    }

    /** Keeps the library entry in step with a product edited inside a routine. */
    suspend fun updateSkincareProductByName(oldName: String, updated: SkincareProduct) {
        val existing = dao.findSkincareProduct(oldName) ?: return
        dao.updateSkincareProduct(updated.copy(id = existing.id, name = updated.name.trim()))
    }

    fun getAllSkincareProducts(): Flow<List<SkincareProduct>> = dao.getAllSkincareProducts()
    suspend fun insertSkincareProduct(product: SkincareProduct) = dao.insertSkincareProduct(product)

    suspend fun prepopulateSkincareProductsIfEmpty() {
        if (dao.getSkincareProductCount() == 0) {
            val defaults = listOf(
                "Cleanser", "Vitamin C", "Hyaluronic Acid",
                "Niacinamide", "Salicylic Acid", "Moisturizer",
                "Sunscreen", "Retinol", "Toner", "Eye Cream"
            )
            defaults.forEach { dao.insertSkincareProduct(SkincareProduct(name = it)) }
        }
    }

}

@PublishedApi
internal val lenientListJson = Json { ignoreUnknownKeys = true }

/** Decodes a JSON list column, treating corrupt or empty values as an empty list. */
inline fun <reified T> decodeList(json: String?): List<T> =
    try { lenientListJson.decodeFromString<List<T>>(json ?: "[]") } catch (_: Exception) { emptyList() }

/** The tick for one product of a routine; this "routine_product" form is shared with Calendar and reminders. */
fun stepId(routineName: String, productName: String) = "${routineName}_${productName}"

/** Product names of a routine, reading both the current list of products and the old list of names. */
fun skincareProductNames(json: String): List<String> = skincareProducts(json).map { it.name }

fun skincareProducts(json: String): List<SkincareProduct> =
    try { Json.decodeFromString<List<SkincareProduct>>(json) }
    catch (_: Exception) { try { Json.decodeFromString<List<String>>(json).map { SkincareProduct(name = it) } } catch (_: Exception) { emptyList() } }

/** Helpers for the id lists stored on a DailyRecord (supplements, skincare routines/steps). */
fun toggleJsonId(json: String, id: String): String {
    val list = decodeList<String>(json)
    return Json.encodeToString(if (id in list) list - id else list + id)
}

fun addJsonIds(json: String, ids: Collection<String>): String {
    val list = decodeList<String>(json)
    return Json.encodeToString(list + ids.filter { it !in list })
}

fun removeJsonIds(json: String, ids: Collection<String>): String =
    Json.encodeToString(decodeList<String>(json).filter { it !in ids })
