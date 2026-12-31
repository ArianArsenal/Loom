package com.example.loom.data.sync

import org.bouncycastle.asn1.x9.ECNamedCurveTable
import org.bouncycastle.math.ec.ECPoint
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The sync's crypto, the same as the laptop's `src-tauri/src/sync/crypto.rs`:
 * SPAKE2 (RFC 9382: P-256, SHA-256, HKDF, HMAC) turns the 6-digit code into a pairing key; each
 * sync session gets fresh AES-256-GCM keys from it. Both are tested against the RFC's vector.
 */
object SyncCrypto {
    private val curve = ECNamedCurveTable.getByName("secp256r1")
    private val G: ECPoint = curve.g
    private val n: BigInteger = curve.n
    private val M: ECPoint = curve.curve.decodePoint(hex("02886e2f97ace46e55ba9dd7242579f2993b64e16ef3dcab95afd497333d8fa12f"))
    private val N: ECPoint = curve.curve.decodePoint(hex("03d8bbd6c639c62937b04d997f38c3770719c629d7014d49a24b4f98baa1292b49"))
    val ID_A = "loom-laptop".toByteArray()
    val ID_B = "loom-phone".toByteArray()
    val AAD = "loom-sync-v1".toByteArray()
    private val rng = SecureRandom()

    fun hex(s: String): ByteArray = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }
    fun random(size: Int): ByteArray = ByteArray(size).also { rng.nextBytes(it) }

    /** The code as a scalar (the laptop computes the same w from the same code) */
    fun wOf(code: String): BigInteger =
        BigInteger(1, MessageDigest.getInstance("SHA-256").digest("loom-sync-pairing-v1|${code.trim()}".toByteArray())).mod(n)

    private fun randomScalar(): BigInteger {
        while (true) {
            val s = BigInteger(1, random(32))
            if (s.signum() > 0 && s < n) return s
        }
    }
    private fun encode(p: ECPoint): ByteArray = p.normalize().getEncoded(false)
    private fun decode(b: ByteArray): ECPoint {
        val p = curve.curve.decodePoint(b)
        require(p.isValid && !p.isInfinity) { "bad point" }
        return p
    }
    private fun scalarBytes(s: BigInteger): ByteArray {
        val raw = s.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
        return ByteArray(32 - raw.size) + raw
    }
    private fun put(out: java.io.ByteArrayOutputStream, part: ByteArray) {
        out.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(part.size.toLong()).array())
        out.write(part)
    }

    class Keys(val ke: ByteArray, val confA: ByteArray, val confB: ByteArray)

    internal fun transcript(idA: ByteArray, idB: ByteArray, pA: ByteArray, pB: ByteArray, k: ByteArray, w: BigInteger): ByteArray {
        val tt = java.io.ByteArrayOutputStream()
        put(tt, idA); put(tt, idB); put(tt, pA); put(tt, pB); put(tt, k); put(tt, scalarBytes(w))
        return tt.toByteArray()
    }

    internal fun keysOf(tt: ByteArray, aad: ByteArray): Keys {
        val h = MessageDigest.getInstance("SHA-256").digest(tt)
        val ke = h.copyOfRange(0, 16)
        val ka = h.copyOfRange(16, 32)
        val kc = hkdf(null, ka, "ConfirmationKeys".toByteArray() + aad, 32)
        return Keys(ke, hmac(kc.copyOfRange(0, 16), tt), hmac(kc.copyOfRange(16, 32), tt))
    }

    /** The phone is SPAKE2's B */
    class Spake internal constructor(private val w: BigInteger, private val secret: BigInteger, private val isA: Boolean) {
        val message: ByteArray = encode(G.multiply(secret).add((if (isA) M else N).multiply(w)))

        fun finish(theirs: ByteArray, aad: ByteArray = AAD, idA: ByteArray = ID_A, idB: ByteArray = ID_B): Keys {
            val t = decode(theirs)
            val k = t.subtract((if (isA) N else M).multiply(w)).multiply(secret)
            val (pA, pB) = if (isA) message to theirs else theirs to message
            return keysOf(transcript(idA, idB, pA, pB, encode(k), w), aad)
        }

        companion object {
            fun startB(w: BigInteger) = Spake(w, randomScalar(), false)
            internal fun with(w: BigInteger, secret: BigInteger, isA: Boolean) = Spake(w, secret, isA)
        }
    }

    fun same(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)

    fun hmac(key: ByteArray, vararg parts: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        parts.forEach { mac.update(it) }
        return mac.doFinal()
    }

    /** RFC 5869 (no salt = 32 zero bytes, as the laptop's) */
    fun hkdf(salt: ByteArray?, ikm: ByteArray, info: ByteArray, length: Int): ByteArray {
        val prk = hmac(salt ?: ByteArray(32), ikm)
        val out = java.io.ByteArrayOutputStream()
        var t = ByteArray(0)
        var i = 1
        while (out.size() < length) {
            t = hmac(prk, t, info, byteArrayOf(i.toByte()))
            out.write(t)
            i++
        }
        return out.toByteArray().copyOf(length)
    }

    /** The long-lived key both devices keep after pairing */
    fun pairingKey(ke: ByteArray): ByteArray = hkdf(null, ke, "loom-pairing-key".toByteArray(), 32)

    /** One direction of the connection: AES-256-GCM with a counting nonce */
    class Seal(key: ByteArray) {
        private val key = SecretKeySpec(key, "AES")
        private var counter = 0L
        private fun nonce(): ByteArray = ByteBuffer.allocate(12).putInt(0).putLong(counter++).array()
        fun seal(plain: ByteArray): ByteArray =
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce())) }.doFinal(plain)
        fun open(data: ByteArray): ByteArray = try {
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce())) }.doFinal(data)
        } catch (e: Exception) {
            throw SyncException("The connection was tampered with")
        }
    }

    /** (laptop -> phone, phone -> laptop) */
    fun session(pairing: ByteArray, nLaptop: ByteArray, nPhone: ByteArray): Pair<Seal, Seal> {
        val out = hkdf(nLaptop + nPhone, pairing, "loom-session-v1".toByteArray(), 64)
        return Seal(out.copyOfRange(0, 32)) to Seal(out.copyOfRange(32, 64))
    }
}

/** A sync problem, worded for the user */
class SyncException(message: String, val code: String? = null) : Exception(message)
