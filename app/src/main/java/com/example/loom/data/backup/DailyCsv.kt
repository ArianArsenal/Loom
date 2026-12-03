package com.example.loom.data.backup

import com.example.loom.data.local.entity.DailyRecord
import java.util.Locale

/** Daily records as a spreadsheet: one row per day, oldest first, blanks for values never logged. */
object DailyCsv {
    const val HEADER = "date,calories,protein_g,carbs_g,fats_g,water_ml,sleep_h,sleep_rating,weight_kg"

    fun build(records: List<DailyRecord>): String = buildString {
        appendLine(HEADER)
        records.sortedBy { it.dateId }.forEach { r ->
            appendLine(listOf(
                r.dateId,
                r.calories.toString(), r.protein.toString(), r.carbs.toString(), r.fats.toString(),
                r.waterIntakeMl.toString(),
                r.sleepHours.takeIf { it > 0f }?.let { String.format(Locale.US, "%.1f", it) } ?: "",
                r.sleepRating.takeIf { it > 0 }?.toString() ?: "",
                r.weightLogKg.takeIf { it > 0f }?.let { String.format(Locale.US, "%.1f", it) } ?: ""
            ).joinToString(","))
        }
    }
}
