package com.example.loom.ui.calendar

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.data.birthdays.BirthdayMath
import com.example.loom.data.local.entity.Birthday
import com.example.loom.ui.home.components.DialogActions
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.HomeCardAction
import com.example.loom.ui.home.components.LoomFieldShape
import com.example.loom.ui.home.components.loomChipColors
import com.example.loom.util.DateUtils
import com.example.loom.util.Jalali
import com.example.loom.util.NumberInput
import kotlinx.coroutines.launch
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** The Calendar's birthday list: everyone sorted by days left; add, edit, delete (with Undo) and import. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BirthdaysSheet(viewModel: CalendarViewModel, onDismiss: () -> Unit) {
    // The sheet is its own window, so it shows its own message bar (the screen's would be hidden behind it)
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val showMessage: (String, (() -> Unit)?) -> Unit = { text, undo ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(text, actionLabel = if (undo != null) "Undo" else null, duration = androidx.compose.material3.SnackbarDuration.Short)
            if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }
    val upcoming by viewModel.upcomingBirthdays.collectAsStateWithLifecycle()
    val all by viewModel.birthdays.collectAsStateWithLifecycle()
    val system by viewModel.calendarSystem.collectAsStateWithLifecycle()
    val myId by viewModel.myBirthdayId.collectAsStateWithLifecycle()
    val mine = BirthdayMath.mine(all, myId)
    // 0 = new, an id = edit, null = closed
    var editingId by rememberSaveable { mutableStateOf<Int?>(null) }
    var showImport by rememberSaveable { mutableStateOf(false) }

    editingId?.let { id ->
        val existing = all.firstOrNull { it.id == id }
        if (id == 0 || existing != null) {
            BirthdayEditDialog(
                initial = existing,
                defaultJalali = system == "Jalali",
                isMe = existing != null && existing.id == mine?.id,
                onSave = { b, me -> viewModel.saveBirthday(b, me); editingId = null },
                onDelete = existing?.let { b -> { editingId = null; delete(viewModel, b, showMessage) } },
                onDismiss = { editingId = null }
            )
        }
    }
    if (showImport) ContactImportDialog(viewModel, existingNames = all.mapTo(HashSet()) { it.name.lowercase() }, onDismiss = { showImport = false }, showMessage = showMessage)

    // Fully open, so the bottom of the sheet (with its message bar) is always on screen
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Birthdays", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                HomeCardAction("+ Add") { editingId = 0 }
            }
            TextButton(onClick = { showImport = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) { Text("Import from contacts") }
            if (upcoming.isEmpty()) {
                Text(
                    "Add the people whose birthdays you want to remember. You'll see how many days are left and get a reminder.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                Text("Tap to edit, hold for more.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.heightIn(max = 520.dp)) {
                    items(upcoming, key = { it.birthday.id }) { u ->
                        val b = u.birthday
                        var menu by remember { mutableStateOf(false) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; editingId = b.id })
                            DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; delete(viewModel, b, showMessage) })
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .combinedClickable(onClickLabel = "Edit", onLongClickLabel = "Options", onClick = { editingId = b.id }, onLongClick = { menu = true })
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (u.daysLeft == 0) "🎉" else "🎂", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(b.name + if (b.id == mine?.id) " (you)" else "", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                Text(
                                    BirthdayMath.dateLabel(b, system == "Jalali") + (u.turns?.let { " · turns $it" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (b.note.isNotBlank()) Text(b.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            }
                            Text(
                                BirthdayMath.daysLeftLabel(u.daysLeft),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (u.daysLeft <= 7) FontWeight.Bold else FontWeight.Normal,
                                color = if (u.daysLeft <= 7) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            com.example.loom.ui.home.components.LoomSnackbarHost(snackbar)
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun delete(viewModel: CalendarViewModel, b: Birthday, showMessage: (String, (() -> Unit)?) -> Unit) {
    viewModel.deleteBirthday(b)
    showMessage("${b.name} removed") { viewModel.restoreBirthday(b) }
}

private val REMIND_OPTIONS = listOf(0 to "On the day", 1 to "1 day before", 3 to "3 days before", 7 to "7 days before")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthdayEditDialog(initial: Birthday?, defaultJalali: Boolean, isMe: Boolean, onSave: (Birthday, Boolean) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var me by rememberSaveable { mutableStateOf(isMe) }
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var calendar by rememberSaveable { mutableStateOf(initial?.calendar ?: if (defaultJalali) Birthday.JALALI else Birthday.GREGORIAN) }
    var month by rememberSaveable { mutableIntStateOf(initial?.month ?: 1) }
    var dayText by rememberSaveable { mutableStateOf(initial?.day?.toString() ?: "") }
    var yearText by rememberSaveable { mutableStateOf(initial?.year?.toString() ?: "") }
    var note by rememberSaveable { mutableStateOf(initial?.note ?: "") }
    var remind by rememberSaveable { mutableIntStateOf(initial?.remindDaysBefore ?: 0) }
    var monthMenu by remember { mutableStateOf(false) }

    val isJalali = calendar == Birthday.JALALI
    val monthNames = if (isJalali) Jalali.monthNames else Month.entries.map { it.getDisplayName(TextStyle.FULL, Locale.getDefault()) }
    val maxDay = BirthdayMath.maxDay(calendar, month)
    val day = NumberInput.whole(dayText, 1, maxDay)
    val thisYear = if (isJalali) Jalali.fromGregorian(DateUtils.getLogicalToday()).year else DateUtils.getLogicalToday().year
    val yearOk = yearText.isBlank() || NumberInput.whole(yearText, thisYear - 130, thisYear) != null
    val canSave = name.isNotBlank() && day != null && yearOk

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle(if (initial == null) "Add birthday" else "Edit birthday") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, shape = LoomFieldShape, modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Birthday.GREGORIAN, Birthday.JALALI).forEach { c ->
                        FilterChip(selected = calendar == c, onClick = { calendar = c }, label = { Text(if (c == Birthday.JALALI) "Jalali (شمسی)" else "Gregorian") }, colors = loomChipColors())
                    }
                }
                ExposedDropdownMenuBox(expanded = monthMenu, onExpandedChange = { monthMenu = it }) {
                    OutlinedTextField(
                        value = monthNames[month - 1], onValueChange = {}, readOnly = true, label = { Text("Month") }, shape = LoomFieldShape,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = monthMenu) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = monthMenu, onDismissRequest = { monthMenu = false }) {
                        monthNames.forEachIndexed { i, m -> DropdownMenuItem(text = { Text(m) }, onClick = { month = i + 1; monthMenu = false }) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dayText, onValueChange = { dayText = it }, label = { Text("Day") }, isError = dayText.isNotBlank() && day == null,
                        supportingText = { Text("1–$maxDay") }, singleLine = true, shape = LoomFieldShape,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = yearText, onValueChange = { yearText = it }, label = { Text("Year (optional)") }, isError = !yearOk,
                        supportingText = { Text(if (isJalali) "e.g. 1378" else "e.g. 1999") }, singleLine = true, shape = LoomFieldShape,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note / gift ideas") }, shape = LoomFieldShape, modifier = Modifier.fillMaxWidth())
                Text("Remind me", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    REMIND_OPTIONS.forEach { (days, label) ->
                        FilterChip(selected = remind == days, onClick = { remind = days }, label = { Text(label) }, colors = loomChipColors())
                    }
                }
                if (remind > 0) Text("You'll also get a reminder on the day.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("This is me", style = MaterialTheme.typography.bodyLarge)
                        Text("Your birthday shows as a special day on Home and in Calendar", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(checked = me, onCheckedChange = { me = it })
                }
            }
        },
        confirmButton = {
            DialogActions(onCancel = onDismiss, onDelete = onDelete) {
                DialogButton(onClick = {
                    onSave(
                        (initial ?: Birthday(name = "", month = 1, day = 1)).copy(
                            name = name, calendar = calendar, month = month, day = day ?: 1,
                            year = yearText.trim().toIntOrNull(), note = note, remindDaysBefore = remind
                        ),
                        me
                    )
                }, enabled = canSave) { Text("Save") }
            }
        }
    )
}

/** Asks for contacts access, then lists contacts with a birthday to pick from. */
@Composable
private fun ContactImportDialog(viewModel: CalendarViewModel, existingNames: Set<String>, onDismiss: () -> Unit, showMessage: (String, (() -> Unit)?) -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (!ok) { showMessage("Loom can't read your contacts without permission", null); onDismiss() }
    }
    LaunchedEffect(Unit) { if (!granted && !asked) { asked = true; launcher.launch(Manifest.permission.READ_CONTACTS) } }
    if (!granted) return

    var contacts by remember { mutableStateOf<List<Birthday>?>(null) }
    var chosen by rememberSaveable { mutableStateOf(setOf<String>()) }
    LaunchedEffect(granted) { contacts = viewModel.contactBirthdays() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("Import from contacts") },
        text = {
            val list = contacts
            when {
                list == null -> Text("Reading contacts…")
                list.isEmpty() -> Text("None of your contacts has a birthday saved.")
                else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(list, key = { it.name }) { b ->
                        val added = b.name.lowercase() in existingNames
                        val checked = added || b.name in chosen
                        Row(
                            Modifier.fillMaxWidth()
                                .toggleable(value = checked, enabled = !added, role = Role.Checkbox) { on -> chosen = if (on) chosen + b.name else chosen - b.name }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null, enabled = !added)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(b.name, style = MaterialTheme.typography.bodyLarge)
                                Text(if (added) "Already added" else BirthdayMath.dateLabel(b), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            DialogActions(onCancel = onDismiss) {
                DialogButton(onClick = {
                    val picked = contacts.orEmpty().filter { it.name in chosen }
                    viewModel.addBirthdays(picked)
                    showMessage("${picked.size} birthday${if (picked.size == 1) "" else "s"} added", null)
                    onDismiss()
                }, enabled = chosen.isNotEmpty()) { Text("Add") }
            }
        }
    )
}
