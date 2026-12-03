package com.example.loom

import com.example.loom.util.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class RecurrenceTest {
    private val wed = LocalDate.of(2026, 12, 2)

    @Test fun plainIntervals() {
        assertEquals(wed.plusDays(3), Recurrence.next(wed, "3 DAYS"))
        assertEquals(wed.plusDays(1), Recurrence.next(wed, "1 DAILY"))
        assertEquals(wed.plusWeeks(2), Recurrence.next(wed, "2 WEEKS"))
        assertEquals(wed.plusMonths(1), Recurrence.next(wed, "1 MONTHS"))
    }

    @Test fun weeklyOnChosenDays() {
        // Mon, Wed, Fri: Wednesday -> Friday -> next Monday
        assertEquals(LocalDate.of(2026, 12, 4), Recurrence.next(wed, "1 WEEKS 1,3,5"))
        assertEquals(LocalDate.of(2026, 12, 7), Recurrence.next(LocalDate.of(2026, 12, 4), "1 WEEKS 1,3,5"))
        // Every 2 weeks on Monday, from a Wednesday: Monday two weeks on
        assertEquals(LocalDate.of(2026, 12, 14), Recurrence.next(wed, "2 WEEKS 1"))
    }
}
