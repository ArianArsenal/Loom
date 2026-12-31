package com.example.loom

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.loom.ui.LoomMainScreen
import com.example.loom.ui.home.HomeViewModel
import com.example.loom.ui.theme.LoomTheme
import com.example.loom.worker.CleanupScheduler
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    // 1. Properly delegate ViewModel at the Activity level to handle background Intents
    private val viewModel: HomeViewModel by viewModels()

    // App lock: shown on top of everything until the PIN or fingerprint unlocks it
    private val locked = mutableStateOf(false)

    override fun onStart() {
        super.onStart()
        checkLock()
    }

    private fun checkLock() {
        val awayLong = lastStoppedAt > 0 && android.os.SystemClock.elapsedRealtime() - lastStoppedAt > LOCK_AFTER_MS
        if (com.example.loom.util.SecurityManager.isAppLockEnabled(this) && (!unlockedThisProcess || awayLong)) locked.value = true
    }

    override fun onStop() {
        super.onStop()
        // Rotation also stops the activity; that mustn't count as leaving the app
        if (!isChangingConfigurations) {
            lastStoppedAt = android.os.SystemClock.elapsedRealtime()
            com.example.loom.util.SecurityManager.diaryUnlocked = false
            com.example.loom.util.SecurityManager.spacesUnlocked = false
            com.example.loom.util.SecurityManager.unlockedSpaceIds.clear()
        }
    }

    companion object {
        private const val LOCK_AFTER_MS = 60_000L
        private var unlockedThisProcess = false
        private var lastStoppedAt = 0L
    }

    private val emergencyExportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val file = File(cacheDir, "emergency_backup.json")
            if (file.exists()) {
                // A failure here must not crash the app again and start a crash loop
                try {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        file.inputStream().use { input ->
                            input.copyTo(out)
                        }
                    }
                    file.delete()
                } catch (e: Exception) {
                    android.util.Log.e("MainActivity", "Emergency backup export failed", e)
                    android.widget.Toast.makeText(this, "Could not save backup: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        CleanupScheduler.scheduleBackgroundCleanup(this)

        // Catch cold-boot App Shortcuts. Only on a fresh start: after rotation or a theme change the
        // same intent is redelivered and would log another glass of water.
        if (savedInstanceState == null) {
            intent?.action?.let { handleShortcutIntent(it) }
        }

        checkLock() // before the first frame, so nothing shows through before the lock
        val emergencyFile = File(cacheDir, "emergency_backup.json")
        val hasEmergencyBackup = emergencyFile.exists()

        setContent {
            var showEmergencyDialog by remember { mutableStateOf(hasEmergencyBackup) }
            val appTheme by viewModel.appTheme.collectAsStateWithLifecycle()

            val darkTheme = when (appTheme) {
                "Dark" -> true
                "Light" -> false
                else -> isSystemInDarkTheme()
            }

            val dynamicColor by viewModel.dynamicColor.collectAsStateWithLifecycle()
            val amoled by viewModel.amoled.collectAsStateWithLifecycle()
            val accent by viewModel.accentColor.collectAsStateWithLifecycle()
            val festive by viewModel.festive.collectAsStateWithLifecycle()
            val festiveKeepAccent by viewModel.festiveKeepAccent.collectAsStateWithLifecycle()

            LoomTheme(
                darkTheme = darkTheme,
                dynamicColor = dynamicColor && !festive,
                amoled = amoled,
                festive = festive,
                festiveKeepAccent = festiveKeepAccent,
                accentColor = accent.takeIf { it != 0 }?.let { androidx.compose.ui.graphics.Color(it) }
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val context = LocalContext.current

                    val permissionLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.RequestPermission(),
                        onResult = { isGranted ->
                            // Reminders are armed by LoomApplication; they post once permission exists
                        }
                    )

                    LaunchedEffect(Unit) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val permissionCheckResult = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                            if (permissionCheckResult != PackageManager.PERMISSION_GRANTED) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        // The old fixed 21:00 reminder is now the configurable "daily recap"
                        androidx.work.WorkManager.getInstance(context).cancelUniqueWork("daily_reminder")
                    }

                    // Pass ViewModel to main screen
                    LoomMainScreen(viewModel = viewModel)

                    if (locked.value) {
                        val biometricOn by viewModel.isBiometricEnabled.collectAsStateWithLifecycle()
                        com.example.loom.ui.settings.AppLockScreen(useBiometric = biometricOn) {
                            unlockedThisProcess = true
                            lastStoppedAt = 0L
                            locked.value = false
                        }
                    }

                    if (showEmergencyDialog && !locked.value) {
                        AlertDialog(
                            onDismissRequest = { },
                            title = { com.example.loom.ui.home.components.DialogTitle("App recovered from a crash") },
                            text = { Text("Loom closed unexpectedly, but your data was saved before the crash.\n\nExport this emergency backup to your phone to keep it safe?") },
                            confirmButton = {
                                com.example.loom.ui.home.components.DialogActions(
                                    onCancel = { emergencyFile.delete(); showEmergencyDialog = false }
                                ) {
                                    com.example.loom.ui.home.components.DialogButton(onClick = {
                                        val dateStr = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.getDefault()).format(Date())
                                        emergencyExportLauncher.launch("Loom_Emergency_Backup_$dateStr.json")
                                        showEmergencyDialog = false
                                    }) { Text("Export") }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    // Catch hot-boot App Shortcuts (when the app is already open in the background)
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.action?.let { handleShortcutIntent(it) }
    }

    // High-performance shortcut router
    private fun handleShortcutIntent(action: String) {
        when (action) {
            "com.example.loom.ACTION_LOG_WATER" -> {
                // Silently log water in the background and show a Toast
                viewModel.addWater()
                Toast.makeText(this, "Logged water 💧", Toast.LENGTH_SHORT).show()
                viewModel.clearShortcutAction()
            }
            "com.example.loom.ACTION_NEW_NOTE",
            "com.example.loom.ACTION_QUICK_TASK" -> {
                // Pass to the UI state so Compose can open the correct dialogs/tabs
                viewModel.setShortcutAction(action)
            }
        }
    }
}