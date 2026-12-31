package com.example.loom.ui.notes

import com.example.loom.data.local.entity.DiaryNote
import com.example.loom.data.local.preferences.UserPreferences
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Journal entries can have several tags (as on the laptop): the entry's own `tag` is the first one and gives
 * its colour; the others are kept by entry id in the setting "journal_tags". A tag can be private (setting
 * "private_tags"): every entry with it is private, and stops being private when the tag comes off it.
 */
object JournalTags {
    const val EXTRA = "journal_tags"
    const val PRIVATE = "private_tags"
    private val json = Json { ignoreUnknownKeys = true }
    private val mapSer = MapSerializer(String.serializer(), ListSerializer(String.serializer()))
    private val listSer = ListSerializer(String.serializer())

    fun parseExtras(text: String): Map<Int, List<String>> = runCatching {
        json.decodeFromString(mapSer, text).mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }.toMap()
    }.getOrDefault(emptyMap())
    fun parseList(text: String): List<String> = runCatching { json.decodeFromString(listSer, text) }.getOrDefault(emptyList())
    fun encodeList(list: List<String>): String = json.encodeToString(listSer, list.distinct())

    /** All tags of an entry, the colour-giving one first */
    fun tagsOf(n: DiaryNote, extras: Map<Int, List<String>>): List<String> = (listOf(n.tag) + extras[n.id].orEmpty()).filter { it.isNotBlank() }.distinct()

    suspend fun setExtras(prefs: UserPreferences, id: Int, names: List<String>) {
        if (id == 0) return
        val now = parseExtras(prefs.getString(EXTRA, "{}"))
        val clean = names.filter { it.isNotBlank() }.distinct()
        if (now[id].orEmpty() == clean) return
        val next = if (clean.isEmpty()) now - id else now + (id to clean)
        prefs.setString(EXTRA, json.encodeToString(mapSer, next.mapKeys { it.key.toString() }))
    }
}
