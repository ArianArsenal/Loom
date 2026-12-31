package com.example.loom.data.habits

import com.example.loom.data.local.dao.HabitDao
import com.example.loom.data.local.dao.TrackerDao
import com.example.loom.data.local.entity.DailyRecord
import com.example.loom.data.local.entity.HabitCheck
import com.example.loom.data.local.entity.SkincareRoutine
import com.example.loom.data.local.preferences.UserPreferences
import com.example.loom.data.repository.decodeList
import com.example.loom.data.repository.skincareProductNames
import com.example.loom.data.repository.stepId
import com.example.loom.ui.health.SupplementItem
import com.example.loom.ui.health.isScheduledOn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate

/**
 * Habits that complete themselves (same as the laptop): a habit can be linked to the water goal, the
 * skincare routines pinned to Home, or the day's supplements. Kept in the "habit_links" setting
 * ({"<habitId>": "water" | "skincare" | "supplements"}). The tick only follows its source right after the
 * source changes, so ticking or unticking the habit by hand sticks until then.
 */
class HabitLinks(private val habitDao: HabitDao, private val dao: TrackerDao, private val prefs: UserPreferences) {
    enum class Kind(val key: String, val label: String) {
        WATER("water", "You reach your water goal"),
        SKINCARE("skincare", "All your skincare routines are done"),
        SUPPLEMENTS("supplements", "All of today's supplements are taken");
        companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } }
    }

    val linksFlow: Flow<Map<Int, Kind>> = prefs.stringFlow(KEY, "{}").map(::parse)
    suspend fun links(): Map<Int, Kind> = parse(prefs.getString(KEY, "{}"))

    /** Links (or unlinks, with null) a habit, and ticks it now if today's source is already done. */
    suspend fun setLink(habitId: Int, kind: Kind?, today: String) {
        val now = links().toMutableMap()
        if (now[habitId] == kind) return
        if (kind == null) now.remove(habitId) else now[habitId] = kind
        save(now)
        if (kind != null) dao.getDailyRecordSync(today)?.let { sync(it, setOf(kind)) }
    }

    suspend fun forget(habitId: Int) {
        val now = links()
        if (habitId in now) save(now - habitId)
    }

    /** After a day's record was written: the linked habits whose source changed follow it. */
    suspend fun afterEdit(before: DailyRecord?, after: DailyRecord) {
        val kinds = buildSet {
            if ((before?.waterIntakeMl ?: 0) != after.waterIntakeMl) add(Kind.WATER)
            if (before?.completedSkincareStepsJson != after.completedSkincareStepsJson || before?.completedSkincareRoutinesJson != after.completedSkincareRoutinesJson) add(Kind.SKINCARE)
            if (before?.completedSupplementsJson != after.completedSupplementsJson) add(Kind.SUPPLEMENTS)
        }
        if (kinds.isNotEmpty()) sync(after, kinds)
    }

    suspend fun sync(rec: DailyRecord, kinds: Set<Kind>) {
        val linked = links().filterValues { it in kinds }
        if (linked.isEmpty()) return
        val ctx = Context(
            waterGoal = prefs.waterDailyGoalFlow.first(),
            routines = if (Kind.SKINCARE in kinds) dao.getPinnedSkincareRoutines().first() else emptyList(),
            supplements = decodeList(prefs.supplementsRosterFlow.first()),
            date = runCatching { LocalDate.parse(rec.dateId) }.getOrElse { LocalDate.now() }
        )
        val habits = habitDao.getAllHabitsOnce().mapTo(HashSet()) { it.id }
        for ((id, kind) in linked) {
            if (id !in habits) continue
            val met = met(kind, rec, ctx) ?: continue
            val has = habitDao.countCheck(id, rec.dateId) > 0
            if (met && !has) habitDao.insertCheck(HabitCheck(id, rec.dateId))
            if (!met && has) habitDao.deleteCheck(HabitCheck(id, rec.dateId))
        }
    }

    data class Context(val waterGoal: Int, val routines: List<SkincareRoutine>, val supplements: List<SupplementItem>, val date: LocalDate)

    private suspend fun save(map: Map<Int, Kind>) =
        prefs.setString(KEY, JsonObject(map.entries.associate { (k, v) -> k.toString() to JsonPrimitive(v.key) }).toString())

    companion object {
        const val KEY = "habit_links"

        fun parse(json: String): Map<Int, Kind> = runCatching {
            Json.parseToJsonElement(json).jsonObject.mapNotNull { (k, v) -> k.toIntOrNull()?.let { id -> Kind.of(v.jsonPrimitive.content)?.let { id to it } } }.toMap()
        }.getOrDefault(emptyMap())

        /** Whether a link's condition holds for a day; null when it can't be judged (nothing to do that day). */
        fun met(kind: Kind, rec: DailyRecord, ctx: Context): Boolean? = when (kind) {
            Kind.WATER -> rec.waterIntakeMl >= maxOf(1, ctx.waterGoal)
            Kind.SKINCARE -> if (ctx.routines.isEmpty()) null else {
                val steps = decodeList<String>(rec.completedSkincareStepsJson).toSet()
                val named = decodeList<String>(rec.completedSkincareRoutinesJson)
                ctx.routines.all { r ->
                    val products = skincareProductNames(r.productsJson)
                    if (products.isNotEmpty()) products.all { stepId(r.name, it) in steps } else r.name in named
                }
            }
            Kind.SUPPLEMENTS -> {
                val due = ctx.supplements.filter { it.isScheduledOn(ctx.date) }
                if (due.isEmpty()) null else decodeList<String>(rec.completedSupplementsJson).toSet().let { taken -> due.all { it.id in taken } }
            }
        }
    }
}
