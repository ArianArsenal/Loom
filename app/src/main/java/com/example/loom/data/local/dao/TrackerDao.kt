package com.example.loom.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Transaction
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.loom.data.local.entity.DailyRecord
import com.example.loom.data.local.entity.DiaryNote
import com.example.loom.data.local.entity.Exercise
import com.example.loom.data.local.entity.FastingSession
import com.example.loom.data.local.entity.ExerciseTemplate
import com.example.loom.data.local.entity.FoodItem
import com.example.loom.data.local.entity.NoteTag
import com.example.loom.data.local.entity.SkincareProduct
import com.example.loom.data.local.entity.SkincareRoutine
import com.example.loom.data.local.entity.Task
import com.example.loom.data.local.entity.TaskSection
import com.example.loom.data.local.entity.WorkoutPreset
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackerDao {
    // --- Daily Records ---
    @Query("SELECT * FROM daily_records")
    fun getAllDailyRecords(): Flow<List<DailyRecord>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDailyRecord(record: DailyRecord): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDailyRecordReplace(record: DailyRecord)

    @Update
    suspend fun updateDailyRecord(record: DailyRecord)

    @Query("SELECT * FROM daily_records WHERE dateId = :dateId")
    fun getDailyRecordFlow(dateId: String): Flow<DailyRecord?>

    @Query("SELECT * FROM daily_records WHERE dateId = :dateId")
    suspend fun getDailyRecordSync(dateId: String): DailyRecord?

    @Query("SELECT * FROM daily_records WHERE dateId BETWEEN :monthPrefix || '-01' AND :monthPrefix || '-31'")
    fun getRecordsForMonth(monthPrefix: String): Flow<List<DailyRecord>>

    // --- Tasks Engine ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: Task)

    @Update
    suspend fun updateTask(task: Task)

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getTaskById(id: Int): Task?

    @Delete
    suspend fun deleteTask(task: Task)

    @Query("SELECT * FROM tasks WHERE targetDate = :date ORDER BY isCompleted ASC, priority DESC")
    fun getTasksForDate(date: String): Flow<List<Task>>

    @Query("SELECT * FROM tasks ORDER BY priority DESC, targetDate ASC")
    fun getAllTasks(): Flow<List<Task>>

    @Query("SELECT * FROM daily_records WHERE dateId BETWEEN :fromId AND :toId ORDER BY dateId ASC")
    fun getRecordsBetween(fromId: String, toId: String): Flow<List<DailyRecord>>

    @Query("SELECT * FROM exercises WHERE dateId BETWEEN :fromId AND :toId")
    fun getExercisesBetween(fromId: String, toId: String): Flow<List<Exercise>>

    @Query("SELECT * FROM exercises WHERE exerciseName = :name COLLATE NOCASE ORDER BY dateId DESC, id DESC")
    suspend fun getExerciseHistory(name: String): List<Exercise>

    @Query("SELECT * FROM exercises WHERE isCompleted = 1")
    suspend fun getCompletedExercises(): List<Exercise>

    @Query("UPDATE exercises SET exerciseName = :newName WHERE exerciseName = :oldName COLLATE NOCASE")
    suspend fun renameExercises(oldName: String, newName: String)

    // --- Fasting history ---
    @Query("SELECT * FROM fasting_sessions ORDER BY endMillis DESC")
    fun getFastingSessions(): Flow<List<FastingSession>>
    @Query("SELECT * FROM fasting_sessions") suspend fun getAllFastingSessionsOnce(): List<FastingSession>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertFastingSession(session: FastingSession)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertFastingSessions(sessions: List<FastingSession>)
    @Delete suspend fun deleteFastingSession(session: FastingSession)
    @Query("DELETE FROM fasting_sessions") suspend fun wipeFastingSessions()

    @Query("""
        SELECT food_items.* FROM food_items JOIN food_items_fts ON food_items.rowid = food_items_fts.rowid
        WHERE food_items_fts MATCH :ftsQuery GROUP BY food_items.name ORDER BY food_items.name ASC LIMIT 30
    """)
    fun searchFoodItemsFts(ftsQuery: String): Flow<List<FoodItem>>

    @Query("SELECT * FROM food_items WHERE name IN (:names) GROUP BY name")
    suspend fun getFoodsByNames(names: List<String>): List<FoodItem>

    /** The most pressing open task: dated tasks first (earliest), then by priority. */
    @Query("SELECT * FROM tasks WHERE isCompleted = 0 ORDER BY CASE WHEN targetDate = '' THEN 1 ELSE 0 END, targetDate ASC, priority DESC LIMIT 1")
    suspend fun getNextOpenTask(): Task?

    /** Open tasks due today or earlier (for the morning deadline reminder). */
    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND targetDate != '' AND targetDate <= :todayId ORDER BY targetDate ASC, priority DESC")
    suspend fun getDueTasks(todayId: String): List<Task>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND targetDate != '' AND targetDate <= :todayId ORDER BY targetDate ASC, priority DESC")
    fun observeDueTasks(todayId: String): Flow<List<Task>>

    /** Open tasks due today or earlier, plus those completed since [dayStart] (shown ticked until the day ends). */
    @Query("SELECT * FROM tasks WHERE targetDate != '' AND targetDate <= :todayId AND (isCompleted = 0 OR completionDateMillis >= :dayStart) ORDER BY targetDate ASC, priority DESC")
    fun observeTodayTasks(todayId: String, dayStart: Long): Flow<List<Task>>

    /** Tasks due in a date range, or completed inside a time range (both sides use an index). */
    @Query("""
        SELECT * FROM tasks
        WHERE targetDate BETWEEN :fromDate AND :toDate
           OR (isCompleted = 1 AND completionDateMillis >= :fromMillis AND completionDateMillis < :toMillis)
    """)
    fun getTasksInRange(fromDate: String, toDate: String, fromMillis: Long, toMillis: Long): Flow<List<Task>>

    // --- Task Sections ---
    @Query("SELECT * FROM task_sections ORDER BY orderIndex ASC")
    fun getAllTaskSections(): Flow<List<TaskSection>>

    @Query("SELECT COUNT(*) FROM task_sections")
    suspend fun getTaskSectionCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTaskSection(section: TaskSection)

    @Delete
    suspend fun deleteTaskSection(section: TaskSection)

    // --- Exercises ---
    @Query("SELECT * FROM exercises")
    fun getAllExercises(): Flow<List<Exercise>>

    @Query("SELECT * FROM exercises WHERE dateId = :date ORDER BY id ASC")
    fun getExercisesForDate(date: String): Flow<List<Exercise>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercise(exercise: Exercise)

    @Delete
    suspend fun deleteExercise(exercise: Exercise)

    @Update
    suspend fun updateExercise(exercise: Exercise)

    // --- Presets ---
    @Query("SELECT * FROM workout_presets ORDER BY presetName ASC")
    fun getAllPresets(): Flow<List<WorkoutPreset>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreset(preset: WorkoutPreset): Long

    @Delete
    suspend fun deletePreset(preset: WorkoutPreset)

    // --- Exercise Templates ---
    @Query("SELECT * FROM exercise_templates ORDER BY name ASC")
    fun getAllTemplates(): Flow<List<ExerciseTemplate>>

    @Query("SELECT COUNT(*) FROM exercise_templates")
    suspend fun getTemplateCount(): Int

    @Query("SELECT * FROM exercise_templates WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun getTemplateByName(name: String): ExerciseTemplate?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: ExerciseTemplate)

    @Delete
    suspend fun deleteTemplate(template: ExerciseTemplate)

    // --- Diary Notes & Tags ---
    @Query("SELECT * FROM diary_notes ORDER BY dateId DESC, timestamp DESC")
    fun getAllDiaryNotes(): Flow<List<DiaryNote>>

    @Query("SELECT * FROM diary_notes")
    suspend fun getAllDiaryNotesOnce(): List<DiaryNote>

    @Query("SELECT * FROM diary_notes WHERE id = :id")
    suspend fun getDiaryNote(id: Int): DiaryNote?

    @Query("SELECT * FROM diary_notes WHERE dateId = :dateId ORDER BY timestamp DESC LIMIT 1")
    suspend fun getDiaryNoteByDate(dateId: String): DiaryNote?

    @Query("SELECT * FROM diary_notes WHERE dateId BETWEEN :fromId AND :toId")
    fun getDiaryNotesBetween(fromId: String, toId: String): Flow<List<DiaryNote>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDiaryNote(note: DiaryNote): Long

    @Delete
    suspend fun deleteDiaryNote(note: DiaryNote)

    /** The one-time journal merge, all or nothing. */
    @Transaction
    suspend fun applyJournalMerge(delete: List<DiaryNote>, save: List<DiaryNote>) {
        delete.forEach { deleteDiaryNote(it) }
        save.forEach { insertDiaryNote(it) }
    }

    @Query("SELECT * FROM note_tags ORDER BY name ASC")
    fun getAllNoteTags(): Flow<List<NoteTag>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNoteTag(tag: NoteTag)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNoteTagReplace(tag: NoteTag)

    @Query("SELECT COUNT(*) FROM note_tags")
    suspend fun getNoteTagCount(): Int

    @Delete
    suspend fun deleteNoteTag(tag: NoteTag)


    // --- Skincare Engine ---
    @Query("SELECT * FROM skincare_routines ORDER BY name COLLATE NOCASE ASC")
    fun getAllSkincareRoutines(): Flow<List<SkincareRoutine>>

    @Query("SELECT * FROM skincare_routines WHERE isPinnedToHome = 1")
    fun getPinnedSkincareRoutines(): Flow<List<SkincareRoutine>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSkincareRoutine(routine: SkincareRoutine): Long

    @Delete
    suspend fun deleteSkincareRoutine(routine: SkincareRoutine)

    @Query("SELECT * FROM skincare_products ORDER BY name ASC")
    fun getAllSkincareProducts(): Flow<List<SkincareProduct>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSkincareProduct(product: SkincareProduct)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSkincareProductReplace(product: SkincareProduct)

    @Update
    suspend fun updateSkincareProduct(product: SkincareProduct)

    @Query("SELECT * FROM skincare_products WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findSkincareProduct(name: String): SkincareProduct?

    /** Before the water goal changes, past days keep the goal they were judged against. */
    @Query("UPDATE daily_records SET waterGoalMl = :goal WHERE waterGoalMl = 0 AND dateId < :beforeDateId")
    suspend fun stampWaterGoal(goal: Int, beforeDateId: String)

    @Query("SELECT COUNT(*) FROM skincare_products")
    suspend fun getSkincareProductCount(): Int

    @Delete
    suspend fun deleteSkincareProduct(product: SkincareProduct)

    // --- Food Pantry ---
    @Query("SELECT * FROM food_items")
    fun getAllFoodItems(): Flow<List<FoodItem>>

    @Query("SELECT * FROM food_items WHERE isUserCreated = 1")
    fun getUserCreatedFoodItems(): Flow<List<FoodItem>>

    // --- NEW: Grouped search for the hierarchical UI ---
    @Query("SELECT * FROM food_items WHERE name LIKE '%' || :searchQuery || '%' GROUP BY name ORDER BY (name LIKE :searchQuery || '%') DESC, name ASC LIMIT 30")
    fun searchFoodItemsGrouped(searchQuery: String): Flow<List<FoodItem>>

    // --- NEW: Fetch specific variants of a food ---
    @Query("SELECT * FROM food_items WHERE name = :foodName ORDER BY servingUnit ASC")
    suspend fun getFoodVariantsSync(foodName: String): List<FoodItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFoodItem(food: FoodItem)

    @Delete
    suspend fun deleteFoodItem(food: FoodItem)

    @Query("SELECT * FROM exercises WHERE dateId BETWEEN :monthPrefix || '-01' AND :monthPrefix || '-31'")
    fun getExercisesForMonth(monthPrefix: String): Flow<List<Exercise>>


    // --- BULK IMPORTS FOR LIGHTNING FAST RESTORES ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDailyRecords(records: List<DailyRecord>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<Task>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTaskSections(sections: List<TaskSection>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercises(exercises: List<Exercise>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPresets(presets: List<WorkoutPreset>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplates(templates: List<ExerciseTemplate>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDiaryNotes(notes: List<DiaryNote>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNoteTags(tags: List<NoteTag>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSkincareProducts(products: List<SkincareProduct>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSkincareRoutines(routines: List<SkincareRoutine>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFoodItems(foodItems: List<FoodItem>)

    // --- DANGER ZONE (WIPE ALL DATA) ---
    @Query("DELETE FROM daily_records") suspend fun wipeDailyRecords()
    @Query("DELETE FROM tasks") suspend fun wipeTasks()
    @Query("DELETE FROM task_sections") suspend fun wipeTaskSections()
    @Query("DELETE FROM exercises") suspend fun wipeExercises()
    @Query("DELETE FROM workout_presets") suspend fun wipeWorkoutPresets()
    @Query("DELETE FROM exercise_templates") suspend fun wipeExerciseTemplates()
    @Query("DELETE FROM diary_notes") suspend fun wipeDiaryNotes()
    @Query("DELETE FROM note_tags") suspend fun wipeNoteTags()
    @Query("DELETE FROM skincare_products") suspend fun wipeSkincareProducts()
    @Query("DELETE FROM skincare_routines") suspend fun wipeSkincareRoutines()
    @Query("DELETE FROM food_items WHERE isUserCreated = 1") suspend fun wipeUserCreatedFoodItems()
}