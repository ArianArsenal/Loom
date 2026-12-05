package com.example.loom

import com.example.loom.data.local.entity.ExerciseCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseCategoryTest {
    @Test
    fun builtInExercisesHaveABodyPart() {
        assertEquals(ExerciseCategory.CHEST, ExerciseCategory.defaultFor("bench press"))
        assertEquals(ExerciseCategory.LEGS, ExerciseCategory.defaultFor(" Squat "))
        assertEquals(ExerciseCategory.CARDIO, ExerciseCategory.defaultFor("Running"))
    }

    @Test
    fun libraryIsValid() {
        val names = ExerciseCategory.BUILT_IN.keys.map { it.lowercase() }
        assertEquals(names.size, names.toSet().size) // no duplicates ignoring case
        assertTrue(ExerciseCategory.BUILT_IN.values.all { it in ExerciseCategory.ALL })
        assertTrue(ExerciseCategory.BUILT_IN.size >= 90)
    }

    @Test
    fun unknownOrEmptyIsOther() {
        assertEquals(ExerciseCategory.OTHER, ExerciseCategory.defaultFor("Something new"))
        assertEquals(ExerciseCategory.OTHER, ExerciseCategory.of(""))
        assertEquals(ExerciseCategory.ARMS, ExerciseCategory.of("Arms"))
    }
}
