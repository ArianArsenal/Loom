package com.example.loom.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.loom.data.sync.FoundLaptop
import com.example.loom.data.sync.SyncException
import com.example.loom.data.sync.SyncManager
import com.example.loom.data.sync.SyncProgress
import com.example.loom.data.sync.SyncResult
import com.example.loom.ui.home.components.HomeCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SyncUi {
    data object Idle : SyncUi
    data class Busy(val text: String, val choosing: Boolean = false) : SyncUi
    data class Done(val result: SyncResult) : SyncUi
    data class Failed(val message: String) : SyncUi
}

@HiltViewModel
class SyncViewModel @Inject constructor(private val sync: SyncManager) : ViewModel() {
    /** Looks for laptops only while the screen is shown */
    val laptops: StateFlow<List<FoundLaptop>> = sync.discover().stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), emptyList())

    private val _ui = MutableStateFlow<SyncUi>(SyncUi.Idle)
    val ui: StateFlow<SyncUi> = _ui.asStateFlow()
    private val _paired = MutableStateFlow(sync.pairing()?.laptop)
    val paired: StateFlow<String?> = _paired.asStateFlow()
    val lastSync: Long get() = sync.lastSync()
    private var job: Job? = null

    /** [address]: "host:port" typed in, else the laptop found on the Wi-Fi (or the last one used) */
    fun start(code: String?, address: String?) {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _ui.value = SyncUi.Busy("Looking for your laptop…")
            try {
                val (host, port) = target(address) ?: throw SyncException(
                    "Couldn't find your laptop. On the laptop, open Loom ▸ Settings ▸ Sync with your phone. Keep both on the same Wi-Fi, or type the address it shows."
                )
                val result = sync.sync(host, port, code) { p ->
                    _ui.value = when (p) {
                        SyncProgress.Connecting -> SyncUi.Busy("Connecting…")
                        SyncProgress.ChoosingOnLaptop -> SyncUi.Busy("Some things changed on both. Choose on the laptop which to keep…", choosing = true)
                        is SyncProgress.Working -> SyncUi.Busy(p.text)
                    }
                }
                _paired.value = sync.pairing()?.laptop
                _ui.value = SyncUi.Done(result)
            } catch (e: SyncException) {
                _paired.value = sync.pairing()?.laptop
                _ui.value = SyncUi.Failed(e.message ?: "The sync didn't finish. Nothing was changed.")
            } catch (e: Exception) {
                _ui.value = SyncUi.Failed("The sync didn't finish: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    private suspend fun target(address: String?): Pair<String, Int>? {
        address?.trim()?.takeIf { it.isNotEmpty() }?.let { a ->
            val host = a.substringBeforeLast(':')
            val port = a.substringAfterLast(':', "").toIntOrNull() ?: throw SyncException("Type the address as the laptop shows it, like 192.168.1.20:52341")
            return host to port
        }
        // Wait a little for the laptop to show up on the Wi-Fi
        repeat(40) {
            val found = laptops.value
            if (found.isNotEmpty()) {
                val name = sync.pairing()?.laptop
                val pick = found.firstOrNull { it.name == name } ?: found.first()
                return pick.host to pick.port
            }
            delay(250)
        }
        return sync.lastAddress()?.let { it.substringBeforeLast(':') to (it.substringAfterLast(':').toIntOrNull() ?: return null) }
    }

    fun reset() { _ui.value = SyncUi.Idle }

    fun unpair() {
        sync.unpair()
        _paired.value = null
        _ui.value = SyncUi.Idle
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScreen(viewModel: SyncViewModel, onNavigateBack: () -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val laptops by viewModel.laptops.collectAsStateWithLifecycle()
    val paired by viewModel.paired.collectAsStateWithLifecycle()
    var code by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var showAddress by rememberSaveable { mutableStateOf(false) }
    var askUnpair by remember { mutableStateOf(false) }
    val busy = ui is SyncUi.Busy

    // The screen stays on while syncing
    val view = LocalView.current
    DisposableEffect(busy) {
        view.keepScreenOn = busy
        onDispose { view.keepScreenOn = false }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sync with laptop", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HomeCard(title = if (paired != null) "Paired with $paired" else "Pair with your laptop") {
                if (paired != null) {
                    val last = viewModel.lastSync
                    Text(
                        if (last > 0) "Last synced " + android.text.format.DateUtils.getRelativeTimeSpanString(last) else "Not synced yet",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("On the laptop, open Loom ▸ Settings ▸ Sync with your phone ▸ Sync now. Then press Sync here.")
                } else {
                    Text("On the laptop, open Loom ▸ Settings ▸ Sync with your phone ▸ Pair your phone. Type the code it shows:")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = code,
                        onValueChange = { v -> code = v.filter(Char::isDigit).take(6) },
                        label = { Text("6-digit code") },
                        singleLine = true,
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("You need the code only once.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Laptop, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        if (laptops.isEmpty()) "Looking for Loom on this Wi-Fi…" else "Found: " + laptops.joinToString { it.name },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (showAddress) {
                    OutlinedTextField(
                        value = address, onValueChange = { address = it.trim() }, singleLine = true, enabled = !busy,
                        label = { Text("Address the laptop shows (like 192.168.1.20:52341)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    TextButton(onClick = { showAddress = true }) { Text("Laptop not found? Type its address") }
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        enabled = !busy && (paired != null || code.length == 6),
                        onClick = { viewModel.start(if (paired == null) code else null, address.takeIf { showAddress && it.isNotBlank() }) }
                    ) { Text(if (paired == null) "Pair and sync" else "Sync") }
                    if (paired != null) {
                        Spacer(Modifier.weight(1f))
                        TextButton(enabled = !busy, onClick = { askUnpair = true }) { Text("Unpair", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }

            when (val u = ui) {
                is SyncUi.Busy -> HomeCard(title = if (u.choosing) "Waiting for your choices" else "Syncing") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { contentDescription = u.text }) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.size(12.dp))
                        Text(u.text)
                    }
                    Text("Keep both devices on this screen until it's done.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                is SyncUi.Done -> HomeCard(title = "Synced") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.size(8.dp))
                        Column {
                            Text("On this phone: ${counts(u.result.phone)}")
                            Text("On the laptop: ${counts(u.result.laptop)}")
                            if (u.result.filesIn + u.result.filesOut > 0) {
                                Text("Photos and files: ${u.result.filesIn} came, ${u.result.filesOut} went", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                is SyncUi.Failed -> HomeCard(title = "Didn't sync") {
                    Text(u.message, color = MaterialTheme.colorScheme.error)
                    Text("Nothing was changed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SyncUi.Idle -> Unit
            }

            Text(
                "Syncs over your Wi-Fi (or the phone's hotspot), never the internet. New things, edits and deletions go both ways; settings and goals stay on each device. Nothing runs in the background.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (askUnpair) {
        AlertDialog(
            onDismissRequest = { askUnpair = false },
            title = { Text("Unpair $paired?") },
            text = { Text("Your data stays on both. To sync again, you'll pair with a new code.") },
            confirmButton = { TextButton(onClick = { viewModel.unpair(); askUnpair = false }) { Text("Unpair", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { askUnpair = false }) { Text("Cancel") } }
        )
    }
}

private fun counts(c: com.example.loom.data.sync.Counts): String {
    val parts = listOfNotNull(
        c.added.takeIf { it > 0 }?.let { "$it added" },
        c.changed.takeIf { it > 0 }?.let { "$it changed" },
        c.removed.takeIf { it > 0 }?.let { "$it removed" },
    )
    return if (parts.isEmpty()) "nothing new" else parts.joinToString(", ")
}
