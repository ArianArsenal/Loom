package com.example.loom.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Someone's birthday. [month]/[day] are in [calendar] (Gregorian or Jalali), so a Jalali birthday
 * moves against the Gregorian calendar each year. [year] is optional and only used for the age.
 */
@Entity(tableName = "birthdays")
data class Birthday(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val calendar: String = GREGORIAN,
    val month: Int,
    val day: Int,
    val year: Int? = null,
    val note: String = "",
    /** Extra reminder this many days before; 0 = only on the day. */
    val remindDaysBefore: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
) {
    val isJalali: Boolean get() = calendar == JALALI

    companion object {
        const val GREGORIAN = "Gregorian"
        const val JALALI = "Jalali"
    }
}
