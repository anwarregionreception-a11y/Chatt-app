package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.data.remote.CloudStoreService
import com.rabbta.chatapp.v1.R
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The six built-in avatars: 1 to 3 for boys, 4 to 6 for girls. */
object AvatarRes {
    private val all = intArrayOf(
        R.drawable.avatar_1, R.drawable.avatar_2, R.drawable.avatar_3,
        R.drawable.avatar_4, R.drawable.avatar_5, R.drawable.avatar_6
    )

    fun of(number: Int): Int = all[(number - 1).coerceIn(0, all.size - 1)]
}

/**
 * Turns any picture picked by the Owner into a background of the exact stage size:
 * centre-cropped to 3:2, resized to 720 x 480, saved as WebP and kept small.
 */
object BackgroundImageProcessor {
    const val STAGE_W = 720
    const val STAGE_H = 480
    private const val THUMB_W = 240
    private const val THUMB_H = 160
    private const val FULL_MAX_BYTES = 180_000
    private const val THUMB_MAX_BYTES = 30_000

    /** Returns the full picture and the small preview, both as WebP bytes. */
    fun process(context: Context, uri: Uri): Pair<ByteArray, ByteArray> {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Picture parh nahi sakay" }

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= STAGE_W && bounds.outHeight / (sample * 2) >= STAGE_H) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val source = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("Picture parh nahi sakay")

        val targetRatio = STAGE_W.toFloat() / STAGE_H
        val sourceRatio = source.width.toFloat() / source.height
        val cropW: Int
        val cropH: Int
        if (sourceRatio > targetRatio) {
            cropH = source.height
            cropW = (cropH * targetRatio).toInt().coerceAtMost(source.width)
        } else {
            cropW = source.width
            cropH = (cropW / targetRatio).toInt().coerceAtMost(source.height)
        }
        val cropped = Bitmap.createBitmap(
            source, (source.width - cropW) / 2, (source.height - cropH) / 2, cropW, cropH
        )
        val full = Bitmap.createScaledBitmap(cropped, STAGE_W, STAGE_H, true)
        val thumb = Bitmap.createScaledBitmap(cropped, THUMB_W, THUMB_H, true)
        return compress(full, FULL_MAX_BYTES) to compress(thumb, THUMB_MAX_BYTES)
    }

    @Suppress("DEPRECATION")
    private fun compress(bitmap: Bitmap, maxBytes: Int): ByteArray {
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY
        else Bitmap.CompressFormat.WEBP
        var quality = 90
        while (true) {
            val out = ByteArrayOutputStream()
            bitmap.compress(format, quality, out)
            if (out.size() <= maxBytes || quality <= 30) return out.toByteArray()
            quality -= 10
        }
    }
}

/** Keeps downloaded background pictures in memory and on the phone, so each is fetched only once. */
object BackgroundCache {
    private val memory = LruCache<String, ImageBitmap>(6)

    suspend fun load(context: Context, store: CloudStoreService, id: String): ImageBitmap? {
        memory.get(id)?.let { return it }
        val file = File(context.cacheDir, "bg_$id.webp")
        var bytes: ByteArray? = withContext(Dispatchers.IO) {
            if (file.exists()) file.readBytes() else null
        }
        if (bytes == null) {
            bytes = store.loadBackgroundImage(id).getOrNull()
            if (bytes != null) {
                val toSave: ByteArray = bytes
                withContext(Dispatchers.IO) { runCatching { file.writeBytes(toSave) } }
            }
        }
        val data = bytes ?: return null
        val image = withContext(Dispatchers.Default) { decode(data) } ?: return null
        memory.put(id, image)
        return image
    }

    fun decode(bytes: ByteArray): ImageBitmap? =
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}
