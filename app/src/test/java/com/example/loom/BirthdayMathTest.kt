package com.example.loom

import com.example.loom.data.birthdays.BirthdayMath
import com.example.loom.data.local.entity.Birthday
import com.example.loom.util.Jalali
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BirthdayMathTest {
    private val today = LocalDate.of(2026, 12, 4)

    @Test
    fun todayIsZeroDaysAndPastBirthdaysWrapToNextYear() {
        assertEquals(0, BirthdayMath.upcoming(Birthday(name = "A", month = 12, day = 4), today).daysLeft)
        val past = BirthdayMath.upcoming(Birthday(name = "B", month = 12, day = 3), today)
        assertEquals(LocalDate.of(2027, 12, 3), past.date)
        assertEquals(364, past.daysLeft)
    }

    @Test
    fun leapDayFallsOnFeb28InOtherYears() {
        val b = Birthday(name = "L", month = 2, day = 29, year = 2000)
        assertEquals(LocalDate.of(2027, 2, 28), BirthdayMath.nextOccurrence(b, today))
        assertEquals(LocalDate.of(2028, 2, 29), BirthdayMath.nextOccurrence(b, LocalDate.of(2028, 1, 1)))
        assertEquals(27, BirthdayMath.turns(b, LocalDate.of(2027, 2, 28)))
    }

    @Test
    fun jalaliBirthdaysFollowTheJalaliCalendar() {
        // 12 Azar 1405 = 3 Dec 2026; already passed on 4 Dec, so next is 12 Azar 1406
        val b = Birthday(name = "J", calendar = Birthday.JALALI, month = 9, day = 12, year = 1378)
        val next = BirthdayMath.nextOccurrence(b, today)
        assertEquals(Jalali.toGregorian(1406, 9, 12), next)
        assertEquals(28, BirthdayMath.turns(b, next))
        val soon = Birthday(name = "K", calendar = Birthday.JALALI, month = 9, day = 13)
        assertEquals(today, BirthdayMath.nextOccurrence(soon, today))
    }

    @Test
    fun esfand30MovesToTheLastDayInShortYears() {
        val b = Birthday(name = "E", calendar = Birthday.JALALI, month = 12, day = 30)
        val j = Jalali.fromGregorian(BirthdayMath.nextOccurrence(b, today))
        assertEquals(12, j.month)
        assertTrue(j.day >= 29)
    }

    @Test
    fun sortedByDaysLeftAndMonthOccurrences() {
        val list = listOf(Birthday(name = "Far", month = 6, day = 1), Birthday(name = "Near", month = 12, day = 10), Birthday(name = "Now", month = 12, day = 4))
        assertEquals(listOf("Now", "Near", "Far"), BirthdayMath.sorted(list, today).map { it.birthday.name })
        val month = BirthdayMath.occurrencesBetween(list, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
        assertEquals(setOf(LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 10)), month.keys)
        assertNull(BirthdayMath.turns(list[0], today))
    }

    @Test
    fun jalaliLabelKeepsItsOrderInsideEnglishText() {
        val label = BirthdayMath.dateLabel(Birthday(name = "J", calendar = Birthday.JALALI, month = 9, day = 12, year = 1378))
        assertTrue(label.startsWith(BirthdayMath.RTL_ISOLATE) && label.endsWith(BirthdayMath.POP_ISOLATE))
        val gregorian = BirthdayMath.dateLabel(Birthday(name = "G", month = 3, day = 12))
        assertTrue(BirthdayMath.RTL_ISOLATE !in gregorian && gregorian.startsWith("12 "))
    }

    @Test
    fun contactDatesAreParsed() {
        assertEquals(Triple(3, 12, 1999), BirthdayMath.parseContactDate("1999-03-12"))
        assertEquals(Triple(3, 12, null), BirthdayMath.parseContactDate("--03-12"))
        assertEquals(Triple(3, 12, 1999), BirthdayMath.parseContactDate("19990312"))
        assertNull(BirthdayMath.parseContactDate("13/40"))
        assertNull(BirthdayMath.parseContactDate("1999-02-30"))
    }
}
