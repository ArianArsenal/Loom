package com.example.loom.data.local.entity

/** Body parts exercises are grouped by. Stored on [ExerciseTemplate.category]; empty means [OTHER]. */
object ExerciseCategory {
    const val CHEST = "Chest"
    const val BACK = "Back"
    const val SHOULDERS = "Shoulders"
    const val ARMS = "Arms"
    const val LEGS = "Legs"
    const val CORE = "Core"
    const val CARDIO = "Cardio"
    const val OTHER = "Other"

    val ALL = listOf(CHEST, BACK, SHOULDERS, ARMS, LEGS, CORE, CARDIO, OTHER)

    fun of(category: String): String = category.takeIf { it in ALL } ?: OTHER

    /** Body part of the exercises Loom ships with (also used to fill older installs). */
    val BUILT_IN: Map<String, String> = mapOf(
        "Bench Press" to CHEST, "Incline Bench Press" to CHEST, "Decline Bench Press" to CHEST, "Push-ups" to CHEST, "Dumbbell Flyes" to CHEST,
        "Squat" to LEGS, "Front Squat" to LEGS, "Leg Press" to LEGS, "Lunges" to LEGS, "Calf Raises" to LEGS, "Leg Extensions" to LEGS, "Leg Curls" to LEGS,
        "Deadlift" to BACK, "Romanian Deadlift" to LEGS, "Pull-ups" to BACK, "Lat Pulldown" to BACK, "Barbell Row" to BACK, "Seated Cable Row" to BACK,
        "Overhead Press" to SHOULDERS, "Lateral Raises" to SHOULDERS, "Front Raises" to SHOULDERS, "Face Pulls" to SHOULDERS,
        "Dumbbell Curls" to ARMS, "Hammer Curls" to ARMS, "Preacher Curls" to ARMS,
        "Tricep Pushdown" to ARMS, "Skull Crushers" to ARMS, "Overhead Tricep Extension" to ARMS,
        "Crunches" to CORE, "Plank" to CORE, "Russian Twists" to CORE, "Leg Raises" to CORE
    )

    fun defaultFor(name: String): String = BUILT_IN.entries.firstOrNull { it.key.equals(name.trim(), ignoreCase = true) }?.value ?: OTHER
}
