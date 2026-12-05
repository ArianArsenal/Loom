package com.example.loom.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * End-of-session alarm for Pomodoro timer blocks in Spaces: the countdown itself is stored in the
 * block (so it keeps going while the page is closed), this only buzzes when it ends.
 */
object FocusTimer {
    private const val CHANNEL = "focus_timer"
    private const val EXTRA_TEXT = "text"
    // Every armed timer ("endsAt|armedAt|text" by block id): to cancel ones whose block is gone and re-arm after a reboot
    private const val PREFS = "loom_focus_timers"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun schedule(context: Context, blockId: String, endsAt: Long, text: String) {
        prefs(context).edit().putString(blockId, "$endsAt|${System.currentTimeMillis()}|$text").apply()
        arm(context, blockId, endsAt, text)
    }

    private fun arm(context: Context, blockId: String, endsAt: Long, text: String) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pendingIntent(context, blockId, text)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, pi)
    }

    fun cancel(context: Context, blockId: String) {
        prefs(context).edit().remove(blockId).apply()
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context, blockId, ""))
    }

    /** Cancels armed timers whose block no longer exists or isn't running ([runningIds] = running timer blocks). */
    fun reconcile(context: Context, runningIds: Set<String>) {
        // Just started ones may not be saved yet (saves wait half a second): leave them a moment
        val recent = System.currentTimeMillis() - 10_000
        prefs(context).all.filter { (id, v) -> id !in runningIds && ((v as? String)?.split("|")?.getOrNull(1)?.toLongOrNull() ?: 0L) < recent }
            .keys.forEach { cancel(context, it) }
    }

    fun cancelAll(context: Context) {
        prefs(context).all.keys.forEach { cancel(context, it) }
    }

    /** After a reboot alarms are gone: arm the ones still in the future again. */
    fun rearm(context: Context) {
        val now = System.currentTimeMillis()
        prefs(context).all.forEach { (id, value) ->
            val parts = (value as? String)?.split("|", limit = 3)
            val endsAt = parts?.getOrNull(0)?.toLongOrNull() ?: 0L
            if (endsAt > now) arm(context, id, endsAt, parts?.getOrNull(2).orEmpty())
            else prefs(context).edit().remove(id).apply()
        }
    }

    private fun pendingIntent(context: Context, blockId: String, text: String): PendingIntent = PendingIntent.getBroadcast(
        context, 7400 + (blockId.hashCode() and 0xFFFF),
        Intent(context, FocusTimerReceiver::class.java).putExtra(EXTRA_TEXT, text),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    internal fun finished(context: Context, text: String) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Focus timer", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 150, 300)
            })
        }
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 7399, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Timer finished")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(longArrayOf(0, 300, 150, 300))
            .setAutoCancel(true)
            .setTimeoutAfter(120_000)
            .setContentIntent(open)
            .build()
        try { NotificationManagerCompat.from(context).notify(7399, notification) } catch (_: SecurityException) { /* notifications blocked */ }
    }
}

class FocusTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) =
        FocusTimer.finished(context, intent.getStringExtra("text") ?: "Your session is over")
}
