package com.example.loom.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "daily_records")
data class DailyRecord(
    @PrimaryKey val dateId: String,
    var waterIntakeMl: Int = 0,
    var calories: Int = 0,
    var protein: Int = 0,
    var carbs: Int = 0,
    var fats: Int = 0,
    var completedSkincareRoutinesJson: String = "[]",
    var completedSkincareStepsJson: String = "[]",
    var consumedFoodsJson: String = "[]",
    var waterLogsJson: String = "[]",
    var diaryEntry: String = "",
    var weightLogKg: Float = 0f,

    // NEW FIELDS
    var sleepHours: Float = 0f,
    var sleepRating: Int = 0, // 1 to 5 stars
    var measurementsJson: String = "{}", // Stores a Map<String, Float> of body parts
    var completedSupplementsJson: String = "[]",
    // v36: the water goal this day was judged against (0 = not stamped yet, use the current goal)
    var waterGoalMl: Int = 0
)

@Serializable
data class WaterLog(
    val id: String,
    val containerName: String,
    val emoji: String,
    val amountMl: Int,
    val hydrationFactor: Float,
    val timestamp: Long
)

@Serializable
data class WaterContainer(
    val id: String,
    val name: String,
    val iconEmoji: String,
    val volumeMl: Int,
    val hydrationFactor: Float = 1.0f
)

@Entity(
    tableName = "tasks",
    indices = [Index("targetDate"), Index("isCompleted", "completionDateMillis")]
)
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val description: String = "",
    val targetDate: String,
    var isCompleted: Boolean = false,
    var status: String = "TO DO",
    var priority: Int = 1,
    var tagsJson: String = "[]",
    var sectionId: Int = 1,
    var subtasksJson: String = "[]",
    var isRecurring: Boolean = false,
    var recurringInterval: String = "NONE",
    var completionDateMillis: Long = 0L
)

@Serializable
data class ConsumedFoodLog(
    val id: String,
    val foodName: String,
    val emoji: String,
    val servings: Float,
    val servingUnit: String = "",
    val calories: Int,
    val protein: Int,
    val carbs: Int,
    val fats: Int,
    val timestamp: Long
)

@Entity(tableName = "task_sections")
data class TaskSection(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val orderIndex: Int = 0
)

@Serializable
data class SubTask(
    val id: String,
    val title: String,
    var isCompleted: Boolean = false
)

@Entity(tableName = "exercises", indices = [Index("dateId")])
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateId: String,
    val exerciseName: String,
    val sets: Int = 0,
    val reps: Int = 0,
    val weight: Float = 0f,
    val weightListJson: String = "[]",
    val isTimeBased: Boolean = false,
    val durationInSeconds: Int = 0,
    val presetName: String? = null,
    val isCompleted: Boolean = false,
    // v36: one entry per set ({reps, weight, seconds, done}); "[]" = older row, read from sets/reps/weights
    val setLogJson: String = "[]",
    // v36: groups the exercises logged together from one routine, so two sessions on a day stay apart
    val sessionId: String? = null
)

/** One finished (or abandoned) fast. */
@Entity(tableName = "fasting_sessions", indices = [Index("endMillis")])
data class FastingSession(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val startMillis: Long,
    val endMillis: Long,
    val goalHours: Int
) {
    val reachedGoal: Boolean get() = endMillis - startMillis >= goalHours * 3_600_000L
}

@Serializable
data class PresetExercise(
    val name: String,
    val sets: Int,
    val reps: Int,
    val weight: Float,
    val weightListJson: String = "[]",
    val isTimeBased: Boolean = false,
    val durationInSeconds: Int = 0
)

@Entity(tableName = "workout_presets")
data class WorkoutPreset(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val presetName: String,
    val exercises: List<PresetExercise>
)

@Entity(tableName = "exercise_templates")
data class ExerciseTemplate(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    // v37: body part (see ExerciseCategory); "" = not set yet, shown as Other
    val category: String = ""
)

/**
 * A journal entry: one per day ([dateId], the logical day it is about). [timestamp] is when it was
 * last edited. Private entries keep [title] and [blocksJson] encrypted on the phone (NoteCrypto).
 */
@Entity(tableName = "diary_notes", indices = [Index("timestamp"), Index("dateId")])
data class DiaryNote(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val tag: String = "Personal",
    val imageUri: String? = null,
    val imagesJson: String = "[]",
    val blocksJson: String = "[]",
    val isFavorite: Boolean = false,
    val isPrivate: Boolean = false,
    val isPinned: Boolean = false,
    val isChecklistMode: Boolean = false,
    // v39: the day the entry is about ("" = not assigned yet, set by the journal migration)
    val dateId: String = "",
    /** 0 = not set, 1 (awful) … 5 (great). */
    val mood: Int = 0,
    val feelingsJson: String = "[]"
)

@Entity(tableName = "note_tags")
data class NoteTag(
    @PrimaryKey val name: String,
    val colorHex: String
)

@Serializable
@Entity(tableName = "skincare_products")
data class SkincareProduct(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val brand: String = "",
    val details: String = "",
    val timeOfUseEmoji: String = "☀️/🌙",
    val frequency: String = "Daily"
)

@Entity(tableName = "skincare_routines", indices = [Index("isPinnedToHome")])
data class SkincareRoutine(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val productsJson: String = "[]",
    val isPinnedToHome: Boolean = true
)

@Entity(tableName = "food_items", indices = [Index("name"), Index("isUserCreated")])
data class FoodItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val servingUnit: String,
    val calories: Float,
    val protein: Float,
    val carbs: Float,
    val fats: Float,
    var isUserCreated: Boolean = false
)

/** Full-text index over food names (kept in sync with food_items by Room's triggers). */
@androidx.room.Fts4(contentEntity = FoodItem::class)
@Entity(tableName = "food_items_fts")
data class FoodItemFts(val name: String)

object FoodSearch {
    /** "chicken bre" -> "chicken* bre*": every word must match the start of a word in the name. */
    fun ftsQuery(input: String): String? {
        val tokens = input.trim().split(Regex("\\s+"))
            .map { token -> token.filter { it.isLetterOrDigit() } }
            .filter { it.isNotEmpty() }
        return if (tokens.isEmpty()) null else tokens.joinToString(" ") { "$it*" }
    }
}

/** A journal day and its mood (0 = none), for charts. */
data class DayMood(val dateId: String, val mood: Int)
