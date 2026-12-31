package com.example.loom.util

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.loom.data.local.entity.DiaryNote
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Private diary entries are stored encrypted (AES-GCM, key kept in the Android Keystore, never
 * leaves the phone). Backups and exports use [open] so they stay readable on another phone.
 */
object NoteCrypto {
    private const val PREFIX = "enc1:"
    private const val ALIAS = "loom_private_notes"
    private const val IV_BYTES = 12

    fun isEncrypted(text: String): Boolean = text.startsWith(PREFIX)

    /** Sealed on the laptop with its password ("LOOMENC1:…" in content): kept exactly as it is here. */
    fun isLaptopSealed(note: DiaryNote): Boolean = note.content.startsWith("LOOMENC1:")

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    /** "enc1:" + base64(iv + ciphertext). */
    internal fun encryptWith(key: SecretKey, plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return PREFIX + Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8)))
    }

    internal fun decryptWith(key: SecretKey, text: String): String {
        if (!isEncrypted(text)) return text
        val bytes = Base64.getDecoder().decode(text.removePrefix(PREFIX))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, IV_BYTES))
        return String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
    }

    /** The entry as stored: private ones encrypted (left readable if the Keystore fails). */
    fun seal(note: DiaryNote): DiaryNote {
        if (!note.isPrivate || isEncrypted(note.blocksJson)) return note
        return runCatching {
            val key = keystoreKey()
            note.copy(title = encryptWith(key, note.title), blocksJson = encryptWith(key, note.blocksJson))
        }.getOrElse { note }
    }

    /** The entry readable again (unchanged when it isn't encrypted or can't be decrypted). */
    fun open(note: DiaryNote): DiaryNote {
        if (!isEncrypted(note.blocksJson) && !isEncrypted(note.title)) return note
        return runCatching {
            val key = keystoreKey()
            note.copy(title = decryptWith(key, note.title), blocksJson = decryptWith(key, note.blocksJson))
        }.getOrElse { note }
    }
}
