package com.example.loom

import com.example.loom.data.birthdays.BirthdayMath
import com.example.loom.data.food.FoodRank
import com.example.loom.data.habits.HabitLinks
import com.example.loom.data.local.entity.Birthday
import com.example.loom.data.local.entity.DailyRecord
import com.example.loom.data.local.entity.DiaryNote
import com.example.loom.data.local.entity.FoodItem
import com.example.loom.data.local.entity.SkincareRoutine
import com.example.loom.data.local.entity.Task
import com.example.loom.data.tasks.TaskExtras
import com.example.loom.ui.components.LoomIcons
import com.example.loom.ui.health.SupplementItem
import com.example.loom.ui.health.WorkoutExtras
import com.example.loom.ui.notes.JournalTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Android 2.0: the features ported from the laptop behave as they do there. */
class CatchUpTest {
    private val day = LocalDate.of(2026, 12, 30) // a Wednesday

    @Test
    fun linkedHabitsFollowTheirSource() {
        val ctx = HabitLinks.Context(waterGoal = 2000, routines = emptyList(), supplements = emptyList(), date = day)
        assertEquals(false, HabitLinks.met(HabitLinks.Kind.WATER, DailyRecord(dateId = "2026-12-30", waterIntakeMl = 1500), ctx))
        assertEquals(true, HabitLinks.met(HabitLinks.Kind.WATER, DailyRecord(dateId = "2026-12-30", waterIntakeMl = 2000), ctx))
        // Nothing to judge: no pinned routines, nothing scheduled
        assertNull(HabitLinks.met(HabitLinks.Kind.SKINCARE, DailyRecord(dateId = "2026-12-30"), ctx))
        assertNull(HabitLinks.met(HabitLinks.Kind.SUPPLEMENTS, DailyRecord(dateId = "2026-12-30"), ctx))
        val routine = SkincareRoutine(id = 1, name = "AM", productsJson = "[\"Cleanser\",\"SPF\"]")
        val skin = ctx.copy(routines = listOf(routine))
        assertEquals(false, HabitLinks.met(HabitLinks.Kind.SKINCARE, DailyRecord(dateId = "2026-12-30", completedSkincareStepsJson = "[\"AM_Cleanser\"]"), skin))
        assertEquals(true, HabitLinks.met(HabitLinks.Kind.SKINCARE, DailyRecord(dateId = "2026-12-30", completedSkincareStepsJson = "[\"AM_Cleanser\",\"AM_SPF\"]"), skin))
        val pills = ctx.copy(supplements = listOf(SupplementItem("d", "Vitamin D", "1", isActive = true)))
        assertEquals(true, HabitLinks.met(HabitLinks.Kind.SUPPLEMENTS, DailyRecord(dateId = "2026-12-30", completedSupplementsJson = "[\"d\"]"), pills))
        assertEquals(mapOf(12 to HabitLinks.Kind.WATER), HabitLinks.parse("{\"12\":\"water\",\"x\":\"water\",\"13\":\"nope\"}"))
    }

    @Test
    fun repeatRulesMatchTheLaptop() {
        assertEquals(LocalDate.of(2027, 1, 11), TaskExtras.nthWeekday(YearMonth.of(2027, 1), 2, 1)) // 2nd Monday
        assertEquals(LocalDate.of(2027, 1, 29), TaskExtras.nthWeekday(YearMonth.of(2027, 1), 5, 5)) // last Friday
        val monthly = Task(id = 1, title = "Rent", targetDate = "2026-12-14", isRecurring = true, recurringInterval = "1 MONTHS")
        assertEquals(LocalDate.of(2027, 1, 11), TaskExtras.nextWithRule(monthly, TaskExtras.Rule(nth = listOf(2, 1)), day))
        // From when it's finished, not from its deadline
        val weekly = Task(id = 2, title = "Gym", targetDate = "2026-12-01", isRecurring = true, recurringInterval = "1 WEEKS")
        assertEquals(day.plusWeeks(1), TaskExtras.nextWithRule(weekly, TaskExtras.Rule(after = true), day))
        // Past its end date: no more repeats
        assertNull(TaskExtras.nextWithRule(weekly, TaskExtras.Rule(until = "2026-12-05"), day))
        val r = TaskExtras.Reminder("18:30", 15)
        assertEquals(LocalDate.of(2026, 12, 14).atTime(18, 30), TaskExtras.dueAt(monthly, r))
        assertEquals(LocalDate.of(2026, 12, 14).atTime(9, 0), TaskExtras.dueAt(monthly, TaskExtras.Reminder()))
    }

    @Test
    fun foodsAreRankedAndFilteredByLanguage() {
        fun f(id: Int, name: String, own: Boolean = false) = FoodItem(id = id, name = name, servingUnit = "100 g", calories = 0f, protein = 0f, carbs = 0f, fats = 0f, isUserCreated = own)
        val found = listOf(f(1, "Chicken feet"), f(2, "Chicken breast, grilled"), f(3, "Chicken"), f(4, "My chicken bowl", own = true))
        assertEquals(listOf(4, 3, 2, 1), FoodRank.order(found, "chicken").map { it.id })
        assertTrue(FoodRank.keep(f(5, "کباب کوبیده"), "fa"))
        assertFalse(FoodRank.keep(f(5, "کباب کوبیده"), "en"))
        assertTrue(FoodRank.keep(f(6, "Naan"), "all"))
        assertEquals("کباب کوبیده", FoodRank.persianFor("kebab koobideh"))
        assertEquals(listOf("naan"), FoodRank.words("Nan"))
        assertEquals("کیک", FoodRank.normalize("كيك"))
    }

    @Test
    fun journalTagsAndIcons() {
        val n = DiaryNote(id = 9, title = "", content = "", tag = "Work")
        val extras = JournalTags.parseExtras("{\"9\":[\"Gym\",\"Work\"],\"x\":[\"a\"]}")
        assertEquals(listOf("Work", "Gym"), JournalTags.tagsOf(n, extras))
        assertEquals(listOf("Gym"), JournalTags.parseList("[\"Gym\"]"))
        assertEquals(LoomIcons.Kind.MDI, LoomIcons.parse("mdi:star|#E5A50A").kind)
        assertEquals("star", LoomIcons.parse("mdi:star|#E5A50A").name)
        assertEquals(LoomIcons.Kind.DOODLE, LoomIcons.parse("dish|#D2791F").kind)
        assertEquals(LoomIcons.Kind.EMOJI, LoomIcons.parse("💪").kind)
        assertEquals("12:34", WorkoutExtras.clock(754))
        assertEquals("1:05:09", WorkoutExtras.clock(3909))
        assertEquals(mapOf("2026-12-30" to 754L), WorkoutExtras.parseSeconds("{\"2026-12-30\":754}"))
    }

    @Test
    fun yourOwnBirthday() {
        val me = Birthday(id = 3, name = "Arash (Me)", month = 12, day = 30, year = 2000)
        val sara = Birthday(id = 4, name = "Sara", month = 12, day = 30, year = 1999)
        assertEquals(me, BirthdayMath.mine(listOf(sara, me), 0))
        assertEquals(sara, BirthdayMath.mine(listOf(sara, me), 4))
        assertNull(BirthdayMath.mine(listOf(sara, me), -1))
        val t = BirthdayMath.today(listOf(sara, me), 0, day)
        assertTrue(t.mine)
        assertEquals(26, t.myAge)
        assertEquals(listOf("Sara" to 27), t.others)
        // A Gregorian birthday shown in the Jalali calendar
        assertTrue(BirthdayMath.dateLabel(me, jalali = true, today = day).contains("۱۳۷۹"))
    }

    @Test
    fun sleepTimesFillTheHoursAndShowHowRegularBedtimeIs() {
        val S = com.example.loom.ui.health.SleepTimes
        assertEquals(7.5f, S.hoursBetween("23:30", "07:00"))
        assertEquals(8f, S.hoursBetween("22:00", "06:00"))
        val times = mapOf("2026-12-30" to ("23:00" to "07:00"), "2026-12-29" to ("23:30" to "07:00"), "2026-12-28" to ("00:30" to "08:00"))
        // Bedtimes around midnight count as one evening: 23:00, 23:30, 00:30 wander about 37 minutes
        assertEquals(37, S.spread(times, day))
        assertNull(S.spread(times.minus("2026-12-28"), day))
    }
}
