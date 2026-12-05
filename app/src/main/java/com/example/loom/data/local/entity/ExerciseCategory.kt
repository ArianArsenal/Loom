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
        "Crunches" to CORE, "Plank" to CORE, "Russian Twists" to CORE, "Leg Raises" to CORE,
        // Library version 2
        "Incline Dumbbell Press" to CHEST, "Dumbbell Bench Press" to CHEST, "Machine Chest Press" to CHEST, "Cable Crossover" to CHEST,
        "Pec Deck" to CHEST, "Chest Dips" to CHEST,
        "T-Bar Row" to BACK, "Dumbbell Row" to BACK, "Chin-ups" to BACK, "Straight-Arm Pulldown" to BACK, "Rack Pull" to BACK,
        "Back Extension" to BACK, "Inverted Row" to BACK,
        "Dumbbell Shoulder Press" to SHOULDERS, "Arnold Press" to SHOULDERS, "Rear Delt Fly" to SHOULDERS, "Cable Lateral Raise" to SHOULDERS,
        "Upright Row" to SHOULDERS, "Shrugs" to SHOULDERS,
        "Barbell Curl" to ARMS, "Cable Curl" to ARMS, "Concentration Curl" to ARMS, "Incline Dumbbell Curl" to ARMS,
        "Close-Grip Bench Press" to ARMS, "Tricep Dips" to ARMS, "Tricep Kickback" to ARMS, "Rope Pushdown" to ARMS, "Wrist Curls" to ARMS,
        "Hip Thrust" to LEGS, "Bulgarian Split Squat" to LEGS, "Hack Squat" to LEGS, "Goblet Squat" to LEGS, "Step-ups" to LEGS,
        "Glute Bridge" to LEGS, "Seated Calf Raise" to LEGS, "Hip Abduction" to LEGS, "Hip Adduction" to LEGS, "Sumo Deadlift" to LEGS,
        "Walking Lunges" to LEGS, "Wall Sit" to LEGS,
        "Hanging Leg Raise" to CORE, "Bicycle Crunch" to CORE, "Ab Wheel Rollout" to CORE, "Side Plank" to CORE, "Mountain Climbers" to CORE,
        "Dead Bug" to CORE, "Cable Crunch" to CORE, "Sit-ups" to CORE,
        "Running" to CARDIO, "Treadmill" to CARDIO, "Cycling" to CARDIO, "Rowing Machine" to CARDIO, "Elliptical" to CARDIO,
        "Jump Rope" to CARDIO, "Stair Climber" to CARDIO, "Walking" to CARDIO, "Swimming" to CARDIO, "HIIT" to CARDIO, "Burpees" to CARDIO,
        "Jumping Jacks" to CARDIO,
        "Kettlebell Swing" to OTHER, "Farmer's Walk" to OTHER, "Clean and Press" to OTHER, "Thrusters" to OTHER, "Battle Ropes" to OTHER,
        "Stretching" to OTHER, "Yoga" to OTHER
    )

    /** Bump when [BUILT_IN] grows, so existing installs get the new exercises once. */
    const val LIBRARY_VERSION = 2

    fun defaultFor(name: String): String = BUILT_IN.entries.firstOrNull { it.key.equals(name.trim(), ignoreCase = true) }?.value ?: OTHER
}
