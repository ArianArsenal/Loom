@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.example.loom.ui.health

import androidx.compose.foundation.combinedClickable

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.EmojiFoodBeverage
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.Sanitizer
import androidx.compose.material.icons.outlined.SportsBar
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WineBar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.data.local.entity.WaterContainer
import com.example.loom.data.local.entity.WaterLog
import com.example.loom.ui.home.components.DialogActions
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.HomeCard
import com.example.loom.ui.home.components.LoomFieldShape
import com.example.loom.ui.home.components.formatClock
import com.example.loom.util.NumberInput
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.math.roundToInt

/** Icon key → (icon, spoken name). Keys are stored on containers and logs. */
val containerIcons: Map<String, Pair<ImageVector, String>> = linkedMapOf(
    "LocalDrink" to (Icons.Outlined.LocalDrink to "Glass"),
    "WaterDrop" to (Icons.Outlined.WaterDrop to "Bottle"),
    "LocalCafe" to (Icons.Outlined.LocalCafe to "Mug"),
    "Coffee" to (Icons.Outlined.Coffee to "Coffee"),
    "EmojiFoodBeverage" to (Icons.Outlined.EmojiFoodBeverage to "Tea"),
    "SportsBar" to (Icons.Outlined.SportsBar to "Beer glass"),
    "WineBar" to (Icons.Outlined.WineBar to "Wine glass"),
    "Sanitizer" to (Icons.Outlined.Sanitizer to "Shaker")
)

fun getContainerIcon(key: String): ImageVector = containerIcons[key]?.first ?: Icons.Outlined.LocalDrink

/** What a container really adds: its volume times its hydration factor. */
private fun WaterContainer.effectiveMl(): Int = (volumeMl * hydrationFactor).roundToInt()
private fun WaterLog.effectiveMl(): Int = (amountMl * hydrationFactor).roundToInt()

@Composable
fun AnimatedWaterProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), tween(1200, easing = FastOutSlowInEasing), label = "water")
    val waterColor = MaterialTheme.colorScheme.primary
    // The flowing shimmer only runs while the bar is filling, not when it is empty or full
    val flowing = animated > 0f && animated < 1f
    val offsetX = if (flowing) {
        val transition = rememberInfiniteTransition(label = "flow")
        transition.animateFloat(0f, 500f, infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Restart), label = "flowingOffset").value
    } else 0f
    Box(modifier.clip(RoundedCornerShape(50)).background(waterColor.copy(alpha = 0.2f))) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(animated).background(
                Brush.linearGradient(listOf(waterColor, waterColor.copy(alpha = 0.6f), waterColor), start = Offset(offsetX, 0f), end = Offset(offsetX + 500f, 0f))
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HealthHydration(viewModel: HealthViewModel) {
    val todayRecord by viewModel.todayRecord.collectAsStateWithLifecycle()
    val dailyGoal by viewModel.waterDailyGoal.collectAsStateWithLifecycle()
    val containers by viewModel.customWaterContainers.collectAsStateWithLifecycle()
    val logs by viewModel.waterLogs.collectAsStateWithLifecycle()
    val defaultContainerId by viewModel.defaultContainerId.collectAsStateWithLifecycle()
    val messenger = LocalHealthMessenger.current

    var showGoalDialog by rememberSaveable { mutableStateOf(false) }
    var showContainers by rememberSaveable { mutableStateOf(false) }

    if (showGoalDialog) WaterGoalDialog(viewModel) { showGoalDialog = false }
    if (showContainers) ContainersDialog(containers, onSave = { viewModel.saveCustomWaterContainers(it); showContainers = false }, onDismiss = { showContainers = false })

    // The quick-log size: the chosen container by id, else the first one
    val selected = containers.firstOrNull { it.id == defaultContainerId } ?: containers.firstOrNull()
    val intake = todayRecord?.waterIntakeMl ?: 0
    val progress = if (dailyGoal > 0) intake.toFloat() / dailyGoal else 0f

    HomeCard(
        title = "Hydration",
        action = {
            IconButton(onClick = { showGoalDialog = true }) { Icon(Icons.Default.Edit, contentDescription = "Edit daily goal", tint = MaterialTheme.colorScheme.primary) }
        }
    ) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
            Text("$intake ml", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Text("Goal: $dailyGoal ml", style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(8.dp))
        AnimatedWaterProgressBar(progress, Modifier.fillMaxWidth().height(14.dp))

        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Hydration Quick-Add", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { showContainers = true }) { Text("Edit Setup") }
        }
        // Equal tiles, three to a row; tapping one makes it the size the big button logs
        containers.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { c ->
                    val chosen = c.id == selected?.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .selectable(selected = chosen, role = Role.RadioButton, onClick = { viewModel.selectDefaultContainer(c) })
                    ) {
                        Column(Modifier.padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${c.effectiveMl()}ml", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                c.name + if (c.hydrationFactor != 1f) " ×${c.hydrationFactor.formatWeight()}" else "",
                                style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                color = if (chosen) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { selected?.let { viewModel.logDetailedWater(it) } },
            enabled = selected != null,
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (selected != null) "Log ${selected.effectiveMl()}ml" else "Add a container in Edit Setup", fontWeight = FontWeight.Bold)
        }

        if (logs.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text("Today's Logs", style = MaterialTheme.typography.labelMedium)
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.surfaceVariant)
            val sorted = remember(logs) { logs.sortedByDescending { it.timestamp } }
            // A drink's time and amount (hold it, then Edit)
            var editingLog by remember { mutableStateOf<WaterLog?>(null) }
            editingLog?.let { log ->
                val start = java.time.Instant.ofEpochMilli(log.timestamp).atZone(java.time.ZoneId.systemDefault())
                val timeState = rememberTimePickerState(initialHour = start.hour, initialMinute = start.minute, is24Hour = true)
                var amount by remember(log.id) { mutableStateOf(log.amountMl.toString()) }
                val ml = amount.trim().toIntOrNull()?.takeIf { it in 1..5000 }
                AlertDialog(
                    onDismissRequest = { editingLog = null },
                    title = { DialogTitle("Edit ${log.containerName}") },
                    text = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            TimeInput(state = timeState)
                            OutlinedTextField(amount, { amount = it }, label = { Text("Amount") }, suffix = { Text("ml") }, singleLine = true, isError = ml == null,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number), shape = RoundedCornerShape(12.dp))
                        }
                    },
                    confirmButton = { TextButton(enabled = ml != null, onClick = {
                        val t = start.withHour(timeState.hour).withMinute(timeState.minute).toInstant().toEpochMilli()
                        viewModel.editWaterLog(log.id, t, ml!!); editingLog = null
                    }) { Text("Save") } },
                    dismissButton = { TextButton(onClick = { editingLog = null }) { Text("Cancel") } }
                )
            }
            sorted.forEach { log ->
                key(log.id) {
                    // Hold a drink for its menu (as right-click on the laptop)
                    var menu by remember { mutableStateOf(false) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; editingLog = log })
                        DropdownMenuItem(text = { Text("Log it again") }, onClick = { menu = false; containers.firstOrNull { it.name == log.containerName }?.let { viewModel.logDetailedWater(it) } })
                        DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, onClick = {
                            menu = false
                            val day = com.example.loom.util.DateUtils.getTodayDateId()
                            viewModel.removeDetailedWaterLog(log.id)
                            messenger.show("Removed ${log.containerName}") { viewModel.restoreWaterLog(log, day) }
                        })
                    }
                    Row(Modifier.fillMaxWidth().combinedClickable(onLongClickLabel = "Options", onLongClick = { menu = true }) { menu = true }, verticalAlignment = Alignment.CenterVertically) {
                        com.example.loom.ui.components.UiIcon(com.example.loom.ui.components.EmojiIcons.container(log.emoji), 20.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(log.containerName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(formatClock(log.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            "+${log.effectiveMl()} ml" + if (log.hydrationFactor != 1f) " (${log.amountMl} × ${log.hydrationFactor.formatWeight()})" else "",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(onClick = {
                            val day = com.example.loom.util.DateUtils.getTodayDateId()
                            viewModel.removeDetailedWaterLog(log.id)
                            messenger.show("Removed ${log.containerName}") { viewModel.restoreWaterLog(log, day) }
                        }) { Icon(Icons.Default.Close, contentDescription = "Remove ${log.containerName} at ${formatClock(log.timestamp)}", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WaterGoalDialog(viewModel: HealthViewModel, onDismiss: () -> Unit) {
    val goal by viewModel.waterDailyGoal.collectAsStateWithLifecycle()
    val isAuto by viewModel.isAutoWaterGoal.collectAsStateWithLifecycle()
    val weight by viewModel.weight.collectAsStateWithLifecycle()
    var auto by rememberSaveable { mutableStateOf(isAuto) }
    var text by rememberSaveable { mutableStateOf(goal.toString()) }
    val manual = NumberInput.whole(text, 500, 10_000)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("Daily water goal") },
        text = {
            Column {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).toggleable(value = auto, role = Role.Switch, onValueChange = { auto = it }).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("From my weight")
                        Text("${weight.formatWeight()} kg × 35 ml = %,d ml".format(viewModel.autoWaterGoal(weight)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = auto, onCheckedChange = null)
                }
                if (!auto) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = text, onValueChange = { text = it }, label = { Text("Daily goal") }, suffix = { Text("ml") }, singleLine = true, shape = LoomFieldShape,
                        isError = manual == null, supportingText = if (manual == null) { { Text("Between 500 and 10,000 ml") } } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            DialogActions(onCancel = onDismiss) {
                DialogButton(onClick = { viewModel.saveWaterGoal(manual ?: goal, auto); onDismiss() }, enabled = auto || manual != null) { Text("Save") }
            }
        }
    )
}

/** Edit the list of containers; changes are kept until Save (also across rotation). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContainersDialog(initial: List<WaterContainer>, onSave: (List<WaterContainer>) -> Unit, onDismiss: () -> Unit) {
    var listJson by rememberSaveable { mutableStateOf(Json.encodeToString(initial)) }
    val list: List<WaterContainer> = remember(listJson) { try { Json.decodeFromString(listJson) } catch (_: Exception) { emptyList() } }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) } // "" = new container
    fun setList(l: List<WaterContainer>) { listJson = Json.encodeToString(l) }

    editingId?.let { id ->
        val existing = list.firstOrNull { it.id == id }
        ContainerEditor(existing, onDone = { c ->
            setList(if (existing == null) list + c else list.map { if (it.id == c.id) c else it })
            editingId = null
        }, onDismiss = { editingId = null })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("Containers") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (list.isEmpty()) Text("No containers yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                list.forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Edit ${c.name}") { editingId = c.id }.padding(start = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        com.example.loom.ui.components.UiIcon(com.example.loom.ui.components.EmojiIcons.container(c.iconEmoji), 24.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${c.volumeMl} ml" + if (c.hydrationFactor != 1f) " × ${c.hydrationFactor.formatWeight()} = ${c.effectiveMl()} ml counted" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { setList(list.filter { it.id != c.id }) }) { Icon(Icons.Default.Delete, contentDescription = "Remove ${c.name}", tint = MaterialTheme.colorScheme.error) }
                    }
                }
                TextButton(onClick = { editingId = "" }, modifier = Modifier.fillMaxWidth()) { Text("+ Add container") }
            }
        },
        confirmButton = {
            DialogActions(onCancel = onDismiss) { DialogButton(onClick = { onSave(list) }) { Text("Save") } }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContainerEditor(existing: WaterContainer?, onDone: (WaterContainer) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var icon by rememberSaveable { mutableStateOf(existing?.iconEmoji ?: "LocalDrink") }
    var volume by rememberSaveable { mutableStateOf(existing?.volumeMl?.toString() ?: "") }
    var factor by rememberSaveable { mutableStateOf(existing?.hydrationFactor?.formatWeight() ?: "1") }
    val vol = NumberInput.whole(volume, 10, 5000)
    val fac = NumberInput.positive(factor)?.takeIf { it <= 2f }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle(if (existing == null) "New container" else "Edit container") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name (e.g. Glass)") }, singleLine = true, shape = LoomFieldShape, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Text("Icon", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    containerIcons.forEach { (key, value) ->
                        val chosen = icon == key
                        Box(
                            Modifier.size(48.dp).clip(CircleShape)
                                .background(if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                .selectable(selected = chosen, role = Role.RadioButton, onClick = { icon = key })
                                .semantics { contentDescription = value.second },
                            contentAlignment = Alignment.Center
                        ) { Icon(value.first, contentDescription = null, tint = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = volume, onValueChange = { volume = it }, label = { Text("Volume") }, suffix = { Text("ml") }, singleLine = true, shape = LoomFieldShape,
                        isError = volume.isNotBlank() && vol == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = factor, onValueChange = { factor = it }, label = { Text("Counts as") }, suffix = { Text("×") }, singleLine = true, shape = LoomFieldShape,
                        isError = fac == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    "\"Counts as\" is how much of the drink counts as water, e.g. 0.8 for coffee.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)
                )
            }
        },
        confirmButton = {
            DialogActions(onCancel = onDismiss) {
                DialogButton(onClick = {
                    onDone(WaterContainer(existing?.id ?: UUID.randomUUID().toString(), name.trim(), icon, vol ?: return@DialogButton, fac ?: return@DialogButton))
                }, enabled = name.isNotBlank() && vol != null && fac != null) { Text(if (existing == null) "Add" else "Update") }
            }
        }
    )
}
