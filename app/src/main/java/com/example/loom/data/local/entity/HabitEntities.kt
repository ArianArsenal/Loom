package com.example.loom.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A daily habit. [daysOfWeek] is e.g. "MON,WED,FRI"; empty means every day. */
@Entity(tableName = "habits", indices = [Index("archived")])
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val emoji: String = "✅",
    val area: String = AREA_MIND,
    val timeOfDay: String = TIME_ANYTIME,
    val daysOfWeek: String = "",
    val orderIndex: Int = 0,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun isScheduledOn(date: LocalDate): Boolean =
        daysOfWeek.isBlank() || daysOfWeek.split(",").any { it.trim().equals(date.dayOfWeek.name.take(3), ignoreCase = true) }

    /**
     * The first (logical) day this habit counts for streaks; days before it existed are not "missed".
     * Uses the rollover hour, so a habit added at 00:30 still counts for the day that hasn't ended yet.
     */
    fun startDate(rolloverHours: Int = com.example.loom.util.DateUtils.rolloverOffsetHours): LocalDate =
        Instant.ofEpochMilli(createdAt).atZone(ZoneId.systemDefault()).toLocalDateTime().minusHours(rolloverHours.toLong()).toLocalDate()

    companion object {
        const val AREA_SLEEP = "Sleep"
        const val AREA_BODY = "Body"
        const val AREA_WORK = "Work"
        const val AREA_MIND = "Mind"
        val AREAS = listOf(AREA_SLEEP, AREA_BODY, AREA_WORK, AREA_MIND)

        const val TIME_MORNING = "Morning"
        const val TIME_AFTERNOON = "Afternoon"
        const val TIME_EVENING = "Evening"
        const val TIME_ANYTIME = "Anytime"
        /** Display order through the day. */
        val TIMES = listOf(TIME_MORNING, TIME_AFTERNOON, TIME_EVENING, TIME_ANYTIME)
    }
}

/** A habit ticked on a given (logical) day. */
@Entity(
    tableName = "habit_checks",
    primaryKeys = ["habitId", "dateId"],
    foreignKeys = [ForeignKey(entity = Habit::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("dateId")]
)
data class HabitCheck(val habitId: Int, val dateId: String)
