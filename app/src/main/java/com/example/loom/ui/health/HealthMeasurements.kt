@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.example.loom.ui.health

import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs

private fun shortDate(d: LocalDate) = d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
private fun changeText(change: Float, unit: String) = (if (change > 0f) "+" else if (change < 0f) "−" else "±") + abs(change).formatWeight() + " $unit"

/** Latest body measurements with the change since the entry before, and their history. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BodyMeasurementsCard(viewModel: HealthViewModel) {
    val history by viewModel.measurementHistory.collectAsStateWithLifecycle()
    val latest = remember(history) { MeasurementMath.latest(history) }
    var showLog by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }

    if (showLog) {
        val today = remember { DateUtils.getTodayDateId().let(LocalDate::parse) }
        MeasurementsDialog(
            today = history.firstOrNull { it.first == today }?.second ?: emptyMap(),
            latest = latest,
            onSave = { viewModel.logMeasurements(it); showLog = false },
            onDismiss = { showLog = false }
        )
    }
    // A past day's measurements opened for editing (hold one, as right-click on the laptop)
    var editDay by remember { mutableStateOf<LocalDate?>(null) }
    val messenger = LocalHealthMessenger.current
    editDay?.let { day ->
        MeasurementsDialog(
            today = history.firstOrNull { it.first == day }?.second ?: emptyMap(), latest = latest,
            onSave = { viewModel.logMeasurements(it, day.toString()); editDay = null }, onDismiss = { editDay = null },
            title = "Measurements of ${shortDate(day)}"
        )
    }
    val deleteOne: (LocalDate, String) -> Unit = { day, field ->
        val old = history.firstOrNull { it.first == day }?.second?.get(field)
        viewModel.logMeasurements(mapOf(field to null), day.toString())
        if (old != null) messenger.show("$field of ${shortDate(day)} removed") { viewModel.logMeasurements(mapOf(field to old), day.toString()) }
    }
    if (showHistory) MeasurementHistoryDialog(history, onEdit = { editDay = it }, onDelete = deleteOne) { showHistory = false }

    HomeCard(title = "Measurements", action = { HomeCardAction("+ Log") { showLog = true } }) {
        Spacer(Modifier.height(8.dp))
        if (latest.isEmpty()) {
            Text("Log your waist, chest and more to see how they change over time.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
                latest.forEach { m ->
                    val unit = MeasurementMath.unit(m.field)
                    val description = "${m.field} ${MeasurementMath.show(m.field, m.value).formatWeight()} $unit" + (m.change?.let { ", ${changeText(MeasurementMath.show(m.field, it), unit)} since ${shortDate(m.previousDate!!)}" } ?: "")
                    var menu by remember { mutableStateOf(false) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; editDay = m.date })
                        DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; deleteOne(m.date, m.field) })
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).combinedClickable(onLongClickLabel = "Options", onLongClick = { menu = true }) { editDay = m.date }.semantics(mergeDescendants = true) { contentDescription = description }
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text(m.field, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${MeasurementMath.show(m.field, m.value).formatWeight()} $unit", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(
                                m.change?.let { changeText(MeasurementMath.show(m.field, it), unit) } ?: shortDate(m.date),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                            )
                        }
                    }
                }
            }
            TextButton(onClick = { showHistory = true }, contentPadding = PaddingValues(horizontal = 0.dp)) { Text("History") }
        }
        val messenger = LocalHealthMessenger.current
        ProgressPhotos(viewModel.userPreferences) { text, undo -> messenger.show(text, undo) }
    }
}

/** The day's values; empty fields show the latest value as a hint. Clearing a field removes it for that day. */
@Composable
internal fun MeasurementsDialog(today: Map<String, Float>, latest: List<MeasurementLatest>, onSave: (Map<String, Float?>) -> Unit, onDismiss: () -> Unit, title: String = "Today's measurements") {
    val fields = MeasurementMath.FIELDS
    val texts = fields.map { field -> rememberSaveable(field) { mutableStateOf(today[field]?.let { MeasurementMath.show(field, it).formatWeight() } ?: "") } }
    fun valid(field: String, text: String): Boolean {
        if (text.isBlank()) return true
        val v = NumberInput.positive(text) ?: return false
        return if (field == "Body fat") v <= 70f else v <= 300f
    }
    val allValid = fields.indices.all { valid(fields[it], texts[it].value) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Fill in what you measured. Leave the rest empty.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                fields.forEachIndexed { i, field ->
                    val last = latest.firstOrNull { it.field == field }
                    OutlinedTextField(
                        value = texts[i].value, onValueChange = { texts[i].value = it }, label = { Text(field) }, suffix = { Text(MeasurementMath.unit(field)) },
                        placeholder = last?.let { { Text("Last: ${MeasurementMath.show(field, it.value).formatWeight()}") } },
                        isError = !valid(field, texts[i].value), singleLine = true, shape = LoomFieldShape,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            DialogActions(onCancel = onDismiss) {
                DialogButton(onClick = {
                    onSave(fields.indices.associate { fields[it] to NumberInput.positive(texts[it].value)?.let { v -> MeasurementMath.store(fields[it], v) } })
                }, enabled = allValid) { Text("Save") }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MeasurementHistoryDialog(history: List<Pair<LocalDate, Map<String, Float>>>, onEdit: (LocalDate) -> Unit = {}, onDelete: (LocalDate, String) -> Unit = { _, _ -> }, onDismiss: () -> Unit) {
    val available = remember(history) { MeasurementMath.latest(history).map { it.field } }
    var field by rememberSaveable { mutableStateOf(available.firstOrNull() ?: "Waist") }
    val series = remember(history, field) { MeasurementMath.series(history, field) }
    val unit = MeasurementMath.unit(field)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("Measurement history") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    available.forEach { f -> FilterChip(selected = f == field, onClick = { field = f }, label = { Text(f) }, colors = loomChipColors()) }
                }
                Spacer(Modifier.height(12.dp))
                if (series.size >= 2) {
                    MiniLineChart(series.map { it.second }, MaterialTheme.colorScheme.primary, Modifier.fillMaxWidth().height(100.dp).semantics { contentDescription = "$field over time" })
                    Spacer(Modifier.height(12.dp))
                }
                series.reversed().forEachIndexed { i, (date, value) ->
                    val previous = series.reversed().getOrNull(i + 1)?.second
                    var menu by remember { mutableStateOf(false) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit(date); onDismiss() })
                        DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete(date, field) })
                    }
                    Row(Modifier.fillMaxWidth().combinedClickable(onLongClickLabel = "Options", onLongClick = { menu = true }) { menu = true }.padding(vertical = 4.dp)) {
                        Text(shortDate(date), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        if (previous != null) Text(changeText(value - previous, unit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text("${MeasurementMath.show(field, value).formatWeight()} $unit", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = { DialogButton(onClick = onDismiss) { Text("Close") } }
    )
}
