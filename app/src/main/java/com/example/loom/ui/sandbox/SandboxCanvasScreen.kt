package com.example.loom.ui.sandbox

import kotlinx.coroutines.flow.collectLatest
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.toColorInt // --- FIX: Fast string parsing ---
import com.example.loom.data.models.BlockType
import com.example.loom.data.models.SandboxBlock
import com.example.loom.data.models.SandboxSpace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStreamReader
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Suppress("DiscouragedApi") // --- FIX: Tell compiler dynamic resource reflection is intentional ---
@Composable
fun NotionCanvasScreen(
    space: SandboxSpace,
    allSpaces: List<SandboxSpace>,
    onBack: () -> Unit,
    onNavigateToSpace: (String) -> Unit,
    onCreateLinkedSpace: () -> String,
    onSave: (SandboxSpace) -> Unit,
    backlinks: List<SandboxSpace> = emptyList(),
    canLock: Boolean = true,
    onTogglePin: () -> Unit = {},
    onDuplicatePage: () -> Unit = {},
    onTrashPage: () -> Unit = {},
    onMoveBlocks: (List<SandboxBlock>, String) -> Unit = { _, _ -> }
) {
    // Sealed on the laptop with its password: opened with that password (asked once), and saved sealed again so
    // the laptop still opens it; until then shown as locked and never edited or saved here
    if (space.blocks.size == 1 && space.blocks[0].type == BlockType.ENCRYPTED) {
        val vaultContext = LocalContext.current
        val salt by remember { com.example.loom.data.local.preferences.UserPreferences(vaultContext.applicationContext).stringFlow("enc_salt") }.collectAsState("")
        var vaultVersion by remember { mutableIntStateOf(0) }
        val sealedText = space.blocks[0].content
        val opened = remember(sealedText, salt, vaultVersion) {
            com.example.loom.util.LaptopVault.open(vaultContext, salt, sealedText)?.let { runCatching { SpacesJson.decodeFromString<List<SandboxBlock>>(it) }.getOrNull() }
        }
        if (opened != null) {
            NotionCanvasScreen(
                space = space.copy(blocks = opened), allSpaces = allSpaces, onBack = onBack, onNavigateToSpace = onNavigateToSpace,
                onCreateLinkedSpace = onCreateLinkedSpace, backlinks = backlinks, canLock = canLock, onTogglePin = onTogglePin,
                onDuplicatePage = onDuplicatePage, onTrashPage = onTrashPage, onMoveBlocks = onMoveBlocks,
                onSave = { s ->
                    val json = kotlinx.serialization.json.Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(SandboxBlock.serializer()), s.blocks)
                    // Locked again meanwhile: nothing is saved in the clear
                    com.example.loom.util.LaptopVault.seal(vaultContext, salt, json)?.let { sealed ->
                        onSave(s.copy(blocks = listOf(SandboxBlock(id = "sealed", type = BlockType.ENCRYPTED, content = sealed))))
                    }
                }
            )
            return
        }
        var askPassword by remember { mutableStateOf(false) }
        if (askPassword) com.example.loom.ui.components.LaptopPasswordDialog(
            hasSalt = salt.isNotBlank(),
            onTry = { pw -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { com.example.loom.util.LaptopVault.unlock(vaultContext, pw, salt, sealedText) } },
            onDone = { ok -> askPassword = false; if (ok) vaultVersion++ }
        )
        androidx.activity.compose.BackHandler(onBack = onBack)
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("🔒", fontSize = 42.sp)
            Spacer(Modifier.height(12.dp))
            Text(space.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("Encrypted with your laptop's Loom password.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            Button(onClick = { askPassword = true }) { Text("Open with the laptop password") }
            TextButton(onClick = onBack) { Text("Back") }
        }
        return
    }
    var title by remember { mutableStateOf(space.title) }
    var spaceIcon by remember { mutableStateOf(space.icon) }
    var bannerUrl by remember { mutableStateOf(space.bannerUrl) }
    var isPrivate by remember { mutableStateOf(space.isPrivate) }

    var currentSpaceId by remember { mutableStateOf(space.id) }
    val blocks = remember { mutableStateListOf<SandboxBlock>() }

    if (currentSpaceId != space.id) {
        currentSpaceId = space.id
        title = space.title
        spaceIcon = space.icon
        bannerUrl = space.bannerUrl
        isPrivate = space.isPrivate
        blocks.clear()
        blocks.addAll(prepareBlocksForUI(space.blocks))
    } else if (blocks.isEmpty()) {
        blocks.addAll(prepareBlocksForUI(space.blocks))
    }

    val recentTableColors = remember { mutableStateListOf<Color>() }
    var focusedBlockId by remember { mutableStateOf<String?>(null) }
    val focusRequesters = remember { mutableStateMapOf<String, FocusRequester>() }
    val focusManager = LocalFocusManager.current
    val blockPositions = remember { mutableStateMapOf<String, Float>() }
    // Blocks report positions relative to the padded body Column; add the body's own offset
    // (banner, icon, title) so scroll targets land on the block, not a header-height above it.
    var bodyOffsetY by remember { mutableFloatStateOf(0f) }
    val numberIndices by remember {
        derivedStateOf {
            numberedIndices(blocks)
        }
    }

    val canvasScrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    var showBannerPicker by remember { mutableStateOf(false) }
    var showIconPicker by remember { mutableStateOf(false) }
    val context = LocalContext.current

    var showSaveTemplateDialog by remember { mutableStateOf(false) }
    var templateNameInput by remember { mutableStateOf("") }

    var showSpaceMenu by remember { mutableStateOf(false) }
    var showPasteMarkdownDialog by remember { mutableStateOf(false) }
    var pastedMarkdownText by remember { mutableStateOf("") }

    val snackbarHostState = remember { SnackbarHostState() }
    // Markdown waiting for "Replace this page?"
    var pendingImport by remember { mutableStateOf<List<SandboxBlock>?>(null) }
    fun replacePage(imported: List<SandboxBlock>) {
        val previous = blocks.toList()
        blocks.clear()
        blocks.addAll(prepareBlocksForUI(imported.ifEmpty { listOf(SandboxBlock(content = ZWSP)) }))
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            if (snackbarHostState.showSnackbar("Page replaced", actionLabel = "Undo", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
                blocks.clear()
                blocks.addAll(previous)
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            try {
                val text = context.contentResolver.openInputStream(it)?.use { stream -> InputStreamReader(stream).readText() } ?: return@let
                pendingImport = parseMarkdownToBlocks(text)
            } catch (e: Exception) {
                android.util.Log.e("Spaces", "Markdown import failed", e)
                scope.launch { snackbarHostState.showSnackbar("Couldn't read that file") }
            }
        }
    }

    // Save only when the page's state actually changes. Keying a LaunchedEffect on blocks.toList()
    // copied and deep-compared the whole block tree on every recomposition (every keystroke/scroll).
    val latestSpace by rememberUpdatedState(space)
    LaunchedEffect(currentSpaceId) {
        snapshotFlow { listOf(title, spaceIcon, bannerUrl, isPrivate) to blocks.toList() }
            .collect { (header, currentBlocks) ->
                val saved = latestSpace
                if (saved.id != currentSpaceId) return@collect
                val cleaned = withContext(Dispatchers.Default) { cleanBlocksForDB(currentBlocks).takeIf { it != saved.blocks } }
                val (t, i, b, p) = header
                if (t != saved.title || i != saved.icon || b != saved.bannerUrl || p != saved.isPrivate || cleaned != null) {
                    onSave(saved.copy(title = t as String, icon = i as String, bannerUrl = b as String, isPrivate = p as Boolean, updatedAt = System.currentTimeMillis(), blocks = cleaned ?: saved.blocks))
                }
            }
    }

    // Undo/redo: snapshots of the block list, recorded after edits settle (so a burst of typing
    // is one step). Restoring a snapshot goes through the normal autosave.
    val undoStack = remember(currentSpaceId) { ArrayDeque<List<SandboxBlock>>() }
    val redoStack = remember(currentSpaceId) { ArrayDeque<List<SandboxBlock>>() }
    var historyVersion by remember { mutableIntStateOf(0) }
    var lastSnapshot by remember(currentSpaceId) { mutableStateOf(blocks.toList()) }
    LaunchedEffect(currentSpaceId) {
        snapshotFlow { blocks.toList() }.collectLatest { current ->
            kotlinx.coroutines.delay(700)
            if (current != lastSnapshot) {
                undoStack.addLast(lastSnapshot)
                if (undoStack.size > 50) undoStack.removeFirst()
                redoStack.clear()
                lastSnapshot = current
                historyVersion++
            }
        }
    }
    fun restore(snapshot: List<SandboxBlock>) {
        focusManager.clearFocus()
        blocks.clear()
        blocks.addAll(snapshot)
        lastSnapshot = snapshot
        historyVersion++
    }
    val undo = {
        undoStack.removeLastOrNull()?.let { prev ->
            redoStack.addLast(blocks.toList())
            restore(prev)
        }
    }
    val redo = {
        redoStack.removeLastOrNull()?.let { next ->
            undoStack.addLast(blocks.toList())
            restore(next)
        }
    }

    val iconParts = spaceIcon.split("|")
    val isCustomIcon = iconParts.size == 2
    val iconName = if (isCustomIcon) iconParts[0] else ""
    val iconColorHex = if (isCustomIcon) iconParts[1] else ""
    val iconTint = try { Color(iconColorHex.toColorInt()) } catch (_: Exception) { MaterialTheme.colorScheme.onSurface } // --- FIX: KTX & Unused e ---

    // Find & replace across the page (as on the laptop)
    var showFind by remember { mutableStateOf(false) }
    if (showFind) {
        var find by remember { mutableStateOf("") }
        var replace by remember { mutableStateOf("") }
        fun count(list: List<SandboxBlock>): Int = list.sumOf { b -> (if (find.isEmpty()) 0 else b.content.windowed(find.length) { it.toString().equals(find, true) }.count { it }) + count(b.children) }
        fun swap(list: List<SandboxBlock>): List<SandboxBlock> = list.map { b ->
            b.copy(content = if (find.isEmpty()) b.content else b.content.replace(find, replace, ignoreCase = true), textFormats = if (b.content.contains(find, true)) emptyList() else b.textFormats, children = swap(b.children))
        }
        val found = count(blocks)
        AlertDialog(
            onDismissRequest = { showFind = false },
            title = { Text("Find & replace") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(find, { find = it }, label = { Text("Find") }, singleLine = true, supportingText = { if (find.isNotEmpty()) Text(if (found == 0) "Not on this page" else "$found found") })
                    OutlinedTextField(replace, { replace = it }, label = { Text("Replace with") }, singleLine = true)
                }
            },
            confirmButton = { TextButton(enabled = found > 0, onClick = { val next = swap(blocks.toList()); blocks.clear(); blocks.addAll(next); showFind = false }) { Text("Replace all") } },
            dismissButton = { TextButton(onClick = { showFind = false }) { Text("Close") } }
        )
    }

    // Several blocks picked at once (the phone's take on the laptop's drag-select and Ctrl+C/X/V)
    var selecting by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    fun picked() = blocks.filter { it.id in selectedIds }
    fun endSelect() { selecting = false; selectedIds.clear() }
    // Move blocks to another space (as "Move to…" on the laptop)
    var movingBlocks by remember { mutableStateOf<List<SandboxBlock>?>(null) }
    movingBlocks?.let { moving ->
        AlertDialog(
            onDismissRequest = { movingBlocks = null },
            title = { Text("Move ${if (moving.size == 1) "this block" else "${moving.size} blocks"} to…") },
            text = {
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(allSpaces.filter { it.id != currentSpaceId && !it.isDeleted }.size) { i ->
                        val target = allSpaces.filter { it.id != currentSpaceId && !it.isDeleted }[i]
                        TextButton(onClick = {
                            onMoveBlocks(moving, target.id)
                            val ids = moving.map { it.id }.toSet()
                            blocks.removeAll { it.id in ids }
                            movingBlocks = null; endSelect()
                        }) { Text(target.title.ifBlank { "Untitled" }) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { movingBlocks = null }) { Text("Cancel") } }
        )
    }
    fun copyPicked() {
        val list = picked()
        BlockClipboard.blocks = list
        // Other apps get Markdown (as from the laptop)
        clipboard.setText(androidx.compose.ui.text.AnnotatedString(exportSpaceToMarkdown("", list).trim()))
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {

        Column(modifier = Modifier.fillMaxSize().verticalScroll(canvasScrollState)) {

            Box(modifier = Modifier.fillMaxWidth()) {

                if (bannerUrl.isNotEmpty()) {
                    val bannerColor = try { Color(bannerUrl.toColorInt()) } catch(_:Exception){ Color.LightGray } // --- FIX: KTX & Unused e ---
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .graphicsLayer {
                                val scrollOffset = canvasScrollState.value.toFloat()
                                translationY = scrollOffset * 0.5f
                                alpha = (1f - (scrollOffset / 500f)).coerceIn(0f, 1f)
                            }
                            .background(bannerColor)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.background(if (bannerUrl.isNotEmpty()) Color.Black.copy(alpha = 0.4f) else Color.Transparent, CircleShape).size(40.dp)
                    ) {
                        // --- FIX: Using AutoMirrored ---
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = if (bannerUrl.isNotEmpty()) Color.White else MaterialTheme.colorScheme.onSurface)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (bannerUrl.isNotEmpty()) {
                            TextButton(
                                onClick = { showBannerPicker = true },
                                modifier = Modifier.background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(50)).height(40.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp)
                            ) {
                                Icon(Icons.Default.Palette, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Change Cover", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.width(12.dp))
                        }

                        @Suppress("UNUSED_EXPRESSION") historyVersion // re-read so the buttons update
                        val barTint = if (bannerUrl.isNotEmpty()) Color.White else MaterialTheme.colorScheme.onSurface
                        val barBg = if (bannerUrl.isNotEmpty()) Color.Black.copy(alpha = 0.4f) else Color.Transparent
                        if (undoStack.isNotEmpty() || redoStack.isNotEmpty()) {
                            IconButton(onClick = { undo() }, enabled = undoStack.isNotEmpty(), modifier = Modifier.background(barBg, CircleShape).size(40.dp)) {
                                Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = barTint.copy(alpha = if (undoStack.isNotEmpty()) 1f else 0.4f))
                            }
                            Spacer(Modifier.width(8.dp))
                            IconButton(onClick = { redo() }, enabled = redoStack.isNotEmpty(), modifier = Modifier.background(barBg, CircleShape).size(40.dp)) {
                                Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = barTint.copy(alpha = if (redoStack.isNotEmpty()) 1f else 0.4f))
                            }
                            Spacer(Modifier.width(8.dp))
                        }

                        Box {
                            IconButton(
                                onClick = { showSpaceMenu = true },
                                modifier = Modifier.background(if (bannerUrl.isNotEmpty()) Color.Black.copy(alpha = 0.4f) else Color.Transparent, CircleShape).size(40.dp)
                            ) {
                                Icon(Icons.Default.MoreVert, "Options", tint = if (bannerUrl.isNotEmpty()) Color.White else MaterialTheme.colorScheme.onSurface)
                            }

                            DropdownMenu(expanded = showSpaceMenu, onDismissRequest = { showSpaceMenu = false }) {
                                // Locking needs an App PIN or fingerprint, or the space could never be opened again
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(if (isPrivate) "Unlock Space" else "Lock Space")
                                            if (!isPrivate && !canLock) Text("Set up a PIN in Settings first", style = MaterialTheme.typography.bodySmall)
                                        }
                                    },
                                    leadingIcon = { Icon(if (isPrivate) Icons.Default.LockOpen else Icons.Default.Lock, null) },
                                    enabled = isPrivate || canLock,
                                    onClick = {
                                        // This page is open, so it counts as unlocked for the session
                                        if (!isPrivate) com.example.loom.util.SecurityManager.unlockedSpaceIds.add(space.id)
                                        isPrivate = !isPrivate
                                        showSpaceMenu = false
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Export Markdown") },
                                    leadingIcon = { Icon(Icons.Default.FileUpload, null) },
                                    onClick = {
                                        val mdStr = exportSpaceToMarkdown(title, blocks.toList())
                                        val sendIntent = Intent().apply {
                                            action = Intent.ACTION_SEND
                                            putExtra(Intent.EXTRA_TEXT, mdStr)
                                            type = "text/plain"
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Export Space"))
                                        showSpaceMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Import Markdown") },
                                    leadingIcon = { Icon(Icons.Default.FileDownload, null) },
                                    onClick = {
                                        importLauncher.launch("*/*")
                                        showSpaceMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Paste Markdown") },
                                    leadingIcon = { Icon(Icons.Default.ContentPaste, null) },
                                    onClick = {
                                        showPasteMarkdownDialog = true
                                        showSpaceMenu = false
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Save Space Layout") },
                                    leadingIcon = { Icon(Icons.Default.Save, null) },
                                    onClick = {
                                        showSaveTemplateDialog = true
                                        showSpaceMenu = false
                                    }
                                )
                                // Page actions
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Find & replace") },
                                    onClick = { showSpaceMenu = false; showFind = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (space.isPinned) "Unpin Space" else "Pin Space") },
                                    leadingIcon = { Icon(Icons.Default.PushPin, null) },
                                    onClick = { showSpaceMenu = false; onTogglePin() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Duplicate Space") },
                                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                    onClick = { showSpaceMenu = false; onDuplicatePage() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Move to Trash", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { showSpaceMenu = false; onTrashPage() }
                                )
                                HorizontalDivider()
                                // Word count and when it was last changed
                                val words = remember(showSpaceMenu) { countWords(blocks.toList()) }
                                Text(
                                    "$words words · edited ${com.example.loom.ui.home.components.formatClock(space.updatedAt).let { t ->
                                        if (java.time.Instant.ofEpochMilli(space.updatedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == java.time.LocalDate.now()) t
                                        else java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault()).format(java.util.Date(space.updatedAt))
                                    }}",
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { bodyOffsetY = it.positionInParent().y }
                    .padding(horizontal = 24.dp)
            ) {
                Box(
                    modifier = Modifier
                        .offset(y = if (bannerUrl.isNotEmpty()) (-44).dp else 24.dp)
                        .size(88.dp)
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(24.dp))
                        .border(4.dp, MaterialTheme.colorScheme.background, RoundedCornerShape(24.dp))
                        .shadow(if (bannerUrl.isNotEmpty()) 8.dp else 0.dp, RoundedCornerShape(24.dp), spotColor = Color.Black.copy(alpha = 0.1f))
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClickLabel = "Change icon") { showIconPicker = true },
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(targetState = isCustomIcon, label = "IconTransition") { custom ->
                        if (spaceIcon.startsWith("mdi:")) {
                            com.example.loom.ui.components.LoomIcon(spaceIcon, 48.dp, fallback = "📄")
                        } else if (custom) {
                            val resId = remember(iconName) { context.resources.getIdentifier(iconName, "drawable", context.packageName) }
                            if (resId != 0) {
                                Icon(painterResource(resId), contentDescription = "Space Icon", tint = iconTint, modifier = Modifier.size(48.dp))
                            } else {
                                Text("❓", fontSize = 42.sp)
                            }
                        } else {
                            Text(spaceIcon.ifEmpty { "📄" }, fontSize = 42.sp, textAlign = TextAlign.Center)
                        }
                    }
                }

                Spacer(Modifier.height(if (bannerUrl.isNotEmpty()) 0.dp else 48.dp))

                if (bannerUrl.isEmpty()) {
                    TextButton(
                        onClick = { showBannerPicker = true },
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.height(32.dp).padding(bottom = 8.dp)
                    ) {
                        Icon(Icons.Default.Palette, null, tint = Color.Gray, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Cover", color = Color.Gray, fontSize = 14.sp)
                    }
                }

                BasicTextField(
                    value = title,
                    onValueChange = { value ->
                        if (value.contains('\n')) {
                            title = value.replace("\n", "")
                            val first = blocks.firstOrNull()
                            if (first != null && first.type in listOf(BlockType.TEXT, BlockType.HEADING, BlockType.HEADING_2, BlockType.HEADING_3, BlockType.HEADING_4, BlockType.BULLET, BlockType.NUMBER, BlockType.TODO, BlockType.QUOTE, BlockType.CALLOUT, BlockType.TOGGLE)) {
                                focusedBlockId = first.id
                            } else {
                                val newId = UUID.randomUUID().toString()
                                blocks.add(0, SandboxBlock(id = newId, type = BlockType.TEXT, content = ZWSP))
                                focusedBlockId = newId
                            }
                        } else title = value
                    },
                    textStyle = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground, fontSize = 42.sp, letterSpacing = (-1).sp, textDirection = androidx.compose.ui.text.style.TextDirection.Content),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    decorationBox = { innerTextField ->
                        Box {
                            if (title.isEmpty()) Text("Untitled", style = MaterialTheme.typography.headlineLarge.copy(color = Color.LightGray, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp))
                            innerTextField()
                        }
                    },
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                )

                HorizontalDivider(
                    modifier = Modifier.padding(bottom = 24.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )

                blocks.forEachIndexed { index, block ->
                    val currentNumberedIndex = numberIndices.getOrElse(index) { 1 }

                    key(block.id) {
                        // The line's indent (as on the laptop)
                        Row(modifier = Modifier.padding(start = (block.indent.coerceIn(0, 6) * 24).dp).onGloballyPositioned { coords ->
                            blockPositions[block.id] = coords.positionInParent().y
                        }, verticalAlignment = Alignment.CenterVertically) {
                            if (selecting) Checkbox(checked = block.id in selectedIds, onCheckedChange = { on -> if (on) selectedIds.add(block.id) else selectedIds.remove(block.id) })
                            Box(Modifier.weight(1f)) {
                            BlockRenderer(
                                block = block,
                                numberIndex = currentNumberedIndex,
                                onDuplicate = {
                                    val index = blocks.indexOfFirst { it.id == block.id }
                                    if (index != -1) blocks.add(index + 1, reIdBlocks(listOf(blocks[index])).first())
                                },
                                onStartSelect = { selecting = true; selectedIds.clear(); selectedIds.add(block.id) },
                                onMoveTo = { movingBlocks = listOf(block) },
                                onPasteBelow = BlockClipboard.blocks.takeIf { it.isNotEmpty() }?.let { copied -> {
                                    val index = blocks.indexOfFirst { it.id == block.id }
                                    if (index != -1) blocks.addAll(index + 1, reIdBlocks(copied))
                                } },
                                allSpaces = allSpaces,
                                currentSpaceId = currentSpaceId,
                                recentTableColors = recentTableColors,
                                focusRequesters = focusRequesters,
                                focusTargetId = focusedBlockId,
                                allBlocks = blocks,
                                onScrollToBlock = { targetId ->
                                    // Nested targets (e.g. a heading inside a toggle) scroll to their top-level block
                                    val topId = blocks.getOrNull(topLevelIndexOf(blocks, targetId))?.id
                                    scope.launch {
                                        blockPositions[topId]?.let { yPos ->
                                            canvasScrollState.animateScrollTo((bodyOffsetY + yPos).toInt())
                                        }
                                    }
                                },
                                onMove = { offset ->
                                    val currentIndex = blocks.indexOfFirst { it.id == block.id }
                                    if (currentIndex != -1) {
                                        val newIndex = currentIndex + offset
                                        if (newIndex in blocks.indices) { // --- FIX: Using .indices ---
                                            val temp = blocks[currentIndex]
                                            blocks[currentIndex] = blocks[newIndex]
                                            blocks[newIndex] = temp
                                        }
                                    }
                                },
                                onFocusRequest = { focusedBlockId = it },
                                onScrollToTop = { scope.launch { canvasScrollState.animateScrollTo(0) } },
                                onNavigateToSpace = onNavigateToSpace,
                                onCreateLinkedSpace = onCreateLinkedSpace,
                                onUpdate = { updatedBlock ->
                                    val safeIndex = blocks.indexOfFirst { it.id == updatedBlock.id }
                                    if (safeIndex != -1) blocks[safeIndex] = updatedBlock
                                },
                                onSplitBlock = { currentContent, nextType, nextContent ->
                                    val safeIndex = blocks.indexOfFirst { it.id == block.id }
                                    if (safeIndex != -1) {
                                        blocks[safeIndex] = blocks[safeIndex].copy(content = currentContent)
                                        val newBlockId = UUID.randomUUID().toString()
                                        blocks.add(safeIndex + 1, SandboxBlock(id = newBlockId, type = nextType, content = nextContent))
                                        focusedBlockId = newBlockId
                                    }
                                },
                                onDeleteBlock = { remainder, deleteEntirely ->
                                    val safeIndex = blocks.indexOfFirst { it.id == block.id }
                                    if (safeIndex != -1 && safeIndex < blocks.size) {
                                        if (deleteEntirely) {
                                            val prevId = if (safeIndex > 0) blocks[safeIndex - 1].id else null
                                            blocks.removeAt(safeIndex)
                                            if (blocks.isEmpty()) {
                                                val newId = UUID.randomUUID().toString()
                                                blocks.add(SandboxBlock(id = newId, type = BlockType.TEXT, content = "\u200B"))
                                                focusedBlockId = newId
                                            } else {
                                                prevId?.let {
                                                    focusedBlockId = it
                                                    try { focusRequesters[it]?.requestFocus() } catch(_:Exception){} // --- FIX ---
                                                }
                                            }
                                        } else if (safeIndex > 0) {
                                            val prevBlock = blocks[safeIndex - 1]
                                            val isPrevTextBased = prevBlock.type in listOf(BlockType.TEXT, BlockType.HEADING, BlockType.HEADING_2, BlockType.HEADING_3, BlockType.HEADING_4, BlockType.BULLET, BlockType.NUMBER, BlockType.TODO, BlockType.QUOTE, BlockType.CALLOUT, BlockType.TOGGLE)
                                            if (isPrevTextBased) {
                                                val prevId = prevBlock.id
                                                blocks[safeIndex - 1] = prevBlock.copy(content = prevBlock.content + remainder)
                                                blocks.removeAt(safeIndex)
                                                focusedBlockId = prevId
                                                try { focusRequesters[prevId]?.requestFocus() } catch(_:Exception){} // --- FIX ---
                                            } else if (remainder.isEmpty()) {
                                                blocks.removeAt(safeIndex)
                                                focusedBlockId = null
                                                focusManager.clearFocus()
                                            }
                                        } else if (safeIndex == 0 && blocks.size == 1) {
                                            blocks[0] = blocks[0].copy(type = BlockType.TEXT, content = "\u200B" + remainder)
                                        }
                                    }
                                }
                            )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }

                if (backlinks.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(top = 24.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text("Linked from", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        backlinks.forEach { linked ->
                            AssistChip(
                                onClick = { onNavigateToSpace(linked.id) },
                                label = { Text(linked.title.ifBlank { "Untitled Space" }) },
                                leadingIcon = { Text(if (linked.icon.contains("|")) "📄" else linked.icon.ifEmpty { "📄" }) }
                            )
                        }
                    }
                }
            }

            Spacer(
                modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.ime.only(WindowInsetsSides.Bottom)).height(300.dp).pointerInput(Unit) {
                    detectTapGestures(onTap = {
                        focusManager.clearFocus()
                        val lastBlock = blocks.lastOrNull()
                        if (lastBlock != null && lastBlock.type == BlockType.TEXT && lastBlock.content == "\u200B") {
                            focusedBlockId = lastBlock.id
                        } else {
                            val newBlockId = UUID.randomUUID().toString()
                            blocks.add(SandboxBlock(id = newBlockId, type = BlockType.TEXT, content = "\u200B"))
                            focusedBlockId = newBlockId
                        }
                    })
                }
            )
        }

        Box(modifier = Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding()) {
            com.example.loom.ui.home.components.LoomSnackbarHost(snackbarHostState)
        }
    
        // The picked blocks: what to do with them
        if (selecting) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp),
                shape = RoundedCornerShape(18.dp), tonalElevation = 6.dp, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${selectedIds.size} selected", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp).weight(1f))
                    TextButton(enabled = selectedIds.isNotEmpty(), onClick = { copyPicked(); endSelect() }) { Text("Copy") }
                    TextButton(enabled = selectedIds.isNotEmpty(), onClick = { copyPicked(); blocks.removeAll { it.id in selectedIds }; endSelect() }) { Text("Cut") }
                    TextButton(enabled = selectedIds.isNotEmpty(), onClick = {
                        val list = picked(); val last = blocks.indexOfLast { it.id in selectedIds }
                        if (last != -1) blocks.addAll(last + 1, reIdBlocks(list)); endSelect()
                    }) { Text("Duplicate") }
                    TextButton(enabled = selectedIds.isNotEmpty(), onClick = { movingBlocks = picked() }) { Text("Move") }
                    TextButton(enabled = selectedIds.isNotEmpty(), onClick = { blocks.removeAll { it.id in selectedIds }; endSelect() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { endSelect() }) { Text("Done") }
                }
            }
        }
    }

    pendingImport?.let { imported ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { com.example.loom.ui.home.components.DialogTitle("Replace this page?") },
            text = { Text("The ${imported.size} imported blocks replace everything on this page. You can undo it right after.") },
            confirmButton = {
                com.example.loom.ui.home.components.DialogActions(onCancel = { pendingImport = null }) {
                    com.example.loom.ui.home.components.DialogButton(onClick = { pendingImport = null; replacePage(imported) }) { Text("Replace") }
                }
            }
        )
    }

    if (showPasteMarkdownDialog) {
        AlertDialog(
            onDismissRequest = { showPasteMarkdownDialog = false },
            title = { Text("Paste Markdown") },
            text = {
                OutlinedTextField(
                    value = pastedMarkdownText,
                    onValueChange = { pastedMarkdownText = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp, max = 300.dp),
                    placeholder = { Text("Paste your markdown here...") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (pastedMarkdownText.isNotBlank()) {
                        pendingImport = parseMarkdownToBlocks(pastedMarkdownText)
                    }
                    pastedMarkdownText = ""
                    showPasteMarkdownDialog = false
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { pastedMarkdownText = ""; showPasteMarkdownDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSaveTemplateDialog) {
        AlertDialog(
            onDismissRequest = { showSaveTemplateDialog = false; templateNameInput = "" },
            title = { Text("Save Space Layout") },
            text = {
                Column {
                    Text("Save this space's current layout to use as a template later.", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = templateNameInput,
                        onValueChange = { templateNameInput = it },
                        placeholder = { Text("e.g., Weekly Workout Plan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (templateNameInput.isNotBlank()) {
                        com.example.loom.util.TemplateManager.saveCustomTemplate(context, templateNameInput.trim(), spaceIcon, cleanBlocksForDB(blocks.toList()))
                        val saved = templateNameInput.trim()
                        showSaveTemplateDialog = false
                        templateNameInput = ""
                        scope.launch { snackbarHostState.showSnackbar("Layout \"$saved\" saved") }
                    }
                }) { Text("Save Template") }
            },
            dismissButton = { TextButton(onClick = { showSaveTemplateDialog = false; templateNameInput = "" }) { Text("Cancel") } }
        )
    }

    if (showBannerPicker) {
        var hue by remember { mutableFloatStateOf(210f) }
        var saturation by remember { mutableFloatStateOf(0.9f) }
        var value by remember { mutableFloatStateOf(0.9f) }

        AlertDialog(
            onDismissRequest = { showBannerPicker = false },
            title = { Text("Select Cover Color") },
            text = {
                Column {
                    Box(modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(8.dp)).background(Color.hsv(hue, 1f, 1f))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                saturation = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                value = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                saturation = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                value = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                            }
                        }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRect(Brush.horizontalGradient(listOf(Color.White, Color.Transparent)))
                            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                            drawCircle(Color.White, 6.dp.toPx(), Offset(saturation * size.width, (1f - value) * size.height), style = Stroke(2.dp.toPx()))
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Canvas(modifier = Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(50))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                hue = (offset.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                hue = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            }
                        }
                    ) {
                        drawRect(Brush.horizontalGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                        drawCircle(Color.White, 12.dp.toPx(), Offset((hue / 360f) * size.width, size.height / 2), style = Stroke(3.dp.toPx()))
                    }

                    Spacer(Modifier.height(16.dp))
                    Button(modifier = Modifier.fillMaxWidth(), onClick = {
                        val pickedColor = Color.hsv(hue, saturation, value)
                        val hex = String.format("#%06X", (0xFFFFFF and pickedColor.toArgb()))
                        bannerUrl = hex
                        showBannerPicker = false
                    }) { Text("Apply Color") }

                    TextButton(modifier = Modifier.fillMaxWidth(), onClick = { bannerUrl = ""; showBannerPicker = false }) { Text("Remove Cover", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = { TextButton(onClick = { showBannerPicker = false }) { Text("Close") } }
        )
    }

    if (showIconPicker) {
        // The same picker as the laptop (emojis, doodles, the icon pack); a colour tap recolours at once
        com.example.loom.ui.components.LoomIconPicker(
            current = spaceIcon,
            onPick = { spaceIcon = it },
            onDismiss = { showIconPicker = false },
            onRemove = { spaceIcon = ""; showIconPicker = false }
        )
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DiscouragedApi") // --- FIX: Intentional resource fetching ---
@Composable
fun SpaceIconPicker(
    initialIcon: String,
    onIconSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    val iconParts = initialIcon.split("|")
    val initialColorHex = if (iconParts.size == 2) iconParts[1] else "#607D8B"
    // --- FIX: Extract the initial icon name to track selection before saving ---
    val initialIconName = if (iconParts.size == 2) iconParts[0] else ""
    var selectedIconName by remember { mutableStateOf(initialIconName) }

    val initialColor = try { Color(initialColorHex.toColorInt()) } catch (_: Exception) { Color(0xFF607D8B) }
    val hsv = remember { FloatArray(3).apply { android.graphics.Color.colorToHSV(initialColor.toArgb(), this) } }

    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }
    val selectedColor = Color.hsv(hue, saturation, value)

    var selectedCategory by remember { mutableStateOf("All") }

    val iconLibrary = DoodleLibrary

    val categoriesList = listOf("All") + iconLibrary.keys.toList()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Select Icon", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(12.dp))
                        Box(modifier = Modifier.size(16.dp).clip(CircleShape).background(selectedColor).border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha=0.2f), CircleShape))
                    }
                    TextButton(onClick = { onIconSelected("") }, contentPadding = PaddingValues(0.dp)) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier.fillMaxWidth().height(100.dp).clip(RoundedCornerShape(8.dp)).background(Color.hsv(hue, 1f, 1f))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                saturation = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                value = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                saturation = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                value = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(Brush.horizontalGradient(listOf(Color.White, Color.Transparent)))
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                        drawCircle(Color.White, 6.dp.toPx(), Offset(saturation * size.width, (1f - value) * size.height), style = Stroke(2.dp.toPx()))
                    }
                }

                Spacer(Modifier.height(12.dp))

                Canvas(
                    modifier = Modifier.fillMaxWidth().height(24.dp).clip(RoundedCornerShape(50))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                hue = (offset.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                hue = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            }
                        }
                ) {
                    drawRect(Brush.horizontalGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                    drawCircle(Color.White, 10.dp.toPx(), Offset((hue / 360f) * size.width, size.height / 2), style = Stroke(3.dp.toPx()))
                }

                Spacer(modifier = Modifier.height(16.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    lazyRowItems(categoriesList) { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(category, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                                selectedLabelColor = MaterialTheme.colorScheme.surface,
                                containerColor = Color.Transparent,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = null
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))

                val iconsToShow = if (selectedCategory == "All") {
                    iconLibrary.values.flatten()
                } else {
                    iconLibrary[selectedCategory] ?: emptyList()
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 44.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(iconsToShow) { iconName ->
                        val resId = remember(iconName) { context.resources.getIdentifier(iconName, "drawable", context.packageName) }

                        if (resId != 0) {
                            val isSelected = selectedIconName == iconName
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                                    .border(if (isSelected) 2.dp else 0.dp, if (isSelected) selectedColor else Color.Transparent, RoundedCornerShape(8.dp))
                                    .clickable {
                                        // --- FIX: Only track the selection internally, do not trigger save yet ---
                                        selectedIconName = iconName
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(id = resId),
                                    contentDescription = null,
                                    tint = selectedColor,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }

                // --- FIX: Added explicit Action Row to save the configuration ---
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = selectedIconName.isNotBlank(),
                    onClick = {
                        val hexColor = String.format("#%06X", (0xFFFFFF and selectedColor.toArgb()))
                        onIconSelected("$selectedIconName|$hexColor")
                    }
                ) {
                    Text("Save Icon & Color")
                }
            }
        }
    }
}

/** Index of the top-level block that is [id] or contains it somewhere in its children; -1 if absent. */
private fun topLevelIndexOf(blocks: List<SandboxBlock>, id: String): Int {
    fun contains(block: SandboxBlock): Boolean = block.id == id || block.children.any { contains(it) }
    return blocks.indexOfFirst { contains(it) }
}


/** Words in the page's text (nested blocks included), for the page menu. */
private fun countWords(blocks: List<SandboxBlock>): Int = blocks.sumOf { b ->
    b.content.replace(ZWSP, " ").split(Regex("\\s+")).count { it.isNotBlank() } + countWords(b.children)
}

/** The doodle icons (drawables, tinted), by category: space icons, habits and callouts */
val DoodleLibrary: Map<String, List<String>> = linkedMapOf(
    "Arrows" to listOf("arrow", "arrow_circle_down", "arrow_circle_left", "arrow_circle_right", "arrow_circle_up", "arrow_down", "arrow_left", "arrow_right", "arrow_single_down", "arrow_single_left", "arrow_single_right", "arrow_single_up", "arrow_square_down", "arrow_square_left", "arrow_square_right", "arrow_square_up", "backward", "chevrons", "chevrons_down", "chevrons_left", "chevrons_right", "forward"),
    "Currency" to listOf("dollar", "euro", "franc", "pound", "ruble", "rupee"),
    "E-Commerce" to listOf("bag", "bag_2", "basket", "box", "box_2", "card", "card_2", "card_3", "cart", "cart_delete", "cart_remove", "conveyor_belt", "factory", "hand_truck", "location", "offer", "qr", "sale", "shop", "shopping_cart", "shopping_cart_2", "shopping_cart_3", "tag", "tag_2", "truck"),
    "Emojis" to listOf("confused_emoji", "cool_emoji", "crying_emoji", "grinning_squinting_emoji", "happy_emoji", "heart_eyes_emoji", "laugh_emoji", "sad_emoji", "shocked_emoji", "smiling_emoji", "smiling_with_eyes_emoji", "surprised_emoji"),
    "Files" to listOf("doc", "doc_remove", "file", "file_attachment", "file_audio", "file_code", "file_contract", "file_figma", "file_form", "file_image", "file_image_2", "file_invoice", "file_list", "file_mp4", "file_notes", "file_spreadsheet", "file_text", "file_vector", "folder", "folder_delete", "folder_empty", "folder_remove", "png"),
    "Finance" to listOf("bank", "bill", "cash", "coin", "coin_2", "diamond", "money_plant", "piggy_bank", "safe", "saving", "trend", "trend_down", "trend_down_square"),
    "Food" to listOf("burger", "cake", "candy", "cutlery", "dish", "drink", "egg", "fork", "ice_cream", "pizza", "pizza_2", "popsicle", "spoon"),
    "Gender" to listOf("bisexual", "femaile", "gay", "genderless", "hetro", "intersex", "lesbian", "male", "non_binary_transgender", "other_gender", "transgender", "transgender_2"),
    "Gestures" to listOf("clap", "folded_hands", "free_drag", "hand", "horizontal_scroll", "multi_touch", "ok", "page_move", "point", "point_down", "point_left", "point_right", "rotate", "scan", "scan_fingerprint", "screen_rotate", "scroll", "scroll_down", "scroll_left", "scroll_left_1", "swipe_left", "swipe_right", "tap", "tap_1", "thumbs", "thumbs_down", "touch_hold", "transform", "vibrate", "_2", "_2_double_tap", "_2_scroll_left", "_2_scroll_right", "_2_scroll_up", "_2_scroll_up_1", "_2_tap_1", "_2_touch_hold", "_3", "_3_scroll_down", "_3_scroll_up", "_3_tap_scroll"),
    "Health" to listOf("blood", "bottle", "dropper", "first", "firstaid_2", "flask", "heart_beat", "injection", "lungs", "medical_logo", "microscope", "pills", "stethoscope", "tablet", "test_tube", "tooth"),
    "Interface" to listOf("analytics", "at_the_rate", "bell", "bell_2", "bluetooth", "bookmark", "bot", "bug", "bulb", "calculator", "calendar", "call", "camera", "caution", "center_align", "center_align_2", "checklist", "chip", "clock", "cloud", "cloud_down", "coffee_cup_1", "coffee_cup_2", "cookie", "copy", "crop", "cross", "cut", "dashboard", "dashboard_2", "dashboard_3", "dashboard_4", "delete", "download", "drawer", "eject", "eraser", "filter", "flag", "flag_2", "flip", "floppy", "gift", "globe", "grid", "grid_2", "headphone", "heart", "hide", "home", "home_1", "info", "key", "layer", "left_align", "left_align_2", "link", "list", "lock", "login", "logout", "magic_wand", "mail", "mail_gift", "mail_open", "mail_surprise", "map", "maximize", "megaphone", "menu", "menu_2", "message", "message_2", "mic", "mic_2", "minimize", "move", "movie_clapper", "music", "music_2", "music_3", "mute", "navigation", "navigation_2", "note", "paint_brush", "paint_brush_2", "paint_bucket", "paint_roller", "paper_clip", "paper_clip_2", "paste", "pause", "pen", "pencil", "pencil_2", "pencil_3", "pencil_ruler", "pen_tool", "phone", "phone_setting", "photo", "pie", "pin", "play", "puzzle", "puzzle_2", "qr", "question", "question_2", "record", "rectangle", "right_align", "right_align_2", "rss", "ruler", "search", "send", "send_2", "send_3", "server", "setting", "setting_2", "setting_3", "shape", "shield", "shield_2", "shuffle", "signal", "speaker", "square", "star", "stopwatch", "suitcase", "switch_1", "sync", "target", "target_2", "tick", "tick_2", "unhide", "upload", "user", "user_caution", "user_delete", "user_female", "user_male", "user_remove", "video_camera", "zap", "zoom_in"),
    "Logos" to listOf("apple", "behance", "codepen", "dribbble", "dropbox", "facebook", "facebook_2", "fb_messenger", "google", "instagram", "linkedin", "paypal", "pinterest", "product_hunt", "skype", "snapchat", "spotify", "tik_tok", "tumblr", "twitch", "uber", "webflow"),
    "Misc" to listOf("automation", "bus", "car", "fire", "hot_air_balloon", "plane", "rocket", "satellite", "ship", "trophy"),
    "Objects" to listOf("anchor", "balloon", "balloon_2", "crown", "flashlight", "frame", "guitar", "sofa", "tv"),
    "Weather" to listOf("night", "rain_heavy", "rain_light", "snow", "snowflake", "snowman", "sun", "sun_2", "sun_3", "sun_4", "sunny", "thunderstorm", "tornado")
)

/** Blocks copied in Loom (pasted with their content; other apps get them as Markdown) */
object BlockClipboard {
    var blocks: List<SandboxBlock> = emptyList()
}
