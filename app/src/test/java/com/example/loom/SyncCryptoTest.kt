package com.example.loom

import com.example.loom.data.sync.SyncCrypto
import com.example.loom.data.sync.SyncCrypto.hex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigInteger

class SyncCryptoTest {
    private fun scalar(h: String) = BigInteger(h, 16)

    /** RFC 9382 Appendix B, the first P-256 vector (A = "server", B = "client", no AAD) */
    @Test
    fun matchesTheRfcVector() {
        val w = scalar("2ee57912099d31560b3a44b1184b9b4866e904c49d12ac5042c97dca461b1a5f")
        val x = scalar("43dd0fd7215bdcb482879fca3220c6a968e66d70b1356cac18bb26c84a78d729")
        val y = scalar("dcb60106f276b02606d8ef0a328c02e4b629f84f89786af5befb0bc75b6e66be")
        val a = SyncCrypto.Spake.with(w, x, true)
        val b = SyncCrypto.Spake.with(w, y, false)
        val ka = a.finish(b.message, ByteArray(0), "server".toByteArray(), "client".toByteArray())
        val kb = b.finish(a.message, ByteArray(0), "server".toByteArray(), "client".toByteArray())
        assertEquals("0e0672dc86f8e45565d338b0540abe69", hex(ka.ke))
        assertEquals("58ad4aa88e0b60d5061eb6b5dd93e80d9c4f00d127c65b3b35b1b5281fee38f0", hex(ka.confA))
        assertEquals("d3e2e547f1ae04f2dbdbf0fc4b79f8ecff2dff314b5d32fe9fcef2fb26dc459b", hex(ka.confB))
        assertArrayEquals(ka.ke, kb.ke)
        assertArrayEquals(ka.confB, kb.confB)
    }

    /** The same values the laptop's crypto.rs checks (`interop` test) */
    @Test
    fun agreesWithTheLaptop() {
        val w = SyncCrypto.wOf("123456").toString(16).padStart(64, '0')
        assertEquals("23e290612dc4cfb07ea861f2f2c13757052dc1570ed16bc555dbc079859f440b", w)
        assertEquals("f7ddc57b349d2d17b94ad094a54beba4beb4a2170de5a9be02567bbd3dbb3e0c", hex(SyncCrypto.pairingKey(ByteArray(16) { 1 })))
        val (l2p, p2l) = SyncCrypto.session(ByteArray(32) { 7 }, "aaaa".toByteArray(), "bbbb".toByteArray())
        assertEquals("571b0d5fd2b166fa38eb49bc6671e251442883b5df", hex(l2p.seal("hello".toByteArray())))
        assertEquals("ebd2f515adce7bf7446d45fb537ea0b6e27260f589", hex(p2l.seal("hello".toByteArray())))
    }

    @Test
    fun aWrongCodeDoesNotConfirmAndTamperingIsCaught() {
        val a = SyncCrypto.Spake.with(SyncCrypto.wOf("482913"), BigInteger.valueOf(12345), true)
        val right = SyncCrypto.Spake.startB(SyncCrypto.wOf("482913"))
        val wrong = SyncCrypto.Spake.startB(SyncCrypto.wOf("482914"))
        assertArrayEquals(a.finish(right.message).confA, right.finish(a.message).confA)
        assertNotEquals(hex(a.finish(wrong.message).confA), hex(wrong.finish(a.message).confA))

        val (send, _) = SyncCrypto.session(ByteArray(32) { 3 }, "n1".toByteArray(), "n2".toByteArray())
        val (recv, _) = SyncCrypto.session(ByteArray(32) { 3 }, "n1".toByteArray(), "n2".toByteArray())
        val sealed = send.seal("data".toByteArray())
        sealed[0] = (sealed[0].toInt() xor 1).toByte()
        assertThrows(Exception::class.java) { recv.open(sealed) }
    }
}
