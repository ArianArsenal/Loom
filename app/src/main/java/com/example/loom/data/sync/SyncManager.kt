package com.example.loom.data.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.loom.data.backup.BackupManager
import com.example.loom.data.sync.SyncCrypto.hex
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** A laptop found on the Wi-Fi */
data class FoundLaptop(val name: String, val host: String, val port: Int)

/** How far a sync got, for the screen */
sealed interface SyncProgress {
    data object Connecting : SyncProgress
    data class Working(val text: String) : SyncProgress
    data object ChoosingOnLaptop : SyncProgress
}

data class SyncResult(val phone: Counts, val laptop: Counts, val filesIn: Int, val filesOut: Int)
data class Counts(val added: Int, val changed: Int, val removed: Int)

/**
 * The phone's side of the laptop sync (the laptop's `src-tauri/src/sync/net.rs` is the other half).
 * Runs only while the Sync screen is open: discovery, the session, nothing in the background.
 */
@Singleton
class SyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backupManager: BackupManager,
) {
    private val prefs get() = context.getSharedPreferences(BackupManager.SYNC_PREFS, Context.MODE_PRIVATE)

    // ------------------------------------------------------------ pairing, kept on this phone

    data class Pairing(val id: String, val key: ByteArray, val laptop: String)

    fun pairing(): Pairing? {
        val id = prefs.getString("pair_id", null) ?: return null
        val wrapped = prefs.getString("pair_key", null) ?: return null
        val key = runCatching { unwrap(wrapped) }.getOrNull() ?: return null
        return Pairing(id, key, prefs.getString("laptop_name", null) ?: "your laptop")
    }

    fun lastSync(): Long = prefs.getLong("last_sync", 0L)
    fun lastAddress(): String? = prefs.getString("last_address", null)

    fun unpair() {
        prefs.edit().remove("pair_id").remove("pair_key").remove("laptop_name").remove("last_sync").apply()
    }

    private fun savePairing(id: String, key: ByteArray, laptop: String) {
        prefs.edit().putString("pair_id", id).putString("pair_key", wrap(key)).putString("laptop_name", laptop).apply()
    }

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }
    private fun wrap(key: ByteArray): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, keystoreKey()) }
        return Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(key))
    }
    private fun unwrap(text: String): ByteArray {
        val b = Base64.getDecoder().decode(text)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, b, 0, 12)) }
        return cipher.doFinal(b, 12, b.size - 12)
    }

    // ------------------------------------------------------------ finding the laptop

    /** Laptops announcing Loom on this Wi-Fi, while collected (stops when the screen closes). */
    fun discover(): Flow<List<FoundLaptop>> = callbackFlow {
        val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
        val found = linkedMapOf<String, FoundLaptop>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(info: NsdServiceInfo) {
                found.remove(info.serviceName)
                trySend(found.values.toList())
            }
            override fun onServiceFound(info: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                nsd.resolveService(info, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(i: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(i: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val host = i.host?.hostAddress ?: return
                        val name = i.attributes["name"]?.toString(Charsets.UTF_8) ?: i.serviceName.removePrefix("Loom on ")
                        found[i.serviceName] = FoundLaptop(name, host, i.port)
                        trySend(found.values.toList())
                    }
                })
            }
        }
        runCatching { nsd.discoverServices(SERVICE, NsdManager.PROTOCOL_DNS_SD, listener) }
        awaitClose { runCatching { nsd.stopServiceDiscovery(listener) } }
    }

    // ------------------------------------------------------------ the session

    /** What the protocol ([SyncClient]) needs from this phone */
    private val io = object : SyncClient.Io {
        override fun deviceName() = this@SyncManager.deviceName()
        override fun pairing() = this@SyncManager.pairing()?.let { SyncClient.Paired(it.id, it.key) }
        override fun savePairing(id: String, key: ByteArray, laptop: String) = this@SyncManager.savePairing(id, key, laptop)
        override fun unpair() = this@SyncManager.unpair()
        override suspend fun snapshot() = backupManager.syncSnapshot()
        override fun generation() = backupManager.syncGeneration()
        override fun nextIds() = backupManager.syncNextIds()
        override fun media() = backupManager.mediaFiles()
        override fun incoming(name: String) = File(context.filesDir, name)
        override suspend fun apply(ops: JsonObject) = backupManager.applySync(ops)
        override fun synced(address: String) {
            prefs.edit().putString("last_address", address).putLong("last_sync", System.currentTimeMillis()).apply()
        }
    }

    /**
     * One sync with the laptop at [host]:[port]. With [code], pairs first. [progress] is told how
     * far it got. Throws [SyncException] with words for the user.
     */
    suspend fun sync(host: String, port: Int, code: String?, progress: (SyncProgress) -> Unit): SyncResult = withContext(Dispatchers.IO) {
        SyncClient(io).run(host, port, code, progress)
    }

    private fun deviceName(): String =
        runCatching { android.provider.Settings.Global.getString(context.contentResolver, "device_name") }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: Build.MODEL ?: "Phone"

    companion object {
        const val SERVICE = "_loom-sync._tcp."
        private const val KEY_ALIAS = "loom_sync_pairing"
    }
}
