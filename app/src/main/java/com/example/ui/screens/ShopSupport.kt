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
import com.example.data.remote.CloudWardrobeService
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
 * centre-cropped to 23:10, resized to 736 x 320, saved as WebP and kept small.
 */
object BackgroundImageProcessor {
    const val STAGE_W = 736
    const val STAGE_H = 320
    private const val THUMB_W = 230
    private const val THUMB_H = 100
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


/** Costume pictures (with see-through background) are shrunk to a fixed height, never stretched. */
object CostumeImageProcessor {
    private const val FULL_H = 480
    private const val THUMB_H = 160
    private const val FULL_MAX_BYTES = 120_000
    private const val THUMB_MAX_BYTES = 20_000

    /** Returns the full picture and the small preview as WebP bytes. */
    fun process(context: Context, uri: Uri): Pair<ByteArray, ByteArray> {
        val source = decodeScaled(context, uri, FULL_H)
        val full = scaleToHeight(source, FULL_H)
        val thumb = scaleToHeight(source, THUMB_H)
        return compressWebp(full, FULL_MAX_BYTES) to compressWebp(thumb, THUMB_MAX_BYTES)
    }
}

/** A gift picture becomes a small square (at most 96 x 96) so it looks right in Info. */
object GiftImageProcessor {
    private const val SIZE = 96
    private const val MAX_BYTES = 12_000

    fun process(context: Context, uri: Uri): ByteArray {
        val source = decodeScaled(context, uri, SIZE)
        val scale = SIZE.toFloat() / maxOf(source.width, source.height)
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        return compressWebp(Bitmap.createScaledBitmap(source, width, height, true), MAX_BYTES)
    }
}

internal fun decodeScaled(context: Context, uri: Uri, targetHeight: Int): Bitmap {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Picture parh nahi sakay" }
    var sample = 1
    while (bounds.outHeight / (sample * 2) >= targetHeight) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: error("Picture parh nahi sakay")
}

internal fun scaleToHeight(source: Bitmap, height: Int): Bitmap {
    val scale = height.toFloat() / source.height
    val width = (source.width * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, width, height, true)
}

@Suppress("DEPRECATION")
internal fun compressWebp(bitmap: Bitmap, maxBytes: Int): ByteArray {
    val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY
    else Bitmap.CompressFormat.WEBP
    var quality = 90
    while (true) {
        val out = ByteArrayOutputStream()
        bitmap.compress(format, quality, out)
        if (out.size() <= maxBytes || quality <= 20) return out.toByteArray()
        quality -= 10
    }
}

/** Costume pictures of other people, downloaded once and kept on the phone. */
object CostumeCache {
    private val memory = LruCache<String, ImageBitmap>(24)

    fun cached(id: String): ImageBitmap? = memory.get(id)

    suspend fun load(context: Context, wardrobe: CloudWardrobeService, id: String): ImageBitmap? {
        memory.get(id)?.let { return it }
        val file = File(context.cacheDir, "costume_$id.webp")
        var bytes: ByteArray? = withContext(Dispatchers.IO) { if (file.exists()) file.readBytes() else null }
        if (bytes == null) {
            bytes = wardrobe.loadCostumeImage(id).getOrNull()
            if (bytes != null) {
                val toSave: ByteArray = bytes
                withContext(Dispatchers.IO) { runCatching { file.writeBytes(toSave) } }
            }
        }
        val data = bytes ?: return null
        val image = withContext(Dispatchers.Default) { BackgroundCache.decode(data) } ?: return null
        memory.put(id, image)
        return image
    }
}

/** Draws an avatar by its key: "b1".."b6" are built in, "c_<id>" is a costume added by the Owner. */
@androidx.compose.runtime.Composable
fun AvatarPicture(
    key: String,
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val wardrobe = LocalAppViewModel.current.wardrobe
    if (key.startsWith("c_")) {
        val id = key.removePrefix("c_")
        var image by androidx.compose.runtime.remember(id) {
            androidx.compose.runtime.mutableStateOf(CostumeCache.cached(id))
        }
        androidx.compose.runtime.LaunchedEffect(id) {
            if (image == null) image = CostumeCache.load(context, wardrobe, id)
        }
        image?.let {
            androidx.compose.foundation.Image(
                bitmap = it,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = modifier
            )
        }
    } else {
        val number = key.removePrefix("b").toIntOrNull() ?: 1
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(id = AvatarRes.of(number)),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = modifier
        )
    }
}
