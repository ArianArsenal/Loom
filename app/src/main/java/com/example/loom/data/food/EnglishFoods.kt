package com.example.loom.data.food

import android.content.Context
import com.example.loom.data.local.AppDatabase
import com.example.loom.data.local.entity.FoodItem
import java.io.File

/**
 * English foods (USDA FNDDS, the same list as the laptop: assets/foods_en.db), ids from 1,000,000. Added once,
 * also to a database made before they existed. Built-in foods never go into backups or sync.
 */
object EnglishFoods {
    const val FIRST_ID = 1_000_000

    /** Reads the list with its own connection and adds it through Room (so Room sees the change) */
    suspend fun seedIfNeeded(context: Context, db: AppDatabase) {
        val tmp = File(context.cacheDir, "foods_en_seed.db")
        try {
            context.assets.open("foods_en.db").use { input -> tmp.outputStream().use { input.copyTo(it) } }
            val rows = android.database.sqlite.SQLiteDatabase.openDatabase(tmp.absolutePath, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { seed ->
                seed.rawQuery("SELECT id, name, servingUnit, calories, protein, carbs, fats FROM food_items", null).use { c ->
                    buildList {
                        while (c.moveToNext()) add(FoodItem(id = c.getInt(0), name = c.getString(1), servingUnit = c.getString(2), calories = c.getFloat(3), protein = c.getFloat(4), carbs = c.getFloat(5), fats = c.getFloat(6), isUserCreated = false))
                    }
                }
            }
            // Already there (all of them): nothing to do
            if (db.trackerDao.countEnglishFoods() >= rows.size) return
            rows.chunked(2000).forEach { db.trackerDao.insertFoodItems(it) }
        } finally { tmp.delete() }
    }
}

/**
 * Food search order, as on the laptop: your own foods first, then how well the name fits what was typed (the name
 * itself, whole words rather than parts of words, the words at the start, usual foods before odd cuts, short names).
 */
object FoodRank {
    /** English names of Persian dishes (the Persian list has Persian names), so "kebab" also finds کباب */
    val PERSIAN_ALIASES = listOf(
        "kebab" to "کباب", "kabab" to "کباب", "kabob" to "کباب", "koobideh" to "کوبیده", "joojeh" to "جوجه", "jujeh" to "جوجه",
        "ghormeh" to "قورمه", "ghorme" to "قورمه", "sabzi" to "سبزی", "gheymeh" to "قیمه", "fesenjan" to "فسنجان", "fesenjoon" to "فسنجان",
        "tahdig" to "ته دیگ", "polo" to "پلو", "polow" to "پلو", "chelo" to "چلو", "zereshk" to "زرشک", "baghali" to "باقالی",
        "ash" to "آش", "reshteh" to "رشته", "abgoosht" to "آبگوشت", "dizi" to "دیزی", "kotlet" to "کتلت", "kuku" to "کوکو", "kookoo" to "کوکو",
        "halim" to "حلیم", "sholeh" to "شله", "doogh" to "دوغ", "kashk" to "کشک", "lavash" to "لواش", "barbari" to "بربری", "sangak" to "سنگک",
        "taftoon" to "تافتون", "mast" to "ماست", "khoresh" to "خورش", "khoresht" to "خورش", "adas" to "عدس", "dolmeh" to "دلمه",
        "mirza ghasemi" to "میرزا قاسمی", "kashke bademjan" to "کشک بادمجان", "bademjan" to "بادمجان", "faloodeh" to "فالوده", "bastani" to "بستنی"
    )
    private val SPELLINGS = mapOf("nan" to "naan", "yoghurt" to "yogurt", "yoghourt" to "yogurt", "donut" to "doughnut", "ketchup" to "catsup", "bbq" to "barbecue", "hummous" to "hummus", "houmous" to "hummus")
    private val COMMON = setOf("breast", "white", "cooked", "raw", "plain", "boiled", "grilled", "roasted", "steamed", "fresh", "whole", "baked")
    private val ODD = setOf("feet", "skin", "kiev", "back", "liver", "gizzard", "giblets", "neck", "heart", "cake", "milk", "chips", "split", "dirty")

    /** Arabic-keyboard letters are the Persian ones, a half-space splits words like a space */
    fun normalize(text: String) = text.replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک').replace('\u200c', ' ').replace('\u200d', ' ')

    fun words(text: String): List<String> = normalize(text).split(Regex("\\s+"))
        .map { w -> w.filter { it.isLetterOrDigit() }.lowercase() }.filter { it.isNotEmpty() }
        .map { SPELLINGS[it] ?: it }

    fun isPersian(name: String) = name.any { it in '\u0600'..'\u06FF' }

    /** "all", "en" (names without Persian letters) or "fa" */
    fun keep(food: FoodItem, lang: String) = lang != "en" && lang != "fa" || (lang == "fa") == isPersian(food.name)

    private fun rank(name: String, words: List<String>): List<Int> {
        val lower = name.lowercase()
        val nameWords = lower.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        val typed = words.joinToString(" ")
        val exact = if (lower.trim() == typed) 0 else 1
        val starts = if (lower.startsWith(typed) || (nameWords.firstOrNull() != null && nameWords.first() == words.firstOrNull())) 0 else 1
        val whole = if (words.all { q -> nameWords.any { w -> w == q || (w.startsWith(q) && q.length >= 4) } }) 0 else 1
        val usual = nameWords.count { it in COMMON } - 2 * nameWords.count { it in ODD }
        return listOf(exact, whole, starts, -usual, name.length)
    }

    private val byRank = Comparator<List<Int>> { a, b -> a.indices.firstOrNull { a[it] != b[it] }?.let { a[it].compareTo(b[it]) } ?: 0 }

    /** Orders the matches for [query]: own foods first, then by fit */
    fun order(found: List<FoodItem>, query: String): List<FoodItem> {
        val w = words(query)
        return found.sortedWith(compareBy<FoodItem> { !it.isUserCreated }.thenComparator { a, b -> byRank.compare(rank(a.name, w), rank(b.name, w)) })
    }

    /** The Persian names to look for too, when English words of a Persian dish were typed */
    fun persianFor(query: String): String? {
        val typed = words(query).joinToString(" ")
        return PERSIAN_ALIASES.filter { (en, _) -> typed.contains(en) }.map { it.second }.distinct().joinToString(" ").ifBlank { null }
    }
}
