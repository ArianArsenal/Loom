package com.example.loom.ui.health

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.loom.data.local.preferences.UserPreferences
import com.example.loom.util.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** Progress photos, as on the laptop: one per day (setting "progress_photos", {dateId: address}), the photos among Loom's. */
object ProgressPhotoStore {
    const val KEY = "progress_photos"
    private val ser = MapSerializer(String.serializer(), String.serializer())
    fun parse(text: String): Map<String, String> = runCatching { Json.decodeFromString(ser, text) }.getOrDefault(emptyMap())
    suspend fun put(prefs: UserPreferences, day: String, url: String?) {
        val now = parse(prefs.getString(KEY, "{}"))
        prefs.setString(KEY, Json.encodeToString(ser, if (url == null) now - day else now + (day to url)))
    }
    fun fileOf(context: Context, url: String): File? = url.substringAfterLast('/').let { n -> File(context.filesDir, n).takeIf { n.startsWith("media_") && it.exists() } }
    /** Copies the picked photo among Loom's photos; returns its address */
    fun copy(context: Context, uri: Uri): String? = runCatching {
        val type = context.contentResolver.getType(uri).orEmpty()
        val ext = when { "png" in type -> "png"; "webp" in type -> "webp"; else -> "jpg" }
        val file = File(context.filesDir, "media_${UUID.randomUUID()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } } ?: return null
        "file://${file.absolutePath}"
    }.getOrNull()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProgressPhotos(prefs: UserPreferences, onMessage: (String, (() -> Unit)?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photos by remember { prefs.stringFlow(ProgressPhotoStore.KEY, "{}").map(ProgressPhotoStore::parse) }.collectAsState(initial = emptyMap())
    val days = photos.keys.sortedDescending()
    var viewing by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val url = withContext(Dispatchers.IO) { ProgressPhotoStore.copy(context, uri) } ?: return@launch onMessage("Couldn't read that photo", null)
            val day = DateUtils.getTodayDateId()
            val old = photos[day]
            ProgressPhotoStore.put(prefs, day, url)
            if (old != null) onMessage("Today's photo replaced") { scope.launch { ProgressPhotoStore.put(prefs, day, old) } } else onMessage("Progress photo saved for today", null)
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text("Progress photos", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        TextButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("+ Today's photo") }
    }
    if (days.isEmpty()) {
        Text("One photo a day, to see how you change. They stay on your devices and in your backups.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(days, key = { it }) { day ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val file = ProgressPhotoStore.fileOf(context, photos[day].orEmpty())
                    Box(Modifier.size(72.dp, 96.dp).clip(RoundedCornerShape(10.dp))
                        .combinedClickable(onClickLabel = "View", onLongClickLabel = "Remove", onClick = { viewing = day }, onLongClick = {
                            val url = photos[day] ?: return@combinedClickable
                            scope.launch { ProgressPhotoStore.put(prefs, day, null) }
                            onMessage("Photo of ${com.example.loom.ui.home.components.shortDateLabel(day)} removed") { scope.launch { ProgressPhotoStore.put(prefs, day, url) } }
                        })) {
                        if (file != null) AsyncImage(file, contentDescription = "Photo of $day", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        else Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxSize()) {}
                    }
                    Text(com.example.loom.ui.home.components.shortDateLabel(day), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    viewing?.let { day ->
        // The day next to the oldest one (or the newest, when it is the oldest), to compare
        var left by remember(day) { mutableStateOf(if (day == days.last()) days.first() else days.last()) }
        var right by remember(day) { mutableStateOf(day) }
        Dialog(onDismissRequest = { viewing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth(0.95f)) {
                Column(Modifier.padding(12.dp)) {
                    Text("Progress photos", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (if (days.size > 1) listOf(left, right) else listOf(right)).forEachIndexed { side, d ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                val file = ProgressPhotoStore.fileOf(context, photos[d].orEmpty())
                                if (file != null) AsyncImage(file, contentDescription = "Photo of $d", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(12.dp)))
                                // Step through the days on each side
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val i = days.indexOf(d)
                                    TextButton(enabled = i < days.lastIndex, onClick = { if (side == 0 && days.size > 1) left = days[i + 1] else right = days[i + 1] }) { Text("‹") }
                                    Text(com.example.loom.ui.home.components.shortDateLabel(d), style = MaterialTheme.typography.labelMedium)
                                    TextButton(enabled = i > 0, onClick = { if (side == 0 && days.size > 1) left = days[i - 1] else right = days[i - 1] }) { Text("›") }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { viewing = null }) { Text("Close") } }
                }
            }
        }
    }
}
