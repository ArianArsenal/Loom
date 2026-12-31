package com.example.loom.data.tags

import android.content.Context
import com.example.loom.data.local.entity.NoteTag
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Tags kept apart for Tasks and the Journal, as on the laptop (Spaces keep their own tags on each space). The shared
 * tag list (note_tags) stays as it is; this phone keeps which part each tag belongs to, with an optional colour of its
 * own there: { name: { task?: colour, diary?: colour } } ("" = the tag's colour). A tag nobody placed yet goes where it's
 * used, or to both.
 */
object TagScopes {
    const val TASK = "task"
    const val DIARY = "diary"
    private val SCOPES = listOf(TASK, DIARY)
    private val ser = MapSerializer(String.serializer(), MapSerializer(String.serializer(), String.serializer()))
    private fun store(c: Context) = c.applicationContext.getSharedPreferences("tag_scopes", Context.MODE_PRIVATE)
    private val HEX = Regex("^#[0-9a-fA-F]{6}$")

    fun all(c: Context): Map<String, Map<String, String>> = runCatching { Json.decodeFromString(ser, store(c).getString("map", "{}")!!) }.getOrDefault(emptyMap())
    private fun save(c: Context, m: Map<String, Map<String, String>>) = store(c).edit().putString("map", Json.encodeToString(ser, m)).apply()

    /** The tags of one part, each with the colour it has there */
    fun scoped(c: Context, rows: List<NoteTag>, scope: String): List<NoteTag> {
        val m = all(c)
        return rows.filter { m[it.name] == null || m[it.name]!!.containsKey(scope) }
            .map { t -> m[t.name]?.get(scope)?.takeIf { HEX.matches(it) }?.let { t.copy(colorHex = it) } ?: t }
    }

    /** Places tags not placed yet: where they're used (task tags, journal entries' tags), else in both */
    fun place(c: Context, rows: List<NoteTag>, inTasks: Set<String>, inDiary: Set<String>) {
        val m = all(c).toMutableMap()
        val names = rows.mapTo(HashSet()) { it.name }
        var changed = m.keys.retainAll(names)
        rows.filter { it.name !in m }.forEach { t ->
            val where = buildList { if (t.name in inTasks) add(TASK); if (t.name in inDiary) add(DIARY) }.ifEmpty { SCOPES }
            m[t.name] = where.associateWith { "" }
            changed = true
        }
        if (changed) save(c, m)
    }

    /** A tag made (or picked) in one part belongs there too */
    fun add(c: Context, name: String, scope: String) {
        val m = all(c).toMutableMap()
        m[name] = (m[name] ?: emptyMap()) + (scope to (m[name]?.get(scope) ?: ""))
        save(c, m)
    }

    /** Takes a tag out of one part; returns true when no part has it any more (the tag itself can go) */
    fun remove(c: Context, name: String, scope: String): Boolean {
        val m = all(c).toMutableMap()
        val left = (m[name] ?: SCOPES.associateWith { "" }) - scope
        if (left.isEmpty()) m.remove(name) else m[name] = left
        save(c, m)
        return left.isEmpty()
    }

    /** Puts a tag back in a part (Undo) */
    fun restore(c: Context, name: String, scope: String) = add(c, name, scope)
}
