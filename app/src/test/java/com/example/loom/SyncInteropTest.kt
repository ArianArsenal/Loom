package com.example.loom

import com.example.loom.data.sync.SyncClient
import com.example.loom.data.sync.SyncException
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * The phone's sync protocol against the real laptop code. Needs the laptop stand-in running:
 *
 *     cd Loom-Desktop/src-tauri && cargo run --example sync_laptop
 *
 * (it writes %TEMP%/loom-sync-interop/status.json). Skipped when it isn't running.
 */
class SyncInteropTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "loom-sync-interop")

    /** A phone made of JSON: its data, media folder and pairing */
    private inner class Phone(var data: JsonObject) : SyncClient.Io {
        var paired: SyncClient.Paired? = null
        val media = File(dir, "phone-media").apply { mkdirs() }
        override fun deviceName() = "Interop phone"
        override fun pairing() = paired
        override fun savePairing(id: String, key: ByteArray, laptop: String) { paired = SyncClient.Paired(id, key) }
        override fun unpair() { paired = null }
        override suspend fun snapshot(): JsonObject = data.deepCopy()
        override fun generation() = "interop-1"
        override fun nextIds() = mapOf("tasks" to 100L, "birthdays" to 100L)
        override fun media(): List<File> = media.listFiles()?.filter { it.name.startsWith("media_") && !it.name.endsWith(".part") }.orEmpty()
        override fun incoming(name: String) = File(media, name)
        override suspend fun apply(ops: JsonObject) {
            val key = { list: String -> if (list == "dailyRecords") "dateId" else "id" }
            ops.getAsJsonObject("delete")?.entrySet()?.forEach { (list, keys) ->
                val gone = keys.asJsonArray.map { it.toString() }.toSet()
                val arr = data.getAsJsonArray(list) ?: return@forEach
                val kept = JsonArray().apply { arr.filter { it.asJsonObject[key(list)].toString() !in gone }.forEach(::add) }
                data.add(list, kept)
            }
            ops.getAsJsonObject("upsert")?.entrySet()?.forEach { (list, rows) ->
                val arr = data.getAsJsonArray(list) ?: JsonArray().also { data.add(list, it) }
                rows.asJsonArray.forEach { r ->
                    val k = r.asJsonObject[key(list)]
                    val i = arr.indexOfFirst { it.asJsonObject[key(list)] == k }
                    if (i >= 0) arr.set(i, r) else arr.add(r)
                }
            }
        }
        override fun synced(address: String) {}
    }

    private fun status(): JsonObject = JsonParser.parseString(File(dir, "status.json").readText()).asJsonObject

    private fun waitFor(stage: String) {
        repeat(100) {
            if (runCatching { status()["stage"].asString }.getOrNull() == stage) return
            Thread.sleep(100)
        }
        fail("the laptop never got to $stage")
    }

    @Test
    fun pairsSyncsAndResolvesAgainstTheLaptop() = runBlocking {
        val status = File(dir, "status.json")
        // Only while the stand-in is listening (it writes this file and deletes it when it ends)
        assumeTrue("laptop stand-in not running", status.exists() && System.currentTimeMillis() - status.lastModified() < 170_000)
        File(dir, "phone-media").deleteRecursively()
        val phone = Phone(JsonParser.parseString("""
            {"tasks": [{"id": 1, "title": "Phone task", "description": "", "targetDate": "", "isCompleted": false, "status": "TODO", "priority": 2,
              "tagsJson": "[]", "sectionId": 0, "subtasksJson": "[]", "isRecurring": false, "recurringInterval": "NONE", "completionDateMillis": 0}],
             "birthdays": [{"id": 5, "name": "Sara", "calendar": "GREGORIAN", "month": 3, "day": 4, "year": 0, "note": "", "remindDaysBefore": 1, "createdAt": 1}],
             "preferences": [{"key": "app_theme", "type": "string", "value": "Dark"}]}
        """).asJsonObject)
        File(phone.media, "media_phone.jpg").writeText("phone photo")
        waitFor("waiting")
        val code = status()["code"].asString
        val port = status()["port"].asInt

        // A wrong code first: refused, and the laptop shows a new one
        val wrong = if (code == "000000") "111111" else "000000"
        try {
            SyncClient(phone).run("127.0.0.1", port, wrong) {}
            fail("a wrong code paired")
        } catch (e: SyncException) {
            assertEquals("wrong", e.code)
        }
        Thread.sleep(300)
        val code2 = status()["code"].asString
        assertTrue(code2 != code)

        // Pair and sync: each gets the other's task, Sara stays one birthday, photos cross
        val r1 = SyncClient(phone).run("127.0.0.1", port, code2) {}
        assertNotNull(phone.paired)
        val titles = phone.data.getAsJsonArray("tasks").map { it.asJsonObject["title"].asString }.sorted()
        assertEquals(listOf("Laptop task", "Phone task"), titles)
        assertEquals(1, phone.data.getAsJsonArray("birthdays").size())
        assertEquals(1, r1.filesIn)
        assertEquals(1, r1.filesOut)
        assertEquals("laptop photo", File(phone.media, "media_laptop.jpg").readText())
        assertEquals("phone photo", File(dir, "media/media_phone.jpg").readText())
        Thread.sleep(500)
        val laptop1 = JsonParser.parseString(File(dir, "laptop-1.json").readText()).asJsonObject
        assertTrue(laptop1.getAsJsonArray("tasks").any { it.asJsonObject["title"].asString == "Phone task" })
        assertTrue("settings stay on the phone", laptop1.getAsJsonArray("preferences").none { it.asJsonObject["key"].asString == "app_theme" })

        // Second sync, no code: the birthday changed on both; the laptop picks the phone's
        phone.data.getAsJsonArray("birthdays")[0].asJsonObject.addProperty("note", "phone note")
        waitFor("waiting")
        val r2 = SyncClient(phone).run("127.0.0.1", port, null) {}
        assertEquals("phone note", phone.data.getAsJsonArray("birthdays")[0].asJsonObject["note"].asString)
        assertEquals(0, r2.filesIn)
        Thread.sleep(500)
        val laptop2 = JsonParser.parseString(File(dir, "laptop-2.json").readText()).asJsonObject
        assertEquals("phone note", laptop2.getAsJsonArray("birthdays")[0].asJsonObject["note"].asString)
    }
}
