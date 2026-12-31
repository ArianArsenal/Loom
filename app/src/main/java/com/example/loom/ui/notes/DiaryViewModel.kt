package com.example.loom.ui.notes

import kotlinx.coroutines.flow.combine

import kotlinx.serialization.json.jsonPrimitive

import kotlinx.serialization.json.jsonObject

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
    val isPinned: Boolean,
    /** The entry's other tags (the first one is `tag`), kept in the setting "journal_tags" as on the laptop */
    val extraTags: List<String> = emptyList()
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
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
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

    // ---- Entries encrypted on the laptop with its password (opened once the password was given here)
    val encSalt: StateFlow<String> = userPreferences.stringFlow("enc_salt", "").stateIn(viewModelScope, SharingStarted.Eagerly, "")
    private val vaultVersion = MutableStateFlow(0)
    /** Entries opened from the laptop's encryption: saved sealed again, so the laptop still opens them */
    private val laptopSealedIds = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    fun laptopReady(): Boolean = com.example.loom.util.LaptopVault.ready(appContext, encSalt.value)
    /** Tries the laptop password on [sample]; true when it opened it (the key is then kept) */
    suspend fun unlockLaptop(password: String, sample: String): Boolean = withContext(Dispatchers.Default) {
        com.example.loom.util.LaptopVault.unlock(appContext, password, userPreferences.getString("enc_salt", ""), sample)
    }.also { if (it) vaultVersion.value++ }
    private fun openLaptop(note: DiaryNote, salt: String): DiaryNote {
        if (!NoteCrypto.isLaptopSealed(note)) return note
        val json = com.example.loom.util.LaptopVault.open(appContext, salt, note.content) ?: return note
        return runCatching {
            val o = kotlinx.serialization.json.Json.parseToJsonElement(json).jsonObject
            fun f(k: String) = o[k]?.jsonPrimitive?.content.orEmpty()
            laptopSealedIds.add(note.id)
            note.copy(title = f("title"), content = f("content"), blocksJson = f("blocksJson").ifBlank { "[]" })
        }.getOrDefault(note)
    }

    /** Entries, newest day first, readable (private ones decrypted in memory only). */
    val entries: StateFlow<List<DiaryNote>> = combine(repository.getAllDiaryNotes(), encSalt, vaultVersion) { list, salt, _ -> list.map { openLaptop(openCached(it), salt) } }
        .map { it }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** Entry id -> its other tags; and the tags that make an entry private (both as on the laptop) */
    val extraTags: StateFlow<Map<Int, List<String>>> = userPreferences.stringFlow(JournalTags.EXTRA, "{}").map(JournalTags::parseExtras)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val privateTags: StateFlow<List<String>> = userPreferences.stringFlow(JournalTags.PRIVATE, "[]").map(JournalTags::parseList)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Makes a tag private or not; every entry with it follows (one with another private tag stays private). */
    fun setTagPrivate(name: String, on: Boolean) = viewModelScope.launch(Dispatchers.IO) {
        val after = if (on) (privateTags.value + name).distinct() else privateTags.value - name
        userPreferences.setString(JournalTags.PRIVATE, JournalTags.encodeList(after))
        val extras = extraTags.value
        saveMutex.withLock {
            dao.getAllDiaryNotesOnce().forEach { n ->
                val tags = JournalTags.tagsOf(n, extras)
                if (name !in tags || NoteCrypto.isLaptopSealed(n)) return@forEach
                val priv = tags.any { it in after }
                if (priv != n.isPrivate) dao.insertDiaryNote(NoteCrypto.seal(NoteCrypto.open(n).copy(isPrivate = priv)))
            }
        }
    }

    // The Journal's own tags (kept apart from Tasks' ones, as on the laptop)
    private val tagScopeVersion = MutableStateFlow(0)
    val tags: StateFlow<List<NoteTag>> = combine(repository.getAllNoteTags(), entries, repository.getAllTasks(), tagScopeVersion) { rows, notes, tasks, _ ->
        com.example.loom.data.tags.TagScopes.place(appContext, rows, tasks.flatMap { com.example.loom.data.repository.decodeList<String>(it.tagsJson) }.toSet(), notes.mapTo(HashSet()) { it.tag })
        com.example.loom.data.tags.TagScopes.scoped(appContext, rows, com.example.loom.data.tags.TagScopes.DIARY)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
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
            val stored = if (id != 0) dao.getDiaryNote(id) else null
            val laptopSealed = stored != null && NoteCrypto.isLaptopSealed(stored)
            val base = stored?.let(NoteCrypto::open)
            val note = (base ?: DiaryNote(title = "", content = "")).copy(
                id = id, title = d.title, content = "", timestamp = System.currentTimeMillis(), tag = d.tag,
                blocksJson = d.blocksJson, dateId = d.dateId, mood = d.mood, feelingsJson = d.feelingsJson,
                isFavorite = d.isFavorite, isPrivate = d.isPrivate, isPinned = d.isPinned
            )
            // Opened from the laptop's encryption: sealed again the laptop's way (else saved as before)
            val laptopCopy = if (laptopSealed) {
                val json = kotlinx.serialization.json.buildJsonObject {
                    put("title", kotlinx.serialization.json.JsonPrimitive(note.title)); put("content", kotlinx.serialization.json.JsonPrimitive(note.content)); put("blocksJson", kotlinx.serialization.json.JsonPrimitive(note.blocksJson))
                }.toString()
                com.example.loom.util.LaptopVault.seal(appContext, encSalt.value, json)?.let { note.copy(title = "", blocksJson = "[]", content = it) }
            } else null
            if (laptopSealed && laptopCopy == null) return@withLock id // locked again: never saved in the clear
            val newId = dao.insertDiaryNote(laptopCopy ?: NoteCrypto.seal(note)).toInt()
            val savedId = if (id != 0) id else newId
            draftIds[draftKey] = savedId
            JournalTags.setExtras(userPreferences, savedId, d.extraTags)
            savedId
        }
    }

    /** Saves even when the editor is gone (rotation, tab switch, app in background). */
    fun saveEntryDetached(draftKey: String, d: EntryDraft) = viewModelScope.launch(NonCancellable) { saveEntry(draftKey, d) }

    /** Voice notes by day (setting "diary_voice", as on the laptop and iPhone) */
    val voiceNotes: StateFlow<Map<String, List<VoiceNote>>> = userPreferences.stringFlow(VoiceNotesStore.KEY, "{}").map(VoiceNotesStore::parse)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    fun setVoice(dateId: String, list: List<VoiceNote>) = viewModelScope.launch { VoiceNotesStore.set(userPreferences, dateId, list) }
    /** The entry moved to another day: its voice notes go with it */
    fun moveVoice(from: String, to: String) = viewModelScope.launch {
        if (from == to) return@launch
        val all = voiceNotes.value
        val moving = all[from].orEmpty()
        if (moving.isEmpty()) return@launch
        VoiceNotesStore.set(userPreferences, from, emptyList())
        VoiceNotesStore.set(userPreferences, to, all[to].orEmpty() + moving.filter { m -> all[to].orEmpty().none { it.url == m.url } })
    }
    // A deleted entry's voice notes, kept for its Undo
    private val takenVoice = mutableMapOf<Int, Pair<String, List<VoiceNote>>>()

    fun deleteEntry(note: DiaryNote) = viewModelScope.launch(Dispatchers.IO) {
        val had = voiceNotes.value[note.dateId].orEmpty()
        if (had.isNotEmpty()) { takenVoice[note.id] = note.dateId to had; VoiceNotesStore.set(userPreferences, note.dateId, emptyList()) }
        repository.deleteDiaryNote(note)
    }
    fun restoreEntry(note: DiaryNote) = viewModelScope.launch(Dispatchers.IO) {
        dao.insertDiaryNote(NoteCrypto.seal(note))
        takenVoice.remove(note.id)?.let { (day, list) ->
            val now = voiceNotes.value[day].orEmpty()
            VoiceNotesStore.set(userPreferences, day, now + list.filter { v -> now.none { it.url == v.url } })
        }
    }

    fun addTag(name: String, colorHex: String) = viewModelScope.launch(Dispatchers.IO) {
        val clean = name.trim()
        if (clean.isNotEmpty()) { com.example.loom.data.tags.TagScopes.add(appContext, clean, com.example.loom.data.tags.TagScopes.DIARY); dao.insertNoteTagReplace(NoteTag(clean, colorHex)); tagScopeVersion.value++ }
    }

    /** Deletes a tag; its entries move to "Personal" (never deleted). Returns what Undo needs. */
    suspend fun deleteTag(tag: NoteTag): List<DiaryNote> = withContext(Dispatchers.IO) {
        val affected = entries.value.filter { it.tag == tag.name }
        // Its place among other entries' extra tags goes too
        val extras = extraTags.value
        extras.filterValues { tag.name in it }.forEach { (id, list) -> JournalTags.setExtras(userPreferences, id, list - tag.name) }
        affected.forEach { dao.insertDiaryNote(NoteCrypto.seal(it.copy(tag = "Personal"))) }
        // Still a Tasks tag: it only leaves the Journal
        if (com.example.loom.data.tags.TagScopes.remove(appContext, tag.name, com.example.loom.data.tags.TagScopes.DIARY)) repository.deleteNoteTag(tag)
        tagScopeVersion.value++
        affected
    }

    fun restoreTag(tag: NoteTag, affected: List<DiaryNote>) = viewModelScope.launch(Dispatchers.IO) {
        com.example.loom.data.tags.TagScopes.restore(appContext, tag.name, com.example.loom.data.tags.TagScopes.DIARY)
        dao.insertNoteTagReplace(tag)
        tagScopeVersion.value++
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
