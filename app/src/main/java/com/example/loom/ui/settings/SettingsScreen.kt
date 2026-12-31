package com.example.loom.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.HealthConnectClient
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.data.backup.AutoBackup
import com.example.loom.data.health.HealthConnectSync
import com.example.loom.ui.health.HealthViewModel
import com.example.loom.ui.home.HomeViewModel
import com.example.loom.ui.home.components.*
import com.example.loom.util.SecurityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

// What a PIN check is for
private const val VERIFY_CHANGE_PIN = "changePin"
private const val VERIFY_BIOMETRIC_OFF = "biometricOff"
private const val VERIFY_APP_LOCK_OFF = "appLockOff"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: HomeViewModel,
    healthViewModel: HealthViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToBugReport: () -> Unit,
    onNavigateToSync: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val say: (String) -> Unit = { msg ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg, withDismissAction = msg.length > 50)
        }
    }

    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val profilePhoto by viewModel.profilePhoto.collectAsStateWithLifecycle()
    var photoMenu by remember { mutableStateOf(false) }
    val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val url = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.example.loom.ui.components.ProfilePhoto.save(context, uri) }
            if (url != null) { viewModel.setProfilePhoto(url); say("Profile picture saved") } else say("Couldn't read that picture")
        }
    }
    val appTheme by viewModel.appTheme.collectAsStateWithLifecycle()
    val biometricSetting by viewModel.biometricSetting.collectAsStateWithLifecycle()
    val isBiometricEnabled = biometricSetting == true
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val rolloverHour by viewModel.dayRolloverHour.collectAsStateWithLifecycle()

    val weight by healthViewModel.weight.collectAsStateWithLifecycle()
    val height by healthViewModel.height.collectAsStateWithLifecycle()
    val age by healthViewModel.age.collectAsStateWithLifecycle()
    val profileSet by healthViewModel.profileSet.collectAsStateWithLifecycle()
    val gender by healthViewModel.gender.collectAsStateWithLifecycle()
    val activity by healthViewModel.activity.collectAsStateWithLifecycle()
    val goal by healthViewModel.goal.collectAsStateWithLifecycle()
    val bodyFat by healthViewModel.bodyFat.collectAsStateWithLifecycle()
    val dietType by healthViewModel.dietType.collectAsStateWithLifecycle()
    val phaseWeeks by healthViewModel.phaseWeeks.collectAsStateWithLifecycle()
    val isCycling by healthViewModel.calorieCycling.collectAsStateWithLifecycle()

    // Not saveable on purpose: after rotation the PIN is looked up again before anything can change it
    var currentPin by remember { mutableStateOf<String?>(null) }
    var isPinLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        currentPin = withContext(Dispatchers.IO) { SecurityManager.getPin(context) }
        isPinLoaded = true
    }
    val hasPin = !currentPin.isNullOrBlank()
    var appLock by remember { mutableStateOf(SecurityManager.isAppLockEnabled(context)) }

    // Things that can change in system settings while we're away: re-checked on every return
    var biometricAvailable by remember { mutableStateOf(SecurityManager.hasBiometricHardware(context)) }
    var hcStatus by remember { mutableIntStateOf(HealthConnectSync.sdkStatus(context)) }
    var hcEnabled by remember { mutableStateOf(HealthConnectSync.isEnabled(context)) }
    var hcPermissionsOk by remember { mutableStateOf(true) }
    var hcLastSync by remember { mutableLongStateOf(HealthConnectSync.lastSyncMillis(context)) }
    var hcSyncing by remember { mutableStateOf(false) }
    var resumeCount by remember { mutableIntStateOf(0) }
    OnResume {
        biometricAvailable = SecurityManager.hasBiometricHardware(context)
        hcStatus = HealthConnectSync.sdkStatus(context)
        hcEnabled = HealthConnectSync.isEnabled(context)
        resumeCount++
    }
    LaunchedEffect(resumeCount, hcEnabled, hcStatus) {
        hcPermissionsOk = !hcEnabled || hcStatus != HealthConnectClient.SDK_AVAILABLE ||
            runCatching { HealthConnectSync.hasAllPermissions(context) }.getOrDefault(true)
    }

    val autoBackup by remember { AutoBackup.observe(context) }.collectAsStateWithLifecycle(AutoBackup.state(context))
    var reminderReloadKey by rememberSaveable { mutableIntStateOf(0) }

    // Dialogs
    var showEditProfile by rememberSaveable { mutableStateOf(false) }
    var showSetPin by rememberSaveable { mutableStateOf(false) }
    var showRemovePin by rememberSaveable { mutableStateOf(false) }
    var verifyPurpose by rememberSaveable { mutableStateOf<String?>(null) }
    var showImportConfirm by rememberSaveable { mutableStateOf(false) }
    var showSafetyCopies by rememberSaveable { mutableStateOf(false) }
    var safetyToRestore by rememberSaveable { mutableStateOf<String?>(null) }
    var showWipeConfirm by rememberSaveable { mutableStateOf(false) }
    var busyLabel by rememberSaveable { mutableStateOf<String?>(null) }

    val onRestored: (Int) -> Unit = { skipped ->
        busyLabel = null
        reminderReloadKey++
        say(if (skipped > 0) "Restored ($skipped invalid items skipped)" else "Restored")
    }
    val onFailed: (String) -> Unit = { err -> busyLabel = null; say("Failed: $err") }

    val onVerified: (String?) -> Unit = { purpose ->
        when (purpose) {
            VERIFY_CHANGE_PIN -> showSetPin = true
            VERIFY_BIOMETRIC_OFF -> viewModel.setBiometricEnabled(false)
            VERIFY_APP_LOCK_OFF -> { SecurityManager.setAppLockEnabled(context, false); appLock = false }
        }
    }
    // Fingerprint/face first when it's on, otherwise (or on "Use App PIN") the PIN
    val requireAuth: (String) -> Unit = { purpose ->
        if (isBiometricEnabled && biometricAvailable) {
            SecurityManager.authenticate(
                context = context, title = "Confirm it's you", subtitle = "Needed to change security settings",
                onSuccess = { onVerified(purpose) }, onFallback = { if (hasPin) verifyPurpose = purpose }
            )
        } else if (hasPin) {
            verifyPurpose = purpose
        } else {
            onVerified(purpose)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let {
            busyLabel = "Exporting…"
            viewModel.exportDatabase(context, it,
                onSuccess = { busyLabel = null; AutoBackup.markExported(context); say("Backup saved") },
                onError = onFailed
            )
        }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { viewModel.exportCsv(context, it, onSuccess = { say("Spreadsheet saved") }, onError = onFailed) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            busyLabel = "Importing…"
            viewModel.importDatabase(context, it, onSuccess = onRestored, onError = onFailed)
        }
    }
    val backupFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            AutoBackup.enable(context, uri)
            say("Weekly backups on. First backup started.")
        }
    }
    val runHealthSync = {
        hcSyncing = true
        viewModel.syncHealthConnect(context) { msg ->
            hcSyncing = false
            hcLastSync = HealthConnectSync.lastSyncMillis(context)
            say(msg)
        }
    }
    val healthPermissionLauncher = rememberLauncherForActivityResult(
        androidx.health.connect.client.PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        if (granted.containsAll(HealthConnectSync.permissions)) {
            HealthConnectSync.setEnabled(context, true)
            hcEnabled = true
            hcPermissionsOk = true
            runHealthSync()
        } else {
            say("Health Connect access wasn't granted")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        snackbarHost = { LoomSnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // --- Profile ---
            HomeCard(title = "Profile") {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Edit profile") { showEditProfile = true }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        com.example.loom.ui.components.ProfileAvatar(profilePhoto, 48.dp, Modifier.clip(CircleShape).clickable(onClickLabel = "Profile picture") { photoMenu = true })
                        DropdownMenu(expanded = photoMenu, onDismissRequest = { photoMenu = false }) {
                            DropdownMenuItem(text = { Text(if (profilePhoto.isBlank()) "Choose a picture" else "Change picture") }, onClick = {
                                photoMenu = false
                                pickPhoto.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                            })
                            if (profilePhoto.isNotBlank()) DropdownMenuItem(text = { Text("Remove picture", color = MaterialTheme.colorScheme.error) }, onClick = { photoMenu = false; viewModel.setProfilePhoto(null) })
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(userName.ifBlank { "Add your name" }, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (profileSet && age > 0 && height > 0 && weight > 0f) "$age yrs  •  ${com.example.loom.util.Units.height(height.toFloat())}  •  ${com.example.loom.util.Units.weight(weight)}" else "Tap to set your age, height and weight",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // --- Security ---
            HomeCard(title = "Security") {
                SettingsRow(
                    icon = Icons.Default.Lock,
                    title = if (hasPin) "App PIN is on" else "App PIN",
                    subtitle = "Protects private spaces and notes",
                    trailing = {
                        HomeCardAction(if (hasPin) "Change" else "Set up", enabled = isPinLoaded) {
                            if (hasPin) requireAuth(VERIFY_CHANGE_PIN) else showSetPin = true
                        }
                    }
                )
                RowDivider()
                SettingsSwitchRow(
                    icon = Icons.Default.Fingerprint,
                    title = "Fingerprint / face unlock",
                    subtitle = if (biometricAvailable) "Open locked items without typing the PIN" else "Set up a fingerprint or face unlock in your phone's settings first",
                    checked = isBiometricEnabled && biometricAvailable,
                    enabled = biometricSetting != null && (biometricAvailable || isBiometricEnabled)
                ) { on ->
                    if (on) viewModel.setBiometricEnabled(true) else requireAuth(VERIFY_BIOMETRIC_OFF)
                }
                RowDivider()
                SettingsSwitchRow(
                    icon = Icons.Default.PhonelinkLock,
                    title = "Lock Loom",
                    subtitle = if (hasPin) "Ask for your PIN when you open Loom or come back after a minute" else "Set up an App PIN first",
                    checked = appLock && hasPin,
                    enabled = hasPin
                ) { on ->
                    if (on) { SecurityManager.setAppLockEnabled(context, true); appLock = true; say("Loom will ask for your PIN when opened") }
                    else requireAuth(VERIFY_APP_LOCK_OFF)
                }
            }

            // --- Appearance ---
            HomeCard(title = "Appearance") {
                val dynamicColor by viewModel.dynamicColor.collectAsStateWithLifecycle()
                val amoled by viewModel.amoled.collectAsStateWithLifecycle()
                val accent by viewModel.accentColor.collectAsStateWithLifecycle()
                val systemDark = isSystemInDarkTheme()
                val effectiveDark = appTheme == "Dark" || (appTheme == "System" && systemDark)

                Text("Theme", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf("System", "Light", "Dark").forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = appTheme == option,
                            onClick = { viewModel.setAppTheme(option) },
                            shape = SegmentedButtonDefaults.itemShape(index, 3),
                            colors = SegmentedButtonDefaults.colors(activeContainerColor = MaterialTheme.colorScheme.primary, activeContentColor = MaterialTheme.colorScheme.onPrimary)
                        ) { Text(option) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    SettingsSwitchRow(null, "Material You colours", "Use colours from your wallpaper", dynamicColor) { viewModel.setDynamicColor(it) }
                }
                SettingsSwitchRow(
                    null, "Pure black",
                    if (effectiveDark) "True black backgrounds (saves battery on OLED screens)" else "Only in dark mode",
                    amoled, enabled = effectiveDark
                ) { viewModel.setAmoled(it) }
                // Metric or Imperial (as on the laptop): only what's shown and typed changes
                Text("Units", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(false to "Metric (kg, cm)", true to "Imperial (lb, ft)").forEachIndexed { index, (imp, label) ->
                        SegmentedButton(
                            selected = com.example.loom.util.Units.imperial == imp,
                            onClick = { com.example.loom.util.Units.imperial = imp; scope.launch { viewModel.setUnits(imp) } },
                            shape = SegmentedButtonDefaults.itemShape(index, 2),
                            colors = SegmentedButtonDefaults.colors(activeContainerColor = MaterialTheme.colorScheme.primary, activeContentColor = MaterialTheme.colorScheme.onPrimary)
                        ) { Text(label) }
                    }
                }
                // The festive look (as on the laptop): red, pine and gold, with snow on Home
                val festive by viewModel.festive.collectAsStateWithLifecycle()
                val festiveSnow by viewModel.festiveSnow.collectAsStateWithLifecycle()
                val festiveKeepAccent by viewModel.festiveKeepAccent.collectAsStateWithLifecycle()
                SettingsSwitchRow(null, "Festive look", "Christmas colours, with snow on Home", festive) { viewModel.setFestive("festive", it) }
                if (festive) {
                    SettingsSwitchRow(null, "Snow", "Gently falling snow on Home", festiveSnow) { viewModel.setFestive("festive_snow", it) }
                    SettingsSwitchRow(null, "Keep my accent colour", "Only the rest turns festive", festiveKeepAccent) { viewModel.setFestive("festive_keep_accent", it) }
                }

                if (!dynamicColor) {
                    Text("Accent colour", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                    val accents = listOf(
                        0 to "Sage", 0xFF5B7FA6.toInt() to "Blue", 0xFF8E6BA8.toInt() to "Purple",
                        0xFFC0705A.toInt() to "Terracotta", 0xFFC49A3A.toInt() to "Gold", 0xFF4E9A9A.toInt() to "Teal"
                    )
                    FlowRow(modifier = Modifier.padding(top = 4.dp)) {
                        accents.forEach { (argb, name) ->
                            val color = if (argb == 0) com.example.loom.ui.theme.SagePrimary else Color(argb)
                            val selected = accent == argb || (argb == 0 && accent == 0xFF6B8E76.toInt())
                            Box(
                                modifier = Modifier.size(48.dp).clip(CircleShape)
                                    .selectable(selected = selected, role = Role.RadioButton) { viewModel.setAccentColor(argb) }
                                    .semantics { contentDescription = name },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier.size(34.dp).clip(CircleShape).background(color)
                                        .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                )
                            }
                        }
                    }
                }
            }

            // --- Date & time ---
            HomeCard(title = "Date & time") {
                val calendarSystem by viewModel.calendarSystem.collectAsStateWithLifecycle()
                val weekStart by viewModel.weekStart.collectAsStateWithLifecycle()
                var rolloverMenu by remember { mutableStateOf(false) }

                SettingsSwitchRow(null, "Jalali calendar", "Show dates in the Solar Hijri calendar", calendarSystem == "Jalali") { on ->
                    viewModel.setCalendarSystem(if (on) "Jalali" else "Gregorian")
                }
                RowDivider()
                Text("Week starts on", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)) {
                    listOf("SATURDAY" to "Saturday", "SUNDAY" to "Sunday", "MONDAY" to "Monday").forEach { (key, label) ->
                        FilterChip(selected = weekStart == key, onClick = { viewModel.setWeekStart(key) }, label = { Text(label) }, colors = loomChipColors())
                    }
                }
                RowDivider()
                Box {
                    SettingsRow(
                        icon = null,
                        title = "New day starts at ${rolloverLabel(rolloverHour)}",
                        subtitle = "Things you log before this time count for the day before, handy if you stay up late",
                        onClick = { rolloverMenu = true },
                        trailing = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) }
                    )
                    DropdownMenu(expanded = rolloverMenu, onDismissRequest = { rolloverMenu = false }) {
                        (0..6).forEach { hour ->
                            DropdownMenuItem(
                                text = { Text(rolloverLabel(hour)) },
                                trailingIcon = { if (hour == rolloverHour) Icon(Icons.Default.Check, contentDescription = "Selected") },
                                onClick = { viewModel.setDayRolloverHour(hour); rolloverMenu = false }
                            )
                        }
                    }
                }
            }

            // --- Sync with the laptop ---
            HomeCard(title = "Laptop") {
                SettingsRow(Icons.Default.Laptop, "Sync with laptop", "Over your Wi-Fi with Loom on your computer. Both ways, no internet",
                    onClick = onNavigateToSync,
                    trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
            }

            // --- Backup & restore ---
            HomeCard(title = "Backup & restore") {
                SettingsRow(
                    icon = Icons.Default.CloudUpload, title = "Export data",
                    subtitle = "Save everything, including images, to a ZIP file" +
                        (if (autoBackup.lastExportMillis > 0) "\nLast export: ${daysAgo(autoBackup.lastExportMillis)}" else ""),
                    onClick = { exportLauncher.launch("Loom_Backup_${LocalDate.now()}.zip") }
                )
                RowDivider()
                SettingsRow(Icons.Default.TableChart, "Export as spreadsheet", "Daily calories, macros, water, sleep and weight as a CSV file",
                    onClick = { csvLauncher.launch("Loom_Daily_${LocalDate.now()}.csv") })
                RowDivider()
                SettingsRow(Icons.Default.CloudDownload, "Import data", "Replace everything with a Loom backup (.zip or older .json)", onClick = { showImportConfirm = true })
                RowDivider()
                SettingsRow(Icons.Default.Restore, "Restore a safety copy", "Undo the last import or erase", onClick = { showSafetyCopies = true })
                RowDivider()
                SettingsSwitchRow(
                    icon = Icons.Default.Schedule,
                    title = "Weekly automatic backup",
                    subtitle = when {
                        !autoBackup.enabled -> "Keeps the latest ${AutoBackup.KEEP_COPIES} backups in a folder you choose"
                        autoBackup.running -> "Backing up…"
                        autoBackup.lastError != null -> "The last backup failed. Check the folder still exists, or choose it again."
                        autoBackup.lastBackupMillis == 0L -> "Waiting for the first backup"
                        else -> "Last backup: ${daysAgo(autoBackup.lastBackupMillis)}"
                    },
                    subtitleColor = if (autoBackup.enabled && autoBackup.lastError != null && !autoBackup.running) MaterialTheme.colorScheme.error else null,
                    checked = autoBackup.enabled
                ) { on ->
                    if (on) backupFolderLauncher.launch(autoBackup.folder) else { AutoBackup.disable(context); say("Weekly backups off") }
                }
                if (autoBackup.enabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 40.dp, bottom = 4.dp)) {
                        HomeCardAction(if (autoBackup.running) "Backing up…" else "Back up now", enabled = !autoBackup.running) { AutoBackup.backUpNow(context) }
                        TextButton(onClick = { backupFolderLauncher.launch(autoBackup.folder) }) { Text("Change folder") }
                    }
                }
            }

            // --- Health Connect ---
            HomeCard(title = "Health Connect") {
                when (hcStatus) {
                    HealthConnectClient.SDK_AVAILABLE -> {
                        SettingsSwitchRow(
                            icon = Icons.Default.Favorite,
                            title = "Sync with Health Connect",
                            subtitle = when {
                                !hcEnabled -> "Share weight, sleep and water; import weight and sleep from other apps"
                                !hcPermissionsOk -> "Access was removed. Turn this off and on again to allow it."
                                hcLastSync == 0L -> "Not synced yet"
                                System.currentTimeMillis() - hcLastSync < 60_000 -> "Last synced just now"
                                else -> "Last synced " + android.text.format.DateUtils.getRelativeTimeSpanString(hcLastSync)
                            },
                            subtitleColor = if (hcEnabled && !hcPermissionsOk) MaterialTheme.colorScheme.error else null,
                            checked = hcEnabled
                        ) { on ->
                            if (on) healthPermissionLauncher.launch(HealthConnectSync.permissions)
                            else { HealthConnectSync.setEnabled(context, false); hcEnabled = false }
                        }
                        if (hcEnabled && hcPermissionsOk) {
                            Row(modifier = Modifier.padding(start = 40.dp, bottom = 4.dp)) {
                                HomeCardAction(if (hcSyncing) "Syncing…" else "Sync now", enabled = !hcSyncing) { runHealthSync() }
                            }
                        }
                    }
                    HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> SettingsRow(
                        Icons.Default.Favorite, "Health Connect needs an update", "Install or update it from the Play Store to sync",
                        trailing = {
                            HomeCardAction("Install") {
                                val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding"))
                                runCatching { context.startActivity(market) }.onFailure { say("Couldn't open the Play Store") }
                            }
                        }
                    )
                    else -> SettingsRow(Icons.Default.Favorite, "Health Connect isn't available", "This phone doesn't support Health Connect")
                }
            }

            // --- Reminders ---
            ReminderSettingsSection(
                reloadKey = reminderReloadKey,
                onChanged = { viewModel.rescheduleReminders(context) },
                onTest = { kind ->
                    if (!androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                        say("Notifications are off for Loom")
                    } else {
                        context.sendBroadcast(
                            Intent(context, com.example.loom.reminders.ReminderReceiver::class.java)
                                .setAction(com.example.loom.reminders.ReminderReceiver.ACTION_TEST)
                                .putExtra(com.example.loom.reminders.ReminderReceiver.EXTRA_KIND, kind.name)
                        )
                        say("Test notification sent")
                    }
                }
            )

            // --- Support ---
            HomeCard(title = "Support") {
                SettingsRow(Icons.Default.BugReport, "Report a bug", "Found a problem? Send it with your phone's details", onClick = onNavigateToBugReport,
                    trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
            }

            // --- About ---
            HomeCard(title = "About") {
                val info = remember {
                    runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
                }
                @Suppress("DEPRECATION")
                val version = info?.let { "${it.versionName} (build ${it.versionCode})" } ?: "unknown"
                val flavour = if (context.packageName.endsWith(".debug")) " · test build" else ""
                SettingsRow(Icons.Default.Info, "Loom $version$flavour", "Your data stays on this phone unless you export it")
                UpdateRow()
                var showWhatsNew by remember { mutableStateOf(false) }
                SettingsRow(Icons.Default.NewReleases, "What's new", "What changed in each version", onClick = { showWhatsNew = true })
                if (showWhatsNew) WhatsNewDialog { showWhatsNew = false }
            }

            // --- Danger zone ---
            HomeCard(title = "Danger zone", titleColor = MaterialTheme.colorScheme.error) {
                SettingsRow(
                    icon = Icons.Default.DeleteForever, iconTint = MaterialTheme.colorScheme.error,
                    title = "Erase all data", titleColor = MaterialTheme.colorScheme.error,
                    subtitle = "Delete every task, log, space and setting on this phone",
                    onClick = { showWipeConfirm = true }
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // ---------------------------------------------------------------- dialogs

    if (showEditProfile) {
        var nameInput by rememberSaveable { mutableStateOf(userName) }
        var ageInput by rememberSaveable { mutableStateOf(if (age > 0) "$age" else "") }
        var heightInput by rememberSaveable { mutableStateOf(if (height > 0) "$height" else "") }
        var weightInput by rememberSaveable { mutableStateOf(if (weight > 0f) ProfileInput.format(weight) else "") }
        val checked = ProfileInput.check(ageInput, heightInput, weightInput)
        val savedBirth by viewModel.birthDate.collectAsStateWithLifecycle()
        var birthInput by rememberSaveable { mutableStateOf(savedBirth) }
        var pickBirth by remember { mutableStateOf(false) }
        if (pickBirth) {
            val state = rememberDatePickerState(initialSelectedDateMillis = runCatching { java.time.LocalDate.parse(birthInput).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull())
            DatePickerDialog(
                onDismissRequest = { pickBirth = false },
                confirmButton = { TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val d = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                        birthInput = d.toString()
                        java.time.Period.between(d, java.time.LocalDate.now()).years.takeIf { it in 1..129 }?.let { ageInput = "$it" }
                    }
                    pickBirth = false
                }) { Text("OK") } },
                dismissButton = { TextButton(onClick = { birthInput = ""; pickBirth = false }) { Text("Clear") } }
            ) { DatePicker(state = state) }
        }

        AlertDialog(
            onDismissRequest = { showEditProfile = false },
            title = { DialogTitle("Edit Profile") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ProfileField("Your name", nameInput, if (nameInput.isBlank()) "Enter your name" else null, KeyboardType.Text) { nameInput = it }
                    // A birth date keeps the age right by itself (as on the laptop)
                    TextButton(onClick = { pickBirth = true }, contentPadding = PaddingValues(0.dp)) { Text(if (birthInput.isBlank()) "Add your birth date (optional)" else "Born ${birthInput}") }
                    ProfileField("Age", ageInput, checked.ageError.takeIf { ageInput.isNotBlank() }, KeyboardType.Number) { ageInput = it }
                    ProfileField("Height (cm)", heightInput, checked.heightError.takeIf { heightInput.isNotBlank() }, KeyboardType.Decimal) { heightInput = it }
                    ProfileField("Weight (kg)", weightInput, checked.weightError.takeIf { weightInput.isNotBlank() }, KeyboardType.Decimal) { weightInput = it }
                }
            },
            confirmButton = {
                DialogButton(enabled = nameInput.isNotBlank() && checked.valid, onClick = {
                    viewModel.saveUserName(nameInput.trim())
                    viewModel.setBirthDate(birthInput)
                    healthViewModel.saveBioMetrics(
                        weight = checked.weight!!, height = checked.height!!, age = checked.age!!,
                        gender = gender, activity = activity, goal = goal, bodyFat = bodyFat,
                        dietType = dietType, phaseWeeks = phaseWeeks, isCycling = isCycling
                    )
                    showEditProfile = false
                    say("Profile saved")
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditProfile = false }) { Text("Cancel") } }
        )
    }

    if (showSetPin) {
        var firstPin by rememberSaveable { mutableStateOf<String?>(null) }
        var input by rememberSaveable { mutableStateOf("") }
        var mismatch by rememberSaveable { mutableStateOf(false) }
        val confirming = firstPin != null
        val close = { showSetPin = false }

        AlertDialog(
            onDismissRequest = close,
            title = { DialogTitle(if (confirming) "Confirm your PIN" else if (hasPin) "New PIN" else "Set an App PIN") },
            text = {
                Column {
                    Text(
                        if (confirming) "Enter the same 4 digits again." else "Choose 4 digits. You'll use them to open private spaces and notes.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    PinField(input, isError = mismatch) { input = it; mismatch = false }
                    if (mismatch) Text("The PINs didn't match. Choose your PIN again.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                }
            },
            confirmButton = {
                DialogActions(onCancel = close, onDelete = if (hasPin && !confirming) ({ showRemovePin = true }) else null, deleteText = "Remove PIN") {
                    DialogButton(enabled = input.length == 4, onClick = {
                        when {
                            !confirming -> { firstPin = input; input = "" }
                            input != firstPin -> { mismatch = true; firstPin = null; input = "" }
                            else -> {
                                val pin = input
                                val changed = hasPin
                                scope.launch {
                                    // PBKDF2 takes a moment: keep it off the main thread
                                    withContext(Dispatchers.Default) { SecurityManager.savePin(context, pin) }
                                    currentPin = withContext(Dispatchers.IO) { SecurityManager.getPin(context) }
                                    showSetPin = false
                                    say(if (changed) "PIN changed" else "PIN set")
                                }
                            }
                        }
                    }) { Text(if (confirming) "Save PIN" else "Next") }
                }
            }
        )
    }

    if (showRemovePin) {
        AlertDialog(
            onDismissRequest = { showRemovePin = false },
            title = { DialogTitle("Remove your PIN?") },
            text = { Text("Private spaces and notes will open without a PIN, and \"Lock Loom\" turns off.") },
            confirmButton = {
                DialogButton(destructive = true, onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { SecurityManager.clearPin(context) }
                        currentPin = null
                        appLock = false // the lock needs a PIN
                        showRemovePin = false
                        showSetPin = false
                        say("PIN removed")
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { showRemovePin = false }) { Text("Cancel") } }
        )
    }

    verifyPurpose?.let { purpose ->
        var input by rememberSaveable { mutableStateOf("") }
        var error by rememberSaveable { mutableStateOf<String?>(null) }
        var checking by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { verifyPurpose = null },
            title = { DialogTitle("Enter your PIN") },
            text = {
                Column {
                    Text("Confirm it's you to change this setting.", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    PinField(input, isError = error != null) { input = it; error = null }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                }
            },
            confirmButton = {
                DialogButton(enabled = input.length == 4 && !checking, onClick = {
                    checking = true
                    scope.launch {
                        val ok = SecurityManager.lockoutRemainingMillis(context) == 0L &&
                            withContext(Dispatchers.Default) { SecurityManager.verifyPin(context, input) }
                        checking = false
                        if (ok) {
                            verifyPurpose = null
                            onVerified(purpose)
                        } else {
                            val wait = SecurityManager.lockoutRemainingMillis(context)
                            error = if (wait > 0) "Too many wrong tries. Try again in ${wait / 1000 + 1} seconds." else "Wrong PIN. Try again."
                            input = ""
                        }
                    }
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { verifyPurpose = null }) { Text("Cancel") } }
        )
    }

    if (showImportConfirm) {
        AlertDialog(
            onDismissRequest = { showImportConfirm = false },
            title = { DialogTitle("Replace all data?") },
            text = { Text("Importing replaces everything in Loom with the backup's contents. A safety copy of your current data is kept, so you can undo it from \"Restore a safety copy\".") },
            confirmButton = {
                DialogButton(onClick = {
                    showImportConfirm = false
                    importLauncher.launch(arrayOf("application/zip", "application/json", "application/octet-stream"))
                }) { Text("Choose backup") }
            },
            dismissButton = { TextButton(onClick = { showImportConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showSafetyCopies) {
        val copies = remember { viewModel.listSafetyCopies(context) }
        val formatter = remember { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT) }
        AlertDialog(
            onDismissRequest = { showSafetyCopies = false },
            title = { DialogTitle("Restore a safety copy") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (copies.isEmpty()) {
                        Text("No safety copies yet. Loom makes one automatically before every import or erase.")
                    } else {
                        Text("Loom saved these before an import or erase. Restoring replaces everything with that copy (photos aren't included).",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        copies.forEach { copy ->
                            SettingsRow(
                                Icons.Default.History, copy.label,
                                Instant.ofEpochMilli(copy.createdAt).atZone(ZoneId.systemDefault()).let { at ->
                                    if (com.example.loom.util.DateUtils.jalali) com.example.loom.ui.home.components.shortDateLabel(at.toLocalDate().toString(), true) + " · " + com.example.loom.ui.home.components.formatClock(copy.createdAt)
                                    else at.format(formatter)
                                },
                                onClick = { safetyToRestore = copy.path }
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSafetyCopies = false }) { Text("Close") } }
        )
    }

    safetyToRestore?.let { path ->
        AlertDialog(
            onDismissRequest = { safetyToRestore = null },
            title = { DialogTitle("Restore this copy?") },
            text = { Text("Everything in Loom is replaced with this copy. Your current data gets its own safety copy first.") },
            confirmButton = {
                DialogButton(onClick = {
                    safetyToRestore = null
                    showSafetyCopies = false
                    busyLabel = "Restoring…"
                    viewModel.restoreSafetyCopy(path, onSuccess = onRestored, onError = onFailed)
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { safetyToRestore = null }) { Text("Cancel") } }
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { DialogTitle("Erase all data?") },
            text = {
                Text("Everything in Loom is deleted: tasks, logs, habits, spaces, photos, settings, your PIN, reminders and weekly backups. " +
                    "A safety copy (without photos) stays on this phone so you can restore it.")
            },
            confirmButton = {
                DialogButton(destructive = true, onClick = {
                    showWipeConfirm = false // closes at once, so the erase can't be started twice
                    busyLabel = "Erasing data…"
                    viewModel.wipeAllData(context,
                        onSuccess = {
                            busyLabel = null
                            currentPin = null
                            appLock = false
                            hcEnabled = false
                            reminderReloadKey++
                            say("All data erased")
                        },
                        onError = onFailed
                    )
                }) { Text("Erase everything") }
            },
            dismissButton = { TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") } }
        )
    }

    if (isLoading) {
        AlertDialog(
            onDismissRequest = { },
            confirmButton = {},
            title = { DialogTitle(busyLabel ?: "Working…") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(20.dp))
                    Text("Please keep Loom open.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        )
    }
}

/** Runs [action] every time the screen comes back to the foreground (e.g. from system settings). */
@Composable
internal fun OnResume(action: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(action)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) latest() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

private fun rolloverLabel(hour: Int): String = if (hour == 0) "midnight" else "$hour:00 AM"

/** "today", "yesterday" or "n days ago", by calendar day. */
private fun daysAgo(millis: Long): String {
    val days = ChronoUnit.DAYS.between(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate(), LocalDate.now())
    return when (days) { 0L -> "today"; 1L -> "yesterday"; else -> "$days days ago" }
}

@Composable
private fun SettingsRow(
    icon: ImageVector?,
    title: String,
    subtitle: String? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = iconTint)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = titleColor)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** A switch row: the whole row toggles and is announced as one switch with its name. */
@Composable
private fun SettingsSwitchRow(
    icon: ImageVector?,
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean = true,
    subtitleColor: Color? = null,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun RowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

@Composable
private fun ProfileField(label: String, value: String, error: String?, keyboard: KeyboardType, onChange: (String) -> Unit) {
    OutlinedTextField(
        shape = LoomFieldShape,
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth()
    )
}

/** 4 digits only, hidden as typed; focused with the keyboard up as soon as it appears. */
@Composable
internal fun PinField(value: String, isError: Boolean, onChange: (String) -> Unit) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(150) // dialogs attach their window a moment later
        runCatching { focus.requestFocus() }
    }
    OutlinedTextField(
        shape = LoomFieldShape,
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit).take(4)) },
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        textStyle = LocalTextStyle.current.copy(fontSize = 22.sp, letterSpacing = 8.sp, textAlign = TextAlign.Center),
        modifier = Modifier.fillMaxWidth().focusRequester(focus)
    )
}
