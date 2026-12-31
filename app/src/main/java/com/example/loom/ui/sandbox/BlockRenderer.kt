package com.example.loom.ui.sandbox

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.toColorInt
import com.example.loom.data.models.BlockType
import com.example.loom.data.models.SandboxBlock
import com.example.loom.data.models.SandboxSpace
import com.example.loom.data.models.TextFormatSpan
import com.example.loom.ui.sandbox.blocks.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BlockRenderer(
    block: SandboxBlock,
    numberIndex: Int,
    allSpaces: List<SandboxSpace>,
    currentSpaceId: String,
    recentTableColors: MutableList<Color>,
    focusRequesters: MutableMap<String, FocusRequester>,
    focusTargetId: String?,
    allBlocks: List<SandboxBlock>,
    isWidgetMode: Boolean = false,
    isReadOnly: Boolean = false,
    onScrollToBlock: (String) -> Unit,
    onMove: (Int) -> Unit,
    onFocusRequest: (String) -> Unit,
    onScrollToTop: () -> Unit,
    onNavigateToSpace: (String) -> Unit,
    onCreateLinkedSpace: () -> String,
    onUpdate: (SandboxBlock) -> Unit,
    onSplitBlock: (String, BlockType, String) -> Unit,
    onDeleteBlock: (remainder: String, deleteEntirely: Boolean) -> Unit,
    onDuplicate: (() -> Unit)? = null,
    /** Pick several blocks (copy, cut, duplicate, delete), and paste copied ones below this one */
    onStartSelect: (() -> Unit)? = null,
    onMoveTo: (() -> Unit)? = null,
    onPasteBelow: (() -> Unit)? = null
) {
    val currentBlock by rememberUpdatedState(block)
    val context = LocalContext.current
    // Registered while this block is composed (lazy items come and go): writing the shared map during
    // composition and never removing entries left requesters for blocks no longer on screen.
    val focusRequester = remember(block.id) { FocusRequester() }
    DisposableEffect(block.id) {
        focusRequesters[block.id] = focusRequester
        onDispose { if (focusRequesters[block.id] === focusRequester) focusRequesters.remove(block.id) }
    }
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    var textState by remember { mutableStateOf(TextFieldValue(buildAnnotated(block.content, block.textFormats), TextRange(block.content.length))) }
    var showMenu by remember { mutableStateOf(false) }
    var commandQuery by remember { mutableStateOf("") }
    var isProcessingEnter by remember { mutableStateOf(false) }

    val isFocused = focusTargetId == block.id

    LaunchedEffect(block.content, block.textFormats) {
        if (textState.text != block.content) {
            textState = TextFieldValue(
                annotatedString = buildAnnotated(block.content, block.textFormats),
                selection = TextRange(block.content.length)
            )
        }
    }

    val mediaScope = rememberCoroutineScope()
    val latestBlock by rememberUpdatedState(currentBlock)
    val mediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            mediaScope.launch {
                val localUrl = copyMediaToLocal(context, it)
                if (localUrl != null && !isReadOnly) onUpdate(latestBlock.copy(url = localUrl))
            }
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            mediaScope.launch {
                val localUrl = copyMediaToLocal(context, it)
                if (localUrl != null && !isReadOnly) onUpdate(latestBlock.copy(url = localUrl))
            }
        }
    }

    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    // True when the text field itself has focus (e.g. the user tapped it): then keep their cursor
    var fieldHasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(isFocused, block.type) {
        if (isFocused && !isReadOnly && !fieldHasFocus) {
            try {
                focusRequester.requestFocus()
                keyboardController?.show()
            } catch (_: Exception) {}
            textState = textState.copy(selection = TextRange(textState.text.length))
        }
    }

    val applyFormat: (String, String) -> Unit = applyFormat@{ type, value ->
        if (isReadOnly) return@applyFormat
        val selStart = textState.selection.min
        val selEnd = textState.selection.max
        val overlapping = currentBlock.textFormats.filter { it.type == type && maxOf(it.start, selStart) < minOf(it.end, selEnd) }
        val cleared = currentBlock.textFormats - overlapping.toSet()

        val newFormats = if (value.isNotEmpty()) {
            cleared + TextFormatSpan(selStart, selEnd, type, value)
        } else if (type in listOf("BOLD", "ITALIC", "STRIKE", "UNDERLINE")) {
            if (overlapping.isNotEmpty()) cleared else cleared + TextFormatSpan(selStart, selEnd, type, "")
        } else {
            cleared
        }

        onUpdate(currentBlock.copy(textFormats = newFormats))
        textState = textState.copy(annotatedString = buildAnnotated(textState.text, newFormats))
    }

    val handleTextChange: (TextFieldValue) -> Unit = handleTextChange@{ newTextState ->
        if (isReadOnly) return@handleTextChange

        val newText = newTextState.text
        val oldText = textState.text
        var newFormats = currentBlock.textFormats

        if (newText != oldText) {
            newFormats = adjustFormats(oldText, newText, currentBlock.textFormats, newTextState.selection.start)
        }

        val needsZWSP = block.type in listOf(BlockType.TEXT, BlockType.HEADING, BlockType.HEADING_2, BlockType.HEADING_3, BlockType.HEADING_4, BlockType.BULLET, BlockType.NUMBER, BlockType.TODO, BlockType.QUOTE, BlockType.CALLOUT, BlockType.TOGGLE, BlockType.IMAGE, BlockType.AUDIO, BlockType.FILE, BlockType.SPACE, BlockType.LINK, BlockType.PROGRESS, BlockType.MATH, BlockType.VIDEO, BlockType.KANBAN, BlockType.SKETCH, BlockType.GALLERY, BlockType.CARD, BlockType.TIMELINE)
        if (!needsZWSP) {
            textState = newTextState.copy(annotatedString = buildAnnotated(newText, newFormats))
            onUpdate(currentBlock.copy(content = newText, textFormats = newFormats))
        } else if (newText != block.content) {
            val cleanCurrent = newText.removePrefix(ZWSP)

            when (cleanCurrent) {
                "# " -> { textState = TextFieldValue(ZWSP, TextRange(1)); onUpdate(currentBlock.copy(type = BlockType.HEADING, content = ZWSP, textFormats = emptyList())); return@handleTextChange }
                "## " -> { textState = TextFieldValue(ZWSP, TextRange(1)); onUpdate(currentBlock.copy(type = BlockType.HEADING_2, content = ZWSP, textFormats = emptyList())); return@handleTextChange }
                "### " -> { textState = TextFieldValue(ZWSP, TextRange(1)); onUpdate(currentBlock.copy(type = BlockType.HEADING_3, content = ZWSP, textFormats = emptyList())); return@handleTextChange }
                "#### " -> { textState = TextFieldValue(ZWSP, TextRange(1)); onUpdate(currentBlock.copy(type = BlockType.HEADING_4, content = ZWSP, textFormats = emptyList())); return@handleTextChange }
                "- " -> { textState = TextFieldValue(ZWSP, TextRange(1)); onUpdate(currentBlock.copy(type = BlockType.BULLET, content = ZWSP, textFormats = emptyList())); return@handleTextChange }
                "1. " -> { textState = TextFieldValue(ZWSP, TextRange(1)); onUpdate(currentBlock.copy(type = BlockType.NUMBER, content = ZWSP, textFormats = emptyList())); return@handleTextChange }
                "[] " -> { textState = TextFieldValue(ZWSP, TextRange(1)); onUpdate(currentBlock.copy(type = BlockType.TODO, content = ZWSP, textFormats = emptyList())); return@handleTextChange }
                "> " -> { textState = TextFieldValue(ZWSP, TextRange(1)); onUpdate(currentBlock.copy(type = BlockType.QUOTE, content = ZWSP, textFormats = emptyList())); return@handleTextChange }
            }

            if (!newText.startsWith(ZWSP) || newText.isEmpty()) {
                val isDeletion = newText.length < oldText.length

                if (isDeletion) {
                    val remainder = newText.replace(ZWSP, "")

                    if (block.type in listOf(BlockType.CARD, BlockType.TIMELINE, BlockType.IMAGE, BlockType.AUDIO, BlockType.FILE, BlockType.SPACE, BlockType.LINK, BlockType.PROGRESS, BlockType.MATH, BlockType.VIDEO, BlockType.KANBAN, BlockType.SKETCH, BlockType.GALLERY)) {
                        val safeText = ZWSP + remainder
                        textState = newTextState.copy(annotatedString = buildAnnotated(safeText, newFormats), selection = TextRange(1.coerceAtMost(safeText.length)))
                        onUpdate(currentBlock.copy(content = safeText, textFormats = newFormats))
                        return@handleTextChange
                    }

                    if (block.type in listOf(BlockType.HEADING, BlockType.HEADING_2, BlockType.HEADING_3, BlockType.HEADING_4, BlockType.BULLET, BlockType.NUMBER, BlockType.TODO, BlockType.QUOTE, BlockType.CALLOUT, BlockType.TOGGLE)) {
                        textState = newTextState.copy(
                            annotatedString = buildAnnotated(ZWSP + remainder, newFormats),
                            selection = TextRange(1)
                        )
                        onUpdate(currentBlock.copy(type = BlockType.TEXT, content = ZWSP + remainder, textFormats = newFormats))
                        return@handleTextChange
                    }

                    onDeleteBlock(remainder, false)
                    keyboardController?.show()
                    return@handleTextChange

                } else {
                    val restoredText = ZWSP + newText.replace(ZWSP, "")
                    val newCursor = newTextState.selection.start.coerceAtLeast(1)

                    textState = newTextState.copy(
                        annotatedString = buildAnnotated(restoredText, newFormats),
                        selection = TextRange(newCursor)
                    )
                    onUpdate(currentBlock.copy(content = restoredText, textFormats = newFormats))
                    return@handleTextChange
                }
            }

            val newlyAddedNewline = newText.length > oldText.length && newText.count { it == '\n' } > oldText.count { it == '\n' }

            if (newlyAddedNewline) {
                if (isProcessingEnter) return@handleTextChange
                isProcessingEnter = true

                val parts = newText.substring(1).split('\n', limit = 2)
                val currentLine = parts[0]
                val nextContent = ZWSP + (parts.getOrNull(1) ?: "")

                if (isWidgetMode && block.type == BlockType.CARD) {
                    isProcessingEnter = false
                    return@handleTextChange
                }
                if (currentLine.isEmpty() && block.type != BlockType.TEXT && block.type != BlockType.TOGGLE && block.type != BlockType.CARD) {
                    textState = newTextState.copy(text = ZWSP, selection = TextRange(1))
                    onUpdate(currentBlock.copy(type = BlockType.TEXT, content = ZWSP, textFormats = emptyList()))
                    scope.launch { delay(50.milliseconds); isProcessingEnter = false }
                } else {
                    val nextType = if (block.type in listOf(BlockType.TODO, BlockType.BULLET, BlockType.NUMBER)) block.type else BlockType.TEXT

                    textState = TextFieldValue(
                        annotatedString = buildAnnotated(ZWSP + currentLine, newFormats),
                        selection = TextRange((ZWSP + currentLine).length)
                    )

                    onSplitBlock(ZWSP + currentLine, nextType, nextContent)
                    scope.launch { delay(50.milliseconds); isProcessingEnter = false }
                }
            } else {
                isProcessingEnter = false
                textState = newTextState.copy(annotatedString = buildAnnotated(newText, newFormats))
                onUpdate(currentBlock.copy(content = newText, textFormats = newFormats))

                val slashIndex = cleanCurrent.lastIndexOf('/')
                if (slashIndex != -1 && !cleanCurrent.substring(slashIndex).contains(' ')) {
                    showMenu = true
                    commandQuery = cleanCurrent.substring(slashIndex + 1).lowercase(Locale.ROOT)
                } else {
                    showMenu = false
                    commandQuery = ""
                }
            }
        } else {
            textState = newTextState.copy(annotatedString = buildAnnotated(newText, newFormats))
        }
    }

    val commonModifier = Modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = 24.dp)
        .focusRequester(focusRequester)
        .onFocusChanged { state ->
            fieldHasFocus = state.isFocused
            if (state.isFocused) onFocusRequest(block.id)
        }

    val placeholderUI: @Composable (innerTextField: @Composable () -> Unit) -> Unit = { inner ->
        Box {
            if (textState.text.replace(ZWSP, "").isEmpty() && isFocused) {
                val hint = when(block.type) {
                    BlockType.HEADING -> "Heading 1"
                    BlockType.HEADING_2 -> "Heading 2"
                    BlockType.HEADING_3 -> "Heading 3"
                    BlockType.HEADING_4 -> "Heading 4"
                    BlockType.IMAGE, BlockType.AUDIO, BlockType.FILE -> "Write a caption..."
                    BlockType.VIDEO -> "Video caption..."
                    BlockType.SPACE -> "Space Link"
                    BlockType.LINK -> "Web Link"
                    BlockType.PROGRESS -> "Task Name"
                    BlockType.MATH -> "E = mc^2"
                    BlockType.SKETCH -> "Canvas Notes"
                    BlockType.KANBAN -> "Board Name"
                    BlockType.CARD -> "Widget Name"
                    else -> "Type '/' for commands"
                }
                Text(hint, color = Color.LightGray, fontStyle = if (block.type == BlockType.MATH) FontStyle.Italic else FontStyle.Normal)
            }
            inner()
        }
    }

    val isTextBased = block.type in listOf(BlockType.TEXT, BlockType.HEADING, BlockType.HEADING_2, BlockType.HEADING_3, BlockType.HEADING_4, BlockType.BULLET, BlockType.NUMBER, BlockType.TODO, BlockType.QUOTE, BlockType.CALLOUT, BlockType.TOGGLE)
    var isDragging by remember { mutableStateOf(false) }

    val isEmptyText = block.type == BlockType.TEXT && textState.text.replace(ZWSP, "").trim().isEmpty()

    val hideDragHandle = (isWidgetMode && block.type == BlockType.CARD) || isReadOnly
    val showHandle = when {
        hideDragHandle -> false
        isTextBased -> !isEmptyText && (isFocused || isDragging)
        else -> true
    }

    val elevation by animateDpAsState(if (isDragging) 6.dp else 0.dp, label = "drag_elevation")
    val bgColor = if (isDragging) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else Color.Transparent

    var rowModifier = Modifier.fillMaxWidth()
    if (isDragging) {
        rowModifier = rowModifier.zIndex(1f).shadow(elevation, RoundedCornerShape(8.dp)).background(bgColor, RoundedCornerShape(8.dp))
    }

    Row(modifier = rowModifier, verticalAlignment = Alignment.Top) {
        val handleTopPadding = when (block.type) {
            BlockType.HEADING -> 20.dp
            BlockType.HEADING_2 -> 16.dp
            BlockType.HEADING_3 -> 12.dp
            BlockType.HEADING_4 -> 10.dp
            BlockType.IMAGE, BlockType.VIDEO, BlockType.AUDIO, BlockType.FILE, BlockType.SPACE, BlockType.LINK, BlockType.CARD -> 22.dp
            BlockType.SKETCH, BlockType.KANBAN, BlockType.CALENDAR, BlockType.TABLE -> 16.dp
            BlockType.DIVIDER -> 6.dp
            else -> 6.dp
        }

        var dragOffset by remember { mutableFloatStateOf(0f) }

        if (!hideDragHandle) {
            Box(
                modifier = Modifier
                    .width(28.dp)
                    .padding(top = handleTopPadding)
                    .pointerInput(block.id) {
                        if (!isReadOnly) {
                            detectVerticalDragGestures(
                                onDragStart = { isDragging = true },
                                onDragEnd = { isDragging = false; dragOffset = 0f },
                                onDragCancel = { isDragging = false; dragOffset = 0f }
                            ) { change, dragAmount ->
                                change.consume()
                                dragOffset += dragAmount
                                if (dragOffset > 40f) { onMove(1); dragOffset = 0f }
                                else if (dragOffset < -40f) { onMove(-1); dragOffset = 0f }
                            }
                        }
                    },
                contentAlignment = Alignment.TopStart
            ) {
                // Tap the handle for block actions; drag it to reorder
                var showHandleMenu by remember { mutableStateOf(false) }
                val menuDates = LocalSpacesDates.current
                if (showHandle) {
                    Icon(
                        Icons.Default.DragIndicator, "Drag to reorder, tap for options", tint = Color.LightGray,
                        modifier = Modifier.size(20.dp).pointerInput(block.id) {
                            if (!isReadOnly) detectTapGestures(onTap = { showHandleMenu = true })
                        }
                    )
                }
                DropdownMenu(expanded = showHandleMenu, onDismissRequest = { showHandleMenu = false }, modifier = Modifier.width(300.dp)) {
                    // The laptop's line menu: Turn into, Duplicate, Move, Indent, Colour, Delete
                    Text("Turn into", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp))
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                        BLOCK_CHOICES.forEach { c ->
                            Box(Modifier.clip(RoundedCornerShape(10.dp)).then(if (c.type == block.type) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)) else Modifier)
                                .clickable(onClickLabel = "Turn into ${c.label}") {
                                    showHandleMenu = false
                                    var nb = currentBlock.copy(type = c.type, isExpanded = if (c.type == BlockType.TOGGLE) true else currentBlock.isExpanded,
                                        dateSystem = if (c.type in DATE_BLOCKS && currentBlock.dateSystem == null) (if (menuDates.jalali) "JALALI" else "GREGORIAN") else currentBlock.dateSystem)
                                    if (c.type == BlockType.TABLE && nb.tableData.isEmpty()) nb = nb.copy(tableData = List(3) { List(3) { encodeCell(TableCellData()) } })
                                    onUpdate(nb)
                                }.padding(3.dp)) { BlockIcon(c.type, 30.dp) }
                        }
                    }
                    if (onDuplicate != null) DropdownMenuItem(text = { Text("Duplicate") }, onClick = { showHandleMenu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text("Move up") }, onClick = { showHandleMenu = false; onMove(-1) })
                    DropdownMenuItem(text = { Text("Move down") }, onClick = { showHandleMenu = false; onMove(1) })
                    // Indent the line (as Tab / Shift+Tab on the laptop)
                    DropdownMenuItem(text = { Text("Indent") }, enabled = block.indent < 6, onClick = { showHandleMenu = false; onUpdate(currentBlock.copy(indent = block.indent + 1)) })
                    DropdownMenuItem(text = { Text("Outdent") }, enabled = block.indent > 0, onClick = { showHandleMenu = false; onUpdate(currentBlock.copy(indent = block.indent - 1)) })
                    if (isTextBased) {
                        Text("Colour", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 4.dp))
                        // Text colour and highlight for the whole line (the laptop's swatches)
                        fun colour(kind: String, hex: String) {
                            val without = currentBlock.textFormats.filter { it.type != kind }
                            onUpdate(currentBlock.copy(textFormats = if (hex.isEmpty()) without else without + TextFormatSpan(0, currentBlock.content.length, kind, hex)))
                        }
                        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                            listOf("" to "Default", "#E53935" to "Red", "#FB8C00" to "Orange", "#43A047" to "Green", "#1E88E5" to "Blue", "#8E24AA" to "Purple", "#757575" to "Grey").forEach { (hex, name) ->
                                Box(Modifier.size(30.dp).clip(CircleShape).clickable(onClickLabel = "Text colour $name") { showHandleMenu = false; colour("COLOR", hex) }, contentAlignment = Alignment.Center) {
                                    Text("A", fontWeight = FontWeight.Bold, color = if (hex.isEmpty()) MaterialTheme.colorScheme.onSurface else Color(android.graphics.Color.parseColor(hex)))
                                }
                            }
                        }
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                            listOf("" to "None", "#FFF17680" to "Yellow", "#A5D6A780" to "Green", "#90CAF980" to "Blue", "#F48FB180" to "Pink").forEach { (hex, name) ->
                                Box(Modifier.size(30.dp).clip(CircleShape).background(if (hex.isEmpty()) Color.Transparent else Color(android.graphics.Color.parseColor("#" + hex.drop(7) + hex.substring(1, 7))))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape).clickable(onClickLabel = "Highlight $name") { showHandleMenu = false; colour("HIGHLIGHT", hex) }, contentAlignment = Alignment.Center) {
                                    if (hex.isEmpty()) Text("⊘", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (onMoveTo != null) DropdownMenuItem(text = { Text("Move to…") }, onClick = { showHandleMenu = false; onMoveTo() })
                    if (onStartSelect != null) DropdownMenuItem(text = { Text("Select blocks") }, onClick = { showHandleMenu = false; onStartSelect() })
                    if (onPasteBelow != null) DropdownMenuItem(text = { Text("Paste blocks below") }, onClick = { showHandleMenu = false; onPasteBelow() })
                    DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, onClick = { showHandleMenu = false; onDeleteBlock("", true) })
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (isTextBased) {
                val textStyle = when (block.type) {
                    BlockType.HEADING -> MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    BlockType.HEADING_2 -> MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    BlockType.HEADING_3 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    BlockType.HEADING_4 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    BlockType.QUOTE -> MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onBackground, fontSize = 18.sp)
                    BlockType.CALLOUT -> MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
                    BlockType.TOGGLE -> MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    BlockType.TODO -> MaterialTheme.typography.bodyLarge.copy(color = if (block.isChecked) Color.Gray else MaterialTheme.colorScheme.onBackground, textDecoration = if (block.isChecked) TextDecoration.LineThrough else null)
                    else -> MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground)
                }.copy(textDirection = TextDirection.Content)
                // A Persian line puts its bullet, number, checkbox or quote bar on the right
                val paragraphRtl = remember(textState.text) { isRtlText(textState.text) }

                val calloutBaseColor = try {
                    if (block.secondaryContent.isNotEmpty()) Color(block.secondaryContent.toColorInt())
                    else Color(0xFF4CAF50)
                } catch (_: Exception) { Color(0xFF4CAF50) }

                val bgColorCallout = if (block.type == BlockType.CALLOUT) calloutBaseColor.copy(alpha = 0.1f) else if (block.type == BlockType.QUOTE) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f) else Color.Transparent
                val shape = if (block.type == BlockType.CALLOUT || block.type == BlockType.QUOTE) RoundedCornerShape(12.dp) else RoundedCornerShape(0.dp)

                val shadowElevation = if (block.type == BlockType.CALLOUT) 16.dp else 0.dp
                val spotShadowColor = if (block.type == BlockType.CALLOUT) calloutBaseColor else Color.Black

                var showCalloutPicker by remember { mutableStateOf(false) }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        color = bgColorCallout, shape = shape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = if (block.type == BlockType.QUOTE || block.type == BlockType.CALLOUT) 4.dp else 0.dp)
                            .shadow(shadowElevation, shape, ambientColor = spotShadowColor, spotColor = spotShadowColor)
                    ) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides if (paragraphRtl) LayoutDirection.Rtl else LocalLayoutDirection.current) {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .then(if (block.type == BlockType.QUOTE) Modifier.height(IntrinsicSize.Min) else Modifier)
                                .padding(if (block.type == BlockType.CALLOUT) 14.dp else if (block.type == BlockType.QUOTE) 16.dp else 0.dp),
                            verticalAlignment = if (block.type == BlockType.CALLOUT) Alignment.CenterVertically else Alignment.Top
                        ) {

                            when (block.type) {
                                BlockType.QUOTE -> {
                                    Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                                    Spacer(Modifier.width(16.dp))
                                }
                                BlockType.BULLET -> {
                                    Text("•", modifier = Modifier.padding(end = 8.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                }
                                BlockType.NUMBER -> {
                                    Text("$numberIndex.", modifier = Modifier.padding(end = 8.dp), fontWeight = FontWeight.Bold)
                                }
                                BlockType.TODO -> {
                                    Icon(
                                        imageVector = if (block.isChecked) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                        contentDescription = if (block.isChecked) "Done" else "Not done",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp).padding(end = 8.dp).clickable { onUpdate(currentBlock.copy(isChecked = !currentBlock.isChecked)) }
                                    )
                                }
                                BlockType.CALLOUT -> {
                                    // The callout's icon: tap for the picker (emojis, doodles, the icon pack), as on the laptop
                                    var pickIcon by remember { mutableStateOf(false) }
                                    Box(Modifier.padding(end = 10.dp).clickable(enabled = !isReadOnly, onClickLabel = "Change icon") { pickIcon = true }) {
                                        com.example.loom.ui.components.LoomIcon(block.icon, 22.dp, fallback = "💡")
                                    }
                                    if (pickIcon) com.example.loom.ui.components.LoomIconPicker(
                                        current = block.icon, onPick = { onUpdate(currentBlock.copy(icon = it)) }, onDismiss = { pickIcon = false }
                                    )
                                }
                                BlockType.TOGGLE -> {
                                    Icon(
                                        imageVector = if (block.isExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = if (block.isExpanded) "Collapse" else "Expand",
                                        modifier = Modifier.size(24.dp).clickable { onUpdate(currentBlock.copy(isExpanded = !block.isExpanded)) }
                                    )
                                }
                                else -> {}
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                BasicTextField(
                                    value = textState, onValueChange = handleTextChange, textStyle = textStyle,
                                    modifier = commonModifier.padding(start = if (block.type == BlockType.TOGGLE) 4.dp else 0.dp),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), decorationBox = placeholderUI,
                                    readOnly = isReadOnly
                                )
                                if (block.type == BlockType.QUOTE) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    BasicTextField(
                                        value = block.secondaryContent, onValueChange = { if (!isReadOnly) onUpdate(currentBlock.copy(secondaryContent = it)) },
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier.align(Alignment.End), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        decorationBox = { inner -> Box { if (block.secondaryContent.isEmpty()) Text("- Author", color = Color.LightGray) else Row{ Text("- "); inner() } } },
                                        readOnly = isReadOnly
                                    )
                                }
                            }

                            if (block.type == BlockType.CALLOUT && !isReadOnly) {
                                IconButton(onClick = { showCalloutPicker = true }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.MoreVert, "Change Color", tint = calloutBaseColor)
                                }
                            }
                        }
                        }
                    }

                    if (block.type == BlockType.TOGGLE && block.isExpanded) {
                        Column(modifier = Modifier.padding(start = 28.dp, top = 4.dp)) {
                            block.children.forEachIndexed { childIndex, childBlock ->
                                val cNumberedIndex = if (childBlock.type == BlockType.NUMBER) {
                                    var cCount = 1
                                    for (i in childIndex - 1 downTo 0) { if (block.children[i].type == BlockType.NUMBER) cCount++ else break }
                                    cCount
                                } else 1

                                key(childBlock.id) {
                                    BlockRenderer(
                                        block = childBlock, numberIndex = cNumberedIndex, allSpaces = allSpaces, currentSpaceId = currentSpaceId, recentTableColors = recentTableColors,
                                        focusRequesters = focusRequesters, focusTargetId = focusTargetId, allBlocks = allBlocks,
                                        isWidgetMode = isWidgetMode, isReadOnly = isReadOnly,
                                        onScrollToBlock = onScrollToBlock,
                                        onMove = { offset ->
                                            val currentIndex = currentBlock.children.indexOfFirst { it.id == childBlock.id }
                                            if (currentIndex != -1) {
                                                val newIndex = currentIndex + offset
                                                if (newIndex in currentBlock.children.indices) {
                                                    val newChildren = currentBlock.children.toMutableList()
                                                    val temp = newChildren[currentIndex]
                                                    newChildren[currentIndex] = newChildren[newIndex]
                                                    newChildren[newIndex] = temp
                                                    onUpdate(currentBlock.copy(children = newChildren))
                                                }
                                            }
                                        },
                                        onFocusRequest = onFocusRequest, onScrollToTop = onScrollToTop, onNavigateToSpace = onNavigateToSpace, onCreateLinkedSpace = onCreateLinkedSpace,
                                        onUpdate = { updatedChild ->
                                            val newChildren = currentBlock.children.toMutableList()
                                            val safeIndex = newChildren.indexOfFirst { it.id == updatedChild.id }
                                            if (safeIndex != -1) { newChildren[safeIndex] = updatedChild; onUpdate(currentBlock.copy(children = newChildren)) }
                                        },
                                        onSplitBlock = { currentContent, nextType, nextContent ->
                                            val newChildren = currentBlock.children.toMutableList()
                                            val safeIndex = newChildren.indexOfFirst { it.id == childBlock.id }
                                            if (safeIndex != -1) {
                                                newChildren[safeIndex] = newChildren[safeIndex].copy(content = currentContent)
                                                val newBlockId = UUID.randomUUID().toString()
                                                newChildren.add(safeIndex + 1, SandboxBlock(id = newBlockId, type = nextType, content = nextContent))
                                                onUpdate(currentBlock.copy(children = newChildren))
                                                onFocusRequest(newBlockId)
                                            }
                                        },
                                        onDeleteBlock = { remainder, deleteEntirely ->
                                            val newChildren = currentBlock.children.toMutableList()
                                            val safeIndex = newChildren.indexOfFirst { it.id == childBlock.id }
                                            if (safeIndex != -1 && safeIndex < newChildren.size) {
                                                if (deleteEntirely) {
                                                    val prevId = if (safeIndex > 0) newChildren[safeIndex - 1].id else block.id
                                                    newChildren.removeAt(safeIndex)
                                                    onUpdate(currentBlock.copy(children = newChildren))
                                                    onFocusRequest(prevId)
                                                    try { focusRequesters[prevId]?.requestFocus() } catch(_:Exception){}
                                                } else if (safeIndex > 0) {
                                                    val prevChild = newChildren[safeIndex - 1]
                                                    val isPrevTextBased = prevChild.type in listOf(BlockType.TEXT, BlockType.HEADING, BlockType.HEADING_2, BlockType.HEADING_3, BlockType.HEADING_4, BlockType.BULLET, BlockType.NUMBER, BlockType.TODO, BlockType.QUOTE, BlockType.CALLOUT, BlockType.TOGGLE)
                                                    if (isPrevTextBased) {
                                                        val prevId = prevChild.id
                                                        newChildren[safeIndex - 1] = prevChild.copy(content = prevChild.content + remainder)
                                                        newChildren.removeAt(safeIndex)
                                                        onUpdate(currentBlock.copy(children = newChildren))
                                                        onFocusRequest(prevId)
                                                        try { focusRequesters[prevId]?.requestFocus() } catch(_:Exception){}
                                                    } else if (remainder.isEmpty()) {
                                                        newChildren.removeAt(safeIndex)
                                                        onUpdate(currentBlock.copy(children = newChildren))
                                                    }
                                                } else if (safeIndex == 0) {
                                                    onUpdate(currentBlock.copy(content = block.content + remainder, children = newChildren.drop(1)))
                                                    onFocusRequest(block.id)
                                                }
                                            }
                                        }
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                            }
                            if (!isReadOnly && block.children.isEmpty()) {
                                TextButton(onClick = { onUpdate(currentBlock.copy(children = listOf(SandboxBlock(content = ZWSP)))) }) { Text("+ Add inside toggle", color = Color.Gray) }
                            }
                        }
                    }

                    if (showCalloutPicker) {
                        CalloutColorPicker(
                            currentBlock = currentBlock,
                            onUpdate = onUpdate,
                            onDismiss = { showCalloutPicker = false }
                        )
                    }
                }
            } else {
                // Locked cards: whatever a block offers, nothing it does may change or delete it
                val onUpdate: (SandboxBlock) -> Unit = if (isReadOnly) { nb -> if (lockedChangeAllowed(block, nb)) onUpdate(nb) } else onUpdate
                val onDeleteBlock: (String, Boolean) -> Unit = if (isReadOnly) { _, _ -> } else onDeleteBlock
                // A date block's own calendar (absent = follow Settings), with its switch, as on the laptop
                val settingsDates = LocalSpacesDates.current
                val blockJalali = block.dateSystem?.let { it == "JALALI" } ?: settingsDates.jalali
                if (block.type in DATE_BLOCKS && !isReadOnly) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                        androidx.compose.material3.OutlinedButton(
                            onClick = { onUpdate(currentBlock.copy(dateSystem = if (blockJalali) "GREGORIAN" else "JALALI")) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp), modifier = Modifier.height(28.dp)
                        ) { Text(if (blockJalali) "Jalali" else "Gregorian", style = MaterialTheme.typography.labelSmall) }
                    }
                }
                androidx.compose.runtime.CompositionLocalProvider(LocalSpacesDates provides settingsDates.copy(jalali = blockJalali)) {
                when (block.type) {
                    BlockType.CALENDAR -> CalendarBlockRenderer(currentBlock, onUpdate, onDeleteBlock)
                    BlockType.SKETCH -> SketchBlockRenderer(currentBlock, textState, handleTextChange, commonModifier, placeholderUI, onUpdate, onDeleteBlock, isReadOnly)
                    BlockType.KANBAN -> KanbanBlockRenderer(currentBlock, textState, handleTextChange, commonModifier, placeholderUI, onUpdate, onDeleteBlock, isReadOnly)
                    BlockType.TABLE -> TableBlockRenderer(currentBlock, recentTableColors, onUpdate, onDeleteBlock)
                    BlockType.DATABASE -> DatabaseBlockRenderer(currentBlock, allSpaces, currentSpaceId, onNavigateToSpace, onUpdate, onDeleteBlock)
                    BlockType.TIMELINE -> TimelineBlockRenderer(currentBlock, allSpaces, currentSpaceId, recentTableColors, focusRequesters, onUpdate, onDeleteBlock, isReadOnly)
                    BlockType.IMAGE -> ImageBlockRenderer(currentBlock, textState, handleTextChange, commonModifier, placeholderUI, mediaLauncher, onDeleteBlock, onUpdate)
                    BlockType.VIDEO -> VideoBlockRenderer(currentBlock, textState, handleTextChange, commonModifier, placeholderUI, videoLauncher, onUpdate, onDeleteBlock)
                    BlockType.AUDIO -> AudioBlockRenderer(currentBlock, textState, handleTextChange, commonModifier, placeholderUI, mediaLauncher, audioLauncher, onUpdate, onDeleteBlock, isReadOnly)
                    BlockType.FILE -> FileBlockRenderer(currentBlock, textState, handleTextChange, commonModifier, placeholderUI, mediaLauncher, onDeleteBlock)
                    BlockType.CHART -> ChartBlockRenderer(currentBlock, textState, onUpdate, onDeleteBlock)
                    BlockType.PROGRESS -> ProgressBlockRenderer(currentBlock, textState, handleTextChange, commonModifier, placeholderUI, onUpdate, onDeleteBlock)
                    BlockType.TIMER -> TimerBlockRenderer(currentBlock, onDeleteBlock, onUpdate, isReadOnly)
                    BlockType.COUNTDOWN -> CountdownBlockRenderer(currentBlock, onUpdate, onDeleteBlock)
                    BlockType.LINK -> LinkBlockRenderer(currentBlock, textState, handleTextChange, commonModifier, placeholderUI, onUpdate, onDeleteBlock)
                    BlockType.BOOKMARK -> BookmarkBlockRenderer(currentBlock, onUpdate, onDeleteBlock)
                    BlockType.GALLERY -> GalleryBlockRenderer(currentBlock, onUpdate, onDeleteBlock)
                    BlockType.CARD -> CardBlockRenderer(currentBlock, textState, handleTextChange, commonModifier, placeholderUI, isWidgetMode, isReadOnly, allSpaces, currentSpaceId, recentTableColors, focusRequesters, focusTargetId, allBlocks, onScrollToBlock, onFocusRequest, onScrollToTop, onNavigateToSpace, onCreateLinkedSpace, onUpdate, onDeleteBlock)
                    BlockType.MATH -> MathBlockRenderer(currentBlock, textState, handleTextChange, commonModifier, placeholderUI, isReadOnly, onUpdate)
                    BlockType.CODE -> CodeBlockRenderer(textState, handleTextChange, commonModifier, isReadOnly, onDeleteBlock, currentBlock, onUpdate)
                    BlockType.SPACE -> SpaceBlockRenderer(currentBlock, isReadOnly, allSpaces, currentSpaceId, onUpdate, onDeleteBlock, onScrollToTop, onNavigateToSpace, onCreateLinkedSpace)
                    BlockType.DIVIDER -> DividerBlockRenderer(isReadOnly, onDeleteBlock)
                    BlockType.TOC -> TocBlockRenderer(textState, handleTextChange, commonModifier, placeholderUI, isReadOnly, allBlocks, onScrollToBlock, onDeleteBlock)
                    // Sealed on the laptop: kept exactly as it is (never shown or saved as text)
                    BlockType.ENCRYPTED -> Text("🔒 Locked with your laptop's password", color = Color.Gray, modifier = Modifier.padding(vertical = 8.dp))
                    else -> {}
                }
                }
            }

            TextFormatToolbar(isFocused && !isReadOnly, textState, currentBlock, recentTableColors, onUpdate, applyFormat)
            val slashDates = LocalSpacesDates.current
            SlashCommandMenu(showMenu, { showMenu = false }, commandQuery) { type ->
                val cleanText = textState.text.substringBeforeLast('/')
                textState = textState.copy(text = cleanText, selection = TextRange(cleanText.length))
                // A new date block starts in the calendar Settings uses (and keeps it)
                val updated = currentBlock.copy(type = type, content = cleanText, dateSystem = if (type in DATE_BLOCKS) (if (slashDates.jalali) "JALALI" else "GREGORIAN") else currentBlock.dateSystem)
                if (type == BlockType.TABLE) updated.tableData = List(3) { List(3) { encodeCell(TableCellData()) } }
                onUpdate(updated)
                showMenu = false
                try { focusRequester.requestFocus() } catch(_: Exception){}
                onFocusRequest(block.id)
            }
        }
    }
}