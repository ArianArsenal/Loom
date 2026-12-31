package com.example.loom.ui.notes

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.loom.data.local.entity.DiaryNote
import com.example.loom.data.local.entity.NoteTag
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

private val editorJson = Json { ignoreUnknownKeys = true }

/** The blocks being edited survive rotation and tab switches. */
private val BlocksSaver = Saver<SnapshotStateList<NoteBlock>, String>(
    save = { editorJson.encodeToString(it.toList()) },
    restore = { saved -> mutableStateListOf<NoteBlock>().apply { addAll(editorJson.decodeFromString<List<NoteBlock>>(saved)) } }
)

private fun withMarker(b: NoteBlock) =
    if ((b.type == "text" || b.type == "check") && !b.content.startsWith(ZWSP)) b.copy(content = ZWSP + b.content) else b

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun NoteEditor(
    initialNote: DiaryNote?,
    startDate: String,
    draftKey: String,
    allTags: List<NoteTag>,
    viewModel: DiaryViewModel,
    jalali: Boolean,
    onSaved: (Int) -> Unit,
    onOpenOther: (DiaryNote) -> Unit,
    onNavigateBack: () -> Unit
) {
    var currentId by rememberSaveable(draftKey) { mutableIntStateOf(initialNote?.id ?: 0) }
    var dateId by rememberSaveable(draftKey) { mutableStateOf(initialNote?.dateId?.takeIf { it.isNotBlank() } ?: startDate) }
    var title by rememberSaveable(draftKey) { mutableStateOf(initialNote?.title ?: "") }
    // Every tag of the entry, the first gives its colour (the others are kept in "journal_tags", as on the laptop)
    val extrasNow by viewModel.extraTags.collectAsStateWithLifecycle()
    val privateTags by viewModel.privateTags.collectAsStateWithLifecycle()
    var tagList by rememberSaveable(draftKey) { mutableStateOf(initialNote?.let { listOf(it.tag) + extrasNow[it.id].orEmpty() }?.filter { it.isNotBlank() }?.distinct() ?: listOf("Personal")) }
    fun firstTag() = tagList.firstOrNull() ?: ""
    // The extra tags load from settings: if they arrive after the entry opened, they join (unless you changed the tags)
    var tagsTouched by rememberSaveable(draftKey) { mutableStateOf(false) }
    LaunchedEffect(extrasNow) {
        val n = initialNote ?: return@LaunchedEffect
        if (!tagsTouched) tagList = (listOf(n.tag) + extrasNow[n.id].orEmpty()).filter { it.isNotBlank() }.distinct()
    }
    var isFavorite by rememberSaveable(draftKey) { mutableStateOf(initialNote?.isFavorite ?: false) }
    var isPrivate by rememberSaveable(draftKey) { mutableStateOf(initialNote?.isPrivate ?: false) }
    var isPinned by rememberSaveable(draftKey) { mutableStateOf(initialNote?.isPinned ?: false) }
    var mood by rememberSaveable(draftKey) { mutableIntStateOf(initialNote?.mood ?: 0) }
    var feelingsJson by rememberSaveable(draftKey) { mutableStateOf(initialNote?.feelingsJson ?: "[]") }
    val feelings = remember(feelingsJson) { try { editorJson.decodeFromString<List<String>>(feelingsJson) } catch (_: Exception) { emptyList() } }

    val blocks = rememberSaveable(draftKey, saver = BlocksSaver) {
        val initialBlocks = try { editorJson.decodeFromString<List<NoteBlock>>(initialNote?.blocksJson ?: "[]") } catch (_: Exception) { emptyList() }
        mutableStateListOf<NoteBlock>().apply {
            when {
                initialBlocks.isEmpty() && initialNote?.content?.isNotBlank() == true -> add(NoteBlock(id = UUID.randomUUID().toString(), type = "text", content = ZWSP + initialNote.content))
                initialBlocks.isEmpty() -> add(NoteBlock(id = UUID.randomUUID().toString(), type = "text", content = ZWSP))
                else -> addAll(initialBlocks.map(::withMarker))
            }
        }
    }

    var focusedBlockId by remember { mutableStateOf<String?>(null) }
    var showTagDialog by rememberSaveable { mutableStateOf(false) }
    var tagToDeleteName by rememberSaveable { mutableStateOf<String?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var otherEntryDate by rememberSaveable { mutableStateOf<String?>(null) }

    val focusRequesters = remember { mutableStateMapOf<String, FocusRequester>() }
    val density = LocalDensity.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    fun message(text: String, undo: (() -> Unit)? = null) = scope.launch {
        snackbar.currentSnackbarData?.dismiss()
        val r = snackbar.showSnackbar(text, actionLabel = if (undo != null) "Undo" else null, duration = SnackbarDuration.Short)
        if (r == SnackbarResult.ActionPerformed) undo?.invoke()
    }
    val summary by remember(dateId) { viewModel.daySummary(dateId) }.collectAsStateWithLifecycle(DaySummary())
    val bodyStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content)

    LaunchedEffect(focusedBlockId) {
        focusedBlockId?.let { id -> try { focusRequesters[id]?.requestFocus() } catch (_: Exception) {} }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        scope.launch {
            uris.forEach { uri ->
                // Copy into the app (like Space images) so the photo survives gallery deletions and is
                // included in backups; fall back to the gallery link if copying fails
                val stored = com.example.loom.ui.sandbox.copyMediaToLocal(context, uri) ?: run {
                    try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) {}
                    uri.toString()
                }
                val insertIndex = blocks.indexOfFirst { it.id == focusedBlockId }.takeIf { it >= 0 }?.plus(1) ?: blocks.size
                blocks.add(insertIndex, NoteBlock(id = UUID.randomUUID().toString(), type = "image", content = stored))
                val newTextId = UUID.randomUUID().toString()
                blocks.add(insertIndex + 1, NoteBlock(id = newTextId, type = "text", content = ZWSP))
                focusedBlockId = newTextId
            }
        }
    }

    // Older notes link to gallery photos (content://): copy any that are still readable into the app
    LaunchedEffect(Unit) {
        blocks.toList().forEach { block ->
            if (block.type == "image" && block.content.startsWith("content://")) {
                val local = com.example.loom.ui.sandbox.copyMediaToLocal(context, android.net.Uri.parse(block.content))
                if (local != null) {
                    val index = blocks.indexOfFirst { it.id == block.id }
                    if (index != -1) blocks[index] = blocks[index].copy(content = local)
                }
            }
        }
    }

    fun cleanBlocksJson(): String = editorJson.encodeToString(blocks.map {
        if (it.type == "text" || it.type == "check") it.copy(content = it.content.replace(ZWSP, "")) else it
    })
    fun draft() = EntryDraft(currentId, dateId, title, firstTag(), cleanBlocksJson(), mood, feelingsJson, isFavorite, isPrivate, isPinned, tagList.drop(1))
    /** A tag on or off; a private tag makes the entry private, and taking the last one off makes it public again */
    fun toggleTag(name: String) {
        tagsTouched = true
        val before = tagList.any { it in privateTags }
        tagList = if (name in tagList) tagList - name else tagList + name
        val after = tagList.any { it in privateTags }
        if (before != after) isPrivate = after
    }
    fun hasContent() = title.isNotBlank() || mood > 0 || feelings.isNotEmpty() ||
        blocks.any { it.content.replace(ZWSP, "").isNotBlank() || it.type == "image" }

    // Autosave, back and leaving can fire together: one save at a time (the ViewModel inserts a new
    // entry once), and nothing is saved when nothing changed.
    val saveMutex = remember { Mutex() }
    var lastSaved by remember { mutableStateOf(draft()) }
    val performSave: suspend () -> Unit = {
        saveMutex.withLock {
            val d = draft()
            if (d != lastSaved && (currentId != 0 || hasContent())) {
                val id = viewModel.saveEntry(draftKey, d)
                if (currentId == 0) { currentId = id; onSaved(id) }
                lastSaved = d.copy(id = id)
            }
        }
    }
    // Rotation, tab switch or the app going to the background: save right away, even as the editor goes
    val saveNow by rememberUpdatedState {
        val d = draft()
        if (d != lastSaved && (currentId != 0 || hasContent())) { viewModel.saveEntryDetached(draftKey, d); lastSaved = d }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) saveNow() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer); saveNow() }
    }

    LaunchedEffect(title, tagList, isFavorite, isPrivate, isPinned, mood, feelingsJson, dateId, blocks.toList()) {
        delay(500.milliseconds)
        performSave()
    }

    fun goBack() = scope.launch { performSave(); onNavigateBack() }
    BackHandler { goBack() }

    if (showDatePicker) {
        val today = LocalDate.parse(viewModel.today())
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.parse(dateId).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(today)
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    val picked = pickerState.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    if (picked != null && picked != dateId) scope.launch {
                        // One entry per day: if that day already has one, offer to open it instead
                        val other = viewModel.findEntry(picked)
                        if (other != null && other.id != currentId) otherEntryDate = picked else { viewModel.moveVoice(dateId, picked); dateId = picked }
                    }
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }

    otherEntryDate?.let { other ->
        AlertDialog(
            onDismissRequest = { otherEntryDate = null },
            title = { Text("That day has an entry") },
            text = { Text("${entryDateLabel(other, jalali)} already has a journal entry. Open it instead?") },
            confirmButton = {
                Button(onClick = {
                    otherEntryDate = null
                    scope.launch {
                        performSave()
                        viewModel.findEntry(other)?.let { onNavigateBack(); onOpenOther(it) }
                    }
                }) { Text("Open it") }
            },
            dismissButton = { TextButton(onClick = { otherEntryDate = null }) { Text("Cancel") } }
        )
    }

    if (showTagDialog) {
        var newTagName by rememberSaveable { mutableStateOf("") }
        var hue by remember { mutableFloatStateOf(210f) }
        var saturation by remember { mutableFloatStateOf(0.9f) }
        var value by remember { mutableFloatStateOf(0.9f) }
        val dynamicColor = Color.hsv(hue, saturation, value)
        val hexString = String.format(java.util.Locale.US, "#%02X%02X%02X", (dynamicColor.red * 255).toInt(), (dynamicColor.green * 255).toInt(), (dynamicColor.blue * 255).toInt())

        AlertDialog(
            onDismissRequest = { showTagDialog = false },
            title = { Text("Create Custom Tag") },
            text = {
                Column {
                    OutlinedTextField(value = newTagName, onValueChange = { newTagName = it }, label = { Text("Tag Name") }, singleLine = true)
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(8.dp)).background(Color.hsv(hue, 1f, 1f))
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume(); saturation = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f); value = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                            }
                        }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRect(brush = Brush.horizontalGradient(colors = listOf(Color.White, Color.Transparent)))
                            drawRect(brush = Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Black)))
                            drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(saturation * size.width, (1f - value) * size.height), style = Stroke(width = 2.dp.toPx()))
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Canvas(modifier = Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(50))
                        .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume(); hue = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f } }
                    ) {
                        drawRect(brush = Brush.horizontalGradient(colors = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                        drawCircle(color = Color.White, radius = 12.dp.toPx(), center = Offset((hue / 360f) * size.width, size.height / 2), style = Stroke(width = 3.dp.toPx()))
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val name = newTagName.trim()
                    viewModel.addTag(name, hexString); if (name.trim() !in tagList) tagList = tagList + name.trim(); showTagDialog = false
                }, enabled = newTagName.isNotBlank()) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showTagDialog = false }) { Text("Cancel") } }
        )
    }

    tagToDeleteName?.let { name ->
        val tag = allTags.firstOrNull { it.name == name }
        if (tag == null) tagToDeleteName = null else AlertDialog(
            onDismissRequest = { tagToDeleteName = null },
            title = { Text("Tag \"${tag.name}\"") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val priv = tag.name in privateTags
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Private tag")
                            Text("Every entry with it is private", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = priv, onCheckedChange = { on ->
                            viewModel.setTagPrivate(tag.name, on)
                            if (tag.name in tagList) isPrivate = on || tagList.any { it != tag.name && it in privateTags }
                        })
                    }
                    Text("Deleting it: entries with this tag keep their text and move to \"Personal\".", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(onClick = {
                    tagToDeleteName = null
                    val wasSelected = tag.name in tagList
                    if (wasSelected) tagList = (tagList - tag.name).ifEmpty { listOf("Personal") }
                    scope.launch {
                        val affected = viewModel.deleteTag(tag)
                        message("Tag deleted") { viewModel.restoreTag(tag, affected); if (wasSelected) tagList = listOf(tag.name) + tagList.filter { it != "Personal" } }
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { tagToDeleteName = null }) { Text("Cancel") } }
        )
    }

    /**
     * A text or checklist field changed: backspace at the start merges into the block above, Enter
     * (or pasted lines) splits into new blocks of the same kind.
     */
    fun onBlockTextChange(blockId: String, newState: TextFieldValue, setState: (TextFieldValue) -> Unit) {
        val currentIndex = blocks.indexOfFirst { it.id == blockId }
        if (currentIndex == -1) return
        val current = blocks[currentIndex]
        val newText = newState.text
        if (newText == current.content) { setState(newState); return }
        if (!newText.startsWith(ZWSP) || newText.isEmpty()) {
            val remainder = newText.replace(ZWSP, "")
            val prev = blocks.getOrNull(currentIndex - 1)
            if (prev != null && (prev.type == "text" || prev.type == "check")) {
                blocks[currentIndex - 1] = prev.copy(content = prev.content + remainder)
                blocks.removeAt(currentIndex)
                focusedBlockId = prev.id
            } else {
                // Nothing to merge into: a checklist item at the very top becomes text; under an image it stays as it is
                setState(newState.copy(text = ZWSP + remainder))
                blocks[currentIndex] = current.copy(type = if (prev == null) "text" else current.type, content = ZWSP + remainder)
            }
        } else if (newText.contains('\n')) {
            val lines = newText.substring(1).split('\n')
            blocks[currentIndex] = current.copy(content = ZWSP + lines.first())
            var lastId = blockId
            lines.drop(1).forEachIndexed { i, line ->
                lastId = UUID.randomUUID().toString()
                blocks.add(currentIndex + 1 + i, NoteBlock(id = lastId, type = current.type, content = ZWSP + line))
            }
            focusedBlockId = lastId
        } else {
            setState(newState)
            blocks[currentIndex] = current.copy(content = newText)
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text("") },
            navigationIcon = {
                IconButton(onClick = { goBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            },
            actions = {
                IconButton(onClick = { photoPickerLauncher.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Icon(Icons.Default.Image, "Add photo", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = {
                    val currentIndex = blocks.indexOfFirst { it.id == focusedBlockId }
                    if (currentIndex >= 0) {
                        val currentBlock = blocks[currentIndex]
                        when (currentBlock.type) {
                            "text" -> blocks[currentIndex] = currentBlock.copy(type = "check")
                            "check" -> blocks[currentIndex] = currentBlock.copy(type = "text")
                            else -> {
                                val newBlockId = UUID.randomUUID().toString()
                                blocks.add(currentIndex + 1, NoteBlock(id = newBlockId, type = "check", content = ZWSP))
                                focusedBlockId = newBlockId
                            }
                        }
                    } else {
                        val newBlockId = UUID.randomUUID().toString()
                        blocks.add(NoteBlock(id = newBlockId, type = "check", content = ZWSP))
                        focusedBlockId = newBlockId
                    }
                }) {
                    Icon(Icons.Default.Checklist, "Checklist item", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                IconButton(onClick = { isPinned = !isPinned }) { Icon(if (isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin, if (isPinned) "Unpin" else "Pin", tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                IconButton(onClick = { isPrivate = !isPrivate }) { Icon(if (isPrivate) Icons.Default.Lock else Icons.Outlined.Lock, if (isPrivate) "Make not private" else "Make private", tint = if (isPrivate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                IconButton(onClick = { isFavorite = !isFavorite }) { Icon(if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder, if (isFavorite) "Remove favourite" else "Favourite", tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = {
                            focusManager.clearFocus()
                            val lastBlock = blocks.lastOrNull()
                            if (lastBlock != null && lastBlock.type == "text") {
                                focusedBlockId = lastBlock.id
                            } else {
                                val newBlockId = UUID.randomUUID().toString()
                                blocks.add(NoteBlock(id = newBlockId, type = "text", content = ZWSP))
                                focusedBlockId = newBlockId
                            }
                        })
                    }
            ) {
                // --- The day: date (tap to change), mood, feelings and what the logs say about it ---
                Text(
                    entryDateLabel(dateId, jalali),
                    style = MaterialTheme.typography.titleMedium.merge(if (jalali) TextStyle(textDirection = TextDirection.Rtl) else TextStyle()),
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 20.dp).clickable(onClickLabel = "Change day") { showDatePicker = true }.padding(vertical = 4.dp)
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Moods.FACES.forEachIndexed { i, face ->
                        val value = i + 1
                        val on = mood == value
                        Box(
                            Modifier.size(52.dp).clip(CircleShape)
                                .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .clickable(role = Role.RadioButton, onClickLabel = Moods.LABELS[i]) { mood = if (on) 0 else value }
                                .semantics { contentDescription = "Mood ${Moods.LABELS[i]}"; selected = on },
                            contentAlignment = Alignment.Center
                        ) { com.example.loom.ui.components.UiIcon(com.example.loom.ui.components.EmojiIcons.MOODS[i], if (on) 34.dp else 28.dp, tone = if (on || mood == 0) null else "muted") }
                    }
                }
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(Moods.FEELINGS, key = { it }) { f ->
                        val on = f in feelings
                        FilterChip(
                            selected = on, label = { Text(f) },
                            onClick = { feelingsJson = editorJson.encodeToString(if (on) feelings - f else feelings + f) }
                        )
                    }
                }
                if (!summary.isEmpty) {
                    val parts = buildList {
                        if (summary.sleepHours > 0f) add("ui:bed-outline|${if (summary.sleepHours % 1f == 0f) summary.sleepHours.toInt() else summary.sleepHours} h")
                        if (summary.exercisesDone > 0) add("ui:dumbbell|${summary.exercisesDone} exercise${if (summary.exercisesDone == 1) "" else "s"}")
                        if (summary.calories > 0) add("ui:silverware-fork-knife|${summary.calories} kcal")
                        if (summary.waterMl > 0) add("ui:cup-water|${String.format(java.util.Locale.US, "%.1f", summary.waterMl / 1000f)} L")
                        if (summary.habitsTotal > 0) add("ui:check-circle-outline|${summary.habitsDone}/${summary.habitsTotal} habits")
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        FlowRow(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            parts.forEach { part ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    com.example.loom.ui.components.UiIcon(part.substringBefore("|").removePrefix("ui:"), 16.dp)
                                    Spacer(Modifier.width(4.dp))
                                    Text(part.substringAfter("|"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item { AssistChip(onClick = { showTagDialog = true }, label = { Text("+ New Tag") }) }
                    items(allTags, key = { it.name }) { tag ->
                        val tagColor = try { Color(tag.colorHex.toColorInt()) } catch (_: Exception) { MaterialTheme.colorScheme.primary }
                        val on = tag.name in tagList
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (on) tagColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .combinedClickable(onClickLabel = if (on) "Remove tag" else "Add tag", onLongClickLabel = "Tag options", onClick = { toggleTag(tag.name) }, onLongClick = { tagToDeleteName = tag.name })
                                .semantics { selected = on }
                        ) {
                            Text((if (tag.name in privateTags) "🔒 " else "") + tag.name, style = MaterialTheme.typography.labelMedium, color = if (on) tagColor else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(bottom = 12.dp, start = 20.dp, end = 20.dp))

                OutlinedTextField(
                    value = title, onValueChange = { title = it },
                    placeholder = { Text("Title (optional)", style = MaterialTheme.typography.titleLarge) },
                    textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, textDirection = TextDirection.Content),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent)
                )

                // Voice notes of this day (they belong to the entry)
                val voice by viewModel.voiceNotes.collectAsStateWithLifecycle()
                Box(Modifier.padding(horizontal = 20.dp)) {
                    VoiceNotes(voice[dateId].orEmpty(), onChange = { viewModel.setVoice(dateId, it) })
                }
                if (initialNote != null) {
                    val edited = remember(initialNote.timestamp) {
                        java.text.SimpleDateFormat("MMMM d, yyyy • h:mm a", java.util.Locale.getDefault()).format(java.util.Date(initialNote.timestamp))
                    }
                    Text(
                        text = "Last edited: $edited",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 36.dp).padding(bottom = 16.dp)
                    )
                }

                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    blocks.forEach { block ->
                        // Keyed by block id, so each field keeps its own text and cursor when blocks move
                        key(block.id) {
                        when (block.type) {
                            "text" -> {
                                val requester = focusRequesters.getOrPut(block.id) { FocusRequester() }
                                var textState by remember(block.id) { mutableStateOf(TextFieldValue(block.content, TextRange(block.content.length))) }
                                if (textState.text != block.content) textState = textState.copy(text = block.content, selection = TextRange(block.content.length))

                                BasicTextField(
                                    value = textState,
                                    onValueChange = { onBlockTextChange(block.id, it) { s -> textState = s } },
                                    modifier = Modifier.fillMaxWidth().focusRequester(requester)
                                        .onFocusChanged { if (it.isFocused) focusedBlockId = block.id }
                                        .padding(vertical = 2.dp),
                                    textStyle = bodyStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                                )
                            }
                            "check" -> {
                                val requester = focusRequesters.getOrPut(block.id) { FocusRequester() }
                                var textState by remember(block.id) { mutableStateOf(TextFieldValue(block.content, TextRange(block.content.length))) }
                                if (textState.text != block.content) textState = textState.copy(text = block.content, selection = TextRange(block.content.length))

                                Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                    Icon(
                                        imageVector = if (block.isChecked) Icons.Outlined.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = if (block.isChecked) "Done" else "Not done",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 1.dp).size(22.dp).clickable(role = Role.Checkbox) {
                                            val currentIndex = blocks.indexOfFirst { it.id == block.id }
                                            if (currentIndex >= 0) blocks[currentIndex] = blocks[currentIndex].copy(isChecked = !blocks[currentIndex].isChecked)
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    BasicTextField(
                                        value = textState,
                                        onValueChange = { onBlockTextChange(block.id, it) { s -> textState = s } },
                                        modifier = Modifier.weight(1f).focusRequester(requester)
                                            .onFocusChanged { if (it.isFocused) focusedBlockId = block.id }
                                            .padding(top = 2.dp),
                                        textStyle = bodyStyle.copy(
                                            color = if (block.isChecked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                            textDecoration = if (block.isChecked) TextDecoration.LineThrough else TextDecoration.None
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                            "image" -> ImageBlock(
                                block = block,
                                isSelected = focusedBlockId == block.id,
                                density = density.density,
                                onSelect = { focusedBlockId = block.id; focusManager.clearFocus() },
                                onChange = { transform ->
                                    val idx = blocks.indexOfFirst { it.id == block.id }
                                    if (idx >= 0) blocks[idx] = transform(blocks[idx])
                                },
                                onMove = { delta ->
                                    val idx = blocks.indexOfFirst { it.id == block.id }
                                    val target = idx + delta
                                    if (idx >= 0 && target in blocks.indices) { val t = blocks[idx]; blocks[idx] = blocks[target]; blocks[target] = t }
                                },
                                onDelete = {
                                    val idx = blocks.indexOfFirst { it.id == block.id }
                                    if (idx >= 0) {
                                        val removed = blocks.removeAt(idx)
                                        focusedBlockId = null
                                        message("Photo removed") { blocks.add(idx.coerceAtMost(blocks.size), removed) }
                                    }
                                }
                            )
                        }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(300.dp))
            }
        }
    }
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

/** A photo in an entry: tap to select; the toolbar (move, align, crop/fit, delete) sits above it. */
@Composable
private fun ImageBlock(
    block: NoteBlock,
    isSelected: Boolean,
    density: Float,
    onSelect: () -> Unit,
    onChange: ((NoteBlock) -> NoteBlock) -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit
) {
    var currentWidth by remember(block.id) { mutableFloatStateOf(block.width) }
    var currentHeight by remember(block.id) { mutableFloatStateOf(block.height) }
    val highlightColor = MaterialTheme.colorScheme.primary
    val horizontal = when (block.alignment) { "Start" -> Alignment.Start; "End" -> Alignment.End; else -> Alignment.CenterHorizontally }

    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = horizontal) {
        if (isSelected) {
            Surface(shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                    IconButton(onClick = { onMove(-1) }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.KeyboardArrowUp, "Move up", tint = Color.White, modifier = Modifier.size(18.dp)) }
                    IconButton(onClick = { onMove(1) }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.KeyboardArrowDown, "Move down", tint = Color.White, modifier = Modifier.size(18.dp)) }
                    Box(modifier = Modifier.width(1.dp).height(16.dp).background(Color.White.copy(alpha = 0.3f)))
                    IconButton(onClick = { onChange { it.copy(alignment = "Start") } }, modifier = Modifier.size(40.dp)) { Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, "Align to start", tint = if (block.alignment == "Start") highlightColor else Color.White, modifier = Modifier.size(16.dp)) }
                    IconButton(onClick = { onChange { it.copy(alignment = "Center") } }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.FormatAlignCenter, "Center", tint = if (block.alignment == "Center") highlightColor else Color.White, modifier = Modifier.size(16.dp)) }
                    IconButton(onClick = { onChange { it.copy(alignment = "End") } }, modifier = Modifier.size(40.dp)) { Icon(Icons.AutoMirrored.Filled.FormatAlignRight, "Align to end", tint = if (block.alignment == "End") highlightColor else Color.White, modifier = Modifier.size(16.dp)) }
                    Box(modifier = Modifier.width(1.dp).height(16.dp).background(Color.White.copy(alpha = 0.3f)))
                    TextButton(onClick = { onChange { it.copy(isCropped = !it.isCropped) } }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(40.dp)) {
                        Text(if (block.isCropped) "Fit" else "Crop", color = Color.White, fontSize = 12.sp)
                    }
                    TextButton(onClick = onDelete, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(40.dp)) {
                        Text("Delete", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            }
        }
        Box(modifier = Modifier.width(currentWidth.dp).height(currentHeight.dp)) {
            AsyncImage(
                model = block.content,
                contentDescription = "Photo",
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).pointerInput(block.id) { detectTapGestures(onTap = { onSelect() }) },
                contentScale = if (block.isCropped) ContentScale.Crop else ContentScale.Fit
            )
            if (isSelected) {
                Box(modifier = Modifier.fillMaxSize().border(2.dp, highlightColor, RoundedCornerShape(8.dp)))
                // Resize handle: only the size changes, alignment and crop stay as they are
                Box(
                    modifier = Modifier.align(Alignment.BottomEnd).offset(16.dp, 16.dp).size(48.dp)
                        .pointerInput(block.id) {
                            detectDragGestures(onDragEnd = { onChange { it.copy(width = currentWidth, height = currentHeight) } }) { change, dragAmount ->
                                change.consume()
                                currentWidth = (currentWidth + dragAmount.x / density).coerceAtLeast(100f)
                                currentHeight = (currentHeight + dragAmount.y / density).coerceAtLeast(100f)
                            }
                        }
                        .semantics { contentDescription = "Resize photo" },
                    contentAlignment = Alignment.Center
                ) {
                    Box(modifier = Modifier.size(16.dp).background(Color.White, CircleShape).border(3.dp, highlightColor, CircleShape))
                }
            }
        }
        // A caption under the photo (kept by photo on this phone, as on the laptop): shown when set or selected
        val context = androidx.compose.ui.platform.LocalContext.current
        val captions = remember { context.getSharedPreferences("photo_captions", android.content.Context.MODE_PRIVATE) }
        var caption by remember(block.id) { mutableStateOf(captions.getString(block.id, "") ?: "") }
        if (caption.isNotBlank() || isSelected) {
            androidx.compose.foundation.text.BasicTextField(
                value = caption,
                onValueChange = { caption = it; captions.edit().apply { if (it.isBlank()) remove(block.id) else putString(block.id, it) }.apply() },
                textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, textDirection = TextDirection.Content),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.width(currentWidth.dp).padding(top = 4.dp),
                decorationBox = { inner -> Box { if (caption.isEmpty()) Text("Add a caption", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline); inner() } }
            )
        }
    }
}
