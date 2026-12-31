package com.example.loom.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.example.loom.data.local.entity.Birthday
import kotlinx.coroutines.flow.Flow

@Dao
interface BirthdayDao {
    @Query("SELECT * FROM birthdays ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Birthday>>

    @Query("SELECT * FROM birthdays")
    suspend fun getAllOnce(): List<Birthday>

    @Upsert
    suspend fun upsert(birthday: Birthday): Long

    @Delete
    suspend fun delete(birthday: Birthday)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(birthdays: List<Birthday>)

    @Query("DELETE FROM birthdays")
    suspend fun wipe()
}
