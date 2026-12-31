package com.example.loom.data.sync

import com.example.loom.data.sync.SyncCrypto.hex
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * The phone's half of the sync protocol (the laptop's `src-tauri/src/sync/net.rs` is the other).
 * Plain Kotlin, so it's tested on the computer against the real laptop code.
 *
 * Frames: a 4-byte big-endian length, then JSON (plain for the handshake) or AES-GCM sealed bytes.
 */
class SyncClient(private val io: Io) {
    class Paired(val id: String, val key: ByteArray)

    interface Io {
        fun deviceName(): String
        fun pairing(): Paired?
        fun savePairing(id: String, key: ByteArray, laptop: String)
        fun unpair()
        suspend fun snapshot(): JsonObject
        fun generation(): String
        fun nextIds(): Map<String, Long>
        fun media(): List<File>
        /** Where a file from the laptop goes (a plain media_ name) */
        fun incoming(name: String): File
        suspend fun apply(ops: JsonObject)
        fun synced(address: String)
    }

    private class Wire(private val socket: Socket) {
        private val input = DataInputStream(socket.getInputStream().buffered())
        private val output = DataOutputStream(socket.getOutputStream().buffered())
        private var tx: SyncCrypto.Seal? = null
        private var rx: SyncCrypto.Seal? = null

        fun secure(send: SyncCrypto.Seal, receive: SyncCrypto.Seal) { tx = send; rx = receive }

        fun rawSend(b: ByteArray) {
            val body = tx?.seal(b) ?: b
            output.writeInt(body.size)
            output.write(body)
            output.flush()
        }
        fun rawRecv(): ByteArray {
            val n = try { input.readInt() } catch (e: SocketTimeoutException) {
                throw SyncException("The laptop stopped answering. Keep both on the same Wi-Fi and try again.")
            }
            if (n < 0 || n > MAX_FRAME) throw SyncException("The laptop sent too much at once")
            val body = ByteArray(n)
            input.readFully(body)
            return rx?.open(body) ?: body
        }
        fun send(o: JsonObject) = rawSend(o.toString().toByteArray(Charsets.UTF_8))
        fun recv(): JsonObject {
            val o = try {
                JsonParser.parseString(String(rawRecv(), Charsets.UTF_8)).asJsonObject
            } catch (e: SyncException) {
                throw e
            } catch (e: java.io.IOException) {
                throw e
            } catch (e: Exception) {
                throw SyncException("The laptop sent something unreadable")
            }
            if (o.str("t") == "error") throw SyncException(o.str("message").ifBlank { "The laptop stopped the sync" }, o.str("code").ifBlank { null })
            return o
        }
        fun expect(t: String): JsonObject {
            while (true) {
                val o = recv()
                if (o.str("t") == "ping") continue
                if (o.str("t") != t) throw SyncException("The laptop answered out of turn")
                return o
            }
        }
        fun close() = runCatching { socket.close() }
    }

    suspend fun run(host: String, port: Int, code: String?, progress: (SyncProgress) -> Unit): SyncResult {
        progress(SyncProgress.Connecting)
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(host, port), 8000)
        } catch (e: Exception) {
            throw SyncException("Couldn't reach the laptop. Open Sync on it, and keep both on the same Wi-Fi.")
        }
        socket.soTimeout = 90_000
        socket.tcpNoDelay = true
        val w = Wire(socket)
        try {
            val device = io.deviceName()
            if (code != null) {
                val b = SyncCrypto.Spake.startB(SyncCrypto.wOf(code))
                w.send(obj("t" to "hello", "v" to VERSION, "mode" to "pair", "device" to device, "pB" to hex(b.message)))
                val reply = w.expect("pair")
                val keys = b.finish(SyncCrypto.hex(reply.str("pA")))
                if (!SyncCrypto.same(SyncCrypto.hex(reply.str("cA")), keys.confA)) {
                    runCatching { w.send(obj("t" to "wrong")) }
                    throw SyncException("That code is wrong. The laptop now shows a new one: type that.", "wrong")
                }
                w.send(obj("t" to "confirm", "cB" to hex(keys.confB)))
                val paired = w.expect("paired")
                io.savePairing(paired.str("pairId"), SyncCrypto.pairingKey(keys.ke), paired.str("laptop").ifBlank { "your laptop" })
            }
            val p = io.pairing() ?: throw SyncException("Pair with the laptop first: type the code it shows.", "unpaired")
            val nPhone = SyncCrypto.random(16)
            w.send(obj("t" to "hello", "v" to VERSION, "mode" to "sync", "device" to device, "pairId" to p.id, "nP" to hex(nPhone)))
            val ch = try {
                w.expect("challenge")
            } catch (e: SyncException) {
                if (e.code == "unpaired") io.unpair()
                throw e
            }
            val nLaptop = SyncCrypto.hex(ch.str("nL"))
            if (!SyncCrypto.same(SyncCrypto.hex(ch.str("mac")), SyncCrypto.hmac(p.key, "laptop".toByteArray(), nLaptop, nPhone))) {
                throw SyncException("This isn't the laptop you paired with. Unpair and pair again.")
            }
            w.send(obj("t" to "auth", "mac" to hex(SyncCrypto.hmac(p.key, "phone".toByteArray(), nLaptop, nPhone))))
            val (l2p, p2l) = SyncCrypto.session(p.key, nLaptop, nPhone)
            w.secure(p2l, l2p)
            w.expect("ready")

            progress(SyncProgress.Working("Sending your data…"))
            val media = io.media()
            w.send(JsonObject().apply {
                addProperty("t", "data")
                addProperty("gen", io.generation())
                add("next", Gson().toJsonTree(io.nextIds()))
                add("media", Gson().toJsonTree(media.map { it.name }))
                add("data", io.snapshot())
            })
            var need: JsonObject? = null
            while (need == null) {
                val o = w.recv()
                when (o.str("t")) {
                    "ping" -> Unit
                    "status" -> if (o.str("stage") == "choosing") progress(SyncProgress.ChoosingOnLaptop)
                    "need" -> need = o
                    else -> throw SyncException("The laptop answered out of turn")
                }
            }
            progress(SyncProgress.Working("Sending photos and files…"))
            var filesOut = 0
            need.getAsJsonArray("media")?.forEach { n ->
                val file = media.firstOrNull { it.name == n.asString } ?: return@forEach
                w.send(obj("t" to "file", "name" to file.name, "size" to file.length()))
                file.inputStream().use { s ->
                    val buf = ByteArray(CHUNK)
                    while (true) {
                        val r = s.read(buf)
                        if (r <= 0) break
                        w.rawSend(buf.copyOf(r))
                    }
                }
                filesOut++
            }
            w.send(obj("t" to "files"))
            val apply = w.expect("apply")
            progress(SyncProgress.Working("Saving on this phone…"))
            var filesIn = 0
            repeat(apply["files"]?.asInt ?: 0) {
                val h = w.expect("file")
                val name = h.str("name")
                var left = h["size"]?.asLong ?: 0L
                val safe = name.startsWith("media_") && '/' !in name && '\\' !in name && ".." !in name
                // Written next to its final place, then moved: a dropped connection leaves no half file
                val dest = io.incoming(if (safe) name else "media_ignored")
                val part = File(dest.parentFile, dest.name + ".part")
                part.outputStream().use { out ->
                    while (left > 0) {
                        val chunk = w.rawRecv()
                        out.write(chunk)
                        left -= chunk.size
                    }
                }
                if (safe && part.renameTo(dest)) filesIn++ else part.delete()
            }
            io.apply(apply.getAsJsonObject("ops") ?: JsonObject())
            w.send(JsonObject().apply {
                addProperty("t", "applied")
                add("data", io.snapshot())
            })
            val done = w.expect("done")
            io.synced("$host:$port")
            val s = done.getAsJsonObject("summary") ?: JsonObject()
            fun counts(k: String) = s.getAsJsonObject(k)?.let { Counts(it["added"]?.asInt ?: 0, it["changed"]?.asInt ?: 0, it["removed"]?.asInt ?: 0) } ?: Counts(0, 0, 0)
            return SyncResult(phone = counts("phone"), laptop = counts("laptop"), filesIn = filesIn, filesOut = filesOut)
        } catch (e: SyncException) {
            throw e
        } catch (e: java.io.IOException) {
            throw SyncException("The connection to the laptop was lost. Keep both on the same Wi-Fi and try again.")
        } finally {
            w.close()
        }
    }

    companion object {
        const val VERSION = 1
        private const val MAX_FRAME = 256 shl 20
        private const val CHUNK = 1 shl 20

        private fun obj(vararg pairs: Pair<String, Any>) = JsonObject().apply {
            pairs.forEach { (k, v) ->
                when (v) {
                    is Number -> addProperty(k, v)
                    is Boolean -> addProperty(k, v)
                    else -> addProperty(k, v.toString())
                }
            }
        }
        private fun JsonObject.str(k: String): String = get(k)?.takeIf { it.isJsonPrimitive }?.asString ?: ""
    }
}
