package com.example.loom.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.example.loom.data.local.entity.Habit
import com.example.loom.data.local.entity.HabitCheck
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY archived ASC, orderIndex ASC, id ASC")
    fun observeHabits(): Flow<List<Habit>>

    @Query("SELECT * FROM habits")
    suspend fun getAllHabitsOnce(): List<Habit>

    @Query("SELECT * FROM habits WHERE archived = 0")
    suspend fun getActiveHabitsOnce(): List<Habit>

    @Query("SELECT COALESCE(MAX(orderIndex), -1) + 1 FROM habits")
    suspend fun nextOrderIndex(): Int

    @Upsert
    suspend fun upsertHabit(habit: Habit): Long

    @Update
    suspend fun updateHabits(habits: List<Habit>)

    @Delete
    suspend fun deleteHabit(habit: Habit)

    @Query("SELECT * FROM habit_checks WHERE dateId BETWEEN :fromId AND :toId")
    fun observeChecksBetween(fromId: String, toId: String): Flow<List<HabitCheck>>

    @Query("SELECT * FROM habit_checks WHERE dateId = :dateId")
    suspend fun getChecksForDate(dateId: String): List<HabitCheck>

    @Query("SELECT * FROM habit_checks")
    suspend fun getAllChecksOnce(): List<HabitCheck>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCheck(check: HabitCheck)

    @Delete
    suspend fun deleteCheck(check: HabitCheck)

    @Query("SELECT COUNT(*) FROM habit_checks WHERE habitId = :habitId AND dateId = :dateId")
    suspend fun countCheck(habitId: Int, dateId: String): Int

    /** Ticks or unticks a habit for a day. */
    @Transaction
    suspend fun toggleCheck(habitId: Int, dateId: String) {
        val check = HabitCheck(habitId, dateId)
        if (countCheck(habitId, dateId) > 0) deleteCheck(check) else insertCheck(check)
    }

    // --- Backup / wipe ---
    @Query("DELETE FROM habit_checks")
    suspend fun wipeChecks()

    @Query("DELETE FROM habits")
    suspend fun wipeHabits()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabits(habits: List<Habit>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertChecks(checks: List<HabitCheck>)
}
