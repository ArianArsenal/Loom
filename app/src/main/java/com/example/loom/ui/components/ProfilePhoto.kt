package com.example.loom.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import java.io.File
import java.util.UUID

/**
 * The profile picture (as on the laptop): a 320 × 320 JPEG among Loom's photos, its address in the setting
 * "profile_photo" (so it travels in backups and sync).
 */
object ProfilePhoto {
    const val KEY = "profile_photo"

    /** The file of a stored address on this phone (addresses from another install point at the same name here). */
    fun fileOf(context: Context, url: String): File? {
        if (url.isBlank()) return null
        val name = url.substringAfterLast('/')
        return File(context.filesDir, name).takeIf { name.startsWith("media_") && it.exists() }
    }

    /** Crops the picked picture to its middle square, makes it 320 × 320 and saves it; returns its address. */
    fun save(context: Context, uri: Uri): String? = runCatching {
        val src = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
        val side = minOf(src.width, src.height)
        val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val small = Bitmap.createScaledBitmap(square, 320, 320, true)
        val file = File(context.filesDir, "media_${UUID.randomUUID()}.jpg")
        file.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        "file://${file.absolutePath}"
    }.getOrNull()
}

@Composable
fun ProfileAvatar(url: String, size: Dp, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val file = ProfilePhoto.fileOf(context, url)
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = modifier.size(size)) {
        if (file != null) AsyncImage(model = file, contentDescription = "Profile picture", contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
        else Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(size / 4))
    }
}
