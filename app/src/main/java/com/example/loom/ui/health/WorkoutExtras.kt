package com.example.loom.ui.health

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.loom.data.local.preferences.UserPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Workout extras, as on the laptop: a note per logged exercise (setting "exercise_notes", by exercise id), the
 * session timer (this phone only, "workout_timer") and the time it saves per day ("workout_seconds", in seconds).
 * The timer keeps milliseconds: what was counted before plus the current run, so pausing and resuming never loses
 * a second, and it stays right even if Loom is closed while it runs.
 */
object WorkoutExtras {
    const val NOTES = "exercise_notes"
    const val SECONDS = "workout_seconds"
    private val json = Json { ignoreUnknownKeys = true }
    private val notesSer = MapSerializer(String.serializer(), String.serializer())
    private val secondsSer = MapSerializer(String.serializer(), Long.serializer())

    fun notesFlow(prefs: UserPreferences): Flow<Map<String, String>> = prefs.stringFlow(NOTES, "{}").map { runCatching { json.decodeFromString(notesSer, it) }.getOrDefault(emptyMap()) }
    suspend fun setNote(prefs: UserPreferences, exerciseId: Int, text: String) {
        val now = runCatching { json.decodeFromString(notesSer, prefs.getString(NOTES, "{}")) }.getOrDefault(emptyMap())
        val clean = text.trim()
        val next = if (clean.isEmpty()) now - exerciseId.toString() else now + (exerciseId.toString() to clean)
        if (next != now) prefs.setString(NOTES, json.encodeToString(notesSer, next))
    }

    fun secondsFlow(prefs: UserPreferences): Flow<Map<String, Long>> = prefs.stringFlow(SECONDS, "{}").map(::parseSeconds)
    fun parseSeconds(text: String): Map<String, Long> = runCatching { json.decodeFromString(secondsSer, text) }.getOrDefault(emptyMap())
    suspend fun setSeconds(prefs: UserPreferences, day: String, seconds: Long) {
        val now = parseSeconds(prefs.getString(SECONDS, "{}"))
        val next = if (seconds > 0) now + (day to seconds) else now - day
        prefs.setString(SECONDS, json.encodeToString(secondsSer, next))
    }

    data class Timer(val day: String, val ms: Long, val since: Long) {
        fun elapsed(now: Long) = ms + if (since > 0) maxOf(0L, now - since) else 0L
        val running get() = since > 0
    }
    private fun store(context: Context) = context.getSharedPreferences("workout_timer", Context.MODE_PRIVATE)
    fun timer(context: Context): Timer? = store(context).let { p ->
        p.getString("day", null)?.let { Timer(it, p.getLong("ms", 0), p.getLong("since", 0)) }
    }
    fun put(context: Context, t: Timer?) = store(context).edit().apply {
        if (t == null) clear() else { putString("day", t.day); putLong("ms", t.ms); putLong("since", t.since) }
    }.apply()

    /** 1:05:09 or 12:34 */
    fun clock(totalSeconds: Long): String {
        val s = maxOf(0L, totalSeconds)
        val h = s / 3600
        val m = (s / 60) % 60
        return (if (h > 0) "$h:" + m.toString().padStart(2, '0') else m.toString()) + ":" + (s % 60).toString().padStart(2, '0')
    }
}

/** The session timer: Start, Pause / Resume, Finish (adds the time to the day), Clear (stops without saving). */
@Composable
fun SessionTimerBar(day: String, prefs: UserPreferences, onMessage: (String, (() -> Unit)?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var timer by remember { mutableStateOf(WorkoutExtras.timer(context)) }
    val saved by remember { WorkoutExtras.secondsFlow(prefs) }.collectAsState(initial = emptyMap())
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer?.running) { while (timer?.running == true) { now = System.currentTimeMillis(); delay(500) } }
    fun set(t: WorkoutExtras.Timer?) { WorkoutExtras.put(context, t); timer = t; now = System.currentTimeMillis() }

    val t = timer
    val today = saved[day] ?: 0L
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Timer, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                if (t != null) Text(WorkoutExtras.clock(t.elapsed(now) / 1000), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                else Text("Session timer", style = MaterialTheme.typography.bodyMedium)
                if (today > 0) Text("Today: ${WorkoutExtras.clock(today)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (t == null) {
                TextButton(onClick = { set(WorkoutExtras.Timer(day, 0, System.currentTimeMillis())) }) { Text("Start") }
            } else {
                IconButton(onClick = {
                    set(if (t.running) t.copy(ms = t.elapsed(System.currentTimeMillis()), since = 0) else t.copy(since = System.currentTimeMillis()))
                }) { Icon(if (t.running) Icons.Default.Pause else Icons.Default.PlayArrow, if (t.running) "Pause" else "Resume") }
                TextButton(onClick = {
                    val s = t.elapsed(System.currentTimeMillis()) / 1000
                    set(null)
                    scope.launch {
                        val before = WorkoutExtras.parseSeconds(prefs.getString(WorkoutExtras.SECONDS, "{}"))[t.day] ?: 0L
                        if (s > 0) WorkoutExtras.setSeconds(prefs, t.day, before + s)
                        onMessage("Saved ${WorkoutExtras.clock(s)} of workout") { scope.launch { WorkoutExtras.setSeconds(prefs, t.day, before) } }
                    }
                }) { Text("Finish") }
                TextButton(onClick = { set(null); onMessage("Timer cleared") { set(t) } }) { Text("Clear") }
            }
        }
    }
}

/** A note on one logged exercise */
@Composable
fun ExerciseNoteField(exerciseId: Int, prefs: UserPreferences) {
    val notes by remember { WorkoutExtras.notesFlow(prefs) }.collectAsState(initial = null)
    val loaded = notes ?: return
    var text by remember(exerciseId, loaded.isNotEmpty()) { mutableStateOf(loaded[exerciseId.toString()].orEmpty()) }
    LaunchedEffect(text) { delay(600); WorkoutExtras.setNote(prefs, exerciseId, text) }
    OutlinedTextField(
        value = text, onValueChange = { text = it }, placeholder = { Text("Note (form, how it felt…)") },
        shape = RoundedCornerShape(12.dp), textStyle = MaterialTheme.typography.bodySmall,
        modifier = Modifier.fillMaxWidth().padding(start = 40.dp, end = 8.dp, bottom = 6.dp)
    )
}

