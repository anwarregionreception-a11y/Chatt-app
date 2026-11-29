package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntSize
import com.example.domain.Auras
import com.rabbta.chatapp.v1.R
import kotlin.math.roundToInt

private val AuraPictures = listOf(
    R.drawable.aura_01, R.drawable.aura_02, R.drawable.aura_03, R.drawable.aura_04,
    R.drawable.aura_05, R.drawable.aura_06, R.drawable.aura_07, R.drawable.aura_08,
    R.drawable.aura_09, R.drawable.aura_10, R.drawable.aura_11, R.drawable.aura_12,
    R.drawable.aura_13, R.drawable.aura_14, R.drawable.aura_15, R.drawable.aura_16
)

/** The glowing, pulsing aura of an authority level, drawn behind an avatar. Level 0 has none. */
@Composable
fun AvatarAura(level: Int, modifier: Modifier = Modifier) {
    val style = Auras.of(level) ?: return
    val picture = ImageBitmap.imageResource(AuraPictures[level - 1])
    val halo = remember(level) {
        val glow = Color(style.glow)
        Brush.radialGradient(
            listOf(glow.copy(alpha = 0.75f), glow.copy(alpha = 0.35f), Color.Transparent)
        )
    }
    val pulse = rememberInfiniteTransition(label = "aura").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(style.cycleMs / 2, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "auraPulse"
    )
    // The pulse is read only while drawing, so nothing is composed again on every frame
    Canvas(
        modifier = modifier.graphicsLayer {
            val grown = 1f + (style.scale - 1f) * pulse.value
            scaleX = grown
            scaleY = grown
        }
    ) {
        val p = pulse.value
        // The glow reaches a little further than the picture
        scale(1.25f) {
            drawCircle(brush = halo, radius = size.minDimension / 2f, alpha = 0.35f + 0.65f * p)
        }
        val whole = IntSize(size.width.roundToInt(), size.height.roundToInt())
        drawImage(picture, dstSize = whole, alpha = 0.92f + 0.08f * p)
        // A second, added layer makes the picture glow brighter
        drawImage(picture, dstSize = whole, alpha = style.boost * p, blendMode = BlendMode.Plus)
    }
}
