package com.example.loom

import com.example.loom.ui.settings.ProfileInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileInputTest {
    @Test fun acceptsDecimalsWithCommaOrDot() {
        val c = ProfileInput.check("25", "170.5", "70,5")
        assertTrue(c.valid)
        assertEquals(171, c.height)
        assertEquals(70.5f, c.weight!!, 0.001f)
    }

    @Test fun rejectsOutOfRangeAndGarbage() {
        val c = ProfileInput.check("999", "abc", "")
        assertFalse(c.valid)
        assertNotNull(c.ageError)
        assertNotNull(c.heightError)
        assertNotNull(c.weightError)
    }

    @Test fun formatsWeight() {
        assertEquals("70", ProfileInput.format(70f))
        assertEquals("70.5", ProfileInput.format(70.5f))
    }
}
