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
data class RingStyle(
    val id: Int, val name: String, val main: Color, val light: Color, val kind: Int,
    val colors: List<Color> = emptyList()
) { val premium get() = id > 25 }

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

    private fun c(v: Long) = Color(v)
    private val rainbow = listOf(c(0xFFFF3B30), c(0xFFFF9500), c(0xFFFFE600), c(0xFF34C759), c(0xFF00C7FF), c(0xFF7C4DFF), c(0xFFFF3B30))

    /** 30 premium event rings (26 to 55), each with its own name. */
    val premium: List<RingStyle> = listOf(
        RingStyle(26, "Christmas Snow", c(0xFFD32F2F), c(0xFFFFFFFF), 7),
        RingStyle(27, "Santa Lights", c(0xFFD32F2F), c(0xFFFFFFFF), 5, listOf(c(0xFFD32F2F), c(0xFFFFFFFF), c(0xFF2E7D32), c(0xFFFFD54F), c(0xFFD32F2F))),
        RingStyle(28, "Eid Crescent", c(0xFF00A86B), c(0xFFFFE082), 8),
        RingStyle(29, "Eid Mubarak", c(0xFFFFC107), c(0xFFB9F6CA), 3),
        RingStyle(30, "Ramadan Lantern", c(0xFFFFB300), c(0xFF9575CD), 8),
        RingStyle(31, "Diwali Diya", c(0xFFFF6D00), c(0xFFFFEA00), 6),
        RingStyle(32, "Diwali Lights", c(0xFFFF8F00), c(0xFFFFF59D), 3),
        RingStyle(33, "New Year Fireworks", c(0xFFFFD600), c(0xFFFFFFFF), 5, listOf(c(0xFFFFD600), c(0xFFFF4081), c(0xFF40C4FF), c(0xFFB2FF59), c(0xFFFFD600))),
        RingStyle(34, "Halloween Flame", c(0xFFFF6D00), c(0xFF7E57C2), 6),
        RingStyle(35, "Halloween Ghost", c(0xFF7E57C2), c(0xFFB9F6CA), 7),
        RingStyle(36, "Valentine Heart", c(0xFFFF4F8B), c(0xFFFFC1D6), 1),
        RingStyle(37, "Love Sparkle", c(0xFFE91E63), c(0xFFFFCDD2), 3),
        RingStyle(38, "Holi Colours", c(0xFFFF4081), c(0xFFFFEB3B), 5, listOf(c(0xFFFF4081), c(0xFFFFEB3B), c(0xFF00E5FF), c(0xFF76FF03), c(0xFFFF4081))),
        RingStyle(39, "Holi Splash", c(0xFFE040FB), c(0xFFFFEE58), 2),
        RingStyle(40, "Pakistan Day", c(0xFF01411C), c(0xFFFFFFFF), 5, listOf(c(0xFF01893A), c(0xFFFFFFFF), c(0xFF01893A), c(0xFFFFFFFF), c(0xFF01893A))),
        RingStyle(41, "14 August", c(0xFF00A152), c(0xFFFFFFFF), 4),
        RingStyle(42, "Easter Pastel", c(0xFFF48FB1), c(0xFFB2EBF2), 5, listOf(c(0xFFF8BBD0), c(0xFFB3E5FC), c(0xFFFFF59D), c(0xFFC8E6C9), c(0xFFF8BBD0))),
        RingStyle(43, "Thanksgiving Harvest", c(0xFFBF6A1B), c(0xFFFFCC80), 6),
        RingStyle(44, "Winter Frost", c(0xFF4FC3F7), c(0xFFE1F5FE), 7),
        RingStyle(45, "Spring Bloom", c(0xFFEC407A), c(0xFFA5D6A7), 8),
        RingStyle(46, "Summer Sun", c(0xFFFFC400), c(0xFFFF7043), 6),
        RingStyle(47, "Autumn Leaves", c(0xFFE65100), c(0xFFFFCC80), 0),
        RingStyle(48, "Black Friday", c(0xFF212121), c(0xFFFFD54F), 2),
        RingStyle(49, "Birthday Party", c(0xFFFF4081), c(0xFFFFEB3B), 5, listOf(c(0xFFFF4081), c(0xFF40C4FF), c(0xFFFFEB3B), c(0xFF69F0AE), c(0xFFFF4081))),
        RingStyle(50, "Wedding Gold", c(0xFFFFC107), c(0xFFFFFFFF), 3),
        RingStyle(51, "Rainbow Magic", c(0xFFFF3B30), c(0xFFFFFFFF), 5, rainbow),
        RingStyle(52, "Galaxy Nebula", c(0xFF7C4DFF), c(0xFFFF80AB), 5, listOf(c(0xFF311B92), c(0xFF7C4DFF), c(0xFFFF4081), c(0xFF00B0FF), c(0xFF311B92))),
        RingStyle(53, "Lunar New Year", c(0xFFD50000), c(0xFFFFD600), 6),
        RingStyle(54, "Shab-e-Barat Night", c(0xFF00C853), c(0xFFE8F5E9), 8),
        RingStyle(55, "Victory Crown", c(0xFFFFD700), c(0xFFFFF8E1), 0)
    )

    val everything: List<RingStyle> get() = all + premium

    fun of(id: Int?): RingStyle? = everything.firstOrNull { it.id == id }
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
        5 -> rotate(t, c) {
            val cols = s.colors.ifEmpty { listOf(s.main, s.light, s.main) }
            drawCircle(Brush.sweepGradient(cols, c), r, c, style = Stroke(w))
        }
        6 -> {
            drawCircle(s.main.copy(alpha = 0.55f + 0.3f * breathe), r, c, style = Stroke(w * 0.8f))
            for (k in 0 until 14) {
                val a = (k * 360f / 14f + t * 0.3f) * PI / 180.0
                val fl = (sin((t * 3f + k * 47f) * PI / 180.0).toFloat() + 1f) / 2f
                val len = w * (0.6f + 1.8f * fl)
                val p1 = Offset(c.x + cos(a).toFloat() * r, c.y + sin(a).toFloat() * r)
                val p2 = Offset(c.x + cos(a).toFloat() * (r + len), c.y + sin(a).toFloat() * (r + len))
                drawLine(if (k % 2 == 0) s.light else s.main, p1, p2, strokeWidth = w * 0.5f)
            }
        }
        7 -> {
            drawCircle(s.main.copy(alpha = 0.7f), r, c, style = Stroke(w * 0.5f))
            for (k in 0 until 16) {
                val a = (t * (if (k % 3 == 0) -0.6f else 0.6f) + k * 22.5f) * PI / 180.0
                val rr = r + (if (k % 2 == 0) -w * 0.7f else w * 0.3f)
                val tw = (sin((t * 2f + k * 70f) * PI / 180.0).toFloat() + 1f) / 2f
                drawCircle(s.light.copy(alpha = 0.35f + 0.65f * tw), (1.5f + 2.5f * tw).dp.toPx(),
                    Offset(c.x + cos(a).toFloat() * rr, c.y + sin(a).toFloat() * rr))
            }
        }
        8 -> {
            drawCircle(s.main.copy(alpha = 0.18f + 0.22f * breathe), r + w * 0.3f, c, style = Stroke(w * 2.4f))
            drawCircle(Brush.sweepGradient(listOf(s.main, s.light, s.main), c), r, c, style = Stroke(w * 0.8f))
            rotate(-t, c) {
                for (i in 0 until 8) drawArc(s.light, i * 45f, 10f, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(w * 1.3f))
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
