package com.example.loom.ui.sandbox

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager // --- FIX: Clean qualifier ---
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.loom.data.models.SandboxBlock
import com.example.loom.data.models.SandboxSpace
import com.example.loom.ui.notes.PrivateUnlockDialogs
import com.example.loom.ui.notes.PrivateUnlocker
import com.example.loom.util.SecurityManager
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds // --- FIX: Duration mapping ---

enum class SandboxRoute { HUB, CANVAS }

@Composable
fun SandboxMainScreen(
    viewModel: SandboxViewModel,
    onCanvasVisibilityChanged: (Boolean) -> Unit,
    openSpaceId: String? = null,
    onOpenSpaceHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    // Saved, so turning the phone keeps the open page instead of going back to the hub
    var currentRoute by rememberSaveable { mutableStateOf(SandboxRoute.HUB) }
    var spaceBackstack by rememberSaveable(saver = listSaver(save = { it.value }, restore = { mutableStateOf(it) })) {
        mutableStateOf(emptyList<String>())
    }

    LaunchedEffect(currentRoute) {
        onCanvasVisibilityChanged(currentRoute == SandboxRoute.CANVAS)
    }

    // Leaving the app writes waiting edits right away: it may be closed before the debounce runs
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) viewModel.flushPendingSaves() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Titles/flags only; the full block content is loaded per space (canvas) or by the hub when shown
    val spaceSummaries by viewModel.spaceSummaries.collectAsStateWithLifecycle()
    val isBiometricEnabled by viewModel.isBiometricEnabled.collectAsStateWithLifecycle()

    val activeSpaceId = spaceBackstack.lastOrNull()
    val activeSpace by remember(activeSpaceId) {
        activeSpaceId?.let { viewModel.observeSpace(it) } ?: kotlinx.coroutines.flow.flowOf(null)
    }.collectAsState(initial = null)

    val unlocker = remember { PrivateUnlocker(noun = "space", markUnlocked = { SecurityManager.spacesUnlocked = true }) }
    val focusManager = LocalFocusManager.current // --- FIX: Replaced redundant qualifier ---
    val scope = rememberCoroutineScope()

    // A page restored after the app was closed must not open a private space without unlocking
    LaunchedEffect(spaceSummaries) {
        if (spaceSummaries.isEmpty()) return@LaunchedEffect
        val ids = spaceSummaries.filter { it.isPrivate && !SecurityManager.isSpaceUnlocked(it.id) }.mapTo(HashSet()) { it.id }
        if (spaceBackstack.any { it in ids }) {
            spaceBackstack = emptyList()
            currentRoute = SandboxRoute.HUB
        }
    }

    val navigateTo = { spaceId: String, isNested: Boolean ->
        if (isNested) spaceBackstack = spaceBackstack + spaceId
        else {
            // Opened from the hub (after any unlock): it moves up as the most recent
            viewModel.touchSpace(spaceId)
            spaceBackstack = listOf(spaceId)
            currentRoute = SandboxRoute.CANVAS
        }
    }

    /** Runs [action] right away, or after unlocking when [space] is private (once per session). */
    val withUnlock = { space: SandboxSpace?, action: () -> Unit ->
        if (space?.isPrivate == true && !SecurityManager.isSpaceUnlocked(space.id)) {
            focusManager.clearFocus()
            unlocker.request(context, scope, isBiometricEnabled, action)
        } else action()
    }

    val attemptNavigateToSpace = { spaceId: String, isNested: Boolean ->
        focusManager.clearFocus()
        withUnlock(spaceSummaries.find { it.id == spaceId }) { navigateTo(spaceId, isNested) }
    }

    // Open a space requested from another tab once the spaces have loaded (goes through the private-space lock)
    LaunchedEffect(openSpaceId, spaceSummaries) {
        val requested = openSpaceId ?: return@LaunchedEffect
        if (spaceSummaries.isEmpty()) return@LaunchedEffect
        if (spaceSummaries.any { it.id == requested }) attemptNavigateToSpace(requested, false)
        onOpenSpaceHandled()
    }

    PrivateUnlockDialogs(unlocker)

    // A page moved to the trash from its own menu: the hub offers Undo
    var trashedFromPage by remember { mutableStateOf<SandboxSpace?>(null) }

    val goBack = {
        if (spaceBackstack.size > 1) {
            spaceBackstack = spaceBackstack.dropLast(1)
        } else {
            spaceBackstack = emptyList()
            currentRoute = SandboxRoute.HUB
        }
    }

    val dates by viewModel.dates.collectAsStateWithLifecycle()
    androidx.compose.runtime.CompositionLocalProvider(LocalSpacesDates provides dates) {
    if (currentRoute == SandboxRoute.HUB) {
        // Full spaces (with blocks) are only needed for hub search/cloning, so only collected here
        val allSpaces by viewModel.allSpaces.collectAsStateWithLifecycle()
        SandboxHubScreen(
            viewModel = viewModel,
            allSpaces = allSpaces,
            onNavigateToSpace = { spaceId ->
                attemptNavigateToSpace(spaceId, false)
            },
            onUnlock = { space, action -> withUnlock(space, action) },
            justTrashed = trashedFromPage,
            onJustTrashedShown = { trashedFromPage = null }
        )
    } else {
        activeSpace?.let { space ->
            BackHandler { goBack() }

            NotionCanvasScreen(
                space = space,
                allSpaces = spaceSummaries,
                backlinks = remember(space.id) { viewModel.backlinks(space.id) }.collectAsState(initial = emptyList()).value,
                canLock = !SecurityManager.getPin(context).isNullOrBlank() || (isBiometricEnabled && SecurityManager.hasBiometricHardware(context)),
                onBack = goBack,
                onNavigateToSpace = { spaceId -> attemptNavigateToSpace(spaceId, true) },
                onCreateLinkedSpace = {
                    val newSpace = SandboxSpace(title = "", blocks = listOf(SandboxBlock(content = ZWSP)))
                    viewModel.createSpace(newSpace)
                    newSpace.id
                },
                onSave = { updatedSpace -> viewModel.saveSpace(updatedSpace) },
                onTogglePin = { viewModel.setPinned(space.id, !space.isPinned) },
                onDuplicatePage = {
                    // Copy first: it reads edits still waiting for their save
                    val copy = viewModel.duplicate(space)
                    viewModel.flushPendingSaves()
                    navigateTo(copy.id, spaceBackstack.size > 1)
                },
                onTrashPage = {
                    viewModel.moveToTrash(space.id)
                    trashedFromPage = space
                    goBack()
                }
            )
        } ?: run {
            // New spaces show at once (the ViewModel keeps them until written); this only waits for
            // the first load, and goes back if the space really is gone (e.g. deleted elsewhere).
            val missingId = spaceBackstack.lastOrNull()
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            LaunchedEffect(missingId) {
                delay(3000.milliseconds)
                currentRoute = SandboxRoute.HUB
                spaceBackstack = emptyList()
            }
        }
    }
    }
}
