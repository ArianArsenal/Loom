package com.example.loom.util

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Items encrypted on the laptop with its Loom password ("LOOMENC1:<iv>:<data>", AES-256-GCM, the key from the
 * password by PBKDF2-SHA256 with 210,000 rounds and the salt the laptop keeps in the setting "enc_salt").
 * The password is asked once; the key it gives is kept here wrapped by a key in Android's Keystore (it never
 * leaves the phone), so after that the phone's own lock (PIN or fingerprint) guards it like any private item.
 */
object LaptopVault {
    const val PREFIX = "LOOMENC1:"
    private const val ROUNDS = 210_000
    private const val ALIAS = "loom_laptop_vault"
    private const val PREFS = "laptop_vault"

    @Volatile private var key: SecretKey? = null
    @Volatile private var keySalt: String? = null

    fun isSealed(text: String?) = text?.startsWith(PREFIX) == true

    /** Whether the key for this salt is known (in memory, or kept from an earlier unlock) */
    fun ready(context: Context, salt: String): Boolean = keyFor(context, salt) != null

    private fun keyFor(context: Context, salt: String): SecretKey? {
        if (salt.isBlank()) return null
        if (keySalt == salt) key?.let { return it }
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getString("salt", null) != salt) return null
        val wrapped = p.getString("key", null) ?: return null
        return runCatching {
            val bytes = Base64.decode(wrapped, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, bytes, 0, 12))
            SecretKeySpec(c.doFinal(bytes, 12, bytes.size - 12), "AES")
        }.getOrNull()?.also { key = it; keySalt = salt }
    }

    /** Works out the key from the laptop password (slow on purpose: run it off the main thread) */
    fun derive(password: String, salt: String): SecretKey {
        val spec = PBEKeySpec(password.toCharArray(), java.util.Base64.getDecoder().decode(salt), ROUNDS, 256)
        val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
    }

    /** Tries the password on a sealed text; when it opens it, keeps the key for next time */
    fun unlock(context: Context, password: String, salt: String, sample: String): Boolean {
        val k = runCatching { derive(password, salt) }.getOrNull() ?: return false
        if (runCatching { openWith(k, sample) }.isFailure) return false
        key = k; keySalt = salt
        runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, keystoreKey())
            val wrapped = c.iv + c.doFinal(k.encoded)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("salt", salt).putString("key", Base64.encodeToString(wrapped, Base64.NO_WRAP)).apply()
        }
        return true
    }

    fun forget(context: Context) {
        key = null; keySalt = null
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** The JSON text inside a sealed text, or null when it can't be opened here */
    fun open(context: Context, salt: String, text: String): String? {
        val k = keyFor(context, salt) ?: return null
        return runCatching { openWith(k, text) }.getOrNull()
    }

    /** Seals a JSON text the way the laptop does (so the laptop opens it with its password) */
    fun seal(context: Context, salt: String, json: String): String? {
        val k = keyFor(context, salt) ?: return null
        return sealWith(k, json)
    }

    internal fun sealWith(k: SecretKey, json: String): String {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv))
        val data = c.doFinal(json.toByteArray(Charsets.UTF_8))
        return PREFIX + java.util.Base64.getEncoder().encodeToString(iv) + ":" + java.util.Base64.getEncoder().encodeToString(data)
    }

    internal fun openWith(k: SecretKey, text: String): String {
        val (iv, data) = text.removePrefix(PREFIX).split(":").let { it[0] to it[1] }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, java.util.Base64.getDecoder().decode(iv)))
        return String(c.doFinal(java.util.Base64.getDecoder().decode(data)), Charsets.UTF_8)
    }

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        return gen.generateKey()
    }
}
