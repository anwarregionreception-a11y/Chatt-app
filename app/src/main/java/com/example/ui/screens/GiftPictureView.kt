package com.example.ui.screens

import android.annotation.TargetApi
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.domain.GiftMotion
import com.example.domain.LiveGift
import com.example.domain.LiveGifts
import com.rabbta.chatapp.v1.R
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val GiftLight = Color(0xFFFFE3A3)

/**
 * The picture of a gift wherever it is shown, with a light behind it so that it stands out.
 * The app's own gifts also move and sparkle; uploaded ones show their picture [bytes].
 */
@Composable
fun GiftPicture(itemId: String, bytes: ByteArray?, description: String, modifier: Modifier = Modifier) {
    val gift = LiveGifts.of(itemId)
    val glow = gift?.let { Color(it.glow) } ?: GiftLight
    val move = rememberInfiniteTransition(label = "gift")
    // Read only while drawing, so a moving gift never rebuilds the page
    val time = move.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "gift_time"
    )
    // Neighbouring gifts do not move in step
    val shift = (LiveGifts.all.indexOfFirst { it.id == itemId }.coerceAtLeast(0) * 0.137f) % 1f

    Box(
        modifier = modifier.semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pulse = if (gift == null) 0.5f else wave(time.value + shift) * 0.5f + 0.5f
            val radius = size.minDimension * (0.46f + 0.08f * pulse)
            drawCircle(
                Brush.radialGradient(
                    listOf(glow.copy(alpha = 0.40f + 0.20f * pulse), Color.Transparent),
                    center = center,
                    radius = radius
                ),
                radius = radius
            )
        }
        when {
            gift?.gem != null -> GemSpin(gift.gem.toInt(), shift)
            gift != null -> {
                Image(
                    painter = painterResource(pictureOf(gift)),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        val t = (time.value + shift) % 1f
                        val w = wave(t)
                        when (gift.motion) {
                            GiftMotion.BEAT -> {
                                val beat = 1f + 0.09f * abs(wave(t * 2f))
                                scaleX = beat * 0.95f
                                scaleY = beat * 0.95f
                            }
                            GiftMotion.FLOAT -> {
                                translationY = size.height * 0.05f * w
                            }
                            GiftMotion.SWING -> {
                                transformOrigin = TransformOrigin(0.5f, 0.1f)
                                rotationZ = 8f * w
                            }
                            GiftMotion.BOUNCE -> {
                                transformOrigin = TransformOrigin(0.5f, 1f)
                                val up = abs(wave(t))
                                translationY = -size.height * 0.07f * up
                                scaleX = 1.04f - 0.07f * up
                                scaleY = 0.93f + 0.06f * up
                            }
                            // Two quick turns, then a rest
                            GiftMotion.WIGGLE -> {
                                rotationZ = if (t < 0.5f) 11f * wave(t * 4f) else 2f * w
                            }
                            GiftMotion.FLUTTER -> {
                                scaleX = 0.72f + 0.28f * abs(wave(t * 2f))
                                translationY = size.height * 0.04f * w
                            }
                            GiftMotion.FLY -> {
                                translationX = size.width * 0.05f * w
                                translationY = -size.height * 0.05f * w
                                rotationZ = 3f * wave(t * 5f)
                            }
                        }
                    }
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    SPARKLES.forEachIndexed { index, (x, y) ->
                        val bright = wave(time.value + shift + index * 0.31f)
                        if (bright > 0f) {
                            sparkle(
                                Offset(x * size.width, y * size.height),
                                size.minDimension * 0.085f * bright,
                                Color.White.copy(alpha = bright)
                            )
                        }
                    }
                }
            }
            bytes != null && GiftImageProcessor.isGif(bytes) && Build.VERSION.SDK_INT >= 28 ->
                AnimatedGif(bytes, description, Modifier.fillMaxSize())
            bytes != null -> AvatarThumb(bytes, description, Modifier.fillMaxSize())
            // A gift that left the shop has no picture any more
            else -> BoxWithConstraints(contentAlignment = Alignment.Center) {
                Text("🎁", fontSize = (maxWidth.value * 0.55f).sp)
            }
        }
    }
}

/** A diamond that turns slowly round its upright axis. */
@Composable
private fun GemSpin(color: Int, shift: Float) {
    val turn = rememberInfiniteTransition(label = "gem")
    val angle = turn.animateFloat(
        initialValue = 0f,
        targetValue = 2f * PI.toFloat(),
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing)),
        label = "gem_angle"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val start = shift * 2f * PI.toFloat()
        GemModel.faces(angle.value + start, color).forEach { face ->
            val path = Path()
            face.xs.indices.forEach { i ->
                val x = face.xs[i] * size.width
                val y = face.ys[i] * size.height
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, Color(face.color))
            drawPath(
                path,
                Color.White.copy(alpha = 0.66f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.minDimension * 0.012f)
            )
        }
    }
}

/** An uploaded GIF keeps moving (Android 9 and newer; older phones show the first picture). */
@TargetApi(28)
@Composable
private fun AnimatedGif(bytes: ByteArray, description: String, modifier: Modifier) {
    AndroidView(
        factory = { context ->
            ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = description
            }
        },
        update = { view ->
            if (view.tag !== bytes) {
                view.tag = bytes
                val drawable = runCatching {
                    ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
                }.getOrNull()
                view.setImageDrawable(drawable)
                (drawable as? AnimatedImageDrawable)?.apply {
                    repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                    start()
                }
            }
        },
        modifier = modifier
    )
}

/** Places of the sparkles, as parts of the picture's width and height. */
private val SPARKLES = listOf(0.16f to 0.22f, 0.86f to 0.34f, 0.24f to 0.84f, 0.76f to 0.80f)

private fun wave(turns: Float): Float = sin(turns * 2f * PI.toFloat())

private fun androidx.compose.ui.graphics.drawscope.DrawScope.sparkle(
    at: Offset,
    radius: Float,
    color: Color
) {
    val thin = radius * 0.22f
    val star = Path().apply {
        moveTo(at.x, at.y - radius)
        lineTo(at.x + thin, at.y - thin)
        lineTo(at.x + radius, at.y)
        lineTo(at.x + thin, at.y + thin)
        lineTo(at.x, at.y + radius)
        lineTo(at.x - thin, at.y + thin)
        lineTo(at.x - radius, at.y)
        lineTo(at.x - thin, at.y - thin)
        close()
    }
    drawPath(star, color)
}

internal fun pictureOf(gift: LiveGift): Int = when (gift.id) {
    "live_midnight_rose" -> R.drawable.gift_midnight_rose
    "live_sunrise_tulips" -> R.drawable.gift_sunrise_tulips
    "live_sky_hearts" -> R.drawable.gift_sky_hearts
    "live_sealed_wish" -> R.drawable.gift_sealed_wish
    "live_cuddle_buddy" -> R.drawable.gift_cuddle_buddy
    "live_cherry_swirl" -> R.drawable.gift_cherry_swirl
    "live_party_tower" -> R.drawable.gift_party_tower
    "live_cozy_cocoa" -> R.drawable.gift_cozy_cocoa
    "live_choco_treats" -> R.drawable.gift_choco_treats
    "live_mango_pop" -> R.drawable.gift_mango_pop
    "live_sapphire_tiara" -> R.drawable.gift_sapphire_tiara
    "live_frost_crystal" -> R.drawable.gift_frost_crystal
    "live_treasure_chest" -> R.drawable.gift_treasure_chest
    "live_golden_cup" -> R.drawable.gift_golden_cup
    "live_wishing_star" -> R.drawable.gift_wishing_star
    "live_moonlight_nap" -> R.drawable.gift_moonlight_nap
    "live_aurora_butterfly" -> R.drawable.gift_aurora_butterfly
    "live_lucky_clover" -> R.drawable.gift_lucky_clover
    "live_wish_lamp" -> R.drawable.gift_wish_lamp
    "live_glow_lantern" -> R.drawable.gift_glow_lantern
    "live_dream_rocket" -> R.drawable.gift_dream_rocket
    "live_rainbow_smile" -> R.drawable.gift_rainbow_smile
    "live_snow_globe" -> R.drawable.gift_snow_globe
    else -> R.drawable.gift_surprise_box
}
