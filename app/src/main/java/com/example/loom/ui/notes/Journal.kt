package com.example.loom.ui.notes

import com.example.loom.data.local.entity.DiaryNote
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Mood faces, 1 (awful) … 5 (great). */
object Moods {
    val FACES = listOf("😫", "😕", "😐", "🙂", "😄")
    val LABELS = listOf("Awful", "Bad", "Okay", "Good", "Great")
    val FEELINGS = listOf("Calm", "Happy", "Grateful", "Motivated", "Tired", "Stressed", "Anxious", "Sad")
    fun face(mood: Int): String? = FACES.getOrNull(mood - 1)
    fun label(mood: Int): String? = LABELS.getOrNull(mood - 1)
}

/** Turning the old notes list into a journal: one entry per day. */
object JournalMerge {
    private val json = Json { ignoreUnknownKeys = true }

    /** The logical day of an edit time ("new day starts at" hour respected). */
    fun dayOf(millis: Long, rolloverHours: Int, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime().minusHours(rolloverHours.toLong()).toLocalDate().toString()

    data class Result(val save: List<DiaryNote>, val delete: List<DiaryNote>)

    /** All entries after giving undated notes their day and merging same-day ones (restore uses this). */
    fun prepareAll(notes: List<DiaryNote>, rolloverHours: Int, zone: ZoneId = ZoneId.systemDefault()): List<DiaryNote> {
        if (notes.none { it.dateId.isBlank() }) return notes
        val result = merge(notes, rolloverHours, zone)
        val replaced = (result.delete + result.save).mapTo(HashSet()) { it.id }
        return notes.filter { it.id !in replaced } + result.save
    }

    private fun blocksOf(n: DiaryNote): List<NoteBlock> {
        val blocks = try { json.decodeFromString<List<NoteBlock>>(n.blocksJson) } catch (_: Exception) { emptyList() }
        return if (blocks.isEmpty() && n.content.isNotBlank()) listOf(textBlock(n.content)) else blocks
    }

    private fun textBlock(text: String) = NoteBlock(id = UUID.randomUUID().toString(), type = "text", content = text)

    /**
     * Notes without a day get the day they were last edited; notes sharing a day become one entry
     * (oldest first; the others' titles become a line of text above their content). [notes] must be readable.
     */
    fun merge(notes: List<DiaryNote>, rolloverHours: Int, zone: ZoneId = ZoneId.systemDefault()): Result {
        val save = mutableListOf<DiaryNote>()
        val delete = mutableListOf<DiaryNote>()
        notes.map { if (it.dateId.isBlank()) it.copy(dateId = dayOf(it.timestamp, rolloverHours, zone)) else it }
            .groupBy { it.dateId }
            .forEach { (_, group) ->
                if (group.size == 1) {
                    val n = group.single()
                    if (notes.first { it.id == n.id }.dateId != n.dateId) save += n
                    return@forEach
                }
                val sorted = group.sortedWith(compareBy<DiaryNote> { it.timestamp }.thenBy { it.id })
                val keep = sorted.first()
                val blocks = sorted.flatMapIndexed { i, n ->
                    val heading = if (i > 0 && n.title.isNotBlank()) listOf(textBlock(n.title)) else emptyList()
                    heading + blocksOf(n)
                }
                save += keep.copy(
                    title = keep.title.ifBlank { sorted.firstOrNull { it.title.isNotBlank() }?.title ?: "" },
                    content = "",
                    blocksJson = json.encodeToString(blocks),
                    isPrivate = sorted.any { it.isPrivate },
                    isPinned = sorted.any { it.isPinned },
                    isFavorite = sorted.any { it.isFavorite },
                    tag = sorted.firstOrNull { it.tag != "Personal" }?.tag ?: keep.tag,
                    mood = sorted.lastOrNull { it.mood > 0 }?.mood ?: 0,
                    timestamp = sorted.maxOf { it.timestamp }
                )
                delete += sorted.drop(1)
            }
        return Result(save, delete)
    }

    /** Search that ignores case and the Arabic/Persian forms of ی and ک. */
    fun normalize(text: String): String = text.lowercase().replace('ي', 'ی').replace('ك', 'ک').replace('ى', 'ی')

    /** Days in a row (up to today) with a journal entry; today without one doesn't break it yet. */
    fun streak(dates: Set<String>, today: LocalDate): com.example.loom.ui.health.Streak {
        val first = dates.minOrNull()?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return com.example.loom.ui.health.Streak()
        return com.example.loom.ui.health.StreakCalculator.compute({ d -> d.toString() in dates }, first, today)
    }
}
