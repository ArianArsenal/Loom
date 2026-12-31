package com.example.loom.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.loom.data.local.preferences.UserPreferences
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import java.time.ZoneId

enum class ReminderKind(val channelId: String, val channelName: String, val notificationId: Int) {
    WATER("reminder_water", "Water reminders", 2001),
    SUPPLEMENTS("reminder_supplements", "Supplement reminders", 2002),
    SKINCARE("reminder_skincare", "Skincare reminders", 2003),
    TASKS("reminder_tasks", "Task deadlines", 2004),
    FASTING("reminder_fasting", "Fasting", 2005),
    RECAP("reminder_recap", "Daily recap", 2006),
    HABITS("reminder_habits", "Habit reminders", 2007),
    BIRTHDAYS("reminder_birthdays", "Birthdays", 2008),
    /** A task's own reminder (its due time, set in the task) */
    TASK_DUE("reminder_task_due", "Task reminders", 2009)
}

/**
 * One alarm per reminder kind, always armed for that kind's next occurrence. Each firing re-arms
 * the next one, so a reminder that isn't needed (goal met, already logged) is simply skipped.
 * Exact alarms are used when the user allowed them, otherwise inexact (may be a few minutes late).
 */
object ReminderScheduler {

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        ReminderKind.entries.forEach { kind ->
            nm.createNotificationChannel(NotificationChannel(kind.channelId, kind.channelName, NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    suspend fun rescheduleAll(context: Context, userPreferences: UserPreferences) {
        val s = ReminderSettings.load(context)
        val now = LocalDateTime.now()

        schedule(context, ReminderKind.WATER, if (s.waterEnabled) nextOccurrence(now, s.waterTimes()) else null)

        schedule(context, ReminderKind.SUPPLEMENTS, if (s.supplementsEnabled) {
            nextOccurrence(now, ReminderSettings.SUPPLEMENT_SLOTS.mapNotNull { s.timeForTimeOfUse(it) }.distinct())
        } else null)

        schedule(context, ReminderKind.SKINCARE, if (s.skincareEnabled) {
            nextOccurrence(now, listOf(s.skincareAmHour to s.skincareAmMinute, s.skincarePmHour to s.skincarePmMinute))
        } else null)

        schedule(context, ReminderKind.TASKS, if (s.tasksEnabled) nextOccurrence(now, listOf(s.tasksHour to s.tasksMinute)) else null)

        schedule(context, ReminderKind.RECAP, if (s.recapEnabled) nextOccurrence(now, listOf(s.recapHour to s.recapMinute)) else null)

        schedule(context, ReminderKind.HABITS, if (s.habitsEnabled) nextOccurrence(now, listOf(s.habitsHour to s.habitsMinute)) else null)

        schedule(context, ReminderKind.BIRTHDAYS, if (s.birthdaysEnabled) nextOccurrence(now, listOf(s.birthdaysHour to s.birthdaysMinute)) else null)

        val fastingEnd = if (s.fastingEnabled && userPreferences.isFastingFlow.first()) {
            val start = userPreferences.fastingStartTimeFlow.first()
            val goalHours = userPreferences.fastingGoalHoursFlow.first()
            (start + goalHours * 3_600_000L).takeIf { start > 0 && it > System.currentTimeMillis() }
        } else null
        schedule(context, ReminderKind.FASTING, fastingEnd)

        // Tasks with their own reminder: armed for the next one not shown yet
        schedule(context, ReminderKind.TASK_DUE, runCatching { nextTaskReminder(context) }.getOrNull())
    }

    private suspend fun nextTaskReminder(context: Context): Long? {
        val reminders = com.example.loom.data.tasks.TaskExtras.reminders(context)
        if (reminders.isEmpty()) return null
        val dao = dagger.hilt.android.EntryPointAccessors.fromApplication(context.applicationContext, ReminderReceiver.ReminderEntryPoint::class.java).trackerDao()
        val now = System.currentTimeMillis()
        return dao.getAllTasks().first().filter { !it.isCompleted }.mapNotNull { t ->
            val r = reminders[t.id.toString()] ?: return@mapNotNull null
            com.example.loom.data.tasks.TaskExtras.remindAt(t, r)?.takeIf { it > now - 60_000 && !com.example.loom.data.tasks.TaskExtras.wasShown(context, com.example.loom.data.tasks.TaskExtras.shownKey(t, r)) }
        }.minOrNull()?.coerceAtLeast(now + 1_000)
    }

    /** Next time today or tomorrow matching one of [times] (hour, minute), strictly after [now]. */
    private fun nextOccurrence(now: LocalDateTime, times: List<Pair<Int, Int>>): Long? {
        val candidates = times.filter { (h, m) -> h in 0..23 && m in 0..59 }.flatMap { (h, m) ->
            val today = now.toLocalDate().atTime(h, m)
            listOf(today, today.plusDays(1))
        }.filter { it.isAfter(now) }
        return candidates.minOrNull()?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
    }

    private fun schedule(context: Context, kind: ReminderKind, triggerAtMillis: Long?) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = firePendingIntent(context, kind)
        if (triggerAtMillis == null) {
            am.cancel(pi)
            return
        }
        try {
            if (canScheduleExact(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (_: SecurityException) {
            // Exact-alarm permission revoked between the check and the call
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun firePendingIntent(context: Context, kind: ReminderKind): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_FIRE)
            .putExtra(ReminderReceiver.EXTRA_KIND, kind.name)
        return PendingIntent.getBroadcast(context, kind.ordinal, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
