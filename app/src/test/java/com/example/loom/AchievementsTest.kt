package com.example.loom

import com.example.loom.data.local.entity.Exercise
import com.example.loom.data.local.entity.ExerciseTemplate
import com.example.loom.ui.health.Achievements
import com.example.loom.ui.health.MedalTier
import com.example.loom.ui.health.ScoreKind
import com.example.loom.ui.health.SetLog
import com.example.loom.ui.health.WorkoutSets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AchievementsTest {
    private val today = LocalDate.of(2026, 12, 4)

    private fun lift(date: String, weight: Float, reps: Int, done: Boolean = true, name: String = "Bench Press") =
        WorkoutSets.apply(Exercise(dateId = date, exerciseName = name, isTimeBased = false), List(3) { SetLog(reps = reps, weight = weight, done = done) })

    private fun timed(date: String, seconds: Int) =
        WorkoutSets.apply(Exercise(dateId = date, exerciseName = "Plank", isTimeBased = true), listOf(SetLog(seconds = seconds, done = true)))

    @Test
    fun medalClimbsWithProgressOverTheFirstSession() {
        val first = listOf(lift("2026-11-01", 60f, 5))
        assertEquals(MedalTier.BRONZE, Achievements.forExercise("Bench Press", "Chest", first)!!.tier)
        val gold = Achievements.forExercise("Bench Press", "Chest", first + lift("2026-11-20", 75f, 5))!!
        assertEquals(MedalTier.GOLD, gold.tier)
        assertEquals(MedalTier.PLATINUM, gold.next)
        assertEquals("75 kg × 5", gold.bestLabel)
        assertEquals(1, gold.prs.size)
        assertTrue(gold.prs.first().records.any { it.startsWith("Heaviest weight") })
    }

    @Test
    fun unfinishedSetsDontCount() {
        val history = listOf(lift("2026-11-01", 60f, 5), lift("2026-11-20", 100f, 5, done = false))
        val a = Achievements.forExercise("Bench Press", "Chest", history)!!
        assertEquals(MedalTier.BRONZE, a.tier)
        assertTrue(a.prs.isEmpty())
        assertNull(Achievements.forExercise("Bench Press", "Chest", listOf(lift("2026-11-01", 60f, 5, done = false))))
    }

    @Test
    fun moreRepsAtTheSameWeightIsAnOneRepMaxPr() {
        val a = Achievements.forExercise("Bench Press", "Chest", listOf(lift("2026-11-01", 80f, 2), lift("2026-11-08", 80f, 8)))!!
        assertTrue(a.prs.single().records.any { it.startsWith("Best estimated 1RM") })
        assertTrue(a.prs.single().records.none { it.startsWith("Heaviest weight") })
    }

    @Test
    fun bodyweightAndTimedExercisesUseRepsAndSeconds() {
        val pushups = Achievements.forExercise("Push-ups", "Chest", listOf(lift("2026-11-01", 0f, 20, name = "Push-ups"), lift("2026-11-08", 0f, 40, name = "Push-ups")))!!
        assertEquals(ScoreKind.REPS, pushups.kind)
        assertEquals(MedalTier.DIAMOND, pushups.tier)
        assertEquals("Most reps 40", pushups.prs.single().records.single())
        val plank = Achievements.forExercise("Plank", "Core", listOf(timed("2026-11-01", 60), timed("2026-11-08", 70)))!!
        assertEquals(ScoreKind.SECONDS, plank.kind)
        assertEquals(MedalTier.SILVER, plank.tier)
    }

    @Test
    fun everyMilestoneBelongsToARow() {
        val state = Achievements.compute(listOf(lift("2026-11-01", 60f, 5)), emptyList(), "", today)
        assertTrue(state.milestones.all { it.group in Achievements.MILESTONE_GROUPS })
        assertEquals(Achievements.MILESTONE_GROUPS, Achievements.MILESTONE_GROUPS.filter { g -> state.milestones.any { it.group == g } })
    }

    @Test
    fun resetDateAndMilestones() {
        val all = listOf(lift("2026-11-01", 60f, 5), lift("2026-11-02", 66f, 5), lift("2026-12-04", 70f, 5))
        val templates = listOf(ExerciseTemplate(name = "Bench Press", category = "Chest"))
        val state = Achievements.compute(all, templates, "", today)
        assertEquals("Chest", state.exercises.single().category)
        assertEquals(2, state.totalPrs)
        assertEquals(1, state.prsThisMonth)
        assertTrue(state.milestones.first { it.id == "first" }.achieved)
        assertEquals(2f, state.milestones.first { it.id == "streak7" }.current)
        // Reset today: only today's session counts, so it is the new baseline (Bronze, no PRs)
        val reset = Achievements.compute(all, templates, "2026-12-04", today)
        assertEquals(MedalTier.BRONZE, reset.exercises.single().tier)
        assertEquals(0, reset.totalPrs)
    }
}
