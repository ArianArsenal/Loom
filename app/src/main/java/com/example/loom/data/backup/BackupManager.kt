package com.example.loom.data.backup

import android.content.Context
import androidx.annotation.Keep
import androidx.room.withTransaction
import com.example.loom.data.local.AppDatabase
import com.example.loom.data.local.dao.SandboxDao
import com.example.loom.data.local.dao.TrackerDao
import com.example.loom.data.local.entity.NotionSpaceEntity
import com.example.loom.data.local.preferences.UserPreferences
import com.example.loom.ui.home.LoomBackup
import com.example.loom.ui.home.SpaceBackupDto
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** A single stored setting, typed so it can be written back losslessly. */
@Keep
data class PrefBackup(val key: String, val type: String, val value: String) {
    fun decodeSet(): Set<String> = try { Json.decodeFromString<Set<String>>(value) } catch (_: Exception) { emptySet() }

    companion object {
        fun of(key: String, value: Any?): PrefBackup? = when (value) {
            is Int -> PrefBackup(key, "int", value.toString())
            is Long -> PrefBackup(key, "long", value.toString())
            is Float -> PrefBackup(key, "float", value.toString())
            is Double -> PrefBackup(key, "double", value.toString())
            is Boolean -> PrefBackup(key, "bool", value.toString())
            is String -> PrefBackup(key, "string", value)
            is Set<*> -> PrefBackup(key, "stringSet", Json.encodeToString(value.map { it.toString() }.toSet()))
            else -> null
        }
    }
}

/**
 * Builds and restores full Loom backups. Shared by Settings export/import and the crash handler
 * so every path writes the same complete format.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val trackerDao: TrackerDao,
    private val sandboxDao: SandboxDao,
    private val userPreferences: UserPreferences,
    private val habitDao: com.example.loom.data.local.dao.HabitDao,
    private val birthdayDao: com.example.loom.data.local.dao.BirthdayDao
) {
    /** [openPrivate]: exports carry private entries readable (they must restore on another phone);
     *  safety copies kept inside the app leave them sealed. */
    suspend fun createBackup(openPrivate: Boolean = true): LoomBackup {
        // Include trashed spaces too: import wipes the whole spaces table
        val spaces = sandboxDao.getAllSpacesOnce().map { it.toDomainModel() }.map { space ->
            SpaceBackupDto(
                id = space.id, title = space.title, icon = space.icon, bannerUrl = space.bannerUrl,
                updatedAt = space.updatedAt, isPinned = space.isPinned,
                tagsJson = Json.encodeToString(space.tags),
                isPrivate = space.isPrivate, isDeleted = space.isDeleted, deletedAt = space.deletedAt,
                blocks = space.blocks
            )
        }

        return LoomBackup(
            backupVersion = CURRENT_BACKUP_VERSION,
            dailyRecords = trackerDao.getAllDailyRecords().first(),
            tasks = trackerDao.getAllTasks().first(),
            taskSections = trackerDao.getAllTaskSections().first(),
            exercises = trackerDao.getAllExercises().first(),
            workoutPresets = trackerDao.getAllPresets().first(),
            exerciseTemplates = trackerDao.getAllTemplates().first(),
            diaryNotes = trackerDao.getAllDiaryNotes().first().map { if (openPrivate) com.example.loom.util.NoteCrypto.open(it) else it },
            noteTags = trackerDao.getAllNoteTags().first(),
            skincareProducts = trackerDao.getAllSkincareProducts().first(),
            skincareRoutines = trackerDao.getAllSkincareRoutines().first(),
            foodItems = trackerDao.getUserCreatedFoodItems().first(),
            habits = habitDao.getAllHabitsOnce(),
            habitChecks = habitDao.getAllChecksOnce(),
            fastingSessions = trackerDao.getAllFastingSessionsOnce(),
            birthdays = birthdayDao.getAllOnce(),
            notionSpaces = spaces,
            targetCalories = userPreferences.targetCaloriesFlow.first(),
            targetProtein = userPreferences.targetProteinFlow.first(),
            targetCarbs = userPreferences.targetCarbsFlow.first(),
            targetFats = userPreferences.targetFatsFlow.first(),
            defaultWaterIncrement = userPreferences.defaultWaterIncrementFlow.first(),
            appTheme = userPreferences.appThemeFlow.first(),
            isBiometricEnabled = userPreferences.biometricEnabledFlow.first(),
            dayRolloverHour = userPreferences.dayRolloverHourFlow.first(),
            preferences = userPreferences.snapshot(),
            templatePrefs = sharedPrefsSnapshot(TEMPLATE_PREFS),
            reminderPrefs = sharedPrefsSnapshot(com.example.loom.reminders.ReminderSettings.PREFS_NAME)
        )
    }

    /**
     * Full backup as a ZIP: `backup.json` plus every media file (images, audio, video, files copied
     * into the app), so a restore on another install or phone keeps pictures working.
     */
    suspend fun writeZip(out: OutputStream) {
        val data = createBackup()
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(ZIP_JSON_ENTRY))
            val writer = zip.writer()
            prettyGson.toJson(data, writer)
            writer.flush()
            zip.closeEntry()
            mediaFiles().forEach { file ->
                zip.putNextEntry(ZipEntry(ZIP_MEDIA_DIR + file.name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Restores from a Loom ZIP backup or a plain JSON backup (older exports). */
    suspend fun restoreFrom(input: InputStream): Int {
        val stream = BufferedInputStream(input)
        stream.mark(4)
        val isZip = stream.read() == 'P'.code && stream.read() == 'K'.code
        stream.reset()
        if (!isZip) return restore(stream.bufferedReader().readText())

        var json: String? = null
        ZipInputStream(stream).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                when {
                    entry.name == ZIP_JSON_ENTRY -> json = zip.bufferedReader().readText()
                    entry.name.startsWith(ZIP_MEDIA_DIR) && !entry.isDirectory -> {
                        // Only plain file names: never let an entry escape filesDir ("zip slip")
                        val name = entry.name.removePrefix(ZIP_MEDIA_DIR)
                        if (name.startsWith("media_") && '/' !in name && ".." !in name) {
                            File(context.filesDir, name).outputStream().use { zip.copyTo(it) }
                        }
                    }
                }
            }
        }
        return restore(json ?: throw IllegalArgumentException("ZIP does not contain a Loom backup"))
    }

    fun mediaFiles(): List<File> = context.filesDir.listFiles { f -> f.isFile && f.name.startsWith("media_") }?.toList().orEmpty()

    /**
     * Media urls are absolute paths into the exporting app's private folder
     * (file:///data/user/0/<package>/files/media_x). Point them at this install's folder.
     */
    internal fun relinkMedia(json: String): String {
        val local = "file://" + context.filesDir.absolutePath + "/"
        return MEDIA_URL_PATTERN.replace(json) { local + it.groupValues[1] }
    }

    /** Streams the backup as JSON instead of building one giant string in memory. */
    suspend fun writeBackup(out: OutputStream, openPrivate: Boolean = true) {
        val data = createBackup(openPrivate)
        out.bufferedWriter().use { writer -> prettyGson.toJson(data, writer) }
    }

    /**
     * Parses and validates [json] first, then replaces all data in one transaction.
     * Any failure leaves the existing data untouched. A safety copy of the current data is
     * written to filesDir/backups before anything is replaced.
     *
     * @return how many invalid items were skipped
     */
    suspend fun restore(json: String): Int {
        val tree = try {
            JsonParser.parseString(relinkMedia(json))
        } catch (_: JsonParseException) {
            throw IllegalArgumentException("Not a valid Loom backup file")
        }
        if (tree == null || !tree.isJsonObject) throw IllegalArgumentException("Not a valid Loom backup file")
        // Repair older formats (obfuscated keys, missing fields) before binding to classes
        val normalized = BackupJsonNormalizer.normalize(tree.asJsonObject)
        val backup = Gson().fromJson(normalized.backup, LoomBackup::class.java)
            ?: throw IllegalArgumentException("Backup file is empty")

        // Gson bypasses Kotlin null-safety, so treat every list as possibly null / containing nulls
        val dailyRecords = backup.dailyRecords.orEmpty().filterNotNull()
        val tasks = backup.tasks.orEmpty().filterNotNull()
        val taskSections = backup.taskSections.orEmpty().filterNotNull()
        val exercises = backup.exercises.orEmpty().filterNotNull()
        val presets = backup.workoutPresets.orEmpty().filterNotNull()
        val templates = backup.exerciseTemplates.orEmpty().filterNotNull()
        val diaryNotes = backup.diaryNotes.orEmpty().filterNotNull()
        val noteTags = backup.noteTags.orEmpty().filterNotNull()
        val skincareProducts = backup.skincareProducts.orEmpty().filterNotNull()
        val skincareRoutines = backup.skincareRoutines.orEmpty().filterNotNull()
        val foodItems = backup.foodItems.orEmpty().filterNotNull().map { it.copy(isUserCreated = true) }
        val habits = backup.habits.orEmpty().filterNotNull()
        val habitIds = habits.mapTo(HashSet()) { it.id }
        val habitChecks = backup.habitChecks.orEmpty().filterNotNull().filter { it.habitId in habitIds }
        val fastingSessions = backup.fastingSessions.orEmpty().filterNotNull()
        val birthdays = backup.birthdays.orEmpty().filterNotNull()
        // Older versions saved a chain of empty placeholder blocks inside every block; drop it on import
        val spaces = backup.notionSpaces.orEmpty().filterNotNull().map { it.toDomainModel() }
            .map { it.copy(blocks = com.example.loom.ui.sandbox.cleanBlocksForDB(it.blocks)) }

        val totalItems = habits.size + birthdays.size + dailyRecords.size + tasks.size + exercises.size + diaryNotes.size + spaces.size +
            presets.size + skincareRoutines.size + foodItems.size
        require(totalItems > 0 || !backup.preferences.isNullOrEmpty()) { "Backup contains no data" }

        writeSafetyCopy("pre-import") ?: throw IllegalStateException("Couldn't save a safety copy first, so nothing was changed")
        val rollover = userPreferences.dayRolloverHourFlow.first()
        val storedNotes = com.example.loom.ui.notes.JournalMerge.prepareAll(diaryNotes.map(com.example.loom.util.NoteCrypto::open), rollover)
            .map(com.example.loom.util.NoteCrypto::seal)

        // All-or-nothing: a bad row (e.g. a missing NOT NULL field) rolls the whole import back
        db.withTransaction {
            trackerDao.wipeDailyRecords()
            trackerDao.wipeTasks()
            trackerDao.wipeTaskSections()
            trackerDao.wipeExercises()
            trackerDao.wipeWorkoutPresets()
            trackerDao.wipeExerciseTemplates()
            trackerDao.wipeDiaryNotes()
            trackerDao.wipeNoteTags()
            trackerDao.wipeSkincareProducts()
            trackerDao.wipeSkincareRoutines()
            trackerDao.wipeUserCreatedFoodItems()
            sandboxDao.wipeAllSpaces()
            habitDao.wipeChecks()
            habitDao.wipeHabits()
            trackerDao.wipeFastingSessions()
            birthdayDao.wipe()

            trackerDao.insertDailyRecords(dailyRecords)
            trackerDao.insertTasks(tasks)
            trackerDao.insertTaskSections(taskSections)
            trackerDao.insertExercises(exercises)
            trackerDao.insertPresets(presets)
            trackerDao.insertTemplates(templates)
            trackerDao.insertDiaryNotes(storedNotes)
            trackerDao.insertNoteTags(noteTags)
            trackerDao.insertSkincareProducts(skincareProducts)
            trackerDao.insertSkincareRoutines(skincareRoutines)
            trackerDao.insertFoodItems(foodItems)
            habitDao.insertHabits(habits)
            habitDao.insertChecks(habitChecks)
            trackerDao.insertFastingSessions(fastingSessions)
            birthdayDao.insertAll(birthdays)

            spaces.forEach { space ->
                val blockEntities = com.example.loom.ui.sandbox.flattenTree(space.blocks, space.id)
                sandboxDao.saveSpaceWithBlocks(NotionSpaceEntity.fromDomainModel(space), blockEntities)
            }
        }

        // The laptop must match everything again rather than see this as edits
        newSyncGeneration()
        // Settings are restored only after the database commit succeeded
        val prefs = backup.preferences?.filterNotNull()
        if (!prefs.isNullOrEmpty()) {
            userPreferences.restoreSnapshot(prefs)
        } else {
            // Legacy (v1) backups only carried a handful of settings
            userPreferences.saveTargets(backup.targetCalories, backup.targetProtein, backup.targetCarbs, backup.targetFats)
            userPreferences.saveDefaultWaterIncrement(backup.defaultWaterIncrement)
            @Suppress("USELESS_ELVIS") // Gson may leave it null
            userPreferences.saveAppTheme(backup.appTheme ?: "System")
            userPreferences.setBiometricEnabled(backup.isBiometricEnabled)
            userPreferences.saveDayRolloverHour(backup.dayRolloverHour)
        }
        backup.templatePrefs?.let { restoreSharedPrefs(TEMPLATE_PREFS, it.filterNotNull()) }
        backup.reminderPrefs?.let { restoreSharedPrefs(com.example.loom.reminders.ReminderSettings.PREFS_NAME, it.filterNotNull()) }
        com.example.loom.reminders.ReminderScheduler.rescheduleAll(context, userPreferences)
        return normalized.skippedItems
    }

    /** Empties every table, all or nothing (Settings ▸ Erase). */
    suspend fun wipeDatabase() = db.withTransaction {
        newSyncGeneration()
        trackerDao.wipeDailyRecords()
        trackerDao.wipeTasks()
        trackerDao.wipeTaskSections()
        trackerDao.wipeExercises()
        trackerDao.wipeFastingSessions()
        trackerDao.wipeWorkoutPresets()
        trackerDao.wipeExerciseTemplates()
        trackerDao.wipeDiaryNotes()
        trackerDao.wipeNoteTags()
        trackerDao.wipeSkincareProducts()
        trackerDao.wipeSkincareRoutines()
        trackerDao.wipeUserCreatedFoodItems()
        sandboxDao.wipeAllSpaces()
        habitDao.wipeChecks()
        habitDao.wipeHabits()
        birthdayDao.wipe()
    }

    /** Writes the current data to filesDir/backups, keeping only the newest few copies per label. */
    suspend fun writeSafetyCopy(label: String): File? = try {
        val dir = File(context.filesDir, "backups").apply { mkdirs() }
        val file = File(dir, "$label-${System.currentTimeMillis()}.json")
        file.outputStream().use { writeBackup(it, openPrivate = false) }
        dir.listFiles { f -> f.name.startsWith("$label-") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(MAX_SAFETY_COPIES)
            ?.forEach { it.delete() }
        file
    } catch (e: Exception) {
        android.util.Log.e("BackupManager", "Safety copy failed", e)
        null
    }

    private fun sharedPrefsSnapshot(name: String): List<PrefBackup> =
        context.getSharedPreferences(name, Context.MODE_PRIVATE).all.mapNotNull { (k, v) -> PrefBackup.of(k, v) }

    private fun restoreSharedPrefs(name: String, entries: List<PrefBackup>) {
        val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
        entries.forEach { e ->
            when (e.type) {
                "string" -> editor.putString(e.key, e.value)
                "stringSet" -> editor.putStringSet(e.key, e.decodeSet())
                "int" -> e.value.toIntOrNull()?.let { editor.putInt(e.key, it) }
                "long" -> e.value.toLongOrNull()?.let { editor.putLong(e.key, it) }
                "float" -> e.value.toFloatOrNull()?.let { editor.putFloat(e.key, it) }
                "bool" -> editor.putBoolean(e.key, e.value.toBoolean())
            }
        }
        editor.apply()
    }

    // ------------------------------------------------------------ sync with the laptop

    /** Changes when this phone's data is replaced or erased, so the laptop matches items again. */
    fun syncGeneration(): String {
        val prefs = context.getSharedPreferences(SYNC_PREFS, Context.MODE_PRIVATE)
        return prefs.getString("generation", null) ?: newSyncGeneration()
    }

    private fun newSyncGeneration(): String {
        val gen = java.util.UUID.randomUUID().toString()
        context.getSharedPreferences(SYNC_PREFS, Context.MODE_PRIVATE).edit().putString("generation", gen).apply()
        return gen
    }

    /** Everything the laptop syncs with, in the backup's format (private entries readable: the
     *  connection is encrypted and the laptop keeps them behind its own password). */
    suspend fun syncSnapshot(): com.google.gson.JsonObject = Gson().toJsonTree(createBackup(openPrivate = true)).asJsonObject

    /** The next free id per numbered list (the laptop gives new items ids from here). */
    fun syncNextIds(): Map<String, Long> {
        val raw = db.openHelper.readableDatabase
        return SYNC_TABLES.filterValues { it.second }.mapValues { (_, t) ->
            val table = t.first
            raw.query("SELECT MAX(COALESCE((SELECT seq FROM sqlite_sequence WHERE name = '$table'), 0), COALESCE((SELECT MAX(id) FROM `$table`), 0)) + 1").use { c ->
                if (c.moveToFirst()) c.getLong(0) else 1L
            }
        }
    }

    /**
     * Writes the laptop's result of a sync: `upsert` lists in the backup's format, `delete` lists of
     * keys. All or nothing; a safety copy is written first.
     */
    suspend fun applySync(ops: com.google.gson.JsonObject) {
        val upsert = ops.getAsJsonObject("upsert") ?: com.google.gson.JsonObject()
        val delete = ops.getAsJsonObject("delete") ?: com.google.gson.JsonObject()
        if (upsert.size() == 0 && delete.size() == 0) return
        val parsed = Gson().fromJson(relinkMedia(upsert.toString()), LoomBackup::class.java) ?: LoomBackup()
        val notes = parsed.diaryNotes.orEmpty().filterNotNull().map(com.example.loom.util.NoteCrypto::seal)
        val spaces = parsed.notionSpaces.orEmpty().filterNotNull().map { it.toDomainModel() }
            .map { it.copy(blocks = com.example.loom.ui.sandbox.cleanBlocksForDB(it.blocks)) }
        writeSafetyCopy("pre-sync")
        db.withTransaction {
            val raw = db.openHelper.writableDatabase
            for ((list, keys) in delete.entrySet()) {
                val items = if (keys.isJsonArray) keys.asJsonArray.toList() else continue
                when (list) {
                    "notionSpaces" -> items.forEach {
                        raw.execSQL("DELETE FROM notion_blocks WHERE spaceId = ?", arrayOf(it.asString))
                        raw.execSQL("DELETE FROM notion_spaces WHERE id = ?", arrayOf(it.asString))
                    }
                    "habitChecks" -> items.forEach {
                        val o = it.asJsonObject
                        raw.execSQL("DELETE FROM habit_checks WHERE habitId = ? AND dateId = ?", arrayOf(o["habitId"].asLong, o["dateId"].asString))
                    }
                    "preferences", "templatePrefs" -> Unit // after the transaction
                    else -> {
                        val (table) = SYNC_TABLES[list] ?: continue
                        val key = when (list) { "dailyRecords" -> "dateId"; "noteTags" -> "name"; else -> "id" }
                        items.forEach { k ->
                            if (list == "habits") raw.execSQL("DELETE FROM habit_checks WHERE habitId = ?", arrayOf(k.asLong))
                            raw.execSQL("DELETE FROM `$table` WHERE `$key` = ?", arrayOf<Any>(if (key == "id") k.asLong else k.asString))
                        }
                    }
                }
            }
            trackerDao.insertTaskSections(parsed.taskSections.orEmpty().filterNotNull())
            habitDao.insertHabits(parsed.habits.orEmpty().filterNotNull())
            trackerDao.insertDailyRecords(parsed.dailyRecords.orEmpty().filterNotNull())
            trackerDao.insertTasks(parsed.tasks.orEmpty().filterNotNull())
            trackerDao.insertExercises(parsed.exercises.orEmpty().filterNotNull())
            trackerDao.insertPresets(parsed.workoutPresets.orEmpty().filterNotNull())
            trackerDao.insertTemplates(parsed.exerciseTemplates.orEmpty().filterNotNull())
            trackerDao.insertDiaryNotes(notes)
            trackerDao.insertNoteTags(parsed.noteTags.orEmpty().filterNotNull())
            trackerDao.insertSkincareProducts(parsed.skincareProducts.orEmpty().filterNotNull())
            trackerDao.insertSkincareRoutines(parsed.skincareRoutines.orEmpty().filterNotNull())
            trackerDao.insertFoodItems(parsed.foodItems.orEmpty().filterNotNull().map { it.copy(isUserCreated = true) })
            habitDao.insertChecks(parsed.habitChecks.orEmpty().filterNotNull())
            trackerDao.insertFastingSessions(parsed.fastingSessions.orEmpty().filterNotNull())
            birthdayDao.insertAll(parsed.birthdays.orEmpty().filterNotNull())
            spaces.forEach { space ->
                sandboxDao.saveSpaceWithBlocks(NotionSpaceEntity.fromDomainModel(space), com.example.loom.ui.sandbox.flattenTree(space.blocks, space.id))
            }
        }
        // Synced settings (the supplement list) and space templates
        parsed.preferences.orEmpty().filterNotNull().forEach { userPreferences.putSynced(it.key, it.type, it.value) }
        delete.getAsJsonArray("preferences")?.forEach { userPreferences.putSynced(it.asString, "string", null) }
        val templates = parsed.templatePrefs.orEmpty().filterNotNull()
        val gone = delete.getAsJsonArray("templatePrefs")?.map { it.asString }.orEmpty()
        if (templates.isNotEmpty() || gone.isNotEmpty()) {
            val editor = context.getSharedPreferences(TEMPLATE_PREFS, Context.MODE_PRIVATE).edit()
            gone.forEach { editor.remove(it) }
            templates.forEach { e ->
                when (e.type) {
                    "stringSet" -> editor.putStringSet(e.key, e.decodeSet())
                    "int" -> e.value.toIntOrNull()?.let { editor.putInt(e.key, it) }
                    "long" -> e.value.toLongOrNull()?.let { editor.putLong(e.key, it) }
                    "float" -> e.value.toFloatOrNull()?.let { editor.putFloat(e.key, it) }
                    "bool" -> editor.putBoolean(e.key, e.value.toBoolean())
                    else -> editor.putString(e.key, e.value)
                }
            }
            editor.apply()
        }
        // Birthdays and reminders may have changed
        com.example.loom.reminders.ReminderScheduler.rescheduleAll(context, userPreferences)
    }

    companion object {
        const val SYNC_PREFS = "loom_sync"
        /** backup list -> (table, numbered on each device) */
        val SYNC_TABLES = mapOf(
            "dailyRecords" to ("daily_records" to false),
            "tasks" to ("tasks" to true),
            "taskSections" to ("task_sections" to true),
            "exercises" to ("exercises" to true),
            "workoutPresets" to ("workout_presets" to true),
            "exerciseTemplates" to ("exercise_templates" to true),
            "diaryNotes" to ("diary_notes" to true),
            "noteTags" to ("note_tags" to false),
            "skincareProducts" to ("skincare_products" to true),
            "skincareRoutines" to ("skincare_routines" to true),
            "foodItems" to ("food_items" to true),
            "habits" to ("habits" to true),
            "fastingSessions" to ("fasting_sessions" to true),
            "birthdays" to ("birthdays" to true),
        )
        const val CURRENT_BACKUP_VERSION = 2
        const val ZIP_JSON_ENTRY = "backup.json"
        const val ZIP_MEDIA_DIR = "media/"
        private val MEDIA_URL_PATTERN = Regex("""file://[^"\s]*?/files/(media_[^"\s/\\]+)""")
        const val TEMPLATE_PREFS = "loom_templates"
        private const val MAX_SAFETY_COPIES = 3
        private val prettyGson: Gson = GsonBuilder().setPrettyPrinting().create()
    }
}
