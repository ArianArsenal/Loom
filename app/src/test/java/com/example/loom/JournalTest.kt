package com.example.loom

import com.example.loom.data.local.entity.DiaryNote
import com.example.loom.ui.notes.JournalMerge
import com.example.loom.ui.notes.NoteBlock
import com.example.loom.util.NoteCrypto
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.crypto.KeyGenerator

class JournalTest {
    private val utc = ZoneOffset.UTC
    private fun at(y: Int, m: Int, d: Int, h: Int) = LocalDateTime.of(y, m, d, h, 0).toInstant(utc).toEpochMilli()
    private fun note(id: Int, title: String, text: String, millis: Long, private: Boolean = false, tag: String = "Personal") = DiaryNote(
        id = id, title = title, content = "", timestamp = millis, tag = tag, isPrivate = private,
        blocksJson = Json.encodeToString(listOf(NoteBlock(id = "b$id", type = "text", content = text)))
    )

    @Test
    fun lateNightCountsForThePreviousDay() {
        assertEquals("2026-12-03", JournalMerge.dayOf(at(2026, 12, 4, 1), rolloverHours = 2, zone = utc))
        assertEquals("2026-12-04", JournalMerge.dayOf(at(2026, 12, 4, 9), rolloverHours = 2, zone = utc))
    }

    @Test
    fun sameDayNotesBecomeOneEntry() {
        val notes = listOf(
            note(1, "Morning", "coffee", at(2026, 12, 4, 9)),
            note(2, "Gym", "bench day", at(2026, 12, 4, 18), private = true, tag = "Gym"),
            note(3, "Other day", "hello", at(2026, 12, 2, 12))
        )
        val r = JournalMerge.merge(notes, 2, utc)
        assertEquals(listOf(2), r.delete.map { it.id })
        val merged = r.save.single { it.id == 1 }
        assertEquals("2026-12-04", merged.dateId)
        assertTrue(merged.isPrivate)
        assertEquals("Gym", merged.tag)
        val texts = Json.decodeFromString<List<NoteBlock>>(merged.blocksJson).map { it.content }
        assertEquals(listOf("coffee", "Gym", "bench day"), texts)
        assertEquals("2026-12-02", r.save.single { it.id == 3 }.dateId)
    }

    @Test
    fun datedEntriesAreLeftAlone() {
        val dated = note(1, "", "x", at(2026, 12, 4, 9)).copy(dateId = "2026-12-01")
        val r = JournalMerge.merge(listOf(dated), 2, utc)
        assertTrue(r.save.isEmpty() && r.delete.isEmpty())
    }

    @Test
    fun searchIgnoresArabicLetterForms() {
        assertEquals(JournalMerge.normalize("کتاب علی"), JournalMerge.normalize("كتاب علي"))
        assertEquals("gym", JournalMerge.normalize("GYM"))
    }

    @Test
    fun journalStreak() {
        val today = LocalDate.of(2026, 12, 4)
        val s = JournalMerge.streak(setOf("2026-12-01", "2026-12-02", "2026-12-03"), today)
        assertEquals(3, s.current)
        assertEquals(0, JournalMerge.streak(emptySet(), today).current)
    }

    @Test
    fun encryptionRoundTrip() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val sealed = NoteCrypto.encryptWith(key, "سلام, private text")
        assertTrue(NoteCrypto.isEncrypted(sealed))
        assertNotEquals("سلام, private text", sealed)
        assertEquals("سلام, private text", NoteCrypto.decryptWith(key, sealed))
        assertEquals("plain", NoteCrypto.decryptWith(key, "plain"))
    }
}
