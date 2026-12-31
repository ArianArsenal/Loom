package com.example.loom

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.loom.data.backup.BackupManager
import com.example.loom.data.local.preferences.UserPreferences
import com.example.loom.reminders.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.example.loom.util.EmergencyCrashHandler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class LoomApplication : Application(), ImageLoaderFactory {

    // Inject the databases globally so the Crash Handler can reach them
    @Inject lateinit var backupManager: BackupManager
    @Inject lateinit var userPreferences: UserPreferences
    @Inject lateinit var trackerRepository: com.example.loom.data.repository.TrackerRepository
    @Inject lateinit var database: com.example.loom.data.local.AppDatabase

    override fun onCreate() {
        super.onCreate()

        ReminderScheduler.createChannels(this)
        // "New day starts at": reminders, widgets and alarms run without the app open, so load it here
        // (a quick local read) and keep it in sync, instead of relying on Home being opened first
        com.example.loom.util.DateUtils.rolloverOffsetHours =
            kotlinx.coroutines.runBlocking { userPreferences.dayRolloverHourFlow.first() }
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        appScope.launch {
            ReminderScheduler.rescheduleAll(this@LoomApplication, userPreferences)
        }
        com.example.loom.widget.LoomWidgets.keepUpdated(this, appScope)
        // The icon pack (habit, space and callout icons from the laptop): read once, off the main thread
        appScope.launch { com.example.loom.ui.components.LoomIcons.paths(this@LoomApplication) }
        // English foods (as on the laptop): added once, also to a database made before they existed
        appScope.launch { runCatching { com.example.loom.data.food.EnglishFoods.seedIfNeeded(this@LoomApplication, database) } }
        appScope.launch { userPreferences.dayRolloverHourFlow.collect { com.example.loom.util.DateUtils.rolloverOffsetHours = it } }
        appScope.launch { userPreferences.calendarSystemFlow.collect { com.example.loom.util.DateUtils.jalali = it == "Jalali" } }
        appScope.launch { userPreferences.stringFlow("birth_date").collect { runCatching { userPreferences.syncAgeFromBirthDate() } } }
        appScope.launch { userPreferences.stringFlow("units", "metric").collect { u -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { com.example.loom.util.Units.imperial = u == "imperial" } } }
        // Health Connect: sync on each start while the app is in use (if the user turned it on)
        appScope.launch {
            runCatching { com.example.loom.data.health.HealthConnectSync.syncIfEnabled(this@LoomApplication, trackerRepository) }
        }

        // Grab the OS default crash handler
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()

        // Attach our custom parachute
        Thread.setDefaultUncaughtExceptionHandler(
            EmergencyCrashHandler(
                context = this,
                backupManager = backupManager,
                defaultHandler = defaultHandler
            )
        )
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20) // Limit RAM usage to 20% to prevent OutOfMemory crashes
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizePercent(0.02) // Limit disk cache to 2% of total device storage
                    .build()
            }
            .crossfade(true) // Smooth UI transitions
            .respectCacheHeaders(false) // Force caching even for strict network images
            .build()
    }
}