package com.example.loom

import com.example.loom.reminders.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class ReminderSettingsTest {
    @Test fun waterTimesKeepMinutes() {
        val s = ReminderSettings(waterStartHour = 8, waterStartMinute = 30, waterEndHour = 14, waterEndMinute = 0, waterIntervalHours = 2)
        assertEquals(listOf(8 to 30, 10 to 30, 12 to 30), s.waterTimes())
        assertTrue(s.waterRangeValid)
        assertFalse(s.copy(waterEndHour = 8, waterEndMinute = 0).waterRangeValid)
    }

    @Test fun supplementSlotIsTheLatestWithinAnHour() {
        val s = ReminderSettings(morningHour = 8, morningMinute = 30)
        assertEquals("Morning", s.supplementSlotAt(LocalTime.of(8, 31)))
        assertNull(s.supplementSlotAt(LocalTime.of(10, 0)))
    }

    @Test fun skincareMorningOrEvening() {
        val s = ReminderSettings(skincareAmHour = 7, skincareAmMinute = 45, skincarePmHour = 22)
        assertTrue(s.isSkincareMorningAt(LocalTime.of(7, 46)))
        assertFalse(s.isSkincareMorningAt(LocalTime.of(22, 1)))
    }
}
