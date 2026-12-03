package com.example.loom.ui.home

/** Turns the old free-text Daily Agenda into task titles; lines starting with "✓" were ticked. */
object AgendaMigration {
    fun parse(text: String): List<Pair<String, Boolean>> = text.lines().map { it.trim() }.mapNotNull { line ->
        val done = line.startsWith("✓")
        val title = line.removePrefix("✓").trim().trimStart('-', '•', '*').trim()
        if (title.isEmpty()) null else title to done
    }
}
