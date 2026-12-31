package com.example.loom.ui.health

import com.example.loom.data.local.entity.Exercise
import com.example.loom.data.repository.decodeList
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** One set of a logged exercise: what was actually done, ticked off as it happens. */
@Serializable
data class SetLog(val reps: Int = 0, val weight: Float = 0f, val seconds: Int = 0, val done: Boolean = false, val warm: Boolean = false)

object WorkoutSets {
    private val json = Json { ignoreUnknownKeys = true }

    // A typo like "1000 sets" must not create a thousand rows
    const val MAX_SETS = 50

    /** The sets of [e]; rows from before per-set logging are expanded from sets × reps (× per-set weights). */
    fun of(e: Exercise): List<SetLog> {
        val logged = try { json.decodeFromString<List<SetLog>>(e.setLogJson) } catch (_: Exception) { emptyList() }
        if (logged.isNotEmpty()) return logged
        val perSet = decodeList<Float>(e.weightListJson)
        return List(e.sets.coerceIn(0, MAX_SETS)) { i ->
            SetLog(
                reps = if (e.isTimeBased) 0 else e.reps,
                weight = if (e.isTimeBased) 0f else perSet.getOrNull(i) ?: e.weight,
                seconds = if (e.isTimeBased) e.durationInSeconds else 0,
                done = e.isCompleted
            )
        }
    }

    /** A planned exercise: [sets] identical sets, or one weight per set when [perSetWeights] is given. */
    fun plan(sets: Int, reps: Int, weight: Float, perSetWeights: List<Float>, isTimeBased: Boolean, seconds: Int): List<SetLog> =
        List(sets.coerceIn(0, MAX_SETS)) { i ->
            if (isTimeBased) SetLog(seconds = seconds)
            else SetLog(reps = reps, weight = perSetWeights.getOrNull(i) ?: weight)
        }

    /**
     * [e] with [sets] stored, keeping the summary columns (used by Calendar, CSV and older code) in step.
     * The single "weight" is only kept when every set uses it, so it can never inflate records.
     */
    fun apply(e: Exercise, sets: List<SetLog>): Exercise {
        val weights = sets.map { it.weight }.distinct()
        val varied = !e.isTimeBased && weights.size > 1
        return e.copy(
            sets = sets.size,
            reps = if (e.isTimeBased) 0 else sets.firstOrNull()?.reps ?: 0,
            durationInSeconds = if (e.isTimeBased) sets.firstOrNull()?.seconds ?: 0 else 0,
            weight = if (e.isTimeBased || varied) 0f else weights.firstOrNull() ?: 0f,
            weightListJson = if (varied) json.encodeToString(sets.map { it.weight }) else "[]",
            setLogJson = json.encodeToString(sets),
            isCompleted = sets.isNotEmpty() && sets.all { it.done }
        )
    }

    /** Sets that count for records: only the ones actually done. */
    fun doneSets(e: Exercise): List<SetLog> = of(e).filter { it.done && !it.warm }

    /** Epley estimate of the one-rep max. */
    fun estimatedOneRepMax(weight: Float, reps: Int): Float = if (reps <= 0 || weight <= 0f) 0f else weight * (1f + reps / 30f)
}
