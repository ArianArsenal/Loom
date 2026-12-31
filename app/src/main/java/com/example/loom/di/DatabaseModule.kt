package com.example.loom.di

import android.content.Context
import androidx.room.Room
import com.example.loom.data.local.AppDatabase
import com.example.loom.data.local.dao.SandboxDao
import com.example.loom.data.local.dao.TrackerDao
import com.example.loom.data.repository.TrackerRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "loom_database.db"
        )
            .createFromAsset("loom_database.db")
            // Never wipe user data on a version bump: every schema change needs a real Migration.
            // Only databases older than the first supported migration (v15) are recreated.
            .addMigrations(*AppDatabase.MIGRATIONS)
            .fallbackToDestructiveMigrationFrom(*(1..14).toList().toIntArray())
            .addCallback(AppDatabase.ensureFoodIndex)
            .build()
    }

    @Provides
    fun provideTrackerDao(database: AppDatabase): TrackerDao {
        return database.trackerDao
    }

    @Provides
    @Singleton
    fun provideTrackerRepository(dao: TrackerDao, database: AppDatabase, prefs: com.example.loom.data.local.preferences.UserPreferences): TrackerRepository {
        return TrackerRepository(dao).also { it.habitLinks = com.example.loom.data.habits.HabitLinks(database.habitDao, dao, prefs) }
    }

    @Provides
    fun provideSandboxDao(database: AppDatabase): SandboxDao {
        return database.sandboxDao
    }

    @Provides
    fun provideHabitDao(database: AppDatabase): com.example.loom.data.local.dao.HabitDao {
        return database.habitDao
    }

    @Provides
    fun provideBirthdayDao(database: AppDatabase): com.example.loom.data.local.dao.BirthdayDao = database.birthdayDao
}