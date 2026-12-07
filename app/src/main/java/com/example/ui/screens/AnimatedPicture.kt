package com.example.ui.screens

import android.graphics.Canvas as NativeCanvas
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import java.nio.ByteBuffer

/**
 * A GIF or animated WebP costume that keeps moving, standing on the bottom of its box and
 * fitted like AvatarImage does. Needs Android 9 (API 28); older phones show the still picture.
 */
@Composable
fun AnimatedPicture(bytes: ByteArray, modifier: Modifier = Modifier) {
    val drawable = remember(bytes) {
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
            } else null
        }.getOrNull()
    }
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(drawable) {
        val handler = Handler(Looper.getMainLooper())
        val animation = drawable as? AnimatedImageDrawable
        if (animation != null) {
            animation.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            animation.callback = object : Drawable.Callback {
                override fun invalidateDrawable(who: Drawable) { tick++ }
                override fun scheduleDrawable(who: Drawable, what: Runnable, whenMs: Long) {
                    handler.postAtTime(what, who, whenMs)
                }
                override fun unscheduleDrawable(who: Drawable, what: Runnable) {
                    handler.removeCallbacks(what, who)
                }
            }
            animation.start()
        }
        onDispose {
            animation?.stop()
            animation?.callback = null
        }
    }
    Canvas(modifier = modifier) {
        tick // redraw for every frame
        val d = drawable ?: return@Canvas
        val w = d.intrinsicWidth.coerceAtLeast(1)
        val h = d.intrinsicHeight.coerceAtLeast(1)
        val scale = minOf(size.width / w, size.height / h)
        val left = (size.width - w * scale) / 2f
        val top = size.height - h * scale
        drawIntoCanvas { canvas ->
            val native: NativeCanvas = canvas.nativeCanvas
            native.save()
            native.translate(left, top)
            native.scale(scale, scale)
            d.setBounds(0, 0, w, h)
            d.draw(native)
            native.restore()
        }
    }
}
