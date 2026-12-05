package com.example.loom.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.loom.data.local.dao.HabitDao
import com.example.loom.data.local.dao.TrackerDao
import com.example.loom.data.local.entity.DiaryNote
import com.example.loom.data.local.entity.NoteTag
import com.example.loom.data.local.preferences.UserPreferences
import com.example.loom.data.repository.TrackerRepository
import com.example.loom.ui.health.WorkoutSets
import com.example.loom.util.DateUtils
import com.example.loom.util.NoteCrypto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

/** What an entry's editor saves. */
data class EntryDraft(
    val id: Int,
    val dateId: String,
    val title: String,
    val tag: String,
    val blocksJson: String,
    val mood: Int,
    val feelingsJson: String,
    val isFavorite: Boolean,
    val isPrivate: Boolean,
    val isPinned: Boolean
)

/** The day's facts shown in an entry (read-only, from the logs). */
data class DaySummary(
    val sleepHours: Float = 0f,
    val exercisesDone: Int = 0,
    val calories: Int = 0,
    val waterMl: Int = 0,
    val habitsDone: Int = 0,
    val habitsTotal: Int = 0
) {
    val isEmpty: Boolean get() = sleepHours <= 0f && exercisesDone == 0 && calories == 0 && waterMl == 0 && habitsTotal == 0
}

@HiltViewModel
class DiaryViewModel @Inject constructor(
    private val repository: TrackerRepository,
    private val dao: TrackerDao,
    private val habitDao: HabitDao,
    private val userPreferences: UserPreferences,
    private val backupManager: com.example.loom.data.backup.BackupManager
) : ViewModel() {

    // Autosave, back and leaving the screen can all save: one at a time, and a new entry is inserted once.
    // The one-time merge in prepare() takes it too, so it can't overwrite a save.
    private val saveMutex = Mutex()

    // Decrypting through the Keystore is slow: each sealed entry is opened once per version
    private val openedCache = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>()
    private fun openCached(note: DiaryNote): DiaryNote {
        if (!NoteCrypto.isEncrypted(note.blocksJson) && !NoteCrypto.isEncrypted(note.title)) return note
        val (title, blocks) = openedCache.getOrPut(note.title + "\u0000" + note.blocksJson) {
            NoteCrypto.open(note).let { it.title to it.blocksJson }
        }
        return note.copy(title = title, blocksJson = blocks)
    }

    /** Entries, newest day first, readable (private ones decrypted in memory only). */
    val entries: StateFlow<List<DiaryNote>> = repository.getAllDiaryNotes()
        .map { list -> list.map(::openCached) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val tags: StateFlow<List<NoteTag>> = repository.getAllNoteTags().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val isBiometricEnabled: StateFlow<Boolean> = userPreferences.biometricEnabledFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val jalali: StateFlow<Boolean> = userPreferences.calendarSystemFlow.map { it == "Jalali" }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _viewMode = MutableStateFlow(1)
    val viewMode: StateFlow<Int> = _viewMode.asStateFlow()
    fun setViewMode(mode: Int) { _viewMode.value = mode }

    init {
        viewModelScope.launch(Dispatchers.IO) { prepare() }
    }

    /**
     * Notes from before the journal (or from an older backup) have no day: give them one and merge
     * same-day notes into one entry (safety copy first). Private entries saved before encryption get sealed.
     */
    private suspend fun prepare() = saveMutex.withLock {
        val all = dao.getAllDiaryNotesOnce()
        if (all.any { it.dateId.isBlank() }) {
            // No merge without a safety copy
            if (backupManager.writeSafetyCopy("pre-journal") != null) {
                val result = JournalMerge.merge(all.map(NoteCrypto::open), userPreferences.dayRolloverHourFlow.first())
                dao.applyJournalMerge(result.delete, result.save.map(NoteCrypto::seal))
            }
        }
        dao.getAllDiaryNotesOnce().filter { it.isPrivate && !NoteCrypto.isEncrypted(it.blocksJson) }.forEach { dao.insertDiaryNote(NoteCrypto.seal(it)) }
    }

    /** The entry of [dateId] straight from the database (the list may not be loaded yet). */
    suspend fun findEntry(dateId: String): DiaryNote? = withContext(Dispatchers.IO) { dao.getDiaryNoteByDate(dateId)?.let(NoteCrypto::open) }

    // Autosave, back and leaving the screen can all save: one at a time, and a new entry is inserted once
    private val draftIds = mutableMapOf<String, Int>()

    suspend fun saveEntry(draftKey: String, d: EntryDraft): Int = withContext(Dispatchers.IO) {
        saveMutex.withLock {
            val id = if (d.id != 0) d.id else draftIds[draftKey] ?: 0
            val base = if (id != 0) dao.getDiaryNote(id)?.let(NoteCrypto::open) else null
            val note = (base ?: DiaryNote(title = "", content = "")).copy(
                id = id, title = d.title, content = "", timestamp = System.currentTimeMillis(), tag = d.tag,
                blocksJson = d.blocksJson, dateId = d.dateId, mood = d.mood, feelingsJson = d.feelingsJson,
                isFavorite = d.isFavorite, isPrivate = d.isPrivate, isPinned = d.isPinned
            )
            val newId = dao.insertDiaryNote(NoteCrypto.seal(note)).toInt()
            val savedId = if (id != 0) id else newId
            draftIds[draftKey] = savedId
            savedId
        }
    }

    /** Saves even when the editor is gone (rotation, tab switch, app in background). */
    fun saveEntryDetached(draftKey: String, d: EntryDraft) = viewModelScope.launch(NonCancellable) { saveEntry(draftKey, d) }

    fun deleteEntry(note: DiaryNote) = viewModelScope.launch(Dispatchers.IO) { repository.deleteDiaryNote(note) }
    fun restoreEntry(note: DiaryNote) = viewModelScope.launch(Dispatchers.IO) { dao.insertDiaryNote(NoteCrypto.seal(note)) }

    fun addTag(name: String, colorHex: String) = viewModelScope.launch(Dispatchers.IO) {
        val clean = name.trim()
        if (clean.isNotEmpty()) dao.insertNoteTagReplace(NoteTag(clean, colorHex))
    }

    /** Deletes a tag; its entries move to "Personal" (never deleted). Returns what Undo needs. */
    suspend fun deleteTag(tag: NoteTag): List<DiaryNote> = withContext(Dispatchers.IO) {
        val affected = entries.value.filter { it.tag == tag.name }
        affected.forEach { dao.insertDiaryNote(NoteCrypto.seal(it.copy(tag = "Personal"))) }
        repository.deleteNoteTag(tag)
        affected
    }

    fun restoreTag(tag: NoteTag, affected: List<DiaryNote>) = viewModelScope.launch(Dispatchers.IO) {
        dao.insertNoteTagReplace(tag)
        affected.forEach { dao.insertDiaryNote(NoteCrypto.seal(it)) }
    }

    /** Sleep, workout, food, water and habits of [dateId]. */
    fun daySummary(dateId: String): Flow<DaySummary> {
        val date = LocalDate.parse(dateId)
        return combine(
            repository.getDailyRecordFlow(dateId),
            repository.getExercisesForDate(dateId),
            habitDao.observeHabits(),
            habitDao.observeChecksBetween(dateId, dateId)
        ) { record, exercises, habits, checks ->
            val scheduled = habits.filter { !it.archived && it.isScheduledOn(date) && !it.startDate().isAfter(date) }
            val done = checks.mapTo(HashSet()) { it.habitId }
            DaySummary(
                sleepHours = record?.sleepHours ?: 0f,
                exercisesDone = exercises.count { WorkoutSets.doneSets(it).isNotEmpty() },
                calories = record?.calories ?: 0,
                waterMl = record?.waterIntakeMl ?: 0,
                habitsDone = scheduled.count { it.id in done },
                habitsTotal = scheduled.size
            )
        }.flowOn(Dispatchers.Default)
    }

    fun today(): String = DateUtils.getTodayDateId()
}
