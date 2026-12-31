package com.example.loom

import com.example.loom.util.LaptopVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone opens and seals items exactly like the laptop's vault (Web Crypto, made by a Node script). */
class LaptopVaultTest {
    private val salt = "9gLiwr26+k9DT5pV9aq8MA=="
    private val sealed = "LOOMENC1:TYdpfFXeveFnRdS3:6Ltqeu5ldk+cBbFf63h7d3R0FOBZz2DxAjObosLZ5dNaLzslxVIsvwgGMlYoVUQH2+J/S8LGZ0cbazpZySjLW/5oX5pLiDQFMJbD+IuI97ta5PuPfij5x4m2GZmWLbIAj7RE2QpkP1zCOrUn4j4hQUJNipi4cmFWnLx8Z2KXo4x/z50="

    @Test
    fun opensWhatTheLaptopSealed() {
        val key = LaptopVault.derive("test1234", salt)
        val json = LaptopVault.openWith(key, sealed)
        assertTrue(json.contains("\"title\":\"Secret plans\""))
        assertTrue(json.contains("classified"))
    }

    @Test(expected = Exception::class)
    fun aWrongPasswordDoesntOpenIt() {
        LaptopVault.openWith(LaptopVault.derive("wrong", salt), sealed)
    }

    @Test
    fun sealsSoItOpensAgain() {
        val key = LaptopVault.derive("test1234", salt)
        val again = LaptopVault.sealWith(key, "{\"a\":1}")
        assertTrue(again.startsWith(LaptopVault.PREFIX))
        assertEquals("{\"a\":1}", LaptopVault.openWith(key, again))
    }
}
