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
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Rest between sets: a countdown the Workouts card shows, plus a one-shot alarm that buzzes when it
 * ends, so it also works with the phone in a pocket or the app in the background.
 */
object RestTimer {
    private const val PREFS = "loom_rest_timer"
    private const val CHANNEL = "rest_timer"
    private const val NOTIFICATION_ID = 7301
    val CHOICES = listOf(60, 90, 120, 180)

    private val _endsAt = MutableStateFlow(0L)
    /** Wall-clock millis when the current rest ends; 0 = no rest running. */
    val endsAt: StateFlow<Long> = _endsAt.asStateFlow()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context) {
        val end = prefs(context).getLong("endsAt", 0L)
        _endsAt.value = if (end > System.currentTimeMillis()) end else 0L
    }

    fun seconds(context: Context): Int = prefs(context).getInt("seconds", 90)
    fun setSeconds(context: Context, seconds: Int) = prefs(context).edit { putInt("seconds", seconds) }

    fun start(context: Context, seconds: Int = seconds(context)) {
        val end = System.currentTimeMillis() + seconds * 1000L
        prefs(context).edit { putLong("endsAt", end) }
        _endsAt.value = end
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pendingIntent(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pi)
    }

    fun stop(context: Context) {
        prefs(context).edit { remove("endsAt") }
        _endsAt.value = 0L
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, NOTIFICATION_ID, Intent(context, RestTimerReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    internal fun finished(context: Context) {
        prefs(context).edit { remove("endsAt") }
        _endsAt.value = 0L
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Rest timer", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 150, 300)
            })
        }
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, NOTIFICATION_ID, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Rest is over")
            .setContentText("Time for your next set")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(longArrayOf(0, 300, 150, 300))
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .setContentIntent(open)
            .build()
        try { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) } catch (_: SecurityException) { /* notifications blocked */ }
    }
}

class RestTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = RestTimer.finished(context)
}
