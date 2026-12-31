package com.example.loom.ui.habits

import java.util.Locale
import java.time.format.TextStyle
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import com.example.loom.util.Jalali
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.data.local.entity.Habit
import com.example.loom.data.local.entity.Task
import com.example.loom.ui.home.components.HomeCard
import com.example.loom.ui.home.components.HomeCardAction
import kotlinx.coroutines.delay
import java.time.LocalTime

/** Home card: today's habits by time of day, tap to tick. */
@Composable
fun HabitsCard(viewModel: HabitsViewModel, onOpenHabits: () -> Unit) {
    val today by viewModel.todayHabits.collectAsStateWithLifecycle()

    HomeCard(title = "Habits", action = { HomeCardAction(if (today.isEmpty()) "+ Add Habit" else "Manage", onOpenHabits) }) {
        if (today.isEmpty()) {
            Text("Build your daily routine: add habits like reading, stretching or sleeping on time.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@HomeCard
        }

        val done = today.count { it.done }
        ProgressLine(done, today.size, "done today")

        Habit.TIMES.forEach { time ->
            val group = today.filter { it.habit.timeOfDay == time || (time == Habit.TIME_ANYTIME && it.habit.timeOfDay !in Habit.TIMES) }
            if (group.isNotEmpty()) {
                Text(time, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                group.forEach { h ->
                    key(h.habit.id) {
                        CheckRow(emoji = h.habit.emoji, title = h.habit.name, trailing = if (h.streak.current > 0) "🔥 ${h.streak.current}" else "", done = h.done) {
                            viewModel.toggleHabit(h.habit.id)
                        }
                    }
                }
            }
        }
    }
}

/** Home card: one ordered list of everything for today, from morning to night. */
@Composable
fun TodayTimelineCard(viewModel: HabitsViewModel, onToggleTask: (Task) -> Unit) {
    val items by viewModel.timeline.collectAsStateWithLifecycle()
    val hour by produceState(LocalTime.now().hour) { while (true) { delay(60_000); value = LocalTime.now().hour } }
    val currentSlot = slotForHour(hour)
    // Finished parts of the day fold away; these are the ones the user opened again
    var reopened by rememberSaveable { mutableStateOf(listOf<String>()) }

    HomeCard(title = "Today") {
        if (items.isEmpty()) {
            Text("Nothing planned yet. Habits, due tasks, supplements and skincare routines show up here.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@HomeCard
        }
        ProgressLine(items.count { it.done }, items.size, "done")

        DaySlot.entries.forEach { slot ->
            val slotItems = items.filter { it.slot == slot }
            if (slotItems.isEmpty()) return@forEach
            val isNow = slot == currentSlot
            val allDone = slotItems.all { it.done }
            // Only parts of the day that are already over fold away ("Anytime" never does)
            val canFold = allDone && slot != DaySlot.ANYTIME && slot.ordinal < currentSlot.ordinal
            val folded = canFold && slot.name !in reopened

            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .then(if (canFold) Modifier.clickable { reopened = if (slot.name in reopened) reopened - slot.name else reopened + slot.name } else Modifier)
                    .padding(top = 10.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isNow) "${slot.label} · now" else slot.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isNow) FontWeight.Bold else null,
                    color = if (isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (allDone) Text("✓ all ${slotItems.size} done", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (!folded) {
                slotItems.forEach { item ->
                    key(item.key) {
                        CheckRow(
                            emoji = item.emoji, title = item.title, subtitle = item.subtitle, done = item.done,
                            enabled = item.action != TimelineAction.None
                        ) { viewModel.perform(item.action, onToggleTask) }
                    }
                }
            }
        }
    }
}

/** Which part of the day an hour belongs to ("Anytime" is never the current part). */
private fun slotForHour(hour: Int) = when (hour) {
    in 4..11 -> DaySlot.MORNING
    in 12..16 -> DaySlot.AFTERNOON
    else -> DaySlot.EVENING
}

@Composable
private fun ProgressLine(done: Int, total: Int, label: String) {
    Text("$done of $total $label", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    LinearProgressIndicator(
        progress = { if (total > 0) done.toFloat() / total else 0f },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
        gapSize = 0.dp,
        drawStopIndicator = {}
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
internal fun CheckRow(
    emoji: String,
    title: String,
    subtitle: String = "",
    trailing: String = "",
    done: Boolean,
    enabled: Boolean = true,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            // Announced as a checkbox with its state; the emoji is decoration
            .then(if (enabled) Modifier.toggleable(value = done, role = Role.Checkbox, onValueChange = { onToggle() }) else Modifier)
            .heightIn(min = 48.dp)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).clearAndSetSemantics { },
            contentAlignment = Alignment.Center
        ) { com.example.loom.ui.components.LoomIcon(emoji, 19.dp) }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            val titleColor by animateColorAsState(if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, label = "checkTitle")
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(textDecoration = if (done) TextDecoration.LineThrough else null),
                color = titleColor,
                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        if (trailing.isNotBlank()) Text(trailing, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 8.dp))
        if (enabled) {
            Crossfade(targetState = done, label = "checkIcon") { isDone ->
                Icon(
                    if (isDone) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** This week at a glance: a ring per day filled by the share of habits done. Tap a day to open it in Calendar. */
@Composable
fun WeekStrip(viewModel: HabitsViewModel, jalali: Boolean, onOpenDay: (LocalDate) -> Unit) {
    val week by viewModel.week.collectAsStateWithLifecycle()
    if (week.isEmpty()) return
    val ring = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val todayBg = MaterialTheme.colorScheme.primaryContainer

    Row(modifier = Modifier.fillMaxWidth()) {
        week.forEach { d ->
            val progress = if (d.total > 0) d.done.toFloat() / d.total else 0f
            val dayNumber = if (jalali) Jalali.persianDigits(Jalali.fromGregorian(d.date).day.toString()) else d.date.dayOfMonth.toString()
            val description = (if (jalali) com.example.loom.ui.home.components.homeDateLabel(d.date, true)
                else d.date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))) +
                if (d.total > 0) ", ${d.done} of ${d.total} habits" else ""
            Column(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = "Open in Calendar") { onOpenDay(d.date) }
                    .semantics { contentDescription = description }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (jalali) com.example.loom.ui.home.components.persianWeekdayLetter(d.date.dayOfWeek) else d.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (d.isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics { }
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier.size(38.dp).clearAndSetSemantics { }.drawBehind {
                        val stroke = 3.dp.toPx()
                        val inset = Offset(stroke / 2, stroke / 2)
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        if (d.isToday) drawCircle(todayBg, radius = size.minDimension / 2 - stroke)
                        drawArc(track, 0f, 360f, false, topLeft = inset, size = arcSize, style = Stroke(stroke))
                        if (progress > 0f) drawArc(ring, -90f, 360f * progress, false, topLeft = inset, size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        dayNumber, style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (d.isToday) FontWeight.Bold else null,
                        color = if (d.isToday) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
