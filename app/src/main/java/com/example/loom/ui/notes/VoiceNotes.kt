package com.example.loom.ui.notes

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.loom.data.local.preferences.UserPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** A voice note of a journal day (as on the laptop and iPhone): its file's address and a name. */
@Serializable
data class VoiceNote(val url: String, val name: String)

/**
 * Voice notes are kept by day in the setting "diary_voice" ({dateId: [{url, name}]}), the recordings among
 * Loom's photos and files, so they travel in backups and sync. They belong to that day's entry.
 */
object VoiceNotesStore {
    const val KEY = "diary_voice"
    private val json = Json { ignoreUnknownKeys = true }
    private val ser = MapSerializer(String.serializer(), ListSerializer(VoiceNote.serializer()))

    fun parse(text: String): Map<String, List<VoiceNote>> = runCatching { json.decodeFromString(ser, text) }.getOrDefault(emptyMap())

    suspend fun set(prefs: UserPreferences, dateId: String, list: List<VoiceNote>) {
        val now = parse(prefs.getString(KEY, "{}"))
        val next = if (list.isEmpty()) now - dateId else now + (dateId to list)
        prefs.setString(KEY, json.encodeToString(ser, next))
    }

    /** The recording on this phone (an address from another device points at the same file name here) */
    fun fileOf(context: Context, url: String): File? {
        val name = url.substringAfterLast('/')
        return File(context.filesDir, name).takeIf { name.startsWith("media_") && it.exists() }
    }
}

@Composable
fun VoiceNotes(notes: List<VoiceNote>, onChange: (List<VoiceNote>) -> Unit, readOnly: Boolean = false) {
    val context = LocalContext.current
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recording by remember { mutableStateOf<File?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(notes)

    fun stopPlaying() { runCatching { player?.stop() }; player?.release(); player = null; playing = null }

    fun start() {
        val file = File(context.filesDir, "media_${UUID.randomUUID()}.m4a")
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(128_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(file.absolutePath)
            r.prepare(); r.start()
            recorder = r; recording = file
        } catch (_: Exception) {
            r.release(); file.delete()
            android.widget.Toast.makeText(context, "Couldn't start recording", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    fun stop() {
        val file = recording
        val ok = runCatching { recorder?.stop() }.isSuccess
        recorder?.release(); recorder = null; recording = null
        if (file != null) {
            if (ok && file.length() > 0) {
                val name = "Voice note " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                onChange(latest + VoiceNote(Uri.fromFile(file).toString(), name))
            } else file.delete()
        }
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else android.widget.Toast.makeText(context, "Loom needs the microphone to record", android.widget.Toast.LENGTH_SHORT).show()
    }
    DisposableEffect(Unit) { onDispose { if (recorder != null) stop(); stopPlaying() } }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        notes.forEach { n ->
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val file = VoiceNotesStore.fileOf(context, n.url)
                    IconButton(enabled = file != null, onClick = {
                        if (playing == n.url) { stopPlaying(); return@IconButton }
                        stopPlaying()
                        runCatching {
                            MediaPlayer().apply {
                                setDataSource(file!!.absolutePath)
                                setOnCompletionListener { stopPlaying() }
                                prepare(); start()
                            }
                        }.onSuccess { player = it; playing = n.url }
                            .onFailure { android.widget.Toast.makeText(context, "This recording's format can't play on this phone", android.widget.Toast.LENGTH_SHORT).show() }
                    }) { Icon(if (playing == n.url) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing == n.url) "Pause" else "Play") }
                    var name by remember(n.url) { mutableStateOf(n.name) }
                    BasicNameField(name, readOnly, Modifier.weight(1f)) { v ->
                        name = v
                        onChange(latest.map { if (it.url == n.url) it.copy(name = v.ifBlank { it.name }) else it })
                    }
                    if (file == null) Text("Not on this phone", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!readOnly) IconButton(onClick = { if (playing == n.url) stopPlaying(); onChange(latest.filter { it.url != n.url }) }) { Icon(Icons.Default.Close, "Remove ${n.name}") }
                }
            }
        }
        if (!readOnly) {
            if (recorder != null) {
                FilledTonalButton(onClick = { stop() }) { Icon(Icons.Default.Stop, null); Spacer(Modifier.width(6.dp)); Text("Stop recording") }
            } else {
                TextButton(onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
                    else askMic.launch(Manifest.permission.RECORD_AUDIO)
                }) { Icon(Icons.Default.Mic, null); Spacer(Modifier.width(6.dp)); Text("Voice note") }
            }
        }
    }
}

@Composable
private fun BasicNameField(value: String, readOnly: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    androidx.compose.foundation.text.BasicTextField(
        value = value, onValueChange = onChange, readOnly = readOnly, singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier.padding(vertical = 12.dp)
    )
}
