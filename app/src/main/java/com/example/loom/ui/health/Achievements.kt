package com.example.loom.ui.health

import com.example.loom.data.local.entity.Exercise
import com.example.loom.data.local.entity.ExerciseCategory
import com.example.loom.data.local.entity.ExerciseTemplate
import java.time.LocalDate

/** Medal levels: how far an exercise's best has grown past its first session. */
enum class MedalTier(val label: String, val factor: Float) {
    BRONZE("Bronze", 1f),
    SILVER("Silver", 1.10f),
    GOLD("Gold", 1.25f),
    PLATINUM("Platinum", 1.5f),
    DIAMOND("Diamond", 2f)
}

/** What an exercise is measured by: estimated 1-rep max (weighted), reps (bodyweight) or seconds (timed). */
enum class ScoreKind(val unit: String) { ONE_REP_MAX("kg"), REPS("reps"), SECONDS("s") }

/** One session that beat every earlier one, with what it beat ("Heaviest weight 85 kg"). */
data class PrEvent(val date: String, val records: List<String>)

data class ExerciseAchievement(
    val name: String,
    val category: String,
    val kind: ScoreKind,
    val baseline: Float,
    val best: Float,
    /** "82.5 kg × 5", "40 reps", "1:30" */
    val bestLabel: String,
    val tier: MedalTier,
    val next: MedalTier?,
    /** Score needed for [next] (kg of estimated 1RM, reps or seconds). */
    val nextTarget: Float?,
    /** 0..1 from the current tier's target to the next one. */
    val progress: Float,
    /** Best score per session, oldest first (for the chart). */
    val sessions: List<Pair<String, Float>>,
    /** Newest first. */
    val prs: List<PrEvent>
)

data class Milestone(val id: String, val group: String, val emoji: String, val title: String, val description: String, val current: Float, val target: Float) {
    val achieved: Boolean get() = current >= target
    val progress: Float get() = (current / target).coerceIn(0f, 1f)
}

data class AchievementsState(
    val exercises: List<ExerciseAchievement> = emptyList(),
    val milestones: List<Milestone> = emptyList(),
    val prsThisMonth: Int = 0
) {
    val totalPrs: Int get() = exercises.sumOf { it.prs.size }
}

/**
 * Trophies are worked out from the workout log every time (finished sets only), never stored, so
 * deleting or unticking a test workout takes its medal and PRs away by itself. Sessions before
 * [since] (the "Reset achievements" date) are ignored.
 */
object Achievements {
    /** Milestone rows in the trophy room, in this order. */
    val MILESTONE_GROUPS = listOf("Workouts", "Streaks", "Weight lifted", "PRs")

    private class Session(val date: String, val topWeight: Float, val oneRm: Float, val topSetLabel: String, val reps: Int, val seconds: Int)

    private fun sessionsOf(history: List<Exercise>): List<Session> =
        history.filter { WorkoutSets.doneSets(it).isNotEmpty() }
            .groupBy { it.dateId }
            .toSortedMap()
            .map { (date, entries) ->
                val sets = entries.flatMap { e -> WorkoutSets.doneSets(e).map { s -> s to e.isTimeBased } }
                val weighted = sets.filter { !it.second && it.first.weight > 0f }.map { it.first }
                val bestSet = weighted.maxByOrNull { WorkoutSets.estimatedOneRepMax(it.weight, it.reps) }
                Session(
                    date = date,
                    topWeight = weighted.maxOfOrNull { it.weight } ?: 0f,
                    oneRm = bestSet?.let { WorkoutSets.estimatedOneRepMax(it.weight, it.reps) } ?: 0f,
                    topSetLabel = bestSet?.let { "${fmt(it.weight)} kg × ${it.reps}" } ?: "",
                    reps = sets.filter { !it.second }.maxOfOrNull { it.first.reps } ?: 0,
                    seconds = sets.filter { it.second }.maxOfOrNull { it.first.seconds } ?: 0
                )
            }

    /** One exercise's medal and PRs; null when it has no finished set (since [since]). */
    fun forExercise(name: String, category: String, history: List<Exercise>, since: String = ""): ExerciseAchievement? {
        val sessions = sessionsOf(history.filter { it.dateId >= since })
        if (sessions.isEmpty()) return null
        val kind = when {
            sessions.any { it.oneRm > 0f } -> ScoreKind.ONE_REP_MAX
            sessions.any { it.seconds > 0 } && sessions.none { it.reps > 0 } -> ScoreKind.SECONDS
            else -> ScoreKind.REPS
        }
        fun score(s: Session): Float = when (kind) {
            ScoreKind.ONE_REP_MAX -> s.oneRm
            ScoreKind.REPS -> s.reps.toFloat()
            ScoreKind.SECONDS -> s.seconds.toFloat()
        }
        val scored = sessions.filter { score(it) > 0f }
        if (scored.isEmpty()) return null

        // A session is a PR when it beats every earlier one on at least one record
        val prs = mutableListOf<PrEvent>()
        var bestWeight = 0f; var best1Rm = 0f; var bestReps = 0; var bestSeconds = 0
        sessions.forEachIndexed { i, s ->
            val beaten = mutableListOf<String>()
            if (i > 0) {
                if (s.topWeight > bestWeight && bestWeight > 0f) beaten += "Heaviest weight ${fmt(s.topWeight)} kg"
                if (s.oneRm > best1Rm + 0.05f && best1Rm > 0f) beaten += "Best estimated 1RM ${fmt(s.oneRm)} kg"
                if (kind == ScoreKind.REPS && s.reps > bestReps && bestReps > 0) beaten += "Most reps ${s.reps}"
                if (s.seconds > bestSeconds && bestSeconds > 0) beaten += "Longest time ${clock(s.seconds)}"
            }
            if (beaten.isNotEmpty()) prs += PrEvent(s.date, beaten)
            bestWeight = maxOf(bestWeight, s.topWeight); best1Rm = maxOf(best1Rm, s.oneRm)
            bestReps = maxOf(bestReps, s.reps); bestSeconds = maxOf(bestSeconds, s.seconds)
        }

        val baseline = score(scored.first())
        val bestSession = scored.maxBy { score(it) }
        val best = score(bestSession)
        val tier = MedalTier.entries.last { best >= baseline * it.factor - 0.001f }
        val next = MedalTier.entries.getOrNull(tier.ordinal + 1)
        val from = baseline * tier.factor
        val nextTarget = next?.let { baseline * it.factor }
        val progress = if (nextTarget == null) 1f else ((best - from) / (nextTarget - from)).coerceIn(0f, 1f)
        val bestLabel = when (kind) {
            ScoreKind.ONE_REP_MAX -> bestSession.topSetLabel
            ScoreKind.REPS -> "${bestSession.reps} reps"
            ScoreKind.SECONDS -> clock(bestSession.seconds)
        }
        return ExerciseAchievement(
            name = name, category = ExerciseCategory.of(category), kind = kind, baseline = baseline, best = best, bestLabel = bestLabel,
            tier = tier, next = next, nextTarget = nextTarget, progress = progress,
            sessions = scored.map { it.date to score(it) }, prs = prs.reversed()
        )
    }

    fun compute(exercises: List<Exercise>, templates: List<ExerciseTemplate>, since: String, today: LocalDate): AchievementsState {
        val counted = exercises.filter { it.dateId >= since && it.dateId <= today.toString() }
        val categories = templates.associate { it.name.trim().lowercase() to it.category }
        val perExercise = counted.groupBy { it.exerciseName.trim().lowercase() }.mapNotNull { (key, history) ->
            val name = history.maxBy { it.dateId }.exerciseName.trim()
            forExercise(name, categories[key] ?: ExerciseCategory.defaultFor(name), history)
        }.sortedWith(compareByDescending<ExerciseAchievement> { it.tier.ordinal }.thenByDescending { it.progress }.thenBy { it.name.lowercase() })

        val workoutDays = counted.filter { WorkoutSets.doneSets(it).isNotEmpty() }.mapTo(sortedSetOf()) { it.dateId }
        val bestStreak = workoutDays.firstOrNull()?.let { first ->
            StreakCalculator.compute({ d -> d.toString() in workoutDays }, LocalDate.parse(first), today).best
        } ?: 0
        val tonnage = counted.sumOf { ExerciseStats.volume(it).toDouble() }.toFloat()
        val prs = perExercise.sumOf { it.prs.size }.toFloat()
        val days = workoutDays.size.toFloat()
        val milestones = listOf(
            Milestone("first", "Workouts", "flag-checkered", "First workout", "Finish your first exercise", days, 1f),
            Milestone("days10", "Workouts", "arm-flex", "10 workouts", "Work out on 10 different days", days, 10f),
            Milestone("days50", "Workouts", "fire", "50 workouts", "Work out on 50 different days", days, 50f),
            Milestone("days100", "Workouts", "weight-lifter", "100 workouts", "Work out on 100 different days", days, 100f),
            Milestone("days250", "Workouts", "crown", "250 workouts", "Work out on 250 different days", days, 250f),
            Milestone("streak7", "Streaks", "calendar-week", "Week streak", "Work out 7 days in a row", bestStreak.toFloat(), 7f),
            Milestone("streak30", "Streaks", "calendar-month-outline", "Month streak", "Work out 30 days in a row", bestStreak.toFloat(), 30f),
            Milestone("ton1", "Weight lifted", "weight", "1 tonne", "Lift 1,000 kg in total", tonnage, 1_000f),
            Milestone("ton10", "Weight lifted", "crane", "10 tonnes", "Lift 10,000 kg in total", tonnage, 10_000f),
            Milestone("ton100", "Weight lifted", "elephant", "100 tonnes", "Lift 100,000 kg in total", tonnage, 100_000f),
            Milestone("pr10", "PRs", "star", "10 PRs", "Beat your best 10 times", prs, 10f),
            Milestone("pr50", "PRs", "star-shooting-outline", "50 PRs", "Beat your best 50 times", prs, 50f)
        )
        val month = today.toString().take(7)
        return AchievementsState(perExercise, milestones, perExercise.sumOf { a -> a.prs.count { it.date.startsWith(month) } })
    }

    /** "4 kg to Gold", "3 reps to Gold", "10 s to Gold" */
    fun toNextLabel(a: ExerciseAchievement): String {
        val next = a.next ?: return "Top medal reached"
        val gap = ((a.nextTarget ?: 0f) - a.best).coerceAtLeast(0f)
        return when (a.kind) {
            ScoreKind.ONE_REP_MAX -> "${fmt(gap)} kg to ${next.label}"
            ScoreKind.REPS -> "${kotlin.math.ceil(gap).toInt()} reps to ${next.label}"
            ScoreKind.SECONDS -> "${kotlin.math.ceil(gap).toInt()} s to ${next.label}"
        }
    }

    fun scoreLabel(kind: ScoreKind, value: Float): String = when (kind) {
        ScoreKind.ONE_REP_MAX -> com.example.loom.util.Units.weight(value)
        ScoreKind.REPS -> "${kotlin.math.ceil(value).toInt()} reps"
        ScoreKind.SECONDS -> clock(kotlin.math.ceil(value).toInt())
    }

    private fun fmt(v: Float): String = if (v % 1f == 0f) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)
    private fun clock(seconds: Int): String = if (seconds < 60) "$seconds s" else "%d:%02d".format(seconds / 60, seconds % 60)
}
