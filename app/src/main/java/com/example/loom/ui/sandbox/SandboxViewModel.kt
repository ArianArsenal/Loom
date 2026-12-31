package com.example.loom.ui.sandbox

import com.example.loom.data.models.SandboxBlock
import com.example.loom.data.models.BlockType
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.loom.data.local.dao.SandboxDao
import com.example.loom.data.local.entity.NotionSpaceEntity
import com.example.loom.data.models.SandboxSpace
import com.example.loom.data.local.preferences.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@HiltViewModel
class SandboxViewModel @Inject constructor(
    private val sandboxDao: SandboxDao,
    userPreferences: UserPreferences,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context
) : ViewModel() {

    val isBiometricEnabled: StateFlow<Boolean> = userPreferences.biometricEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val dates: StateFlow<SpacesDates> = kotlinx.coroutines.flow.combine(userPreferences.weekStartFlow, userPreferences.calendarSystemFlow) { start, system ->
        SpacesDates(runCatching { java.time.DayOfWeek.valueOf(start) }.getOrDefault(java.time.DayOfWeek.SUNDAY), system == "Jalali")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SpacesDates())

    // Decoding every block's JSON is heavy: keep it off the main thread
    val allSpaces: StateFlow<List<SandboxSpace>> = sandboxDao.getActiveSpaces()
        .map { entities -> entities.map { it.toDomainModel() } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Spaces without their blocks: for navigation, link pickers and anything that only needs titles. */
    val spaceSummaries: StateFlow<List<SandboxSpace>> = sandboxDao.getActiveSpaceRows()
        .map { rows -> rows.map { it.toDomainModelWithoutBlocks() } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Only this space's blocks are loaded and decoded while its page is open. An edit still waiting
     * for its save wins over the database copy, so reopening the page (e.g. after turning the phone)
     * never shows, and then saves over, an older version.
     */
    fun observeSpace(spaceId: String): Flow<SandboxSpace?> = sandboxDao.observeSpace(spaceId)
        .map { pendingSaves[spaceId] ?: it?.toDomainModel() ?: justCreated[spaceId] }
        .flowOn(Dispatchers.Default)

    fun backlinks(spaceId: String): Flow<List<SandboxSpace>> = sandboxDao.getBacklinks(spaceId)
        .map { rows -> rows.map { it.toDomainModelWithoutBlocks() } }

    val trashedSpaces: StateFlow<List<SandboxSpace>> = sandboxDao.getTrashedSpaces()
        .map { rows -> rows.map { it.toDomainModelWithoutBlocks() } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        // A timer whose block was deleted, trashed or undone away must not ring later
        viewModelScope.launch(Dispatchers.IO) {
            sandboxDao.observeRunningTimerIds().collect { ids -> com.example.loom.reminders.FocusTimer.reconcile(appContext, ids.toSet()) }
        }
        val cutoff = System.currentTimeMillis() - TRASH_DAYS * 24L * 60 * 60 * 1000
        SpaceWrites.enqueue {
            val expired = sandboxDao.expiredTrash(cutoff)
            if (expired.isNotEmpty()) expired.chunked(500).forEach { sandboxDao.deleteSpaces(it) }
        }
    }

    // One debounce slot per space: saving space B must never discard a pending edit to space A
    private val pendingSaves = ConcurrentHashMap<String, SandboxSpace>()
    private val saveJobs = mutableMapOf<String, Job>()
    // New spaces until their first write lands, so opening one right away doesn't look "missing"
    private val justCreated = ConcurrentHashMap<String, SandboxSpace>()

    fun saveSpace(space: SandboxSpace) {
        pendingSaves[space.id] = space.copy(updatedAt = System.currentTimeMillis())
        saveJobs[space.id]?.cancel()
        saveJobs[space.id] = viewModelScope.launch {
            delay(500.milliseconds)
            flushPending(space.id)
        }
    }

    /** Writes a brand-new space without the debounce so it exists by the time we navigate into it. */
    fun createSpace(space: SandboxSpace) {
        val stamped = space.copy(updatedAt = System.currentTimeMillis())
        justCreated[space.id] = stamped
        SpaceWrites.enqueue { try { writeSpace(sandboxDao, stamped) } finally { justCreated.remove(space.id) } }
    }


    /** Pin or unpin from the hub: only the flag changes ("last edited" stays). */
    fun setPinned(spaceId: String, pinned: Boolean) {
        pendingSaves.computeIfPresent(spaceId) { _, p -> p.copy(isPinned = pinned) }
        SpaceWrites.enqueue { sandboxDao.setPinned(spaceId, pinned) }
    }

    fun setPrivate(spaceId: String, private: Boolean) {
        pendingSaves.computeIfPresent(spaceId) { _, p -> p.copy(isPrivate = private) }
        SpaceWrites.enqueue { sandboxDao.setPrivate(spaceId, private) }
    }

    fun setTags(spaceId: String, tags: List<String>) {
        pendingSaves.computeIfPresent(spaceId) { _, p -> p.copy(tags = tags) }
        val json = Json.encodeToString(tags)
        SpaceWrites.enqueue { sandboxDao.setTags(spaceId, json) }
    }

    private fun flushPending(spaceId: String) {
        saveJobs.remove(spaceId)?.cancel()
        pendingSaves.remove(spaceId)?.let { space -> SpaceWrites.enqueue { writeSpace(sandboxDao, space) } }
    }

    /** Writes every waiting edit now (the app is going to the background and may be closed). */
    fun flushPendingSaves() {
        pendingSaves.keys.toList().forEach { flushPending(it) }
    }

    override fun onCleared() {
        super.onCleared()
        flushPendingSaves()
    }

    fun moveToTrash(spaceId: String) {
        // Keep any not-yet-saved edits to this space instead of losing them
        flushPending(spaceId)
        val now = System.currentTimeMillis()
        SpaceWrites.enqueue { sandboxDao.setDeleted(spaceId, true, now) }
    }

    fun restoreSpace(spaceId: String) {
        SpaceWrites.enqueue { sandboxDao.setDeleted(spaceId, false, 0) }
    }

    fun permanentlyDeleteSpace(space: SandboxSpace) {
        saveJobs.remove(space.id)?.cancel()
        pendingSaves.remove(space.id)
        SpaceWrites.enqueue { sandboxDao.permanentlyDeleteSpace(NotionSpaceEntity.fromDomainModel(space)) }
    }

    /**
     * Puts a space under another (as dragging it onto another on the laptop): its links in other spaces go, and
     * one link is added at the end of [toId] (null = back to the top level).
     */
    fun moveUnder(space: SandboxSpace, toId: String?) {
        SpaceWrites.enqueue {
            fun drop(list: List<SandboxBlock>): List<SandboxBlock> = list.filter { !(it.type == BlockType.SPACE && it.url == space.id) }.map { it.copy(children = drop(it.children)) }
            fun links(list: List<SandboxBlock>): Boolean = list.any { (it.type == BlockType.SPACE && it.url == space.id) || links(it.children) }
            sandboxDao.getAllSpacesOnce().map { it.toDomainModel() }.forEach { s ->
                val blocks = pendingSaves[s.id]?.blocks ?: s.blocks
                val hasLink = links(blocks)
                if (!hasLink && s.id != toId) return@forEach
                var next = drop(blocks)
                if (s.id == toId) next = next + SandboxBlock(type = BlockType.SPACE, url = space.id, content = space.title)
                writeSpace(sandboxDao, s.copy(blocks = next))
            }
        }
    }

    /** Adds blocks to the end of another space (the "Move to…" of a page's blocks) */
    fun appendBlocks(toId: String, moved: List<SandboxBlock>) {
        SpaceWrites.enqueue {
            val target = pendingSaves[toId] ?: sandboxDao.getAllSpacesOnce().firstOrNull { it.space.id == toId }?.toDomainModel() ?: return@enqueue
            writeSpace(sandboxDao, target.copy(blocks = target.blocks + reIdBlocks(moved), updatedAt = System.currentTimeMillis()))
        }
    }

    /** A copy of [space] with new block ids, saved right away; returns it. */
    fun duplicate(space: SandboxSpace): SandboxSpace {
        val source = pendingSaves[space.id] ?: space
        val copy = SandboxSpace(
            title = (source.title.ifBlank { "Untitled" } + " (copy)"), icon = source.icon, bannerUrl = source.bannerUrl,
            tags = source.tags, isPrivate = source.isPrivate, blocks = reIdBlocks(source.blocks)
        )
        createSpace(copy)
        return copy
    }

    fun emptyTrash() {
        SpaceWrites.enqueue { sandboxDao.emptyTrash() }
    }
}

/**
 * All space writes (pages, hub actions and cards edited on Home/Health) go through one FIFO queue on
 * a process-wide scope, so they survive leaving the screen and an older save can never land after a
 * newer one.
 */
/** Days a space stays in the trash before it's deleted for good. */
const val TRASH_DAYS = 30

internal object SpaceWrites {
    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (write in writes) {
                try {
                    write()
                } catch (e: Exception) {
                    android.util.Log.e("LoomDatabase", "Fatal error saving space", e)
                }
            }
        }
    }

    fun enqueue(write: suspend () -> Unit) {
        writes.trySend(write)
    }
}

internal suspend fun writeSpace(dao: SandboxDao, space: SandboxSpace) {
    dao.syncSpaceWithBlocks(NotionSpaceEntity.fromDomainModel(space), flattenTree(space.blocks, space.id))
}
