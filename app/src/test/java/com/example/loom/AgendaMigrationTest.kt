package com.example.loom

import com.example.loom.ui.home.AgendaMigration
import org.junit.Assert.assertEquals
import org.junit.Test

class AgendaMigrationTest {
    @Test fun linesBecomeTasksAndTicksAreKept() {
        val text = "- Chapter 1 notes\n✓ Gym @ 6PM\n\n   \n• Call mom\n✓"
        assertEquals(listOf("Chapter 1 notes" to false, "Gym @ 6PM" to true, "Call mom" to false), AgendaMigration.parse(text))
    }
}
