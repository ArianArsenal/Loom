package com.example.loom.data.tasks

import android.content.Context
import com.example.loom.data.local.entity.Task
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * A due time with a reminder, and extra repeat rules, per task (as on the laptop, where they're kept on that
 * computer by task id): here they're kept on this phone. Tasks themselves only know their day and interval.
 */
object TaskExtras {
    /** "HH:MM" on the task's day ("" = 09:00); minutes before it (0 = at the time) */
    @Serializable data class Reminder(val time: String = "", val before: Int = 0)
    /** [nth] = which (1–4, 5 = last) and ISO weekday; [after] = count from when it's finished; [until] = no repeats after it */
    @Serializable data class Rule(val nth: List<Int>? = null, val after: Boolean = false, val until: String? = null) {
        val isEmpty get() = nth == null && !after && until.isNullOrBlank()
    }

    val REMIND_CHOICES = listOf(0 to "At the due time", 15 to "15 minutes before", 60 to "1 hour before", 1440 to "1 day before")

    private val json = Json { ignoreUnknownKeys = true }
    private val remSer = MapSerializer(String.serializer(), Reminder.serializer())
    private val ruleSer = MapSerializer(String.serializer(), Rule.serializer())
    private fun store(c: Context) = c.applicationContext.getSharedPreferences("task_extras", Context.MODE_PRIVATE)

    fun reminders(c: Context): Map<String, Reminder> = runCatching { json.decodeFromString(remSer, store(c).getString("reminders", "{}")!!) }.getOrDefault(emptyMap())
    fun reminderOf(c: Context, id: Int) = reminders(c)[id.toString()]
    fun setReminder(c: Context, id: Int, r: Reminder?) {
        val next = reminders(c).let { if (r == null) it - id.toString() else it + (id.toString() to r) }
        store(c).edit().putString("reminders", json.encodeToString(remSer, next)).apply()
    }
    fun rules(c: Context): Map<String, Rule> = runCatching { json.decodeFromString(ruleSer, store(c).getString("rules", "{}")!!) }.getOrDefault(emptyMap())
    fun ruleOf(c: Context, id: Int) = rules(c)[id.toString()]
    fun setRule(c: Context, id: Int, r: Rule?) {
        val next = rules(c).let { if (r == null || r.isEmpty) it - id.toString() else it + (id.toString() to r) }
        store(c).edit().putString("rules", json.encodeToString(ruleSer, next)).apply()
    }
    fun forget(c: Context, id: Int) { setReminder(c, id, null); setRule(c, id, null) }

    /** When a task is due: its day at the reminder's time */
    fun dueAt(task: Task, r: Reminder): LocalDateTime? {
        val day = runCatching { LocalDate.parse(task.targetDate) }.getOrNull() ?: return null
        val (h, m) = (r.time.ifBlank { "09:00" }).split(":").map { it.toIntOrNull() ?: 0 }.let { (it.getOrNull(0) ?: 9) to (it.getOrNull(1) ?: 0) }
        return day.atTime(h.coerceIn(0, 23), m.coerceIn(0, 59))
    }
    fun remindAt(task: Task, r: Reminder): Long? = dueAt(task, r)?.minusMinutes(r.before.toLong())?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()

    /** The nth ISO weekday of a month, 5 = the last one */
    fun nthWeekday(month: YearMonth, n: Int, iso: Int): LocalDate {
        val dow = DayOfWeek.of(iso.coerceIn(1, 7))
        return if (n >= 5) month.atEndOfMonth().with(TemporalAdjusters.previousOrSame(dow))
        else month.atDay(1).with(TemporalAdjusters.dayOfWeekInMonth(n.coerceIn(1, 4), dow))
    }

    /** The next due day with the task's rule applied (null = the repeats are over) */
    fun nextWithRule(task: Task, rule: Rule?, today: LocalDate): LocalDate? {
        val dated = runCatching { LocalDate.parse(task.targetDate) }.getOrNull()
        val from = if (rule?.after == true || dated == null) today else dated
        val next = if (rule?.nth != null && rule.nth.size == 2) {
            val parts = task.recurringInterval.trim().split(" ")
            val months = if (parts.getOrNull(1) == "MONTHS") (parts.getOrNull(0)?.toIntOrNull() ?: 1).coerceAtLeast(1) else 1
            nthWeekday(YearMonth.from(from).plusMonths(months.toLong()), rule.nth[0], rule.nth[1])
        } else com.example.loom.util.Recurrence.next(from, task.recurringInterval)
        val until = rule?.until?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return if (until != null && next.isAfter(until)) null else next
    }

    // ---- Which reminders were already shown (once each)
    fun wasShown(c: Context, key: String) = store(c).getStringSet("shown", emptySet())!!.contains(key)
    fun markShown(c: Context, key: String) {
        val now = store(c).getStringSet("shown", emptySet())!!.toMutableSet().apply { add(key) }
        // Only the latest few hundred are kept
        store(c).edit().putStringSet("shown", now.toList().takeLast(300).toSet()).apply()
    }
    fun shownKey(task: Task, r: Reminder) = "${task.id}|${task.targetDate}|${r.time}|${r.before}"
}
