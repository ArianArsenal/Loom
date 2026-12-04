package com.example.loom.reminders

import android.content.Context
import androidx.core.content.edit
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.min

/**
 * User-configurable reminders. Stored in plain SharedPreferences (not DataStore) because the
 * alarm receiver reads them synchronously; included in backups via BackupManager.
 * Every time is an hour plus a minute (minutes default to 0 for settings saved by older versions).
 */
data class ReminderSettings(
    val waterEnabled: Boolean = false,
    val waterStartHour: Int = 9,
    val waterStartMinute: Int = 0,
    val waterEndHour: Int = 21,
    val waterEndMinute: Int = 0,
    val waterIntervalHours: Int = 2,

    val supplementsEnabled: Boolean = false,
    val morningHour: Int = 8,
    val morningMinute: Int = 0,
    val afternoonHour: Int = 14,
    val afternoonMinute: Int = 0,
    val eveningHour: Int = 19,
    val eveningMinute: Int = 0,
    val beforeBedHour: Int = 22,
    val beforeBedMinute: Int = 0,

    val skincareEnabled: Boolean = false,
    val skincareAmHour: Int = 8,
    val skincareAmMinute: Int = 0,
    val skincarePmHour: Int = 22,
    val skincarePmMinute: Int = 0,

    val tasksEnabled: Boolean = false,
    val tasksHour: Int = 9,
    val tasksMinute: Int = 0,

    val fastingEnabled: Boolean = false,

    val habitsEnabled: Boolean = false,
    val habitsHour: Int = 20,
    val habitsMinute: Int = 0,

    val birthdaysEnabled: Boolean = true,
    val birthdaysHour: Int = 9,
    val birthdaysMinute: Int = 0,

    val recapEnabled: Boolean = true,
    val recapHour: Int = 21,
    val recapMinute: Int = 0
) {
    /** Time for a supplement's "time of use"; null for "Anytime" (no reminder). */
    fun timeForTimeOfUse(timeOfUse: String): Pair<Int, Int>? = when (timeOfUse) {
        "Morning" -> morningHour to morningMinute
        "Afternoon" -> afternoonHour to afternoonMinute
        "Evening" -> eveningHour to eveningMinute
        "Before Bed" -> beforeBedHour to beforeBedMinute
        else -> null
    }

    /** The water window must end after it starts, otherwise no water reminder would ever fire. */
    val waterRangeValid: Boolean get() = waterEndHour * 60 + waterEndMinute > waterStartHour * 60 + waterStartMinute

    /** Water reminder times: from the start time every [waterIntervalHours] until the end time. */
    fun waterTimes(): List<Pair<Int, Int>> {
        val start = waterStartHour * 60 + waterStartMinute
        val end = waterEndHour * 60 + waterEndMinute
        if (end < start) return emptyList()
        return (start..end step waterIntervalHours.coerceAtLeast(1) * 60).map { it / 60 to it % 60 }
    }

    /** The supplement time-of-use whose reminder is due at [now]: the latest one within the past hour. */
    fun supplementSlotAt(now: LocalTime): String? {
        val nowMinutes = now.hour * 60 + now.minute
        return SUPPLEMENT_SLOTS.mapNotNull { name -> timeForTimeOfUse(name)?.let { (h, m) -> name to nowMinutes - (h * 60 + m) } }
            .filter { it.second in 0..59 }
            .minByOrNull { it.second }?.first
    }

    /** Whether [now] is closer to the morning skincare time than to the evening one. */
    fun isSkincareMorningAt(now: LocalTime): Boolean {
        val n = now.hour * 60 + now.minute
        fun distance(h: Int, m: Int): Int { val d = abs(n - (h * 60 + m)); return min(d, 24 * 60 - d) }
        return distance(skincareAmHour, skincareAmMinute) <= distance(skincarePmHour, skincarePmMinute)
    }

    companion object {
        const val PREFS_NAME = "loom_reminders"
        val SUPPLEMENT_SLOTS = listOf("Morning", "Afternoon", "Evening", "Before Bed")

        fun load(context: Context): ReminderSettings {
            val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val d = ReminderSettings()
            return ReminderSettings(
                waterEnabled = p.getBoolean("waterEnabled", d.waterEnabled),
                waterStartHour = p.getInt("waterStartHour", d.waterStartHour),
                waterStartMinute = p.getInt("waterStartMinute", d.waterStartMinute),
                waterEndHour = p.getInt("waterEndHour", d.waterEndHour),
                waterEndMinute = p.getInt("waterEndMinute", d.waterEndMinute),
                waterIntervalHours = p.getInt("waterIntervalHours", d.waterIntervalHours).coerceAtLeast(1),
                supplementsEnabled = p.getBoolean("supplementsEnabled", d.supplementsEnabled),
                morningHour = p.getInt("morningHour", d.morningHour),
                morningMinute = p.getInt("morningMinute", d.morningMinute),
                afternoonHour = p.getInt("afternoonHour", d.afternoonHour),
                afternoonMinute = p.getInt("afternoonMinute", d.afternoonMinute),
                eveningHour = p.getInt("eveningHour", d.eveningHour),
                eveningMinute = p.getInt("eveningMinute", d.eveningMinute),
                beforeBedHour = p.getInt("beforeBedHour", d.beforeBedHour),
                beforeBedMinute = p.getInt("beforeBedMinute", d.beforeBedMinute),
                skincareEnabled = p.getBoolean("skincareEnabled", d.skincareEnabled),
                skincareAmHour = p.getInt("skincareAmHour", d.skincareAmHour),
                skincareAmMinute = p.getInt("skincareAmMinute", d.skincareAmMinute),
                skincarePmHour = p.getInt("skincarePmHour", d.skincarePmHour),
                skincarePmMinute = p.getInt("skincarePmMinute", d.skincarePmMinute),
                tasksEnabled = p.getBoolean("tasksEnabled", d.tasksEnabled),
                tasksHour = p.getInt("tasksHour", d.tasksHour),
                tasksMinute = p.getInt("tasksMinute", d.tasksMinute),
                fastingEnabled = p.getBoolean("fastingEnabled", d.fastingEnabled),
                habitsEnabled = p.getBoolean("habitsEnabled", d.habitsEnabled),
                habitsHour = p.getInt("habitsHour", d.habitsHour),
                habitsMinute = p.getInt("habitsMinute", d.habitsMinute),
                birthdaysEnabled = p.getBoolean("birthdaysEnabled", d.birthdaysEnabled),
                birthdaysHour = p.getInt("birthdaysHour", d.birthdaysHour),
                birthdaysMinute = p.getInt("birthdaysMinute", d.birthdaysMinute),
                recapEnabled = p.getBoolean("recapEnabled", d.recapEnabled),
                recapHour = p.getInt("recapHour", d.recapHour),
                recapMinute = p.getInt("recapMinute", d.recapMinute)
            )
        }

        fun save(context: Context, s: ReminderSettings) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
                putBoolean("waterEnabled", s.waterEnabled)
                putInt("waterStartHour", s.waterStartHour)
                putInt("waterStartMinute", s.waterStartMinute)
                putInt("waterEndHour", s.waterEndHour)
                putInt("waterEndMinute", s.waterEndMinute)
                putInt("waterIntervalHours", s.waterIntervalHours)
                putBoolean("supplementsEnabled", s.supplementsEnabled)
                putInt("morningHour", s.morningHour)
                putInt("morningMinute", s.morningMinute)
                putInt("afternoonHour", s.afternoonHour)
                putInt("afternoonMinute", s.afternoonMinute)
                putInt("eveningHour", s.eveningHour)
                putInt("eveningMinute", s.eveningMinute)
                putInt("beforeBedHour", s.beforeBedHour)
                putInt("beforeBedMinute", s.beforeBedMinute)
                putBoolean("skincareEnabled", s.skincareEnabled)
                putInt("skincareAmHour", s.skincareAmHour)
                putInt("skincareAmMinute", s.skincareAmMinute)
                putInt("skincarePmHour", s.skincarePmHour)
                putInt("skincarePmMinute", s.skincarePmMinute)
                putBoolean("tasksEnabled", s.tasksEnabled)
                putInt("tasksHour", s.tasksHour)
                putInt("tasksMinute", s.tasksMinute)
                putBoolean("fastingEnabled", s.fastingEnabled)
                putBoolean("habitsEnabled", s.habitsEnabled)
                putInt("habitsHour", s.habitsHour)
                putInt("habitsMinute", s.habitsMinute)
                putBoolean("birthdaysEnabled", s.birthdaysEnabled)
                putInt("birthdaysHour", s.birthdaysHour)
                putInt("birthdaysMinute", s.birthdaysMinute)
                putBoolean("recapEnabled", s.recapEnabled)
                putInt("recapHour", s.recapHour)
                putInt("recapMinute", s.recapMinute)
            }
        }

        /** Erase: back to defaults. */
        fun clear(context: Context) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit { clear() }
        }
    }
}
