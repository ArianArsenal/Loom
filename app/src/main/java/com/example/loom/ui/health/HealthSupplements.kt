@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.example.loom.ui.health

import androidx.compose.foundation.combinedClickable

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.ui.home.components.DialogActions
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.HomeCard
import com.example.loom.ui.home.components.HomeCardAction
import com.example.loom.ui.home.components.LoomFieldShape
import com.example.loom.ui.home.components.loomChipColors
import com.example.loom.util.DateUtils
import com.example.loom.util.NumberInput
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

/** Common supplements offered as suggestions; picking one adds it as the user's own item. */
val supplementTemplates = listOf(
    SupplementItem("t1", "Vitamin D3", "2000 IU", "Supplement", "Morning", "DAILY", "", "With Food", false),
    SupplementItem("t2", "Vitamin C", "500mg", "Supplement", "Anytime", "DAILY", "", "None", false),
    SupplementItem("t3", "Magnesium", "200mg", "Supplement", "Before Bed", "DAILY", "", "None", false),
    SupplementItem("t4", "Zinc", "15mg", "Supplement", "Evening", "DAILY", "", "With Food", false),
    SupplementItem("t5", "Omega-3 Fish Oil", "1000mg", "Supplement", "Morning", "DAILY", "", "With Food", false),
    SupplementItem("t6", "Creatine", "5g", "Supplement", "Anytime", "DAILY", "", "With Water", false),
    SupplementItem("t7", "Whey Protein", "30g", "Supplement", "Anytime", "DAILY", "", "With Water", false),
    SupplementItem("t8", "Multivitamin", "1 pill", "Supplement", "Morning", "DAILY", "", "With Food", false),
    SupplementItem("t9", "B-Complex", "1 cap", "Supplement", "Morning", "DAILY", "", "With Food", false),
    SupplementItem("t10", "Iron", "18mg", "Supplement", "Anytime", "DAILY", "", "With Food", false),
    SupplementItem("t11", "Vitamin B12", "1000mcg", "Supplement", "Morning", "DAILY", "", "None", false),
    SupplementItem("t12", "Ashwagandha", "500mg", "Supplement", "Evening", "DAILY", "", "None", false),
    SupplementItem("t13", "Probiotics", "1 cap", "Supplement", "Morning", "DAILY", "", "Empty Stomach", false)
)

private val INSTRUCTIONS = listOf("None", "With Food", "Empty Stomach", "With Water")
private val WEEK = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")

private fun scheduleText(item: SupplementItem): String = when (item.recurrenceType) {
    "SPECIFIC_DAYS" -> item.recurrenceValue.split(",").map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ") { it.lowercase().replaceFirstChar(Char::uppercase) }
    "INTERVAL" -> "Every ${SupplementInterval.days(item.recurrenceValue)} days"
    else -> "Daily"
}

@Composable
fun SupplementsCard(viewModel: HealthViewModel) {
    val todayScheduled by viewModel.todayScheduledSupplements.collectAsStateWithLifecycle()
    val completed by viewModel.completedSupplements.collectAsStateWithLifecycle()
    val roster by viewModel.supplementsRoster.collectAsStateWithLifecycle()
    val messenger = LocalHealthMessenger.current

    var editingId by rememberSaveable { mutableStateOf<String?>(null) } // "" = new item
    var showStack by rememberSaveable { mutableStateOf(false) }
    var showCategories by rememberSaveable { mutableStateOf(false) }

    editingId?.let { id ->
        SupplementEditor(viewModel, roster.firstOrNull { it.id == id }, onDone = { editingId = null })
    }
    if (showStack) StackDialog(viewModel, onEdit = { editingId = it }, onCategories = { showCategories = true }, onDismiss = { showStack = false })
    if (showCategories) CategoriesDialog(viewModel) { showCategories = false }

    fun delete(item: SupplementItem) {
        viewModel.deleteSupplementItem(item.id)
        messenger.show("Removed ${item.name}") { viewModel.restoreSupplementItem(item) }
    }

    HomeCard(
        title = "Supplements",
        action = {
            HomeCardAction("+ Add") { editingId = "" }
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Supplement settings") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("My stack") }, onClick = { menu = false; showStack = true })
                    DropdownMenuItem(text = { Text("Categories") }, onClick = { menu = false; showCategories = true })
                }
            }
        }
    ) {
        Spacer(Modifier.height(8.dp))
        if (todayScheduled.isEmpty()) {
            Text(
                if (roster.none { it.isActive }) "Add what you take, or pick from suggestions in My stack." else "Nothing scheduled for today.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (roster.none { it.isActive }) TextButton(onClick = { showStack = true }, contentPadding = PaddingValues(0.dp)) { Text("Open My stack") }
        } else {
            val taken = todayScheduled.count { it.id in completed }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$taken of ${todayScheduled.size} taken", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            GaplessProgressBar(progress = taken.toFloat() / todayScheduled.size, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth().height(6.dp))
            Spacer(Modifier.height(8.dp))
            todayScheduled.groupBy { it.timeOfUse }.forEach { (time, items) ->
                Text(time, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                items.forEach { item ->
                    key(item.id) {
                        val done = item.id in completed
                        var menu by remember { mutableStateOf(false) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).combinedClickable(role = Role.Checkbox, onClickLabel = if (done) "Untick" else "Tick", onLongClickLabel = "Options", onLongClick = { menu = true }) { viewModel.toggleSupplement(item.id) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = done, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, fontWeight = FontWeight.SemiBold, textDecoration = if (done) TextDecoration.LineThrough else null, color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                                    val details = listOfNotNull(item.dosage.ifBlank { null }, item.instruction.takeIf { it != "None" })
                                    if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Options for ${item.name}") }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; editingId = item.id })
                                    DropdownMenuItem(text = { Text("Pause (keep in stack)") }, onClick = { menu = false; viewModel.toggleSupplementActive(item) })
                                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; delete(item) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Add or edit one item; suggestions fill the fields when adding. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SupplementEditor(viewModel: HealthViewModel, existing: SupplementItem?, onDone: () -> Unit) {
    val categories by viewModel.supplementCategories.collectAsStateWithLifecycle()
    val roster by viewModel.supplementsRoster.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var dosage by rememberSaveable { mutableStateOf(existing?.dosage ?: "") }
    var category by rememberSaveable { mutableStateOf(existing?.category ?: categories.firstOrNull() ?: "Supplement") }
    var time by rememberSaveable { mutableStateOf(existing?.timeOfUse?.ifBlank { null } ?: "Morning") }
    var instruction by rememberSaveable { mutableStateOf(existing?.instruction?.ifBlank { null } ?: "None") }
    var type by rememberSaveable { mutableStateOf(existing?.recurrenceType?.ifBlank { null } ?: "DAILY") }
    var days by rememberSaveable { mutableStateOf(if (existing?.recurrenceType == "SPECIFIC_DAYS") existing.recurrenceValue else "") }
    var every by rememberSaveable { mutableStateOf(if (existing?.recurrenceType == "INTERVAL") SupplementInterval.days(existing.recurrenceValue).toString() else "2") }
    var suggestions by remember { mutableStateOf(false) }
    var catMenu by remember { mutableStateOf(false) }

    val selectedDays = days.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    val interval = NumberInput.whole(every, 2, 365)
    val valid = name.isNotBlank() && when (type) {
        "SPECIFIC_DAYS" -> selectedDays.isNotEmpty()
        "INTERVAL" -> interval != null
        else -> true
    }
    val ownNames = roster.map { it.name.lowercase() }.toSet()
    val matches = remember(name) { supplementTemplates.filter { it.name.contains(name.trim(), ignoreCase = true) && it.name.lowercase() !in ownNames }.take(6) }

    AlertDialog(
        onDismissRequest = onDone,
        title = { DialogTitle(if (existing == null) "Add supplement" else "Edit supplement") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = suggestions && existing == null && matches.isNotEmpty(), onExpandedChange = { suggestions = it }) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it; suggestions = true }, label = { Text("Name") }, singleLine = true, shape = LoomFieldShape,
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable, true).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = suggestions && existing == null && matches.isNotEmpty(), onDismissRequest = { suggestions = false }) {
                        matches.forEach { t ->
                            DropdownMenuItem(text = { Text("${t.name} · ${t.dosage}") }, onClick = {
                                name = t.name; dosage = t.dosage; time = t.timeOfUse; instruction = t.instruction; suggestions = false
                            })
                        }
                    }
                }
                OutlinedTextField(value = dosage, onValueChange = { dosage = it }, label = { Text("Dose (e.g. 500 mg)") }, singleLine = true, shape = LoomFieldShape, modifier = Modifier.fillMaxWidth())
                Box {
                    OutlinedButton(onClick = { catMenu = true }, shape = LoomFieldShape, modifier = Modifier.fillMaxWidth()) { Text("Category: $category", modifier = Modifier.weight(1f)) }
                    DropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                        categories.forEach { c -> DropdownMenuItem(text = { Text(c) }, onClick = { category = c; catMenu = false }) }
                    }
                }
                Text("When", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SUPPLEMENT_TIMES.forEach { t -> FilterChip(selected = time == t, onClick = { time = t }, label = { Text(t) }, colors = loomChipColors()) }
                }
                Text("How", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    INSTRUCTIONS.forEach { t -> FilterChip(selected = instruction == t, onClick = { instruction = t }, label = { Text(if (t == "None") "Any way" else t) }, colors = loomChipColors()) }
                }
                Text("How often", style = MaterialTheme.typography.labelMedium)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("DAILY" to "Daily", "SPECIFIC_DAYS" to "Some days", "INTERVAL" to "Every n days").forEachIndexed { i, (value, label) ->
                        SegmentedButton(
                            selected = type == value, onClick = { type = value }, shape = SegmentedButtonDefaults.itemShape(i, 3),
                            colors = SegmentedButtonDefaults.colors(activeContainerColor = MaterialTheme.colorScheme.primary, activeContentColor = MaterialTheme.colorScheme.onPrimary)
                        ) { Text(label, maxLines = 1) }
                    }
                }
                when (type) {
                    "SPECIFIC_DAYS" -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WEEK.forEach { d ->
                                val label = DayOfWeek.valueOf(when (d) { "MON" -> "MONDAY"; "TUE" -> "TUESDAY"; "WED" -> "WEDNESDAY"; "THU" -> "THURSDAY"; "FRI" -> "FRIDAY"; "SAT" -> "SATURDAY"; else -> "SUNDAY" })
                                    .getDisplayName(TextStyle.SHORT, Locale.getDefault())
                                FilterChip(
                                    selected = d in selectedDays,
                                    onClick = { days = (if (d in selectedDays) selectedDays - d else selectedDays + d).sortedBy { WEEK.indexOf(it) }.joinToString(",") },
                                    label = { Text(label) }, colors = loomChipColors()
                                )
                            }
                        }
                        if (selectedDays.isEmpty()) Text("Pick at least one day", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    "INTERVAL" -> {
                        OutlinedTextField(
                            value = every, onValueChange = { every = it }, label = { Text("Every") }, suffix = { Text("days") }, singleLine = true, shape = LoomFieldShape,
                            isError = interval == null, supportingText = { Text(if (interval == null) "2 to 365 days" else "Counting from today") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            DialogActions(onCancel = onDone) {
                DialogButton(onClick = {
                    val value = when (type) {
                        "SPECIFIC_DAYS" -> days
                        // Keep the original start when only the other fields changed
                        "INTERVAL" -> {
                            val oldStart = existing?.takeIf { it.recurrenceType == "INTERVAL" && SupplementInterval.days(it.recurrenceValue) == interval }?.let { SupplementInterval.start(it.recurrenceValue) }
                            SupplementInterval.encode(interval ?: 2, oldStart ?: LocalDate.parse(DateUtils.getTodayDateId()))
                        }
                        else -> ""
                    }
                    viewModel.saveSupplementItem(
                        SupplementItem(existing?.id ?: UUID.randomUUID().toString(), name, dosage, category, time, type, value, instruction, isActive = existing?.isActive ?: true)
                    )
                    onDone()
                }, enabled = valid) { Text("Save") }
            }
        }
    )
}

/** Everything in the stack with an on/off switch, plus suggestions not added yet. */
@Composable
private fun StackDialog(viewModel: HealthViewModel, onEdit: (String) -> Unit, onCategories: () -> Unit, onDismiss: () -> Unit) {
    val roster by viewModel.supplementsRoster.collectAsStateWithLifecycle()
    val ownNames = roster.map { it.name.lowercase() }.toSet()
    val suggestions = supplementTemplates.filter { it.name.lowercase() !in ownNames }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("My stack") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Switch items on to see them in your daily list. Tap one to edit it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                roster.sortedBy { supplementTimeRank(it.timeOfUse) }.groupBy { it.category }.forEach { (cat, items) ->
                    Text(cat, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp))
                    items.forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Edit ${item.name}") { onEdit(item.id) }.padding(vertical = 8.dp)) {
                                Text(item.name, fontWeight = FontWeight.SemiBold)
                                Text("${item.dosage.ifBlank { "No dose" }} · ${item.timeOfUse} · ${scheduleText(item)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = item.isActive, onCheckedChange = { viewModel.toggleSupplementActive(item) })
                        }
                    }
                }
                if (suggestions.isNotEmpty()) {
                    Text("Suggestions", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp))
                    suggestions.forEach { t ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                Text(t.name)
                                Text("${t.dosage} · ${t.timeOfUse}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { viewModel.toggleSupplementActive(t) }) { Text("Add") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCategories) { Text("Categories") }
                Spacer(Modifier.weight(1f))
                DialogButton(onClick = onDismiss) { Text("Done") }
            }
        }
    )
}

@Composable
private fun CategoriesDialog(viewModel: HealthViewModel, onDismiss: () -> Unit) {
    val categories by viewModel.supplementCategories.collectAsStateWithLifecycle()
    var newName by rememberSaveable { mutableStateOf("") }
    var toDelete by rememberSaveable { mutableStateOf<String?>(null) }
    val exists = categories.any { it.equals(newName.trim(), ignoreCase = true) }

    toDelete?.let { cat ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { DialogTitle("Delete \"$cat\"?") },
            text = { Text("Items in it move to \"Other\".") },
            confirmButton = { DialogButton(onClick = { viewModel.deleteCategory(cat); toDelete = null }, destructive = true) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("Categories") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                categories.forEach { cat ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(cat, modifier = Modifier.weight(1f))
                        IconButton(onClick = { toDelete = cat }) { Icon(Icons.Default.Delete, contentDescription = "Delete $cat", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = newName, onValueChange = { newName = it }, label = { Text("New category") }, singleLine = true, shape = LoomFieldShape,
                    isError = exists, supportingText = if (exists) { { Text("Already exists") } } else null, modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            DialogActions(onCancel = onDismiss) {
                DialogButton(onClick = { viewModel.saveCategory(newName); newName = "" }, enabled = newName.isNotBlank() && !exists) { Text("Add") }
            }
        }
    )
}
