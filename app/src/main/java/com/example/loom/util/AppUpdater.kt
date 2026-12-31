package com.example.loom.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.gson.JsonParser
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Updates from the app's GitHub releases, like the laptop's updater: the latest release's APK is downloaded and
 * Android's installer opens it. Signed with the same key and a higher version, it installs over this app and every
 * bit of data stays. Nothing is sent: it only reads the public release list.
 */
object AppUpdater {
    private const val LATEST = "https://api.github.com/repos/ArianArsenal/Loom/releases/latest"

    data class Release(val version: String, val notes: String, val apkUrl: String, val sizeBytes: Long)

    /** This app's version ("2.0.0") */
    fun currentVersion(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    /** A test build (debug) can't take a release update: it's a different app next to the real one */
    fun isTestBuild(context: Context) = context.packageName != "com.example.loom"

    /** "2.0.1" > "2.0.0" (numbers compared one by one; a leading "v" is ignored) */
    fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V").split('.', '-', ' ').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val a = parts(candidate); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** The latest release, or null when there's no APK in it. Throws when offline. */
    fun latest(): Release? {
        val c = (URL(LATEST).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Loom-Android")
        }
        try {
            if (c.responseCode != 200) error("GitHub answered ${c.responseCode}")
            val o = JsonParser.parseString(c.inputStream.bufferedReader().readText()).asJsonObject
            val apk = o.getAsJsonArray("assets")?.map { it.asJsonObject }?.firstOrNull { it["name"].asString.endsWith(".apk", true) } ?: return null
            return Release(
                version = o["tag_name"].asString.removePrefix("v"),
                notes = o["body"]?.takeIf { !it.isJsonNull }?.asString.orEmpty(),
                apkUrl = apk["browser_download_url"].asString,
                sizeBytes = apk["size"]?.asLong ?: 0L
            )
        } finally { c.disconnect() }
    }

    private fun dir(context: Context) = File(context.filesDir, "updates").apply { mkdirs() }

    /** Removes downloaded installers (once installed they're not needed) */
    fun cleanUp(context: Context) { dir(context).listFiles()?.forEach { it.delete() } }

    /** Downloads the APK, reporting progress 0–1; returns the file */
    fun download(context: Context, release: Release, onProgress: (Float) -> Unit): File {
        cleanUp(context)
        val file = File(dir(context), "Loom-${release.version}.apk")
        val part = File(file.path + ".part")
        val c = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Loom-Android")
        }
        try {
            if (c.responseCode !in 200..299) error("Download failed (${c.responseCode})")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
            c.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024); var done = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        } finally { c.disconnect() }
        if (!part.renameTo(file)) error("Couldn't save the download")
        return file
    }

    /** Whether Android lets Loom open the installer (asked once in Android's settings) */
    fun canInstall(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Opens Android's installer for the downloaded APK */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", apk)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
