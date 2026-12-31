package com.example.loom.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.util.AppUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings ▸ About ▸ Updates, like the laptop's: looks at the app's latest GitHub release (also by itself when
 * Settings opens, at most twice a day), shows what's new, downloads it and opens Android's installer. Your data stays.
 */
@Composable
fun UpdateRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = remember { AppUpdater.currentVersion(context) }
    val prefs = remember { context.getSharedPreferences("app_updates", android.content.Context.MODE_PRIVATE) }
    var status by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<AppUpdater.Release?>(null) }
    var checking by remember { mutableStateOf(false) }
    var showDialog by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }

    fun check(quiet: Boolean) {
        if (checking) return
        checking = true
        scope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { AppUpdater.latest() } }
            prefs.edit().putLong("checked", System.currentTimeMillis()).apply()
            checking = false
            result.onSuccess { r ->
                found = r?.takeIf { AppUpdater.isNewer(it.version, current) }
                status = when {
                    found != null -> "Loom ${found!!.version} is available"
                    else -> "You have the latest version"
                }
                if (found != null && !quiet) showDialog = true
            }.onFailure { if (!quiet) status = "Couldn't check: no connection?" }
        }
    }
    // By itself when Settings opens, at most every 12 hours (as the laptop checks on start)
    LaunchedEffect(Unit) {
        AppUpdater.cleanUp(context)
        if (System.currentTimeMillis() - prefs.getLong("checked", 0) > 12 * 3_600_000L) check(quiet = true)
    }

    ListItem(
        headlineContent = { Text(if (found != null) "Update to Loom ${found!!.version}" else "Check for updates") },
        supportingContent = { Text(if (checking) "Checking…" else status.ifBlank { "Updates come from Loom's GitHub releases; your data stays" }) },
        modifier = Modifier.fillMaxWidth(),
        trailingContent = { if (checking) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) },
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
    )
    Row { TextButton(onClick = { if (found != null) showDialog = true else check(quiet = false) }) { Text(if (found != null) "See what's new" else "Check now") } }

    val release = found
    if (showDialog && release != null) {
        AlertDialog(
            onDismissRequest = { if (progress == null) showDialog = false },
            title = { DialogTitle("Loom ${release.version}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("You have $current. Your data stays: the update installs over this app.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (AppUpdater.isTestBuild(context)) Text("This is a test build: install the update on the real Loom instead.", color = MaterialTheme.colorScheme.error)
                    if (release.notes.isNotBlank()) Text(release.notes, style = MaterialTheme.typography.bodyMedium)
                    progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()); Text("Downloading… ${(it * 100).toInt()}%", style = MaterialTheme.typography.labelSmall) }
                }
            },
            confirmButton = {
                DialogButton(enabled = progress == null && !AppUpdater.isTestBuild(context), onClick = {
                    if (!AppUpdater.canInstall(context)) { AppUpdater.openInstallPermission(context); return@DialogButton }
                    progress = 0f
                    scope.launch {
                        val file = runCatching { withContext(Dispatchers.IO) { AppUpdater.download(context, release) { p -> progress = p } } }
                        progress = null
                        file.onSuccess { AppUpdater.install(context, it); showDialog = false }
                            .onFailure { status = "Download failed: ${it.message}" ; showDialog = false }
                    }
                }) { Text(if (AppUpdater.canInstall(context)) "Download & install" else "Allow installing") }
            },
            dismissButton = { TextButton(enabled = progress == null, onClick = { showDialog = false }) { Text("Later") } }
        )
    }
}
