package com.example.loom.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.example.loom.reminders.ReminderKind
import com.example.loom.reminders.ReminderScheduler
import com.example.loom.reminders.ReminderSettings
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.HomeCard
import com.example.loom.ui.home.components.loomChipColors

/** One editable reminder time: how to read it from the settings and how to change it. */
private class TimeSlot(val key: String, val label: String?, val get: (ReminderSettings) -> Pair<Int, Int>, val set: (ReminderSettings, Int, Int) -> ReminderSettings)

private val TIME_SLOTS = listOf(
    TimeSlot("recap", null, { it.recapHour to it.recapMinute }) { s, h, m -> s.copy(recapHour = h, recapMinute = m) },
    TimeSlot("waterStart", "From", { it.waterStartHour to it.waterStartMinute }) { s, h, m -> s.copy(waterStartHour = h, waterStartMinute = m) },
    TimeSlot("waterEnd", "to", { it.waterEndHour to it.waterEndMinute }) { s, h, m -> s.copy(waterEndHour = h, waterEndMinute = m) },
    TimeSlot("morning", "Morning", { it.morningHour to it.morningMinute }) { s, h, m -> s.copy(morningHour = h, morningMinute = m) },
    TimeSlot("afternoon", "Afternoon", { it.afternoonHour to it.afternoonMinute }) { s, h, m -> s.copy(afternoonHour = h, afternoonMinute = m) },
    TimeSlot("evening", "Evening", { it.eveningHour to it.eveningMinute }) { s, h, m -> s.copy(eveningHour = h, eveningMinute = m) },
    TimeSlot("beforeBed", "Before bed", { it.beforeBedHour to it.beforeBedMinute }) { s, h, m -> s.copy(beforeBedHour = h, beforeBedMinute = m) },
    TimeSlot("skinAm", "AM", { it.skincareAmHour to it.skincareAmMinute }) { s, h, m -> s.copy(skincareAmHour = h, skincareAmMinute = m) },
    TimeSlot("skinPm", "PM", { it.skincarePmHour to it.skincarePmMinute }) { s, h, m -> s.copy(skincarePmHour = h, skincarePmMinute = m) },
    TimeSlot("tasks", null, { it.tasksHour to it.tasksMinute }) { s, h, m -> s.copy(tasksHour = h, tasksMinute = m) },
    TimeSlot("habits", null, { it.habitsHour to it.habitsMinute }) { s, h, m -> s.copy(habitsHour = h, habitsMinute = m) },
    TimeSlot("birthdays", null, { it.birthdaysHour to it.birthdaysMinute }) { s, h, m -> s.copy(birthdaysHour = h, birthdaysMinute = m) }
).associateBy { it.key }

/** Settings card for configurable reminders. [onChanged] re-arms the alarms after each edit. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ReminderSettingsSection(reloadKey: Int, onChanged: () -> Unit, onTest: ((ReminderKind) -> Unit)? = null) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(ReminderSettings.load(context)) }
    var canExact by remember { mutableStateOf(ReminderScheduler.canScheduleExact(context)) }
    var notificationsOn by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    var waterError by rememberSaveable { mutableStateOf(false) }

    // After an import or erase the stored settings changed under us: reload instead of saving a stale copy
    LaunchedEffect(reloadKey) { settings = ReminderSettings.load(context) }

    OnResume {
        settings = ReminderSettings.load(context)
        notificationsOn = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val exactNow = ReminderScheduler.canScheduleExact(context)
        if (exactNow && !canExact) onChanged() // just granted: re-arm the alarms as exact ones
        canExact = exactNow
    }

    fun update(transform: (ReminderSettings) -> ReminderSettings) {
        settings = transform(ReminderSettings.load(context))
        ReminderSettings.save(context, settings)
        onChanged()
    }

    var editingKey by rememberSaveable { mutableStateOf<String?>(null) }

    @Composable
    fun Time(key: String) {
        val slot = TIME_SLOTS.getValue(key)
        val (h, m) = slot.get(settings)
        AssistChip(onClick = { editingKey = key }, label = { Text(listOfNotNull(slot.label, "%02d:%02d".format(h, m)).joinToString(" ")) })
    }

    HomeCard(title = "Reminders") {
        Spacer(Modifier.height(4.dp))
        if (!notificationsOn) {
            Banner(Icons.Default.NotificationsOff, "Notifications are off", "Reminders can't appear until notifications are allowed for Loom.", "Allow") {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }
        }
        if (!canExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Banner(Icons.Default.Alarm, "Allow exact timing", "Without it, Android may deliver reminders several minutes late.", "Allow") {
                context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
            }
        }

        ReminderRow("Daily recap", "Evening nudge to log your day", settings.recapEnabled, { on -> update { it.copy(recapEnabled = on) } },
            onTest = onTest?.let { { it(ReminderKind.RECAP) } }) { Time("recap") }
        ReminderRow("Water", "Every ${settings.waterIntervalHours} h, skipped once your goal is met", settings.waterEnabled, { on -> update { it.copy(waterEnabled = on) } },
            onTest = onTest?.let { { it(ReminderKind.WATER) } }) {
            Time("waterStart")
            Time("waterEnd")
            listOf(1, 2, 3).forEach { n ->
                FilterChip(selected = settings.waterIntervalHours == n, onClick = { update { it.copy(waterIntervalHours = n) } }, label = { Text("every ${n}h") }, colors = loomChipColors())
            }
            if (waterError) {
                Text("The end time must be later than the start time.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth())
            }
        }
        ReminderRow("Supplements", "At each item's time of use, if not taken yet", settings.supplementsEnabled, { on -> update { it.copy(supplementsEnabled = on) } },
            onTest = onTest?.let { { it(ReminderKind.SUPPLEMENTS) } }) {
            Time("morning"); Time("afternoon"); Time("evening"); Time("beforeBed")
        }
        ReminderRow("Skincare", "Morning and evening, if the routine isn't logged", settings.skincareEnabled, { on -> update { it.copy(skincareEnabled = on) } },
            onTest = onTest?.let { { it(ReminderKind.SKINCARE) } }) {
            Time("skinAm"); Time("skinPm")
        }
        ReminderRow("Task deadlines", "Tasks due today and overdue", settings.tasksEnabled, { on -> update { it.copy(tasksEnabled = on) } },
            onTest = onTest?.let { { it(ReminderKind.TASKS) } }) { Time("tasks") }
        ReminderRow("Habits", "Evening nudge if habits are still unticked", settings.habitsEnabled, { on -> update { it.copy(habitsEnabled = on) } },
            onTest = onTest?.let { { it(ReminderKind.HABITS) } }) { Time("habits") }
        ReminderRow("Birthdays", "On the day, and earlier when set for a person", settings.birthdaysEnabled, { on -> update { it.copy(birthdaysEnabled = on) } },
            onTest = onTest?.let { { it(ReminderKind.BIRTHDAYS) } }) { Time("birthdays") }
        ReminderRow("Fasting", "When your fasting goal is reached", settings.fastingEnabled, { on -> update { it.copy(fastingEnabled = on) } },
            onTest = onTest?.let { { it(ReminderKind.FASTING) } }, divider = false)
    }

    editingKey?.let { key ->
        val slot = TIME_SLOTS.getValue(key)
        val (h, m) = slot.get(settings)
        val state = rememberTimePickerState(initialHour = h, initialMinute = m, is24Hour = android.text.format.DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = { editingKey = null },
            title = { DialogTitle("Reminder time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                DialogButton(onClick = {
                    val next = slot.set(ReminderSettings.load(context), state.hour, state.minute)
                    if (key.startsWith("water") && !next.waterRangeValid) {
                        waterError = true // not saved: the water window would be empty
                    } else {
                        if (key.startsWith("water")) waterError = false
                        update { next }
                    }
                    editingKey = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { editingKey = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun Banner(icon: ImageVector, title: String, text: String, action: String, onAction: () -> Unit) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onTest: (() -> Unit)? = null,
    divider: Boolean = true,
    options: (@Composable FlowRowScope.() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        // The whole row toggles the switch (and is announced as one switch with its name)
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .toggleable(value = enabled, role = Role.Switch, onValueChange = onToggle)
                .heightIn(min = 56.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = enabled, onCheckedChange = null)
        }
        if (enabled && (options != null || onTest != null)) {
            FlowRow(
                modifier = Modifier.padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.Center
            ) {
                options?.invoke(this)
                if (onTest != null) TextButton(onClick = onTest) { Text("Send test") }
            }
        }
    }
    if (divider) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
}
