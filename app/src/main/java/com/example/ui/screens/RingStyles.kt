package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** One of the 25 animated Info rings: 5 colours, each with 5 kinds of movement. */
data class RingStyle(val id: Int, val name: String, val main: Color, val light: Color, val kind: Int)

object RingStyles {
    private val palettes = listOf(
        Triple("Gold", Color(0xFFFFB300), Color(0xFFFFF3B0)),
        Triple("Ruby", Color(0xFFE5173F), Color(0xFFFF9AA9)),
        Triple("Ocean", Color(0xFF00A8D6), Color(0xFFA5F3FF)),
        Triple("Emerald", Color(0xFF00B35A), Color(0xFFB6FFD2)),
        Triple("Royal", Color(0xFF7C4DFF), Color(0xFFE3D4FF))
    )
    private val kinds = listOf("Sweep", "Pulse", "Dashes", "Sparkle", "Twin")

    val all: List<RingStyle> = kinds.indices.flatMap { k ->
        palettes.mapIndexed { p, (name, main, light) ->
            RingStyle(k * palettes.size + p + 1, "$name ${kinds[k]}", main, light, k)
        }
    }

    fun of(id: Int?): RingStyle? = all.firstOrNull { it.id == id }
}

/** Draws ring [id] (1 to 25) over a circle; nothing for another number. */
@Composable
fun Modifier.animatedRing(id: Int?): Modifier {
    val style = RingStyles.of(id) ?: return this
    val t by rememberInfiniteTransition(label = "ring").animateFloat(
        0f, 360f, infiniteRepeatable(tween(if (style.kind == 2) 6000 else 3200, easing = LinearEasing), RepeatMode.Restart), label = "t"
    )
    val breathe by rememberInfiniteTransition(label = "breath").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse), label = "b"
    )
    return this.drawWithContent {
        drawContent()
        drawRing(style, t, breathe)
    }
}

private fun DrawScope.drawRing(s: RingStyle, t: Float, breathe: Float) {
    val c = Offset(size.width / 2, size.height / 2)
    val w = 7.dp.toPx()
    val r = size.minDimension / 2 - w / 2
    when (s.kind) {
        0 -> rotate(t, c) {
            drawCircle(
                Brush.sweepGradient(listOf(s.main.copy(alpha = 0.35f), s.main, s.light, Color.White, s.light, s.main, s.main.copy(alpha = 0.35f)), c),
                r, c, style = Stroke(w)
            )
        }
        1 -> {
            val width = w * (0.7f + 0.9f * breathe)
            drawCircle(s.main.copy(alpha = 0.25f + 0.25f * breathe), r + w * 0.4f, c, style = Stroke(w * 2.2f))
            drawCircle(Brush.sweepGradient(listOf(s.main, s.light, s.main), c), r, c, style = Stroke(width))
        }
        2 -> rotate(t, c) {
            val segs = 14
            for (i in 0 until segs) {
                drawArc(
                    if (i % 2 == 0) s.main else s.light, i * 360f / segs, 360f / segs * 0.62f, false,
                    Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(w)
                )
            }
        }
        3 -> {
            drawCircle(s.main, r, c, style = Stroke(w * 0.8f))
            for (k in 0 until 12) {
                val a = (t * (if (k % 2 == 0) 1f else -1f) + k * 30f) * PI / 180.0
                val tw = (sin((t * 2f + k * 60f) * PI / 180.0).toFloat() + 1f) / 2f
                drawCircle(
                    s.light.copy(alpha = 0.3f + 0.7f * tw), (2f + 3f * tw).dp.toPx(),
                    Offset(c.x + cos(a).toFloat() * r, c.y + sin(a).toFloat() * r)
                )
            }
        }
        else -> {
            rotate(t, c) {
                drawArc(s.main, 0f, 250f, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(w * 0.8f))
            }
            val r2 = r - w * 1.1f
            rotate(-t * 1.4f, c) {
                drawArc(s.light, 40f, 220f, false, Offset(c.x - r2, c.y - r2), Size(r2 * 2, r2 * 2), style = Stroke(w * 0.6f))
            }
        }
    }
}

/** A small round preview of a ring, for choosing. */
@Composable
fun RingPreview(id: Int, size: Dp = 56.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Color(0xFF2A2145)).animatedRing(id)
    )
}
