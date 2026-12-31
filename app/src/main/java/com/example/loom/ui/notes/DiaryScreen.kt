package com.example.loom.ui.notes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.data.local.entity.DiaryNote
import com.example.loom.ui.home.components.DialogActions
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.LoomFieldShape
import com.example.loom.util.SecurityManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

/** The journal: a timeline of daily entries and the entry editor. [openDate] opens that day (from Calendar). */
@Composable
fun DiaryScreen(viewModel: DiaryViewModel = hiltViewModel(), openDate: LocalDate? = null, onOpenDateHandled: () -> Unit = {}) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val jalali by viewModel.jalali.collectAsStateWithLifecycle()
    val biometric by viewModel.isBiometricEnabled.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // An entry just opened with the laptop password: opened again once its readable copy is in the list
    var reopenId by remember { mutableStateOf<Int?>(null) }
    val context = LocalContext.current

    // Saved across rotation and tab switches: which entry is open, or which day a new one is for
    var editorSession by rememberSaveable { mutableStateOf<String?>(null) }
    var openEntryId by rememberSaveable { mutableStateOf<Int?>(null) }
    var newEntryDate by rememberSaveable { mutableStateOf<String?>(null) }
    val unlocker = remember { PrivateUnlocker() }
    var unreadable by remember { mutableStateOf(false) }
    var laptopSealed by remember { mutableStateOf(false) }
    var laptopSealedNote by remember { mutableStateOf<DiaryNote?>(null) }
    PrivateUnlockDialogs(unlocker)
    if (laptopSealed) {
        val sample = laptopSealedNote?.content.orEmpty()
        com.example.loom.ui.components.LaptopPasswordDialog(
            hasSalt = viewModel.encSalt.collectAsStateWithLifecycle().value.isNotBlank(),
            onTry = { pw -> viewModel.unlockLaptop(pw, sample) },
            onDone = { opened -> laptopSealed = false; if (opened) reopenId = laptopSealedNote?.id },
        )
    }
    if (unreadable) {
        AlertDialog(
            onDismissRequest = { unreadable = false },
            title = { DialogTitle("Can't open this entry") },
            text = { Text("This private entry was locked with a key that isn't on this phone (for example after moving to a new phone). Restore it from a Loom backup to read it.") },
            confirmButton = { DialogButton(onClick = { unreadable = false }) { Text("OK") } }
        )
    }

    var directNote by remember { mutableStateOf<DiaryNote?>(null) }
    fun startEditor(id: Int?, date: String?) { openEntryId = id; newEntryDate = date; editorSession = UUID.randomUUID().toString() }
    fun open(note: DiaryNote) {
        // Still sealed with the laptop's password: ask it (once), then open as any private entry
        if (com.example.loom.util.NoteCrypto.isLaptopSealed(note)) { laptopSealedNote = note; laptopSealed = true; return }
        if (com.example.loom.util.NoteCrypto.isEncrypted(note.blocksJson)) { unreadable = true; return }
        if (note.isPrivate && !SecurityManager.diaryUnlocked) unlocker.request(context, scope, biometric) { startEditor(note.id, null) }
        else startEditor(note.id, null)
    }
    LaunchedEffect(reopenId, entries) {
        val id = reopenId ?: return@LaunchedEffect
        entries.firstOrNull { it.id == id && !com.example.loom.util.NoteCrypto.isLaptopSealed(it) }?.let { reopenId = null; open(it) }
    }
    fun openDay(dateId: String) = scope.launch {
        val existing = viewModel.findEntry(dateId)
        directNote = existing
        if (existing != null) open(existing) else startEditor(null, dateId)
    }

    LaunchedEffect(openDate) {
        if (openDate != null) { openDay(openDate.toString()); onOpenDateHandled() }
    }

    val session = editorSession
    if (session != null) {
        NoteEditor(
            initialNote = remember(session) { entries.firstOrNull { it.id == openEntryId } ?: directNote?.takeIf { it.id == openEntryId } },
            startDate = newEntryDate ?: viewModel.today(),
            draftKey = session,
            allTags = tags,
            viewModel = viewModel,
            jalali = jalali,
            onSaved = { id -> openEntryId = id },
            onOpenOther = { other -> open(other) },
            onNavigateBack = { editorSession = null; openEntryId = null; newEntryDate = null }
        )
    } else {
        NoteListScreen(
            notes = entries,
            allTags = tags,
            viewMode = viewMode,
            jalali = jalali,
            viewModel = viewModel,
            onWriteToday = { openDay(viewModel.today()) },
            onNoteClick = { open(it) }
        )
    }
}

/**
 * Fingerprint first, then the app PIN; an unlock lasts until the app goes to the background.
 * [noun] is what is being unlocked ("entry", "space"); [markUnlocked] remembers it for the session.
 */
class PrivateUnlocker(
    val noun: String = "entry",
    private val markUnlocked: () -> Unit = { SecurityManager.diaryUnlocked = true }
) {
    var pending by mutableStateOf<(() -> Unit)?>(null)
    var showPin by mutableStateOf(false)
    var showNoSecurity by mutableStateOf(false)
    private var busy = false

    fun markUnlockedNow() = markUnlocked()

    fun request(context: android.content.Context, scope: CoroutineScope, biometricEnabled: Boolean, onUnlocked: () -> Unit) {
        if (busy) return
        busy = true
        val hasPin = !SecurityManager.getPin(context).isNullOrBlank()
        val hasBio = biometricEnabled && SecurityManager.hasBiometricHardware(context)
        when {
            !hasPin && !hasBio -> { showNoSecurity = true; busy = false }
            hasBio -> scope.launch {
                delay(100)
                SecurityManager.authenticate(
                    context = context, title = "Unlock private $noun",
                    onSuccess = { markUnlocked(); busy = false; onUnlocked() },
                    // Cancelled or "Use App PIN": the PIN when there is one, otherwise just stay locked
                    onFallback = { busy = false; if (hasPin) { pending = onUnlocked; showPin = true } }
                )
                // Never leave cards stuck if the prompt didn't open
                delay(1500); busy = false
            }
            else -> { pending = onUnlocked; showPin = true; busy = false }
        }
    }
}

@Composable
fun PrivateUnlockDialogs(unlocker: PrivateUnlocker) {
    val context = LocalContext.current
    if (unlocker.showNoSecurity) {
        AlertDialog(
            onDismissRequest = { unlocker.showNoSecurity = false },
            title = { DialogTitle("Set up a lock first") },
            text = { Text("This ${unlocker.noun} is private, but there's no App PIN or fingerprint unlock yet. Set one up in Settings → Security.") },
            confirmButton = { DialogButton(onClick = { unlocker.showNoSecurity = false }) { Text("OK") } }
        )
    }
    if (unlocker.showPin) {
        var pin by rememberSaveable { mutableStateOf("") }
        var error by rememberSaveable { mutableStateOf<String?>(null) }
        fun close() { unlocker.showPin = false; unlocker.pending = null; pin = ""; error = null }
        AlertDialog(
            onDismissRequest = { close() },
            title = { DialogTitle("Private ${unlocker.noun}") },
            text = {
                Column {
                    Text("Enter your App PIN to unlock.", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pin, onValueChange = { pin = it.filter(Char::isDigit); error = null }, isError = error != null,
                        visualTransformation = PasswordVisualTransformation(), shape = LoomFieldShape,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                DialogActions(onCancel = { close() }) {
                    DialogButton(onClick = {
                        val wait = SecurityManager.lockoutRemainingMillis(context)
                        when {
                            wait > 0 -> error = "Too many tries. Try again in ${(wait + 999) / 1000} s."
                            SecurityManager.verifyPin(context, pin) -> {
                                unlocker.markUnlockedNow()
                                val then = unlocker.pending
                                close()
                                then?.invoke()
                            }
                            else -> {
                                val locked = SecurityManager.lockoutRemainingMillis(context)
                                error = if (locked > 0) "Too many tries. Try again in ${(locked + 999) / 1000} s." else "Incorrect PIN"
                            }
                        }
                    }, enabled = pin.isNotEmpty()) { Text("Unlock") }
                }
            }
        )
    }
}
