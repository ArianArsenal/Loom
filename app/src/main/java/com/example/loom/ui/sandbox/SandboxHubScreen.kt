@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.example.loom.ui.sandbox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import com.example.loom.data.models.SandboxBlock
import com.example.loom.data.models.SandboxSpace
import com.example.loom.util.SpaceTemplate
import com.example.loom.util.TemplateManager
import androidx.activity.compose.BackHandler
import com.example.loom.ui.home.components.DialogActions
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.LoomSnackbarHost
import com.google.gson.Gson
import com.example.loom.ui.notes.JournalMerge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val hubDateFormatter = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat {
        return SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
    }
}

private val trashDateFormatter = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat {
        return SimpleDateFormat("MMM d", Locale.getDefault())
    }
}

private val globalGson = Gson()

/** "Dec 4, 2026 • 9:55 pm", or with the Persian calendar "۱۳ آذر ۱۴۰۵ • 9:55 pm" (kept in its own right-to-left run). */
private fun spaceDateLabel(millis: Long, jalali: Boolean, withTime: Boolean): String {
    if (!jalali) return (if (withTime) hubDateFormatter else trashDateFormatter).get()?.format(Date(millis)) ?: ""
    val date = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val j = com.example.loom.util.Jalali.fromGregorian(date)
    val persian = "\u2067" + com.example.loom.util.Jalali.persianDigits("${j.day} ${com.example.loom.util.Jalali.monthNames[j.month - 1]} ${j.year}") + "\u2069"
    return if (withTime) "$persian • ${com.example.loom.ui.home.components.formatClock(millis)}" else persian
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Suppress("DiscouragedApi", "KotlinConstantConditions")
@Composable
fun SandboxHubScreen(
    viewModel: SandboxViewModel,
    allSpaces: List<SandboxSpace>,
    onNavigateToSpace: (String) -> Unit,
    onUnlock: (SandboxSpace, () -> Unit) -> Unit = { _, action -> action() },
    justTrashed: SandboxSpace? = null,
    onJustTrashedShown: () -> Unit = {}
) {
    var editingTagsForSpace by remember { mutableStateOf<SandboxSpace?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    var templateToDelete by remember { mutableStateOf<SpaceTemplate?>(null) }

    var showCloneSelectDialog by remember { mutableStateOf(false) }
    var showCloneSaveDialog by remember { mutableStateOf<SandboxSpace?>(null) }

    var showingTrash by remember { mutableStateOf(false) }
    var templateTrashTrigger by remember { mutableIntStateOf(0) }

    val trashedSpaces by viewModel.trashedSpaces.collectAsState(initial = emptyList())

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val dates = LocalSpacesDates.current

    // Deleting for good always asks first; moving to the trash can be undone
    var confirmDeleteSpace by remember { mutableStateOf<SandboxSpace?>(null) }
    var confirmDeleteLayout by remember { mutableStateOf<SpaceTemplate?>(null) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }
    val trashWithUndo: (SandboxSpace) -> Unit = { space ->
        viewModel.moveToTrash(space.id)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                "\"${space.title.ifBlank { "Untitled Space" }}\" moved to trash", actionLabel = "Undo", duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.restoreSpace(space.id)
        }
    }

    BackHandler(enabled = showingTrash) { showingTrash = false }

    // Moved to the trash from inside the page: Undo here
    LaunchedEffect(justTrashed) {
        val space = justTrashed ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        val result = snackbarHostState.showSnackbar(
            "\"${space.title.ifBlank { "Untitled Space" }}\" moved to trash", actionLabel = "Undo", duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.restoreSpace(space.id)
        // Cleared only now: clearing it first restarted this effect and cancelled the message
        onJustTrashedShown()
    }

    // Sort order and list/grid are remembered; search and tag survive opening the trash
    val hubPrefs = remember { context.getSharedPreferences("spaces_hub", android.content.Context.MODE_PRIVATE) }
    var sortMode by remember { mutableStateOf(hubPrefs.getString("sort", "EDITED") ?: "EDITED") }
    var gridView by remember { mutableStateOf(hubPrefs.getBoolean("grid", false)) }
    // As on the laptop (kept on this phone): hidden spaces, the list grouped by tag, and folded tag groups
    var hiddenIds by remember { mutableStateOf(hubPrefs.getStringSet("hidden", emptySet())!!.toSet()) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var groupByTag by remember { mutableStateOf(hubPrefs.getBoolean("group_by_tag", false)) }
    var foldedTags by remember { mutableStateOf(hubPrefs.getStringSet("folded_tags", emptySet())!!.toSet()) }
    fun setHidden(id: String, hide: Boolean) { hiddenIds = if (hide) hiddenIds + id else hiddenIds - id; hubPrefs.edit().putStringSet("hidden", hiddenIds).apply() }
    var movingSpace by remember { mutableStateOf<SandboxSpace?>(null) }
    movingSpace?.let { moving ->
        AlertDialog(
            onDismissRequest = { movingSpace = null },
            title = { Text("Put \"${moving.title.ifBlank { "Untitled" }}\" under…") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    item { TextButton(onClick = { viewModel.moveUnder(moving, null); movingSpace = null }) { Text("Top level (no space above it)") } }
                    items(allSpaces.filter { it.id != moving.id && !it.isDeleted }, key = { it.id }) { target ->
                        TextButton(onClick = { viewModel.moveUnder(moving, target.id); movingSpace = null }) { Text(target.title.ifBlank { "Untitled" }) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { movingSpace = null }) { Text("Cancel") } }
        )
    }
    fun toggleFold(tag: String) { foldedTags = if (tag in foldedTags) foldedTags - tag else foldedTags + tag; hubPrefs.edit().putStringSet("folded_tags", foldedTags).apply() }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTag by rememberSaveable { mutableStateOf<String?>(null) }

    val trashedAppTemplates = remember(showingTrash, templateTrashTrigger) { TemplateManager.getTrashedAppTemplates(context) }
    val trashedCustomTemplates = remember(showingTrash, templateTrashTrigger) { TemplateManager.getTrashedCustomTemplates(context) }
    val allTrashedTemplates = trashedAppTemplates + trashedCustomTemplates

    Scaffold(
        snackbarHost = { LoomSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(if (showingTrash) "Trash" else "My Spaces", fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, letterSpacing = (-0.5).sp) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    if (showingTrash && (trashedSpaces.isNotEmpty() || allTrashedTemplates.isNotEmpty())) {
                        TextButton(onClick = { confirmEmptyTrash = true }) {
                            Text("Empty", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (!showingTrash) {
                        var showSort by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { showSort = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort") }
                            DropdownMenu(expanded = showSort, onDismissRequest = { showSort = false }) {
                                listOf("EDITED" to "Last edited", "OLDEST" to "Oldest edited", "TITLE" to "Title A–Z").forEach { (mode, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        trailingIcon = { if (sortMode == mode) Icon(Icons.Default.Check, null) },
                                        onClick = { sortMode = mode; hubPrefs.edit().putString("sort", mode).apply(); showSort = false }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Group by tag") },
                                    trailingIcon = { if (groupByTag) Icon(Icons.Default.Check, null) },
                                    onClick = { groupByTag = !groupByTag; hubPrefs.edit().putBoolean("group_by_tag", groupByTag).apply(); showSort = false }
                                )
                            }
                        }
                        IconButton(onClick = { gridView = !gridView; hubPrefs.edit().putBoolean("grid", gridView).apply() }) {
                            Icon(if (gridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView, if (gridView) "Show as list" else "Show as grid")
                        }
                    }
                    IconButton(onClick = { showingTrash = !showingTrash }) {
                        Icon(if (showingTrash) Icons.Default.Close else Icons.Default.DeleteSweep, "Trash")
                    }
                }
            )
        },
        floatingActionButton = {
            if (!showingTrash) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.offset(y = 28.dp)
                ) { Icon(Icons.Default.Add, "New", tint = MaterialTheme.colorScheme.onPrimary) }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {

            if (!showingTrash) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search spaces & contents...") },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = Color.Gray) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant)
                )

                val allTags = remember(allSpaces) { allSpaces.flatMap { it.tags }.distinct().sorted() }
                // A filter for a tag no space has any more would hide everything
                LaunchedEffect(allTags) { if (selectedTag != null && allSpaces.isNotEmpty() && selectedTag !in allTags) selectedTag = null }

                if (allTags.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = selectedTag == null,
                                onClick = { selectedTag = null },
                                label = { Text("All") },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = MaterialTheme.colorScheme.onPrimary)
                            )
                        }
                        items(allTags, key = { it }) { tag ->
                            val parts = tag.split("|")
                            val text = parts[0]
                            val hex = parts.getOrNull(1) ?: "#4CAF50"
                            val tagColor = try { Color(hex.toColorInt()) } catch (_: Exception) { MaterialTheme.colorScheme.primary }

                            FilterChip(
                                selected = selectedTag == tag,
                                onClick = { selectedTag = if (selectedTag == tag) null else tag },
                                label = { Text(text) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = tagColor,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }

                val searchIndex by produceState(emptyMap<String, String>(), allSpaces) {
                    value = withContext(Dispatchers.Default) {
                        allSpaces.associate { space ->
                            space.id to JournalMerge.normalize(buildString {
                                append(space.title)
                                if (!space.isPrivate) space.blocks.forEach { appendSearchText(it) }
                            })
                        }
                    }
                }
                val filteredSpaces = remember(allSpaces, searchIndex, searchQuery, selectedTag, sortMode, hiddenIds, showHidden) {
                    val query = JournalMerge.normalize(searchQuery.trim())
                    allSpaces.filter { space ->
                        val matchesSearch = query.isEmpty() || (searchIndex[space.id] ?: JournalMerge.normalize(space.title)).contains(query)
                        val matchesTag = selectedTag == null || space.tags.contains(selectedTag)
                        // Hidden spaces still show in search (and under "Hidden")
                        val visible = showHidden || query.isNotEmpty() || space.id !in hiddenIds
                        matchesSearch && matchesTag && visible
                    }.sortedWith(
                        compareByDescending<SandboxSpace> { it.isPinned }.then(
                            when (sortMode) {
                                "OLDEST" -> compareBy { it.updatedAt }
                                "TITLE" -> compareBy<SandboxSpace, String>(String.CASE_INSENSITIVE_ORDER) { it.title.ifBlank { "Untitled Space" } }
                                else -> compareByDescending { it.updatedAt }
                            }
                        )
                    )
                }
                val filtersOn = searchQuery.isNotBlank() || selectedTag != null

                if (filteredSpaces.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (filtersOn || allSpaces.isNotEmpty()) "No spaces match." else "No spaces yet. Create your first workspace!", color = Color.Gray)
                    }
                } else if (gridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp)
                    ) {
                        gridItems(filteredSpaces, key = { it.id }) { space ->
                            SpaceGridCard(
                                space = space, jalali = dates.jalali,
                                onClick = { onNavigateToSpace(space.id) },
                                onTogglePin = { viewModel.setPinned(space.id, !space.isPinned) },
                                onEditTags = { editingTagsForSpace = space },
                                onTrash = { trashWithUndo(space) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item { Spacer(modifier = Modifier.height(4.dp)) }
                        // Grouped by tag (as on the laptop): small dividers that fold, "No tag" last
                        val groups: List<Pair<String?, List<SandboxSpace>>> = if (groupByTag) {
                            val tagNames = filteredSpaces.flatMap { s -> s.tags.map { it.split("|")[0] } }.distinct().sortedBy { it.lowercase() }
                            tagNames.map { t -> t as String? to filteredSpaces.filter { s -> s.tags.any { it.split("|")[0] == t } } } +
                                listOf(null as String? to filteredSpaces.filter { it.tags.isEmpty() }).filter { it.second.isNotEmpty() }
                        } else listOf(null as String? to filteredSpaces)
                        groups.forEach { (groupTag, groupSpaces) ->
                        val groupKey = groupTag ?: "\u0000none"
                        if (groupByTag) item(key = "group-$groupKey") {
                            Row(
                                Modifier.fillMaxWidth().clickable(onClickLabel = if (groupKey in foldedTags) "Show" else "Fold") { toggleFold(groupKey) }.padding(top = 8.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(if (groupKey in foldedTags) Icons.AutoMirrored.Filled.KeyboardArrowRight else androidx.compose.material.icons.Icons.Default.KeyboardArrowDown, null, tint = Color.Gray, modifier = Modifier.size(18.dp))
                                Text((groupTag ?: "No tag") + "  ·  " + groupSpaces.size, style = MaterialTheme.typography.labelLarge, color = Color.Gray)
                                Spacer(Modifier.width(8.dp))
                                HorizontalDivider(Modifier.weight(1f))
                            }
                        }
                        if (!(groupByTag && groupKey in foldedTags)) items(groupSpaces, key = { "$groupKey/" + it.id }) { space ->
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = {
                                    if (it == SwipeToDismissBoxValue.EndToStart) {
                                        trashWithUndo(space)
                                        true
                                    } else false
                                }
                            )

                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = false,
                                backgroundContent = {
                                    val color = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) MaterialTheme.colorScheme.error else Color.Transparent
                                    Box(modifier = Modifier.fillMaxSize().background(color, RoundedCornerShape(20.dp)).padding(end = 24.dp), contentAlignment = Alignment.CenterEnd) {
                                        if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) {
                                            Icon(Icons.Default.Delete, "Trash", tint = MaterialTheme.colorScheme.onError)
                                        }
                                    }
                                }
                            ) {
                                var showSpaceMenu by remember { mutableStateOf(false) }
                                ElevatedCard(
                                    // Hold a space for its menu (as right-click on the laptop)
                                    modifier = Modifier.fillMaxWidth().combinedClickable(onLongClickLabel = "Options", onLongClick = { showSpaceMenu = true }) {
                                        onNavigateToSpace(space.id)
                                    },
                                    shape = RoundedCornerShape(20.dp),
                                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(modifier = Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.size(56.dp)
                                        ) {
                                            val iconParts = space.icon.split("|")
                                            val isCustomIcon = iconParts.size == 2
                                            Box(contentAlignment = Alignment.Center) {
                                                if (space.icon.startsWith("mdi:")) {
                                                    com.example.loom.ui.components.LoomIcon(space.icon, 28.dp, fallback = "📄")
                                                } else if (isCustomIcon) {
                                                    val iconName = iconParts[0]
                                                    val iconColorHex = iconParts[1]
                                                    val iconTint = try { Color(iconColorHex.toColorInt()) } catch (_: Exception) { MaterialTheme.colorScheme.onSurface }
                                                    val resId = remember(iconName) { context.resources.getIdentifier(iconName, "drawable", context.packageName) }
                                                    if (resId != 0) {
                                                        Icon(painterResource(resId), contentDescription = null, tint = iconTint, modifier = Modifier.size(28.dp))
                                                    } else {
                                                        Text("❓", fontSize = 24.sp)
                                                    }
                                                } else {
                                                    Text(space.icon.ifEmpty { "📄" }, fontSize = 28.sp)
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(16.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (space.isPinned) {
                                                    Icon(Icons.Default.PushPin, "Pinned", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                                    Spacer(Modifier.width(4.dp))
                                                }
                                                if (space.isPrivate) {
                                                    Icon(Icons.Default.Lock, "Private", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                                    Spacer(Modifier.width(4.dp))
                                                }
                                                Text(space.title.ifBlank { "Untitled Space" }, style = MaterialTheme.typography.titleLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }

                                            val dateStr = spaceDateLabel(space.updatedAt, dates.jalali, withTime = true)
                                            Text("Last edited: $dateStr", color = Color.Gray, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))

                                            if (space.tags.isNotEmpty()) {
                                                Spacer(Modifier.height(4.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                                    space.tags.forEach { tag ->
                                                        val parts = tag.split("|")
                                                        val text = parts[0]
                                                        val hex = parts.getOrNull(1) ?: "#4CAF50"
                                                        val tagColor = try { Color(hex.toColorInt()) } catch (_: Exception) { MaterialTheme.colorScheme.primary }

                                                        Surface(
                                                            color = tagColor.copy(alpha = 0.2f),
                                                            shape = RoundedCornerShape(4.dp),
                                                            border = BorderStroke(1.dp, tagColor)
                                                        ) {
                                                            Text(text, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = tagColor, fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        Box {
                                            IconButton(onClick = { showSpaceMenu = true }, modifier = Modifier.size(32.dp)) {
                                                Icon(Icons.Default.MoreVert, "Options", tint = Color.Gray)
                                            }
                                            DropdownMenu(expanded = showSpaceMenu, onDismissRequest = { showSpaceMenu = false }) {
                                                DropdownMenuItem(text = { Text("Open") }, onClick = { showSpaceMenu = false; onNavigateToSpace(space.id) })
                                                DropdownMenuItem(
                                                    text = { Text(if (space.isPinned) "Unpin" else "Pin") },
                                                    onClick = {
                                                        viewModel.setPinned(space.id, !space.isPinned)
                                                        showSpaceMenu = false
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Edit tags") },
                                                    onClick = {
                                                        editingTagsForSpace = space
                                                        showSpaceMenu = false
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (space.id in hiddenIds) "Show in the list" else "Hide from the list") },
                                                    onClick = { showSpaceMenu = false; setHidden(space.id, space.id !in hiddenIds) }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (space.isPrivate) "Not private" else "Private") },
                                                    // Making it not private asks to unlock first
                                                    onClick = { showSpaceMenu = false; if (space.isPrivate) onUnlock(space) { viewModel.setPrivate(space.id, false) } else viewModel.setPrivate(space.id, true) }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Move under…") },
                                                    onClick = { showSpaceMenu = false; movingSpace = space }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Duplicate") },
                                                    onClick = { showSpaceMenu = false; onUnlock(space) { viewModel.duplicate(space) } }
                                                )
                                                HorizontalDivider()
                                                DropdownMenuItem(
                                                    text = { Text("Move to Trash", color = MaterialTheme.colorScheme.error) },
                                                    leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                                    onClick = {
                                                        showSpaceMenu = false
                                                        trashWithUndo(space)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        }
                        // Hidden spaces: one row to show them again (as next to Trash on the laptop)
                        val hiddenCount = allSpaces.count { it.id in hiddenIds }
                        if (hiddenCount > 0 && searchQuery.isBlank()) item(key = "hidden-row") {
                            TextButton(onClick = { showHidden = !showHidden }) { Text(if (showHidden) "Hide hidden spaces" else "Hidden ($hiddenCount)") }
                        }
                        item { Spacer(modifier = Modifier.height(80.dp)) }
                    }
                }
            } else {
                if (trashedSpaces.isEmpty() && allTrashedTemplates.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Trash is empty.", color = Color.Gray)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text(
                                "Spaces in the trash are deleted for good after $TRASH_DAYS days.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                        }

                        // 1. SHOW TRASHED SPACES
                        items(trashedSpaces, key = { it.id }) { space ->
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = {
                                    if (it == SwipeToDismissBoxValue.EndToStart) confirmDeleteSpace = space
                                    false
                                }
                            )

                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = false,
                                backgroundContent = {
                                    val color = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) MaterialTheme.colorScheme.error else Color.Transparent
                                    Box(modifier = Modifier.fillMaxSize().background(color, RoundedCornerShape(20.dp)).padding(end = 24.dp), contentAlignment = Alignment.CenterEnd) {
                                        if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) {
                                            Icon(Icons.Default.DeleteForever, "Destroy", tint = MaterialTheme.colorScheme.onError)
                                        }
                                    }
                                }
                            ) {
                                var showTrashMenu by remember { mutableStateOf(false) }
                                ElevatedCard(
                                    modifier = Modifier.fillMaxWidth().combinedClickable(onLongClickLabel = "Options", onLongClick = { showTrashMenu = true }) { showTrashMenu = true },
                                    shape = RoundedCornerShape(20.dp),
                                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 0.dp),
                                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                ) {
                                    Row(modifier = Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.size(56.dp)
                                        ) {
                                            val iconParts = space.icon.split("|")
                                            val isCustomIcon = iconParts.size == 2
                                            Box(contentAlignment = Alignment.Center) {
                                                if (isCustomIcon) {
                                                    val iconName = iconParts[0]
                                                    val iconColorHex = iconParts[1]
                                                    val iconTint = try { Color(iconColorHex.toColorInt()) } catch (_: Exception) { MaterialTheme.colorScheme.onSurface }
                                                    val resId = remember(iconName) { context.resources.getIdentifier(iconName, "drawable", context.packageName) }
                                                    if (resId != 0) {
                                                        Icon(painterResource(resId), contentDescription = null, tint = iconTint.copy(alpha = 0.5f), modifier = Modifier.size(28.dp))
                                                    } else {
                                                        Text("❓", fontSize = 24.sp)
                                                    }
                                                } else {
                                                    Text(space.icon.ifEmpty { "📄" }, fontSize = 28.sp)
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(16.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(space.title.ifBlank { "Untitled Space" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            val dateStr = spaceDateLabel(space.deletedAt.takeIf { it > 0 } ?: space.updatedAt, dates.jalali, withTime = false)
                                            Text("Deleted: $dateStr", color = Color.Gray, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
                                        }

                                        Box {
                                            IconButton(onClick = { showTrashMenu = true }, modifier = Modifier.size(32.dp)) {
                                                Icon(Icons.Default.MoreVert, "Options", tint = Color.Gray)
                                            }
                                            DropdownMenu(expanded = showTrashMenu, onDismissRequest = { showTrashMenu = false }) {
                                                DropdownMenuItem(
                                                    text = { Text("Restore Space") },
                                                    leadingIcon = { Icon(Icons.Default.Restore, null) },
                                                    onClick = {
                                                        viewModel.restoreSpace(space.id)
                                                        showTrashMenu = false
                                                    }
                                                )
                                                HorizontalDivider()
                                                DropdownMenuItem(
                                                    text = { Text("Delete Permanently", color = MaterialTheme.colorScheme.error) },
                                                    leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                                    onClick = {
                                                        confirmDeleteSpace = space
                                                        showTrashMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 2. SHOW TRASHED TEMPLATES
                        if (allTrashedTemplates.isNotEmpty()) {
                            item {
                                if (trashedSpaces.isNotEmpty()) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
                                }
                                Text("Trashed Layouts", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                            }

                            items(allTrashedTemplates, key = { "trash_tpl_" + it.id }) { template ->
                                val dismissState = rememberSwipeToDismissBoxState(
                                    confirmValueChange = {
                                        if (it == SwipeToDismissBoxValue.EndToStart) confirmDeleteLayout = template
                                        false
                                    }
                                )

                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = false,
                                    backgroundContent = {
                                        val color = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) MaterialTheme.colorScheme.error else Color.Transparent
                                        Box(modifier = Modifier.fillMaxSize().background(color, RoundedCornerShape(20.dp)).padding(end = 24.dp), contentAlignment = Alignment.CenterEnd) {
                                            if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) {
                                                Icon(Icons.Default.DeleteForever, "Destroy", tint = MaterialTheme.colorScheme.onError)
                                            }
                                        }
                                    }
                                ) {
                                    ElevatedCard(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(20.dp),
                                        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 0.dp),
                                        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    ) {
                                        Row(modifier = Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier.size(56.dp)
                                            ) {
                                                val iconParts = template.icon.split("|")
                                                Box(contentAlignment = Alignment.Center) {
                                                    if (iconParts.size == 2) {
                                                        val iconTint = try { Color(iconParts[1].toColorInt()) } catch (_: Exception) { MaterialTheme.colorScheme.onSurface }
                                                        val resId = remember(iconParts[0]) { context.resources.getIdentifier(iconParts[0], "drawable", context.packageName) }
                                                        if (resId != 0) Icon(painterResource(resId), null, tint = iconTint.copy(alpha=0.5f), modifier = Modifier.size(28.dp))
                                                    } else {
                                                        Text(template.icon.ifEmpty { "📄" }, fontSize = 28.sp)
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(16.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(template.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("Deleted Layout", color = Color.Gray, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
                                            }

                                            var showTrashMenu by remember { mutableStateOf(false) }
                                            Box {
                                                IconButton(onClick = { showTrashMenu = true }, modifier = Modifier.size(32.dp)) {
                                                    Icon(Icons.Default.MoreVert, "Options", tint = Color.Gray)
                                                }
                                                DropdownMenu(expanded = showTrashMenu, onDismissRequest = { showTrashMenu = false }) {
                                                    DropdownMenuItem(
                                                        text = { Text("Restore Layout") },
                                                        leadingIcon = { Icon(Icons.Default.Restore, null) },
                                                        onClick = {
                                                            if (template.isAppDefault) {
                                                                TemplateManager.restoreAppTemplate(context, template.id)
                                                            } else {
                                                                TemplateManager.restoreCustomTemplate(context, template.name)
                                                            }
                                                            templateTrashTrigger++
                                                            showTrashMenu = false
                                                        }
                                                    )
                                                    HorizontalDivider()
                                                    DropdownMenuItem(
                                                        text = { Text("Delete Permanently", color = MaterialTheme.colorScheme.error) },
                                                        leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                                        onClick = {
                                                            confirmDeleteLayout = template
                                                            showTrashMenu = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingTagsForSpace?.let { editing ->
        val globalTags = allSpaces.flatMap { it.tags }.distinct().sorted()

        EditSpaceTagsDialog(
            space = editing,
            allExistingTags = globalTags,
            onDismiss = { editingTagsForSpace = null },
            onSave = { updatedTags ->
                viewModel.setTags(editing.id, updatedTags)
                editingTagsForSpace = null
            },
            onDeleteGlobalTag = { tagToDelete ->
                allSpaces.forEach { sp ->
                    if (sp.tags.contains(tagToDelete)) viewModel.setTags(sp.id, sp.tags.filter { it != tagToDelete })
                }
            }
        )
    }

    confirmDeleteSpace?.let { space ->
        AlertDialog(
            onDismissRequest = { confirmDeleteSpace = null },
            title = { DialogTitle("Delete for good?") },
            text = { Text("\"${space.title.ifBlank { "Untitled Space" }}\" and everything in it will be deleted. This can't be undone.") },
            confirmButton = {
                DialogActions(
                    onCancel = { confirmDeleteSpace = null },
                    confirm = { DialogButton(onClick = { viewModel.permanentlyDeleteSpace(space); confirmDeleteSpace = null }, destructive = true) { Text("Delete") } }
                )
            }
        )
    }

    confirmDeleteLayout?.let { template ->
        AlertDialog(
            onDismissRequest = { confirmDeleteLayout = null },
            title = { DialogTitle("Delete layout for good?") },
            text = { Text("The \"${template.name}\" layout will be deleted. This can't be undone.") },
            confirmButton = {
                DialogActions(
                    onCancel = { confirmDeleteLayout = null },
                    confirm = { DialogButton(onClick = {
                        if (template.isAppDefault) TemplateManager.permanentlyDeleteAppTemplate(context, template.id)
                        else TemplateManager.permanentlyDeleteCustomTemplate(context, template.name)
                        templateTrashTrigger++
                        confirmDeleteLayout = null
                    }, destructive = true) { Text("Delete") } }
                )
            }
        )
    }

    if (confirmEmptyTrash) {
        AlertDialog(
            onDismissRequest = { confirmEmptyTrash = false },
            title = { DialogTitle("Empty the trash?") },
            text = { Text("Everything in the trash (${trashedSpaces.size + allTrashedTemplates.size} items) will be deleted. This can't be undone.") },
            confirmButton = {
                DialogActions(
                    onCancel = { confirmEmptyTrash = false },
                    confirm = { DialogButton(onClick = {
                        viewModel.emptyTrash()
                        TemplateManager.emptyTemplateTrash(context)
                        templateTrashTrigger++
                        confirmEmptyTrash = false
                    }, destructive = true) { Text("Empty trash") } }
                )
            }
        )
    }

    if (showCloneSelectDialog) {
        AlertDialog(
            onDismissRequest = {
                showCloneSelectDialog = false
                showCreateDialog = true
            },
            title = { Text("Select Space to Clone", fontWeight = FontWeight.Bold) },
            text = {
                if (allSpaces.isEmpty()) {
                    Text("You have no active spaces to clone.", color = Color.Gray)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(allSpaces, key = { it.id }) { space ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showCloneSelectDialog = false
                                        onUnlock(space) { showCloneSaveDialog = space }
                                    }
                                    .clip(RoundedCornerShape(12.dp)),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // --- FIX: Properly parse and display the icon natively ---
                                    val iconParts = space.icon.split("|")
                                    if (iconParts.size == 2) {
                                        val iconName = iconParts[0]
                                        val iconColorHex = iconParts[1]
                                        val iconTint = try { Color(iconColorHex.toColorInt()) } catch (_: Exception) { MaterialTheme.colorScheme.onSurface }
                                        val resId = remember(iconName) { context.resources.getIdentifier(iconName, "drawable", context.packageName) }
                                        if (resId != 0) {
                                            Icon(painterResource(resId), contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
                                        } else {
                                            Text("❓", fontSize = 24.sp)
                                        }
                                    } else {
                                        Text(space.icon.ifEmpty { "📄" }, fontSize = 24.sp)
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(space.title.ifBlank { "Untitled Space" }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = {
                    showCloneSelectDialog = false
                    showCreateDialog = true
                }) { Text("Cancel") }
            }
        )
    }

    // --- FIX: Removed redundant icon input prompt ---
    if (showCloneSaveDialog != null) {
        var cloneNameInput by remember { mutableStateOf(showCloneSaveDialog!!.title + " Template") }

        AlertDialog(
            onDismissRequest = {
                showCloneSaveDialog = null
                showCreateDialog = true
            },
            title = { Text("Save as New Layout", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("This will copy all the blocks from your selected space and save them as a reusable blueprint.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = cloneNameInput,
                        onValueChange = { cloneNameInput = it },
                        label = { Text("Template Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalName = cloneNameInput.ifBlank { "Custom Layout" }
                        TemplateManager.saveCustomTemplate(
                            context = context,
                            name = finalName,
                            icon = showCloneSaveDialog!!.icon, // Inherit native icon automatically
                            blocks = showCloneSaveDialog!!.blocks
                        )
                        scope.launch { snackbarHostState.showSnackbar("Layout \"$finalName\" saved") }
                        templateTrashTrigger++
                        showCloneSaveDialog = null
                        showCreateDialog = true
                    },
                    enabled = cloneNameInput.isNotBlank()
                ) { Text("Save Template") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCloneSaveDialog = null
                    showCloneSelectDialog = true
                }) { Text("Back") }
            }
        )
    }

    if (showCreateDialog) {
        val appTemplates = remember(showCreateDialog, templateTrashTrigger) { TemplateManager.getActiveAppTemplates(context) }
        val userTemplates = remember(showCreateDialog, templateTrashTrigger) { TemplateManager.getCustomTemplates(context) }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Choose a Blueprint", fontWeight = FontWeight.Bold, fontSize = 22.sp) },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {

                    item {
                        OutlinedButton(
                            onClick = {
                                showCreateDialog = false
                                showCloneSelectDialog = true
                            },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.LibraryAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save Layout from Existing Space")
                        }
                    }

                    if (appTemplates.isNotEmpty()) {
                        item { Text("App Layouts", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp, top = 8.dp)) }

                        items(appTemplates, key = { it.id }) { template ->
                            ListItem(
                                headlineContent = { Text(template.name, fontWeight = FontWeight.SemiBold) },
                                leadingContent = {
                                    val iconParts = template.icon.split("|")
                                    if (iconParts.size == 2) {
                                        val iconName = iconParts[0]
                                        val iconColorHex = iconParts[1]
                                        val iconTint = try { Color(iconColorHex.toColorInt()) } catch (_: Exception) { MaterialTheme.colorScheme.onSurface }
                                        val resId = remember(iconName) { context.resources.getIdentifier(iconName, "drawable", context.packageName) }
                                        if (resId != 0) {
                                            Icon(painterResource(resId), contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
                                        } else {
                                            Text("❓", fontSize = 24.sp)
                                        }
                                    } else {
                                        Text(template.icon.ifEmpty { "📄" }, fontSize = 24.sp)
                                    }
                                },
                                trailingContent = {
                                    if (template.id != "empty") {
                                        IconButton(
                                            onClick = {
                                                showCreateDialog = false
                                                templateToDelete = template
                                            }
                                        ) {
                                            Icon(Icons.Default.Delete, "Delete Template", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                },
                                modifier = Modifier.clickable {
                                    val type = TypeToken.getParameterized(List::class.java, SandboxBlock::class.java).type
                                    val initialBlocks: List<SandboxBlock> = try {
                                        globalGson.fromJson<List<SandboxBlock>>(com.example.loom.util.TemplateManager.dated(template.blocksJson), type)?.let { reIdBlocks(it) } ?: listOf(SandboxBlock(content = "\u200B"))
                                    } catch(_: Exception) { listOf(SandboxBlock(content = "\u200B")) }

                                    val newSpace = SandboxSpace(
                                        title = if (template.id == "empty") "" else template.name,
                                        icon = if (template.id == "empty") "📄" else template.icon,
                                        blocks = reIdBlocks(initialBlocks)
                                    )
                                    viewModel.createSpace(newSpace)
                                    onNavigateToSpace(newSpace.id)
                                    showCreateDialog = false
                                }
                            )
                        }
                    }

                    if (userTemplates.isNotEmpty()) {
                        item { Text("Your Layouts", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp, top = 16.dp)) }

                        items(userTemplates, key = { it.id }) { template ->
                            ListItem(
                                headlineContent = { Text(template.name, fontWeight = FontWeight.SemiBold) },
                                leadingContent = {
                                    val iconParts = template.icon.split("|")
                                    if (iconParts.size == 2) {
                                        val iconName = iconParts[0]
                                        val iconColorHex = iconParts[1]
                                        val iconTint = try { Color(iconColorHex.toColorInt()) } catch (_: Exception) { MaterialTheme.colorScheme.onSurface }
                                        val resId = remember(iconName) { context.resources.getIdentifier(iconName, "drawable", context.packageName) }
                                        if (resId != 0) {
                                            Icon(painterResource(resId), contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
                                        } else {
                                            Text("❓", fontSize = 24.sp)
                                        }
                                    } else {
                                        Text(template.icon.ifEmpty { "📄" }, fontSize = 24.sp)
                                    }
                                },
                                trailingContent = {
                                    IconButton(
                                        onClick = {
                                            showCreateDialog = false
                                            templateToDelete = template
                                        }
                                    ) {
                                        Icon(Icons.Default.Delete, "Delete Template", tint = MaterialTheme.colorScheme.error)
                                    }
                                },
                                modifier = Modifier.clickable {
                                    val type = TypeToken.getParameterized(List::class.java, SandboxBlock::class.java).type
                                    val initialBlocks: List<SandboxBlock> = try {
                                        globalGson.fromJson<List<SandboxBlock>>(com.example.loom.util.TemplateManager.dated(template.blocksJson), type)?.let { reIdBlocks(it) } ?: listOf(SandboxBlock(content = "\u200B"))
                                    } catch(_: Exception) { listOf(SandboxBlock(content = "\u200B")) }

                                    val newSpace = SandboxSpace(
                                        title = template.name,
                                        icon = template.icon,
                                        blocks = reIdBlocks(initialBlocks)
                                    )
                                    viewModel.createSpace(newSpace)
                                    onNavigateToSpace(newSpace.id)
                                    showCreateDialog = false
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } }
        )
    }

    if (templateToDelete != null) {
        AlertDialog(
            onDismissRequest = {
                templateToDelete = null
                showCreateDialog = true
            },
            title = { Text("Move Layout to Trash?") },
            text = { Text("Move the '${templateToDelete!!.name}' layout to the trash?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        if (templateToDelete!!.isAppDefault) {
                            TemplateManager.deleteAppTemplate(context, templateToDelete!!.id)
                        } else {
                            TemplateManager.deleteCustomTemplate(context, templateToDelete!!.name)
                        }
                        templateTrashTrigger++
                        templateToDelete = null
                        showCreateDialog = true
                    }
                ) { Text("Trash", color = MaterialTheme.colorScheme.onError) }
            },
            dismissButton = {
                TextButton(onClick = {
                    templateToDelete = null
                    showCreateDialog = true
                }) { Text("Cancel") }
            }
        )
    }
}

/** Compact card for the grid view: icon, title, date and the same menu as the list. */
@Composable
@Suppress("DiscouragedApi")
private fun SpaceGridCard(space: SandboxSpace, jalali: Boolean, onClick: () -> Unit, onTogglePin: () -> Unit, onEditTags: () -> Unit, onTrash: () -> Unit) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val iconParts = space.icon.split("|")
                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    if (iconParts.size == 2) {
                        val tint = try { Color(iconParts[1].toColorInt()) } catch (_: Exception) { MaterialTheme.colorScheme.onSurface }
                        val resId = remember(iconParts[0]) { context.resources.getIdentifier(iconParts[0], "drawable", context.packageName) }
                        if (resId != 0) Icon(painterResource(resId), null, tint = tint, modifier = Modifier.size(26.dp)) else Text("❓", fontSize = 22.sp)
                    } else Text(space.icon.ifEmpty { "📄" }, fontSize = 26.sp)
                }
                Spacer(Modifier.weight(1f))
                if (space.isPinned) Icon(Icons.Default.PushPin, "Pinned", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                if (space.isPrivate) Icon(Icons.Default.Lock, "Private", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                Box {
                    IconButton(onClick = { showMenu = true }) { Icon(Icons.Default.MoreVert, "Options", tint = Color.Gray) }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(text = { Text(if (space.isPinned) "Unpin Space" else "Pin Space") }, onClick = { showMenu = false; onTogglePin() })
                        DropdownMenuItem(text = { Text("Edit Tags") }, onClick = { showMenu = false; onEditTags() })
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Move to Trash", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { showMenu = false; onTrash() }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                space.title.ifBlank { "Untitled Space" }, style = MaterialTheme.typography.titleMedium.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content),
                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2
            )
            Text(spaceDateLabel(space.updatedAt, jalali, withTime = false), color = Color.Gray, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** Text of a block and everything nested inside it (toggles, cards, ...), for the hub search. */
private fun StringBuilder.appendSearchText(block: SandboxBlock) {
    append('\n').append(block.content)
    block.children.forEach { appendSearchText(it) }
}
