package com.example.loom.ui.sandbox

import com.example.loom.data.local.dao.SandboxDao
import com.example.loom.data.models.SandboxBlock
import com.example.loom.data.models.SandboxSpace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Saves Space cards edited on Home or Health. Typing is debounced (only the last keystroke of a
 * burst is written), each save reads the newest copy of the space, and only changed blocks are
 * written. Runs in its own scope so leaving the tab doesn't drop the last edit.
 */
object PinnedCardSaver {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = ConcurrentHashMap<String, Job>()

    fun save(dao: SandboxDao, spaceId: String, card: SandboxBlock) {
        pending.remove(card.id)?.cancel()
        pending[card.id] = scope.launch {
            delay(500)
            withContext(NonCancellable) {
                val clean = cleanBlocksForDB(listOf(card)).first()
                edit(dao, spaceId) { replaceBlockRecursively(it, clean) }
            }
        }
    }

    fun delete(dao: SandboxDao, spaceId: String, cardId: String) {
        pending.remove(cardId)?.cancel()
        edit(dao, spaceId) { removeBlockRecursively(it, cardId) }
    }

    // Through the shared Spaces queue, so it can't race a save made on the page itself
    private fun edit(dao: SandboxDao, spaceId: String, change: (List<SandboxBlock>) -> List<SandboxBlock>) {
        SpaceWrites.enqueue {
            try {
                val current: SandboxSpace = dao.observeSpace(spaceId).first()?.toDomainModel() ?: return@enqueue
                writeSpace(dao, current.copy(blocks = change(current.blocks), updatedAt = System.currentTimeMillis()))
            } catch (e: Exception) {
                android.util.Log.e("LoomDatabase", "Saving a pinned card failed", e)
            }
        }
    }
}
