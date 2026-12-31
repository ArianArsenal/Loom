package com.example.loom

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.loom.data.local.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The real upgrade path of released installs: version 1.1 shipped database 34. Builds a v34
 * database in a separate test file (the app's data is never touched), fills a few rows, runs every
 * migration to the current version and lets Room validate the result against the exported schema.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val name = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun upgradeFromVersion34KeepsData() {
        helper.createDatabase(name, 34).apply {
            insert(this, "daily_records", mapOf("dateId" to "2026-11-20"))
            insert(this, "diary_notes", mapOf("title" to "Old note", "timestamp" to 1763600000000L, "tag" to "Personal", "blocksJson" to "[]"))
            insert(this, "notion_spaces", mapOf("id" to "s1", "title" to "Space", "icon" to "📄", "tagsJson" to "[]", "isDeleted" to 1))
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 41, true, *AppDatabase.MIGRATIONS)
        db.query("SELECT COUNT(*) FROM daily_records").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
        db.query("SELECT dateId, mood FROM diary_notes").use { it.moveToFirst(); assertEquals("", it.getString(0)); assertEquals(0, it.getInt(1)) }
        // A space already in the trash gets a deletion time, so it isn't removed right away
        db.query("SELECT deletedAt FROM notion_spaces WHERE id = 's1'").use { it.moveToFirst(); assert(it.getLong(0) > 0) }
        // v41: blocks keep the laptop's indent and per-block calendar
        db.query("SELECT indent, dateSystem FROM notion_blocks").use { assertEquals(2, it.columnCount) }
        db.close()
    }

    /** Inserts a row giving every other NOT NULL column an empty value of its type (v34 had no defaults). */
    private fun insert(db: androidx.sqlite.db.SupportSQLiteDatabase, table: String, values: Map<String, Any>) {
        val row = android.content.ContentValues()
        db.query("PRAGMA table_info($table)").use { c ->
            while (c.moveToNext()) {
                val column = c.getString(1); val type = c.getString(2); val pk = c.getInt(5) > 0
                when (val v = values[column]) {
                    null -> if (!pk || type != "INTEGER") when (type) {
                        "INTEGER" -> row.put(column, 0); "REAL" -> row.put(column, 0.0); else -> row.put(column, "")
                    }
                    is String -> row.put(column, v); is Long -> row.put(column, v); is Int -> row.put(column, v)
                }
            }
        }
        db.insert(table, android.database.sqlite.SQLiteDatabase.CONFLICT_ABORT, row)
    }
}
