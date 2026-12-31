package com.example.loom.util

import android.content.Context
import androidx.annotation.Keep
import androidx.core.content.edit
import com.example.loom.data.models.BlockType
import com.example.loom.data.models.SandboxBlock
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

@Keep
data class SpaceTemplate(
    val id: String,
    val name: String,
    val icon: String,
    val blocksJson: String,
    val isAppDefault: Boolean
)

@Keep
object TemplateManager {
    private const val PREFS_NAME = "loom_templates"
    private const val KEY_CUSTOM_TEMPLATES = "custom_templates"
    private const val KEY_TRASHED_CUSTOM_TEMPLATES = "trashed_custom_templates"
    private val gson = Gson()

    /**
     * The built-in layouts: the laptop's ten (assets/layouts.json, made from its layouts.ts) plus the empty one.
     * Their dates were made for 2000-01-01; [dated] moves them to today when a layout is used.
     */
    @Volatile private var layouts: List<SpaceTemplate>? = null
    private var layoutsBase = 946_728_000_000L
    fun appTemplates(context: Context): List<SpaceTemplate> = layouts ?: synchronized(this) {
        layouts ?: runCatching {
            val root = com.google.gson.JsonParser.parseString(context.assets.open("layouts.json").bufferedReader().readText()).asJsonObject
            layoutsBase = root["base"].asLong
            root.getAsJsonArray("layouts").map { it.asJsonObject }.map { o ->
                SpaceTemplate(o["id"].asString, o["name"].asString, o["icon"].asString, o["blocksJson"].asString, true)
            }
        }.getOrElse { listOf(SpaceTemplate("empty", "Empty Space", "📄", "[]", true)) }.also { layouts = it }
    }

    /** A layout's blocks with its example dates moved from 2000-01-01 to today (days, timestamps, date cells) */
    fun dated(blocksJson: String, today: java.time.LocalDate = java.time.LocalDate.now()): String {
        val baseDay = java.time.LocalDate.of(2000, 1, 1)
        val shift = java.time.temporal.ChronoUnit.DAYS.between(baseDay, today)
        if (shift == 0L) return blocksJson
        var s = Regex("\\b(1999|2000|2001)-(\\d{2})-(\\d{2})\\b").replace(blocksJson) { m ->
            runCatching { java.time.LocalDate.parse(m.value).plusDays(shift).toString() }.getOrDefault(m.value)
        }
        val cell = java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", java.util.Locale.US)
        s = Regex("\\b(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) (\\d{1,2}), (1999|2000|2001)\\b").replace(s) { m ->
            runCatching { java.time.LocalDate.parse(m.value, cell).plusDays(shift).format(cell) }.getOrDefault(m.value)
        }
        val window = 400L * 86_400_000L
        s = Regex("\\b\\d{12}\\b").replace(s) { m ->
            val v = m.value.toLong()
            if (kotlin.math.abs(v - layoutsBase) <= window) (v + shift * 86_400_000L).toString() else m.value
        }
        return s
    }

    fun getActiveAppTemplates(context: Context): List<SpaceTemplate> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val deletedIds = prefs.getStringSet("deleted_app_templates", emptySet()) ?: emptySet()
        val permDeletedIds = prefs.getStringSet("perm_deleted_app_templates", emptySet()) ?: emptySet()
        return appTemplates(context).filter { it.id == "empty" || (it.id !in deletedIds && it.id !in permDeletedIds) }
    }

    fun getTrashedAppTemplates(context: Context): List<SpaceTemplate> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val deletedIds = prefs.getStringSet("deleted_app_templates", emptySet()) ?: emptySet()
        val permDeletedIds = prefs.getStringSet("perm_deleted_app_templates", emptySet()) ?: emptySet()
        return appTemplates(context).filter { it.id in deletedIds && it.id !in permDeletedIds }
    }

    fun deleteAppTemplate(context: Context, templateId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val deletedIds = prefs.getStringSet("deleted_app_templates", emptySet())?.toMutableSet() ?: mutableSetOf()
        deletedIds.add(templateId)
        prefs.edit { putStringSet("deleted_app_templates", deletedIds) }
    }

    fun restoreAppTemplate(context: Context, templateId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val deletedIds = prefs.getStringSet("deleted_app_templates", emptySet())?.toMutableSet() ?: mutableSetOf()
        deletedIds.remove(templateId)
        prefs.edit { putStringSet("deleted_app_templates", deletedIds) }
    }

    fun permanentlyDeleteAppTemplate(context: Context, templateId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val permDeletedIds = prefs.getStringSet("perm_deleted_app_templates", emptySet())?.toMutableSet() ?: mutableSetOf()
        permDeletedIds.add(templateId)
        prefs.edit { putStringSet("perm_deleted_app_templates", permDeletedIds) }
    }

    fun getCustomTemplates(context: Context): List<SpaceTemplate> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_CUSTOM_TEMPLATES, "[]") ?: "[]"

        val type = TypeToken.getParameterized(List::class.java, SpaceTemplate::class.java).type

        return try { gson.fromJson(jsonStr, type) ?: emptyList() } catch (_: Exception) { emptyList() }
    }

    fun getTrashedCustomTemplates(context: Context): List<SpaceTemplate> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_TRASHED_CUSTOM_TEMPLATES, "[]") ?: "[]"

        val type = TypeToken.getParameterized(List::class.java, SpaceTemplate::class.java).type

        return try { gson.fromJson(jsonStr, type) ?: emptyList() } catch (_: Exception) { emptyList() }
    }

    fun saveCustomTemplate(context: Context, name: String, icon: String, blocks: List<SandboxBlock>) {
        val current = getCustomTemplates(context).toMutableList()

        // Strip out sensitive IDs to make the template fully reusable
        val cleanBlocks = com.example.loom.ui.sandbox.reIdBlocks(blocks)

        val newTemplate = SpaceTemplate(
            id = UUID.randomUUID().toString(),
            name = name,
            icon = icon.ifEmpty { "📁" },
            blocksJson = gson.toJson(cleanBlocks),
            isAppDefault = false
        )
        current.add(newTemplate)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit { putString(KEY_CUSTOM_TEMPLATES, gson.toJson(current)) }
    }

    fun deleteCustomTemplate(context: Context, templateName: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val currentActive = getCustomTemplates(context).toMutableList()
        val toTrash = currentActive.find { it.name == templateName } ?: return

        currentActive.remove(toTrash)
        prefs.edit { putString(KEY_CUSTOM_TEMPLATES, gson.toJson(currentActive)) }
        val currentTrashed = getTrashedCustomTemplates(context).toMutableList()
        currentTrashed.add(toTrash)
        prefs.edit { putString(KEY_TRASHED_CUSTOM_TEMPLATES, gson.toJson(currentTrashed)) }
    }

    fun restoreCustomTemplate(context: Context, templateName: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val currentTrashed = getTrashedCustomTemplates(context).toMutableList()
        val toRestore = currentTrashed.find { it.name == templateName } ?: return

        currentTrashed.remove(toRestore)
        prefs.edit { putString(KEY_TRASHED_CUSTOM_TEMPLATES, gson.toJson(currentTrashed)) }

        val currentActive = getCustomTemplates(context).toMutableList()
        currentActive.add(toRestore)
        prefs.edit { putString(KEY_CUSTOM_TEMPLATES, gson.toJson(currentActive)) }
    }

    fun permanentlyDeleteCustomTemplate(context: Context, templateName: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentTrashed = getTrashedCustomTemplates(context).toMutableList()
        currentTrashed.removeAll { it.name == templateName }
        prefs.edit { putString(KEY_TRASHED_CUSTOM_TEMPLATES, gson.toJson(currentTrashed)) }
    }

    fun emptyTemplateTrash(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val deletedIds = prefs.getStringSet("deleted_app_templates", emptySet()) ?: emptySet()
        val permDeletedIds = prefs.getStringSet("perm_deleted_app_templates", emptySet())?.toMutableSet() ?: mutableSetOf()
        permDeletedIds.addAll(deletedIds)

        prefs.edit {
            putStringSet("perm_deleted_app_templates", permDeletedIds)
            putStringSet("deleted_app_templates", emptySet())
            putString(KEY_TRASHED_CUSTOM_TEMPLATES, "[]")
        }
    }
}