package com.example.loom.ui.home.components

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import java.util.Calendar
import java.util.Locale

@Composable
fun GaplessProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val trackColor = color.copy(alpha = 0.2f)
    Box(modifier = modifier.clip(RoundedCornerShape(50)).background(trackColor)) {
        Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(color))
    }
}

fun getRemainingDaysText(targetDate: String): String? {
    if (targetDate.isBlank()) return null
    return try {
        // Calendar-day difference: millisecond math was off by one across DST changes
        val days = java.time.temporal.ChronoUnit.DAYS.between(
            com.example.loom.util.DateUtils.getLogicalToday(),
            java.time.LocalDate.parse(targetDate)
        )
        when {
            days < 0 -> "${-days}d overdue"
            days == 0L -> "Today"
            else -> "${days}d left"
        }
    } catch (_: Exception) { null } // --- FIX: Removed unused 'e' parameter ---
}

/** Card colour that stands out from the background, including AMOLED mode where surface is pure black. */
@Composable
fun homeCardColor(): Color = MaterialTheme.colorScheme.let { if (it.surface == it.background) it.surfaceContainerHigh else it.surface }

/** Shared frame for every Home card: same shape, padding, title style and header action. */
@Composable
fun HomeCard(
    title: String,
    modifier: Modifier = Modifier,
    titleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    leading: (@Composable () -> Unit)? = null,
    action: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = homeCardColor())
    ) {
        Column(modifier = Modifier.padding(20.dp).fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                leading?.invoke()
                Text(
                    title, style = MaterialTheme.typography.titleMedium,
                    color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                action?.invoke(this)
            }
            content()
        }
    }
}

/** The one button style used by Home cards: filled sage, 12 dp corners. */
@Composable
fun HomeCardAction(text: String, onClick: () -> Unit) = HomeCardAction(text, enabled = true, onClick = onClick)

@Composable
fun HomeCardAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

// --- One format for every popup on Home: bold title, Cancel as text, filled confirm on the right ---

val LoomFieldShape = RoundedCornerShape(12.dp)

@Composable
fun DialogTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
}

/** Filled confirm button of a dialog; red when it deletes something. */
@Composable
fun DialogButton(onClick: () -> Unit, enabled: Boolean = true, destructive: Boolean = false, content: @Composable RowScope.() -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(12.dp),
        colors = if (destructive) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
        else ButtonDefaults.buttonColors(),
        content = content
    )
}

/** Bottom row for editors: optional red "Delete" on the left, Cancel and the confirm button on the right. */
@Composable
fun DialogActions(onCancel: () -> Unit, onDelete: (() -> Unit)? = null, deleteText: String = "Delete", confirm: @Composable () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onDelete != null) {
            TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(deleteText) }
        }
        Spacer(modifier = Modifier.weight(1f))
        TextButton(onClick = onCancel) { Text("Cancel") }
        Spacer(modifier = Modifier.width(8.dp))
        confirm()
    }
}

/** Macro colours shared by the Nutrition card, meal details and the Log Meal preview. */
object MacroColors {
    val carbs = Color(0xFFFFA726)
    val fats = Color(0xFFE57373)
}

@Composable
fun proteinColor(): Color = MaterialTheme.colorScheme.primary

/** Short clock time in the device's style (e.g. 14:05 or 2:05 PM). */
/**
 * A short date for a stored yyyy-MM-dd: "Dec 5" (with the year when it isn't this year), or with the
 * Persian calendar "۱۴ آذر" kept in its own right-to-left run so it reads correctly inside English text.
 */
fun shortDateLabel(dateId: String, jalali: Boolean = com.example.loom.util.DateUtils.jalali): String {
    val date = runCatching { java.time.LocalDate.parse(dateId) }.getOrNull() ?: return dateId
    val thisYear = date.year == java.time.LocalDate.now().year
    if (!jalali) return date.format(DateTimeFormatter.ofPattern(if (thisYear) "MMM d" else "MMM d, yyyy", Locale.getDefault()))
    val j = com.example.loom.util.Jalali.fromGregorian(date)
    val text = "${j.day} ${com.example.loom.util.Jalali.monthNames[j.month - 1]}" + if (thisYear) "" else " ${j.year}"
    return "\u2067" + com.example.loom.util.Jalali.persianDigits(text) + "\u2069"
}

fun formatClock(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

/**
 * "Friday, 4 December", or with the Jalali calendar a fully Persian date ("جمعه ۱۳ آذر ۱۴۰۵").
 * Mixing English words, Latin digits and a Persian month made the line render out of order.
 */
fun homeDateLabel(date: java.time.LocalDate, jalali: Boolean): String {
    if (!jalali) {
        val weekday = date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault())
        return "$weekday, " + date.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault()))
    }
    val j = com.example.loom.util.Jalali.fromGregorian(date)
    return com.example.loom.util.Jalali.persianDigits("${persianWeekday(date.dayOfWeek)} ${j.day} ${com.example.loom.util.Jalali.monthNames[j.month - 1]} ${j.year}")
}

fun persianWeekday(day: java.time.DayOfWeek): String = when (day) {
    java.time.DayOfWeek.SATURDAY -> "شنبه"
    java.time.DayOfWeek.SUNDAY -> "یکشنبه"
    java.time.DayOfWeek.MONDAY -> "دوشنبه"
    java.time.DayOfWeek.TUESDAY -> "سه‌شنبه"
    java.time.DayOfWeek.WEDNESDAY -> "چهارشنبه"
    java.time.DayOfWeek.THURSDAY -> "پنجشنبه"
    java.time.DayOfWeek.FRIDAY -> "جمعه"
}

/** One-letter weekday for compact strips (ش ی د س چ پ ج). */
fun persianWeekdayLetter(day: java.time.DayOfWeek): String = when (day) {
    java.time.DayOfWeek.SATURDAY -> "ش"
    java.time.DayOfWeek.SUNDAY -> "ی"
    java.time.DayOfWeek.MONDAY -> "د"
    java.time.DayOfWeek.TUESDAY -> "س"
    java.time.DayOfWeek.WEDNESDAY -> "چ"
    java.time.DayOfWeek.THURSDAY -> "پ"
    java.time.DayOfWeek.FRIDAY -> "ج"
}

/** Selected chips are filled sage everywhere on Home (task editor, habit editor, servings). */
@Composable
fun loomChipColors() = androidx.compose.material3.FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primary,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
    selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimary
)

/** Undo / message bar in the app's colours (dark card, sage action). */
@Composable
fun LoomSnackbarHost(state: androidx.compose.material3.SnackbarHostState) {
    androidx.compose.material3.SnackbarHost(state) { data ->
        androidx.compose.material3.Snackbar(
            snackbarData = data, shape = RoundedCornerShape(12.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
            actionColor = MaterialTheme.colorScheme.primary,
            dismissActionContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
