package com.example.loom.ui.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.data.local.entity.Habit
import com.example.loom.data.local.entity.Task

/** Home card: today's habits by time of day, tap to tick. */
@Composable
fun HabitsCard(viewModel: HabitsViewModel, onOpenHabits: () -> Unit) {
    val today by viewModel.todayHabits.collectAsStateWithLifecycle()

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(20.dp).fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Habits", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onOpenHabits) { Text(if (today.isEmpty()) "+ Add habits" else "Manage") }
            }

            if (today.isEmpty()) {
                Text("Build your daily routine: add habits like reading, stretching or sleeping on time.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }

            val done = today.count { it.done }
            Text("$done of ${today.size} done today", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { done.toFloat() / today.size },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50))
            )
            Spacer(Modifier.height(12.dp))

            Habit.TIMES.forEach { time ->
                val group = today.filter { it.habit.timeOfDay == time || (time == Habit.TIME_ANYTIME && it.habit.timeOfDay !in Habit.TIMES) }
                if (group.isNotEmpty()) {
                    Text(time, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                    group.forEach { h ->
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

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(20.dp).fillMaxWidth()) {
            Text("Today", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (items.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Nothing planned yet. Habits, due tasks, supplements and skincare routines show up here.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            val doneCount = items.count { it.done }
            Text("$doneCount of ${items.size} done", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            DaySlot.entries.forEach { slot ->
                val slotItems = items.filter { it.slot == slot }
                if (slotItems.isNotEmpty()) {
                    Text(slot.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                    slotItems.forEach { item ->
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
            .then(if (enabled) Modifier.clickable(onClick = onToggle) else Modifier)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) { Text(emoji, fontSize = 17.sp) }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(textDecoration = if (done) TextDecoration.LineThrough else null),
                color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        if (trailing.isNotBlank()) Text(trailing, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 8.dp))
        if (enabled) {
            Icon(
                if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (done) "Done" else "Not done",
                tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
