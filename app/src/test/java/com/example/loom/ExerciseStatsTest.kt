package com.example.loom

import com.example.loom.data.local.entity.Exercise
import com.example.loom.ui.health.ExerciseStats
import com.example.loom.ui.health.SetLog
import com.example.loom.ui.health.WorkoutSets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseStatsTest {
    private val history = listOf( // newest first, as the DAO returns it
        Exercise(id = 3, dateId = "2026-11-20", exerciseName = "Press", sets = 3, reps = 8, weight = 0f, weightListJson = "[60.0,65.0,70.0]", isCompleted = true),
        Exercise(id = 2, dateId = "2026-11-13", exerciseName = "Press", sets = 3, reps = 10, weight = 60f, isCompleted = true),
        Exercise(id = 1, dateId = "2026-11-13", exerciseName = "Press", sets = 1, reps = 5, weight = 62.5f, isCompleted = true)
    )

    @Test
    fun personalRecordsUsePerSetWeights() {
        val stats = ExerciseStats.from(history)
        assertEquals(70f, stats.prWeight)
        assertEquals(1800f, stats.prVolume) // 3 × 10 × 60 beats (60+65+70) × 8 = 1560
        assertEquals(3, stats.last?.id)
    }

    @Test
    fun sessionsAreOneBestPerDayOldestFirst() {
        assertEquals(listOf("2026-11-13" to 62.5f, "2026-11-20" to 70f), ExerciseStats.from(history).sessions)
    }

    @Test
    fun plannedButNotDoneDoesNotCount() {
        val planned = Exercise(id = 9, dateId = "2026-11-25", exerciseName = "Press", sets = 3, reps = 5, weight = 200f)
        val stats = ExerciseStats.from(listOf(planned) + history)
        assertEquals(70f, stats.prWeight)
        assertEquals(3, stats.last?.id)
    }

    @Test
    fun onlyTickedSetsCount() {
        val base = Exercise(id = 1, dateId = "2026-11-25", exerciseName = "Squat")
        val e = WorkoutSets.apply(base, listOf(SetLog(5, 100f, done = true), SetLog(5, 120f, done = false)))
        assertEquals(100f, ExerciseStats.topWeight(e))
        assertEquals(500f, ExerciseStats.volume(e))
        assertEquals(false, e.isCompleted)
        assertEquals(0f, e.weight) // varied weights never leave a misleading single weight
    }

    @Test
    fun timedExercisesHaveNoWeightRecord() {
        val plank = Exercise(id = 1, dateId = "2026-11-25", exerciseName = "Plank", sets = 3, weight = 60f, isTimeBased = true, durationInSeconds = 60, isCompleted = true)
        assertEquals(0f, ExerciseStats.from(listOf(plank)).prWeight)
    }

    @Test
    fun oldRowsExpandToSets() {
        val old = Exercise(id = 1, dateId = "d", exerciseName = "Row", sets = 2, reps = 8, weight = 50f, isCompleted = true)
        assertEquals(listOf(SetLog(8, 50f, 0, true), SetLog(8, 50f, 0, true)), WorkoutSets.of(old))
        assertTrue(WorkoutSets.estimatedOneRepMax(100f, 10) > 133f)
    }

    @Test
    fun warmUpSetsAreKeptAndLeftOutOfRecords() {
        val e = Exercise(dateId = "2026-12-30", exerciseName = "Squat")
        val sets = listOf(SetLog(reps = 5, weight = 40f, done = true, warm = true), SetLog(reps = 5, weight = 100f, done = true))
        val saved = WorkoutSets.apply(e, sets)
        assertTrue(saved.setLogJson.contains("\"warm\":true"))
        assertEquals(sets, WorkoutSets.of(saved))
        assertEquals(listOf(100f), WorkoutSets.doneSets(saved).map { it.weight })
    }
}
