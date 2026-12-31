package com.example.loom.ui.notes

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.Window
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.example.loom.data.local.entity.DiaryNote
import com.example.loom.data.local.entity.NoteTag
import com.example.loom.ui.home.components.homeDateLabel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.LocalDate

private val listJson = Json { ignoreUnknownKeys = true }

/** Readable text of an entry for previews and search (checklist items marked). */
internal fun entryPreview(note: DiaryNote): String {
    if (com.example.loom.util.NoteCrypto.isLaptopSealed(note)) return "Locked with your laptop's password"
    if (com.example.loom.util.NoteCrypto.isEncrypted(note.blocksJson)) return "Private entry that can't be opened on this phone"
    val blocks = try { listJson.decodeFromString<List<NoteBlock>>(note.blocksJson) } catch (_: Exception) { emptyList() }
    return blocks.filter { it.type == "text" || it.type == "check" }
        .joinToString("\n") { (if (it.type == "check") (if (it.isChecked) "[x] " else "[ ] ") else "") + it.content.replace(ZWSP, "") }
        .ifBlank { note.content }
}

/** "Friday, 4 December" (Persian when Jalali is on). */
internal fun entryDateLabel(dateId: String, jalali: Boolean): String = runCatching {
    val date = LocalDate.parse(dateId)
    // The Jalali label has the year; add it to Gregorian ones from other years
    homeDateLabel(date, jalali) + if (!jalali && date.year != LocalDate.now().year) ", ${date.year}" else ""
}.getOrDefault(dateId)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NoteListScreen(
    notes: List<DiaryNote>, allTags: List<NoteTag>, viewMode: Int, jalali: Boolean, viewModel: DiaryViewModel,
    onWriteToday: () -> Unit, onNoteClick: (DiaryNote) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var tagFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var tagToDeleteName by rememberSaveable { mutableStateOf<String?>(null) }

    // Private bodies are left out so search can't reveal what they contain; ی/ي and ک/ك match
    val searchable = remember(notes) {
        notes.associate { n -> n.id to JournalMerge.normalize(if (n.isPrivate) "" else n.title + " " + entryPreview(n)) }
    }
    val extras by viewModel.extraTags.collectAsStateWithLifecycle()
    val filteredNotes = remember(notes, searchQuery, tagFilter, searchable, extras) {
        val q = JournalMerge.normalize(searchQuery.trim())
        notes.filter { n ->
            val tags = JournalTags.tagsOf(n, extras)
            (tagFilter == null || tagFilter in tags) && (q.isEmpty() || searchable[n.id].orEmpty().contains(q) || tags.any { JournalMerge.normalize(it).contains(q) })
        }
    }
    val pinnedNotes = remember(filteredNotes) { filteredNotes.filter { it.isPinned } }
    val unpinnedNotes = remember(filteredNotes) { filteredNotes.filter { !it.isPinned } }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deleteWithUndo: (DiaryNote) -> Unit = { note ->
        viewModel.deleteEntry(note)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar("Entry deleted", actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.restoreEntry(note)
        }
    }

    tagToDeleteName?.let { name ->
        val tag = allTags.firstOrNull { it.name == name }
        if (tag == null) tagToDeleteName = null else AlertDialog(
            onDismissRequest = { tagToDeleteName = null },
            title = { Text("Delete tag \"${tag.name}\"?") },
            text = { Text("Entries with this tag keep their text and move to \"Personal\".") },
            confirmButton = {
                Button(onClick = {
                    tagToDeleteName = null
                    if (tagFilter == tag.name) tagFilter = null
                    scope.launch {
                        val affected = viewModel.deleteTag(tag)
                        val r = snackbarHostState.showSnackbar("Tag deleted", actionLabel = "Undo", duration = SnackbarDuration.Short)
                        if (r == SnackbarResult.ActionPerformed) viewModel.restoreTag(tag, affected)
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { tagToDeleteName = null }) { Text("Cancel") } }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = onWriteToday, containerColor = MaterialTheme.colorScheme.primary) { Icon(Icons.Default.Add, "Write today's entry", tint = MaterialTheme.colorScheme.onPrimary) }
        }
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues).padding(horizontal = 16.dp)) {
            Spacer(modifier = Modifier.height(24.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Journal", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)

                IconButton(onClick = { viewModel.setViewMode((viewMode + 1) % 3) }) {
                    val icon = when (viewMode) { 0 -> Icons.Default.ViewAgenda; 1 -> Icons.Default.GridView; else -> Icons.Default.Window }
                    Icon(icon, contentDescription = "Change layout")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = searchQuery, onValueChange = { searchQuery = it },
                placeholder = { Text("Search entries...") }, leadingIcon = { Icon(Icons.Default.Search, null) },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(50), singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outline, focusedBorderColor = MaterialTheme.colorScheme.primary)
            )
            Spacer(modifier = Modifier.height(16.dp))

            LazyRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(allTags, key = { it.name }) { tag ->
                    val tagColor = try { Color(tag.colorHex.toColorInt()) } catch (_: Exception) { MaterialTheme.colorScheme.primary }
                    val isOn = tagFilter == tag.name
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isOn) tagColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .combinedClickable(
                                onClickLabel = "Filter", onLongClickLabel = "Delete tag",
                                onClick = { tagFilter = if (isOn) null else tag.name },
                                onLongClick = { tagToDeleteName = tag.name }
                            )
                            .semantics { selected = isOn }
                    ) {
                        Text(tag.name, style = MaterialTheme.typography.labelMedium, color = if (isOn) tagColor else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (notes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No entries yet. Tap + to write about today.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else if (filteredNotes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No entries match.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                val gridColumns = when (viewMode) { 0 -> 1; 1 -> 2; else -> 3 }
                val cardHeight = when (viewMode) { 0 -> 140.dp; 1 -> 180.dp; else -> 160.dp }
                val tagColors = remember(allTags) { allTags.associate { t -> t.name to runCatching { Color(t.colorHex.toColorInt()) }.getOrNull() } }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridColumns),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 80.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (pinnedNotes.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text("Pinned", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                        }
                        items(pinnedNotes, key = { it.id }) { note -> NoteCard(note, tagColors[note.tag], cardHeight, jalali, onNoteClick, deleteWithUndo) }
                    }

                    if (unpinnedNotes.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text("Entries", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                        }
                        items(unpinnedNotes, key = { it.id }) { note -> NoteCard(note, tagColors[note.tag], cardHeight, jalali, onNoteClick, deleteWithUndo) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteCard(note: DiaryNote, tagColor: Color?, height: androidx.compose.ui.unit.Dp, jalali: Boolean, onNoteClick: (DiaryNote) -> Unit, onDeleteNote: (DiaryNote) -> Unit) {
    val containerColor = tagColor?.copy(alpha = 0.2f) ?: MaterialTheme.colorScheme.primaryContainer
    val dateLabel = remember(note.dateId, jalali) { entryDateLabel(note.dateId, jalali) }
    val preview = remember(note.blocksJson, note.isPrivate) { if (note.isPrivate) "" else entryPreview(note) }

    // Deleted only once the swipe has settled (Undo in the list's message bar)
    val dismissState = rememberSwipeToDismissBoxState()
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) onDeleteNote(note)
    }

    SwipeToDismissBox(
        state = dismissState, enableDismissFromStartToEnd = false, enableDismissFromEndToStart = !note.isPrivate,
        backgroundContent = {
            val color = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) MaterialTheme.colorScheme.error else Color.Transparent
            Box(modifier = Modifier.fillMaxSize().background(color, RoundedCornerShape(16.dp)).padding(end = 20.dp), contentAlignment = Alignment.CenterEnd) {
                if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) Icon(Icons.Default.Delete, "Delete", tint = MaterialTheme.colorScheme.onError)
            }
        }
    ) {
        ElevatedCard(
            modifier = Modifier.fillMaxWidth().height(height)
                .clickable(onClickLabel = if (note.isPrivate) "Unlock" else "Open") { onNoteClick(note) }
                .semantics(mergeDescendants = true) {
                    contentDescription = dateLabel + (Moods.label(note.mood)?.let { ", mood $it" } ?: "") + if (note.isPrivate) ", private" else ""
                },
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(12.dp).fillMaxSize()) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (note.isPinned) Icon(Icons.Default.PushPin, null, modifier = Modifier.size(16.dp).padding(end = 4.dp), tint = MaterialTheme.colorScheme.primary)
                    if (note.isFavorite) Icon(Icons.Default.Favorite, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp).padding(end = 4.dp))
                    Text(
                        dateLabel, style = MaterialTheme.typography.titleMedium.merge(if (jalali) TextStyle(textDirection = TextDirection.Rtl) else TextStyle()),
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    com.example.loom.ui.components.EmojiIcons.mood(note.mood)?.let { com.example.loom.ui.components.UiIcon(it, 22.dp) }
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (note.isPrivate) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Lock, null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Locked", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
                    }
                } else {
                    if (note.title.isNotBlank() && !com.example.loom.util.NoteCrypto.isEncrypted(note.title)) {
                        Text(note.title, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(preview, style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }

                Spacer(modifier = Modifier.weight(1f))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    Surface(color = containerColor, shape = RoundedCornerShape(8.dp)) {
                        Text(note.tag, style = MaterialTheme.typography.labelSmall, color = tagColor ?: MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                }
            }
        }
    }
}
