package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.example.domain.AvatarLooks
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
 * centre-cropped, resized to 720 x 400, saved as WebP and kept small.
 */
object BackgroundImageProcessor {
    const val STAGE_W = 720
    const val STAGE_H = 400
    private const val THUMB_W = 240
    private const val THUMB_H = 104
    private const val FULL_MAX_BYTES = 180_000
    private const val THUMB_MAX_BYTES = 30_000

    /** Returns the full picture and the small preview, both as WebP bytes. */
    fun process(context: Context, uri: Uri): Pair<ByteArray, ByteArray> {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Could not read the picture" }

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= STAGE_W && bounds.outHeight / (sample * 2) >= STAGE_H) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val source = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("Could not read the picture")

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

}

/**
 * Turns a picture picked by the Owner into a stage avatar: empty transparent borders are cut
 * off, then it is resized and saved as a small WebP that keeps the transparency.
 */
object AvatarImageProcessor {
    private const val MAX_H = 480
    private const val MAX_W = 400
    private const val THUMB_H = 200
    private const val FULL_MAX_BYTES = 150_000
    private const val THUMB_MAX_BYTES = 30_000

    /** True for a GIF or an animated WebP. */
    fun isAnimated(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val head = String(bytes, 0, 4, Charsets.ISO_8859_1)
        if (head == "GIF8") return true
        if (head == "RIFF" && String(bytes, 8, 4, Charsets.ISO_8859_1) == "WEBP") {
            val limit = minOf(bytes.size, 80)
            return String(bytes, 0, limit, Charsets.ISO_8859_1).contains("ANIM")
        }
        return false
    }

    /**
     * An animated picture (GIF or animated WebP) is kept as it is, so that it keeps moving. Returns
     * it with a still preview of its first frame, or null when the file is not animated.
     */
    fun processAnimated(context: Context, uri: Uri): Pair<ByteArray, ByteArray>? {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (!isAnimated(bytes)) return null
        require(bytes.size <= 700_000) { "The animated costume must be under 700 KB" }
        val first = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: error("Could not read the animated picture")
        val still = runCatching { trim(first) }.getOrDefault(first)
        return bytes to compress(fit(still, MAX_W, THUMB_H), THUMB_MAX_BYTES)
    }

    /** Returns the full picture and the small preview. */
    fun process(context: Context, uri: Uri): Pair<ByteArray, ByteArray> {
        val source = decode(context, uri, MAX_H)

        val trimmed = trim(source)
        val full = fit(trimmed, MAX_W, MAX_H)
        val thumb = fit(trimmed, MAX_W, THUMB_H)
        return compress(full, FULL_MAX_BYTES) to compress(thumb, THUMB_MAX_BYTES)
    }

    /** Reads a picture, shrunk while loading to about twice [target]. */
    internal fun decode(context: Context, uri: Uri, target: Int): Bitmap {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Could not read the picture" }

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target * 2) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("Could not read the picture")
    }

    internal fun trim(bitmap: Bitmap): Bitmap {
        val row = IntArray(bitmap.width)
        var left = bitmap.width
        var right = -1
        var top = bitmap.height
        var bottom = -1
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            for (x in row.indices) {
                if ((row[x] ushr 24) > 16) {
                    left = minOf(left, x)
                    right = maxOf(right, x)
                    top = minOf(top, y)
                    bottom = maxOf(bottom, y)
                }
            }
        }
        require(right >= left && bottom >= top) { "The picture is completely empty" }
        return Bitmap.createBitmap(bitmap, left, top, right - left + 1, bottom - top + 1)
    }

    internal fun fit(bitmap: Bitmap, maxWidth: Int, maxHeight: Int): Bitmap {
        val scale = minOf(maxWidth.toFloat() / bitmap.width, maxHeight.toFloat() / bitmap.height)
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }
}

/** A gift picture becomes small (at most 192 x 192) with its see-through parts kept. */
object GiftImageProcessor {
    private const val SIZE = 192
    private const val MAX_BYTES = 25_000

    /** An animated GIF is kept as it is; one this size still fits in the gift's record. */
    const val MAX_GIF_BYTES = 250_000

    fun isGif(bytes: ByteArray): Boolean =
        bytes.size > 6 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == '8'.code.toByte()

    /** The first bytes of the picture, at most [MAX_GIF_BYTES] + 1 of them. */
    private fun head(context: Context, uri: Uri): ByteArray {
        val out = ByteArrayOutputStream()
        context.contentResolver.openInputStream(uri)?.use { input ->
            val chunk = ByteArray(8192)
            while (out.size() <= MAX_GIF_BYTES) {
                val count = input.read(chunk)
                if (count < 0) break
                out.write(chunk, 0, count)
            }
        }
        return out.toByteArray()
    }

    fun process(context: Context, uri: Uri): ByteArray {
        val start = head(context, uri)
        if (isGif(start)) {
            require(start.size <= MAX_GIF_BYTES) {
                "This GIF is bigger than ${MAX_GIF_BYTES / 1000} KB. Make it smaller first (for example at ezgif.com) and choose it again."
            }
            return start
        }
        val trimmed = AvatarImageProcessor.trim(AvatarImageProcessor.decode(context, uri, SIZE))
        return compress(AvatarImageProcessor.fit(trimmed, SIZE, SIZE), MAX_BYTES)
    }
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

/** Keeps downloaded pictures in memory and on the phone, so each is fetched only once. */
object PictureCache {
    private val memory = LruCache<String, ImageBitmap>(16)

    suspend fun background(context: Context, store: CloudStoreService, id: String): ImageBitmap? =
        load(context, "bg_$id") { store.loadBackgroundImage(id).getOrNull() }

    suspend fun avatar(context: Context, store: CloudStoreService, id: String): ImageBitmap? =
        load(context, "av_$id") { store.loadAvatarImage(id).getOrNull() }

    private suspend fun load(context: Context, key: String, fetch: suspend () -> ByteArray?): ImageBitmap? {
        memory.get(key)?.let { return it }
        val file = File(context.cacheDir, "$key.webp")
        var bytes: ByteArray? = withContext(Dispatchers.IO) {
            if (file.exists()) file.readBytes() else null
        }
        if (bytes == null) {
            bytes = fetch()
            if (bytes != null) {
                val toSave: ByteArray = bytes
                withContext(Dispatchers.IO) { runCatching { file.writeBytes(toSave) } }
            }
        }
        val data = bytes ?: return null
        val image = withContext(Dispatchers.Default) { decode(data) } ?: return null
        memory.put(key, image)
        return image
    }

    private val animatedMemory = LruCache<String, ByteArray>(6)

    /** The bytes of an animated uploaded avatar (GIF or animated WebP), or null. Android 9 and up. */
    suspend fun animatedAvatar(context: Context, store: CloudStoreService, id: String): ByteArray? {
        if (Build.VERSION.SDK_INT < 28) return null
        animatedMemory.get(id)?.let { return it }
        avatar(context, store, id) // makes sure the file is on the phone
        val bytes = withContext(Dispatchers.IO) {
            val file = File(context.cacheDir, "av_$id.webp")
            if (file.exists()) file.readBytes() else null
        } ?: return null
        if (!AvatarImageProcessor.isAnimated(bytes)) return null
        animatedMemory.put(id, bytes)
        return bytes
    }

    fun decode(bytes: ByteArray): ImageBitmap? =
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}

/** An avatar by id: built-in ones come with the app, uploaded ones are downloaded once. */
@Composable
fun AvatarImage(id: String, uid: String, description: String, modifier: Modifier = Modifier) {
    val number = AvatarLooks.numberOf(id)
    if (number != null) {
        Image(
            painter = painterResource(id = AvatarRes.of(number)),
            contentDescription = description,
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomCenter,
            modifier = modifier
        )
        return
    }
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    var picture by remember(id) { mutableStateOf<ImageBitmap?>(null) }
    var moving by remember(id) { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(id) {
        picture = PictureCache.avatar(context, viewModel.store, id)
        moving = PictureCache.animatedAvatar(context, viewModel.store, id)
    }
    val loaded = picture
    val animated = moving
    if (animated != null) {
        AnimatedPicture(animated, modifier)
    } else if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = description,
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomCenter,
            modifier = modifier
        )
    } else {
        // Until the picture arrives
        Image(
            painter = painterResource(id = AvatarRes.of(AvatarLooks.defaultNumber(uid))),
            contentDescription = description,
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomCenter,
            alpha = 0.4f,
            modifier = modifier
        )
    }
}
