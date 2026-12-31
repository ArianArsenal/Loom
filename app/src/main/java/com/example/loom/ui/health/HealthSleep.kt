package com.example.loom.ui.health

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.ui.home.components.DialogActions
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.HomeCard
import com.example.loom.ui.home.components.HomeCardAction
import com.example.loom.ui.home.components.MacroColors
import java.util.Locale
import kotlin.math.roundToInt

private val RATING_WORDS = listOf("", "Poor", "Fair", "Okay", "Good", "Great")
private fun hoursText(h: Float) = String.format(Locale.US, "%.1f", h).removeSuffix(".0") + " h"

@Composable
fun SleepRecoveryCard(viewModel: HealthViewModel) {
    val todayRecord by viewModel.todayRecord.collectAsStateWithLifecycle()
    val trends by viewModel.trends.collectAsStateWithLifecycle()
    val messenger = LocalHealthMessenger.current
    val hours = todayRecord?.sleepHours ?: 0f
    val rating = todayRecord?.sleepRating ?: 0
    var showDialog by rememberSaveable { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current
    val today = com.example.loom.util.DateUtils.getTodayDateId()
    var timesVersion by remember { mutableIntStateOf(0) }
    val times = remember(timesVersion) { SleepTimes.all(context) }
    if (showDialog) SleepDialog(hours, rating, times[today], onSave = { h, r, t -> viewModel.logSleep(h, r); SleepTimes.set(context, today, t); timesVersion++; showDialog = false }, onDismiss = { showDialog = false })

    HomeCard(title = "Sleep", action = { HomeCardAction(if (hours > 0f) "Edit" else "+ Log") { showDialog = true } }) {
        Spacer(Modifier.height(8.dp))
        if (hours > 0f) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
                    Text(hoursText(hours), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    if (rating > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { contentDescription = "Rated $rating of 5, ${RATING_WORDS[rating]}" }) {
                            (1..5).forEach { star -> Icon(Icons.Default.Star, contentDescription = null, tint = if (star <= rating) MacroColors.carbs else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f), modifier = Modifier.size(18.dp)) }
                            Spacer(Modifier.width(6.dp))
                            Text(RATING_WORDS[rating], style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                IconButton(onClick = {
                    val day = com.example.loom.util.DateUtils.getTodayDateId()
                    viewModel.logSleep(0f, 0)
                    messenger.show("Removed last night's sleep") { viewModel.logSleep(hours, rating, day) }
                }) { Icon(Icons.Default.Close, contentDescription = "Remove sleep log", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        } else {
            Text("How did you sleep last night?", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        times[today]?.let { (bed, wake) -> Text("Bed $bed · up $wake", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        // How regular bedtime is over the last 7 nights with times (as on the laptop)
        SleepTimes.spread(times, java.time.LocalDate.parse(today))?.let { m ->
            Text("Bedtime varies by about $m min", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trends.sleep.takeIf { trends.days >= 7 }?.let { series ->
            val week = series.points.takeLast(7).mapNotNull { it.value }
            if (week.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("7-day average ${hoursText(week.average().toFloat())} (${week.size} night${if (week.size == 1) "" else "s"} logged)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun SleepDialog(loggedHours: Float, loggedRating: Int, loggedTimes: Pair<String, String>?, onSave: (Float, Int, Pair<String, String>?) -> Unit, onDismiss: () -> Unit) {
    var bed by rememberSaveable { mutableStateOf(loggedTimes?.first ?: "") }
    var wake by rememberSaveable { mutableStateOf(loggedTimes?.second ?: "") }
    var picking by remember { mutableStateOf<String?>(null) } // "bed" or "wake"
    // Picker steps are half hours from 1 to 16; an older odd value snaps to the nearest one
    val steps = remember { (2..32).map { it / 2f } }
    var hours by rememberSaveable { mutableFloatStateOf(if (loggedHours > 0f) ((loggedHours * 2).roundToInt() / 2f).coerceIn(1f, 16f) else 7.5f) }
    var rating by rememberSaveable { mutableIntStateOf(if (loggedRating > 0) loggedRating else 3) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (steps.indexOf(hours) - 2).coerceAtLeast(0))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("Last night's sleep") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(hoursText(hours), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                LazyRow(state = listState, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(steps, key = { it }) { h ->
                        val selected = h == hours
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).selectable(selected = selected, role = Role.RadioButton, onClick = { hours = h })
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp).padding(8.dp)
                        ) {
                            Text(
                                hoursText(h).removeSuffix(" h"),
                                style = if (selected) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                            Box(Modifier.size(6.dp).clip(CircleShape).background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent))
                        }
                    }
                }
                Text("How rested do you feel?", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.padding(top = 4.dp)) {
                    (1..5).forEach { star ->
                        IconButton(onClick = { rating = star }, modifier = Modifier.semantics { contentDescription = "$star of 5, ${RATING_WORDS[star]}" }) {
                            Icon(if (star <= rating) Icons.Default.Star else Icons.Outlined.StarOutline, contentDescription = null, tint = if (star <= rating) MacroColors.carbs else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                        }
                    }
                }
                Text(RATING_WORDS[rating], style = MaterialTheme.typography.labelLarge)
                // Bedtime and wake time fill in the hours (as on the laptop)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                    AssistChip(onClick = { picking = "bed" }, label = { Text(if (bed.isBlank()) "Bedtime" else "Bed $bed") })
                    AssistChip(onClick = { picking = "wake" }, label = { Text(if (wake.isBlank()) "Wake time" else "Up $wake") })
                }
            }
        },
        confirmButton = { DialogActions(onCancel = onDismiss) { DialogButton(onClick = { onSave(hours, rating, if (bed.isNotBlank() && wake.isNotBlank()) bed to wake else null) }) { Text("Save") } } }
    )
    picking?.let { which ->
        val start = (if (which == "bed") bed.ifBlank { "23:00" } else wake.ifBlank { "07:00" }).split(":").map { it.toIntOrNull() ?: 0 }
        val state = rememberTimePickerState(initialHour = start[0], initialMinute = start.getOrElse(1) { 0 }, is24Hour = true)
        AlertDialog(
            onDismissRequest = { picking = null },
            text = { TimePicker(state = state) },
            confirmButton = { TextButton(onClick = {
                val t = "%02d:%02d".format(state.hour, state.minute)
                if (which == "bed") bed = t else wake = t
                if (bed.isNotBlank() && wake.isNotBlank()) SleepTimes.hoursBetween(bed, wake)?.let { hours = it }
                picking = null
            }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { if (which == "bed") bed = "" else wake = ""; picking = null }) { Text("Clear") } }
        )
    }
}

/** Bedtime and wake time by day (this phone's own, as on the laptop where they're laptop-only) */
object SleepTimes {
    private fun store(c: android.content.Context) = c.getSharedPreferences("sleep_times", android.content.Context.MODE_PRIVATE)
    fun all(c: android.content.Context): Map<String, Pair<String, String>> =
        store(c).all.mapNotNull { (k, v) -> (v as? String)?.split("|")?.takeIf { it.size == 2 }?.let { k to (it[0] to it[1]) } }.toMap()
    fun set(c: android.content.Context, day: String, t: Pair<String, String>?) =
        store(c).edit().apply { if (t == null) remove(day) else putString(day, t.first + "|" + t.second) }.apply()
    private fun minutes(t: String) = t.split(":").let { (it[0].toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
    /** Half hours between bedtime and wake time (1–16) */
    fun hoursBetween(bed: String, wake: String): Float? {
        val span = (minutes(wake) - minutes(bed) + 1440) % 1440
        return ((span / 60f) * 2).roundToInt().div(2f).coerceIn(1f, 16f).takeIf { span > 0 }
    }
    /** How far bedtimes wander over the last 7 nights with times (minutes; null with fewer than 3) */
    fun spread(times: Map<String, Pair<String, String>>, today: java.time.LocalDate): Int? {
        val beds = (0L..6L).mapNotNull { times[today.minusDays(it).toString()]?.first }.map { ((minutes(it) + 720) % 1440) - 720 }
        if (beds.size < 3) return null
        val avg = beds.average()
        return kotlin.math.sqrt(beds.sumOf { (it - avg) * (it - avg) } / beds.size).roundToInt()
    }
}
