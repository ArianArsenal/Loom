package com.example.loom

import com.example.loom.data.local.entity.ExerciseCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseCategoryTest {
    @Test
    fun builtInExercisesHaveABodyPart() {
        assertEquals(ExerciseCategory.CHEST, ExerciseCategory.defaultFor("bench press"))
        assertEquals(ExerciseCategory.LEGS, ExerciseCategory.defaultFor(" Squat "))
        assertEquals(ExerciseCategory.CORE, ExerciseCategory.defaultFor("Plank"))
        assertEquals(32, ExerciseCategory.BUILT_IN.size)
    }

    @Test
    fun unknownOrEmptyIsOther() {
        assertEquals(ExerciseCategory.OTHER, ExerciseCategory.defaultFor("Kettlebell swing"))
        assertEquals(ExerciseCategory.OTHER, ExerciseCategory.of(""))
        assertEquals(ExerciseCategory.ARMS, ExerciseCategory.of("Arms"))
    }
}
