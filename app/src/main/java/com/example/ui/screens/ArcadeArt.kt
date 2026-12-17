package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// All art of the Claw Machine and Basketball is drawn here (original GalaxyOra style, no pictures needed).

private val PanelDark = Color(0xFF1A1050)
private val PanelEdge = Color(0x886C4DFF)

/** A glossy rounded button used by the arcade games. */
@Composable
internal fun GameButton(
    text: String,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: androidx.compose.ui.unit.Dp = 54.dp,
    fontSize: Int = 20,
    textColor: Color = Color.White,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(height / 2)
    Box(
        modifier
            .height(height)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(shape)
            .background(Brush.verticalGradient(colors))
            .border(2.dp, Color(0x99FFFFFF), shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = 3.dp).fillMaxWidth(0.82f).height(height / 4)
                .clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF))
        )
        Text(
            text, color = textColor, fontSize = fontSize.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = 2,
            style = TextStyle(shadow = Shadow(Color(0x66000000), Offset(0f, 3f), 5f)),
            modifier = Modifier.padding(horizontal = 10.dp)
        )
    }
}

internal val GreenButton = listOf(Color(0xFF8DF02F), Color(0xFF2DBE1E))
internal val PurpleButton = listOf(Color(0xFFB06BFF), Color(0xFF6A2BDB))
internal val GoldButton = listOf(Color(0xFFFFE066), Color(0xFFFF9F0A))

/** "Win chance 90%" and "Your coins: ..." */
@Composable
internal fun InfoPills(winChance: Int, coinsText: String?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x66000000)).border(1.dp, PanelEdge, RoundedCornerShape(20.dp)),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
        ) {
            Text("\uD83C\uDFC6 Win ", color = Color.White, fontSize = 13.sp, maxLines = 1, softWrap = false)
            Text("$winChance%", color = Color(0xFF7CFF5B), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        }
        if (coinsText != null) Row(
            Modifier.weight(1.25f).height(40.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x66000000)).border(1.dp, PanelEdge, RoundedCornerShape(20.dp)),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
        ) {
            Text("\uD83E\uDE99 ", color = Color.White, fontSize = 14.sp, maxLines = 1, softWrap = false)
            Text(coinsText, color = Color(0xFFFFD76A), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        }
    }
}

// ------------------------------------------------------------------------------------ Basketball

/** The arena: floodlights, a crowd that claps and jumps when [cheer] runs 0..1, banners and the wooden court. */
@Composable
internal fun HoopArena(modifier: Modifier, idle: Float, cheer: Float, hoopX: Float, hoopY: Float, floorHeight: Float) {
    val env = if (cheer <= 0f || cheer >= 1f) 0f else min(1f, sin(PI.toFloat() * cheer) * 2.6f)
    val clock = cheer * 42f
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val d = density
            val w = size.width
            val h = size.height
            val floorTop = h - floorHeight * d
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFF0A1040), Color(0xFF2A1A80), Color(0xFF5A2CB8)), 0f, floorTop),
                size = Size(w, floorTop)
            )
            // beams of the two floodlights
            for (side in 0..1) {
                val dir = if (side == 0) 1f else -1f
                val lx = if (side == 0) w * 0.13f else w * 0.87f
                val beam = Path().apply {
                    moveTo(lx - 10 * d, 24 * d); lineTo(lx + 10 * d, 24 * d)
                    lineTo(lx + dir * 230 * d, floorTop); lineTo(lx + dir * 20 * d, floorTop); close()
                }
                drawPath(beam, Brush.verticalGradient(listOf(Color(0x44FFFFFF), Color(0x00FFFFFF)), 24 * d, floorTop))
                drawCircle(Brush.radialGradient(listOf(Color(0xAAFFFFFF), Color.Transparent), Offset(lx, 24 * d), 54 * d), 54 * d, Offset(lx, 24 * d))
                drawRoundRect(Color(0xFF141C58), Offset(lx - 24 * d, 10 * d), Size(48 * d, 28 * d), CornerRadius(6 * d))
                for (r in 0..1) for (c in 0..3) drawCircle(Color.White, 3 * d, Offset(lx - 15 * d + c * 10 * d, 18 * d + r * 11 * d))
            }
            // gold glow behind the hoop: always a little, strong when someone scores
            val pulse = 0.5f + 0.5f * sin(idle)
            val glow = 0.18f * pulse + 0.6f * env
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFFFC857).copy(alpha = glow), Color.Transparent), Offset(hoopX * d, hoopY * d), 150 * d),
                150 * d, Offset(hoopX * d, hoopY * d)
            )
            // crowd
            val skin = listOf(Color(0xFFF2C29B), Color(0xFFD9A07A), Color(0xFFB9784F), Color(0xFF8D5A3B))
            val shirt = listOf(Color(0xFF3A4CC8), Color(0xFF7B3CFF), Color(0xFF1F8FE0), Color(0xFFE0407A), Color(0xFF22B8A8), Color(0xFFFFB02E))
            val night = Color(0xFF0A1040)
            val bright = 0.45f + 0.55f * env
            for (tier in 0..2) {
                val y0 = 150 * d + tier * 36 * d
                val count = (w / (17 * d)).toInt() + 2
                for (i in 0 until count) {
                    val s = i * 7 + tier * 13
                    val x = i * 17 * d + (tier % 2) * 8 * d - 6 * d + sin(idle + s) * 1.2f * d
                    val jump = env * abs(sin(clock + s * 0.7f)) * 10 * d
                    val y = y0 - jump
                    drawRoundRect(lerp(night, shirt[s % 6], bright), Offset(x - 7 * d, y + 8 * d), Size(14 * d, 20 * d), CornerRadius(6 * d))
                    val sk = lerp(night, skin[s % 4], bright)
                    if (env > 0f) {
                        val wave = sin(clock * 1.6f + s)
                        val up = 12 * d + 5 * d * wave
                        drawLine(sk, Offset(x - 6 * d, y + 13 * d), Offset(x - 10 * d, y + 13 * d - up), 2.4f * d, StrokeCap.Round)
                        drawLine(sk, Offset(x + 6 * d, y + 13 * d), Offset(x + 10 * d, y + 13 * d - up * 0.9f), 2.4f * d, StrokeCap.Round)
                    }
                    drawCircle(sk, 5.6f * d, Offset(x, y + 4 * d))
                }
            }
            // camera flashes
            val limit = if (env > 0f) 0.6f else 0.965f
            for (j in 0 until 14) {
                if (sin(idle * 2f + j * 11.3f + clock) > limit) {
                    val fx = ((j * 83) % 100) / 100f * w
                    val fy = 140 * d + ((j * 37) % 90) * d
                    val len = 8 * d
                    drawLine(Color.White, Offset(fx - len, fy), Offset(fx + len, fy), 1.6f * d)
                    drawLine(Color.White, Offset(fx, fy - len), Offset(fx, fy + len), 1.6f * d)
                    drawCircle(Color(0xAAFFFFFF), 2.5f * d, Offset(fx, fy))
                }
            }
            // purple wall under the crowd
            drawRect(Brush.verticalGradient(listOf(Color(0x00000000), Color(0xCC2A0F6E)), floorTop - 46 * d, floorTop), Offset(0f, floorTop - 46 * d), Size(w, 46 * d))
            // wooden court
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFFF7B25C), Color(0xFFD9772A), Color(0xFF9E4B12)), floorTop, h),
                Offset(0f, floorTop), Size(w, h - floorTop)
            )
            for (k in -8..8) {
                val topX = w / 2 + k * 34 * d
                val botX = w / 2 + k * 62 * d
                drawLine(Color(0x22000000), Offset(topX, floorTop), Offset(botX, h), 1.2f * d)
            }
            val cx = hoopX * d
            drawArc(Color(0x99FFFFFF), 180f, 180f, false, Offset(cx - 60 * d, floorTop - 10 * d), Size(120 * d, 38 * d), style = Stroke(2 * d))
            drawLine(Color(0x99FFFFFF), Offset(cx - 70 * d, h - 6 * d), Offset(cx - 44 * d, floorTop + 10 * d), 2 * d)
            drawLine(Color(0x99FFFFFF), Offset(cx + 70 * d, h - 6 * d), Offset(cx + 44 * d, floorTop + 10 * d), 2 * d)
            drawOval(Color(0x33FFFFFF), Offset(cx - 90 * d, floorTop + 8 * d), Size(180 * d, 24 * d))
            drawLine(Color(0x55B388FF), Offset(0f, floorTop), Offset(w, floorTop), 7 * d)
            drawLine(Color(0xFFD6B8FF), Offset(0f, floorTop), Offset(w, floorTop), 2.2f * d)
        }
        ArenaBanner("GALAXYORA", "\uD83D\uDC51", Modifier.align(Alignment.TopStart).offset(x = 10.dp, y = (HOOP_BANNER_Y).dp))
        ArenaBanner("PLAY & WIN", "\u2B50", Modifier.align(Alignment.TopEnd).offset(x = (-10).dp, y = (HOOP_BANNER_Y).dp))
    }
}

internal const val HOOP_BANNER_Y = 240f

@Composable
private fun ArenaBanner(text: String, icon: String, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1A1F66), Color(0xFF0E1140))))
            .border(1.5.dp, Color(0xFFFFC857), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(icon, fontSize = 12.sp)
        Spacer(Modifier.width(4.dp))
        Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** Backboard, rim and net. [front] draws the part that is in front of the ball (net and front rim). */
@Composable
internal fun HoopLayer(modifier: Modifier, hoopX: Float, hoopY: Float, rim: Float, sway: Float, front: Boolean) {
    Canvas(modifier) {
        val d = density
        val cx = hoopX * d
        val ry = hoopY * d
        val rr = rim * d
        if (!front) {
            // backboard
            drawRoundRect(Color(0x55000000), Offset(cx - 64 * d, 38 * d), Size(130 * d, 82 * d), CornerRadius(10 * d))
            drawRoundRect(
                Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD5E1F5)), 30 * d, 112 * d),
                Offset(cx - 62 * d, 32 * d), Size(124 * d, 80 * d), CornerRadius(9 * d)
            )
            drawRoundRect(Color(0xFF9FB3D6), Offset(cx - 62 * d, 32 * d), Size(124 * d, 80 * d), CornerRadius(9 * d), style = Stroke(3.5f * d))
            drawRoundRect(Color(0xFFE53935), Offset(cx - 23 * d, 66 * d), Size(46 * d, 36 * d), CornerRadius(3 * d), style = Stroke(4 * d))
            val streak = Path().apply {
                moveTo(cx - 50 * d, 34 * d); lineTo(cx - 30 * d, 34 * d); lineTo(cx - 52 * d, 80 * d); lineTo(cx - 60 * d, 80 * d); close()
            }
            drawPath(streak, Color(0x66FFFFFF))
            drawRect(Color(0xFF39406B), Offset(cx - 9 * d, 108 * d), Size(18 * d, ry - 108 * d - 8 * d))
            drawArc(
                Brush.horizontalGradient(listOf(Color(0xFFFF8A3D), Color(0xFFE64A19), Color(0xFFFF8A3D))),
                180f, 180f, false, Offset(cx - rr, ry - 9 * d), Size(rr * 2, 18 * d), style = Stroke(5 * d)
            )
        } else {
            // net: lines hang from the rim and meet in a smaller ring; the sway moves the lower part
            val n = 8
            val depth = 66 * d
            fun topPoint(k: Int) = Offset(cx - rr + k * (rr * 2 / n), ry + 6 * d * sin(PI.toFloat() * k / n))
            fun point(k: Int, f: Float): Offset {
                val top = topPoint(k)
                val bx = cx - 27 * d + k * (54 * d / n)
                return Offset(top.x + (bx - top.x) * f + sway * 9 * d * f * f, top.y + depth * f)
            }
            val net = Color(0xE6FFFFFF)
            for (k in 0..n) {
                val p = Path().apply {
                    moveTo(point(k, 0f).x, point(k, 0f).y)
                    for (s in 1..6) { val q = point(k, s / 6f); lineTo(q.x, q.y) }
                }
                drawPath(p, net, style = Stroke(1.5f * d))
            }
            for (j in 0 until n) for (s in 0 until 5) {
                val f0 = s * 0.2f
                val f1 = f0 + 0.2f
                drawLine(net, point(j, f0), point(j + 1, f1), 1.3f * d)
                drawLine(net, point(j + 1, f0), point(j, f1), 1.3f * d)
            }
            drawArc(
                Brush.horizontalGradient(listOf(Color(0xFFFF8A3D), Color(0xFFE64A19), Color(0xFFFF8A3D))),
                0f, 180f, false, Offset(cx - rr, ry - 9 * d), Size(rr * 2, 18 * d), style = Stroke(5.5f * d)
            )
            drawArc(Color(0x66FFFFFF), 20f, 60f, false, Offset(cx - rr + 3 * d, ry - 7 * d), Size(rr * 2 - 6 * d, 14 * d), style = Stroke(1.5f * d))
        }
    }
}

/** A round, shaded basketball that turns by [rotation] degrees. */
@Composable
internal fun Ball3D(size: androidx.compose.ui.unit.Dp, rotation: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = Offset(r, r)
        val d = density
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFFFB066), Color(0xFFEE6A1C), Color(0xFFA83A06)),
                Offset(r * 0.7f, r * 0.62f), r * 1.35f
            ),
            r, c
        )
        val ball = Path().apply { addOval(Rect(c, r)) }
        clipPath(ball) {
            rotate(rotation, c) {
                val seam = Color(0xFF3A1704)
                val sw = 2.1f * d
                drawLine(seam, Offset(c.x, 0f), Offset(c.x, 2 * r), sw)
                drawLine(seam, Offset(0f, c.y), Offset(2 * r, c.y), sw)
                drawArc(seam, -62f, 124f, false, Offset(-r * 1.25f, 0f), Size(r * 1.6f, 2 * r), style = Stroke(sw))
                drawArc(seam, 118f, 124f, false, Offset(r * 1.65f, 0f), Size(r * 1.6f, 2 * r), style = Stroke(sw))
            }
            // roundness: dark rim, bright spot
            drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color(0x66000000)), c, r), r, c)
            drawOval(Color(0x55FFFFFF), Offset(r * 0.42f, r * 0.2f), Size(r * 0.62f, r * 0.36f))
        }
    }
}

// ------------------------------------------------------------------------------------ Claw machine

/** Inside of the claw cabinet: night sky, planet, hood lights and a pile of plush toys and presents. */
@Composable
internal fun ClawBackdrop(modifier: Modifier, bob: Float) {
    Canvas(modifier) {
        val d = density
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0B1050), Color(0xFF2B1A8C), Color(0xFF5A2FC2)), 0f, h))
        // planet horizon
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFF5CD0FF), Color(0xFF2C6DDB), Color(0xFF1C2A8F)), Offset(w * 0.5f, h * 0.98f), w * 0.7f),
            w * 0.62f, Offset(w * 0.5f, h * 1.12f)
        )
        drawArc(Color(0x88A8F0FF), 200f, 140f, false, Offset(w * 0.5f - w * 0.62f, h * 1.12f - w * 0.62f), Size(w * 1.24f, w * 1.24f), style = Stroke(2 * d))
        // hood
        drawRect(Brush.verticalGradient(listOf(Color(0xFF3B25A8), Color(0xFF241470)), 0f, 34 * d), Offset.Zero, Size(w, 34 * d))
        for (k in 0..1) {
            val lx = w * (0.27f + 0.46f * k)
            val beam = Path().apply {
                moveTo(lx - 12 * d, 30 * d); lineTo(lx + 12 * d, 30 * d); lineTo(lx + 60 * d, h * 0.72f); lineTo(lx - 60 * d, h * 0.72f); close()
            }
            drawPath(beam, Brush.verticalGradient(listOf(Color(0x44BFD8FF), Color.Transparent), 30 * d, h * 0.72f))
            drawOval(Color(0xFFFFF3C4), Offset(lx - 20 * d, 22 * d), Size(40 * d, 12 * d))
        }
        // toys
        val base = h - 20 * d
        val toys = listOf(
            Triple(2, 0.10f, 30f), Triple(1, 0.25f, 36f), Triple(0, 0.42f, 42f), Triple(4, 0.62f, 38f),
            Triple(2, 0.80f, 30f), Triple(5, 0.93f, 28f), Triple(3, 0.52f, 30f)
        )
        gift(Offset(w * 0.34f, base - 6 * d), 30 * d, Color(0xFF3F7BFF))
        gift(Offset(w * 0.73f, base - 4 * d), 34 * d, Color(0xFF8E44E8))
        toys.forEachIndexed { i, (kind, fx, rad) ->
            plush(kind, Offset(w * fx, base - rad * d * 0.85f + 2 * d * sin(bob + i)), rad * d)
        }
        gift(Offset(w * 0.18f, base + 2 * d), 24 * d, Color(0xFFEC407A))
        // metal floor
        drawRect(Brush.verticalGradient(listOf(Color(0xFF8E7BFF), Color(0xFF3C2AA0)), h - 14 * d, h), Offset(0f, h - 14 * d), Size(w, 14 * d))
    }
}

private fun DrawScope.gift(bottomCentre: Offset, s: Float, color: Color) {
    val left = bottomCentre.x - s / 2
    val top = bottomCentre.y - s
    drawRoundRect(color, Offset(left, top), Size(s, s), CornerRadius(s * 0.1f))
    drawRoundRect(Color(0x33FFFFFF), Offset(left, top), Size(s, s * 0.25f), CornerRadius(s * 0.1f))
    val ribbon = Color(0xFFFFD76A)
    drawRect(ribbon, Offset(bottomCentre.x - s * 0.09f, top), Size(s * 0.18f, s))
    drawRect(ribbon, Offset(left, top + s * 0.4f), Size(s, s * 0.16f))
    drawCircle(ribbon, s * 0.13f, Offset(bottomCentre.x - s * 0.13f, top - s * 0.05f))
    drawCircle(ribbon, s * 0.13f, Offset(bottomCentre.x + s * 0.13f, top - s * 0.05f))
    drawCircle(Color(0xFFFFB300), s * 0.08f, Offset(bottomCentre.x, top))
}

private fun DrawScope.face(fc: Offset, fr: Float) {
    val eye = Color(0xFF2B1B3A)
    for (s in listOf(-1f, 1f)) {
        drawCircle(eye, fr * 0.11f, Offset(fc.x + s * fr * 0.32f, fc.y - fr * 0.05f))
        drawCircle(Color.White, fr * 0.04f, Offset(fc.x + s * fr * 0.35f, fc.y - fr * 0.1f))
        drawCircle(Color(0x66FF6F91), fr * 0.15f, Offset(fc.x + s * fr * 0.56f, fc.y + fr * 0.2f))
    }
    drawArc(eye, 20f, 140f, false, Offset(fc.x - fr * 0.14f, fc.y), Size(fr * 0.28f, fr * 0.24f), style = Stroke(fr * 0.05f, cap = StrokeCap.Round))
}

private fun DrawScope.plush(kind: Int, c: Offset, r: Float) {
    when (kind) {
        0 -> { // bear
            val fur = Color(0xFFB8651E); val belly = Color(0xFFE9BE92)
            drawOval(fur, Offset(c.x - r * 0.8f, c.y + r * 0.45f), Size(r * 1.6f, r * 1.2f))
            drawOval(belly, Offset(c.x - r * 0.45f, c.y + r * 0.62f), Size(r * 0.9f, r * 0.8f))
            for (s in listOf(-1f, 1f)) {
                drawCircle(fur, r * 0.32f, Offset(c.x + s * r * 0.72f, c.y - r * 0.7f))
                drawCircle(belly, r * 0.17f, Offset(c.x + s * r * 0.72f, c.y - r * 0.7f))
            }
            drawCircle(fur, r, c)
            drawOval(belly, Offset(c.x - r * 0.38f, c.y + r * 0.02f), Size(r * 0.76f, r * 0.55f))
            face(Offset(c.x, c.y - r * 0.08f), r)
            drawCircle(Color(0xFF3A1A10), r * 0.1f, Offset(c.x, c.y + r * 0.14f))
            drawCircle(Color(0xFFE53935), r * 0.13f, Offset(c.x - r * 0.14f, c.y + r * 0.98f))
            drawCircle(Color(0xFFE53935), r * 0.13f, Offset(c.x + r * 0.14f, c.y + r * 0.98f))
        }
        1 -> { // bunny
            val fur = Color(0xFFF4EAF8)
            drawOval(fur, Offset(c.x - r * 0.75f, c.y + r * 0.5f), Size(r * 1.5f, r * 1.1f))
            for (s in listOf(-1f, 1f)) {
                drawOval(fur, Offset(c.x + s * r * 0.4f - r * 0.22f, c.y - r * 1.85f), Size(r * 0.44f, r * 1.25f))
                drawOval(Color(0xFFFFA6C9), Offset(c.x + s * r * 0.4f - r * 0.11f, c.y - r * 1.65f), Size(r * 0.22f, r * 0.8f))
            }
            drawCircle(fur, r, c)
            face(Offset(c.x, c.y), r)
            drawCircle(Color(0xFFFF7FA8), r * 0.08f, Offset(c.x, c.y + r * 0.12f))
            drawCircle(Color(0xFFEC407A), r * 0.13f, Offset(c.x, c.y + r * 0.98f))
        }
        2 -> { // duck
            val fur = Color(0xFFFFD43B)
            drawOval(fur, Offset(c.x - r * 0.9f, c.y + r * 0.35f), Size(r * 1.8f, r * 1.2f))
            drawOval(Color(0xFFFFB300), Offset(c.x + r * 0.1f, c.y + r * 0.6f), Size(r * 0.8f, r * 0.5f))
            drawCircle(fur, r, c)
            drawOval(Color(0xFFFF8F00), Offset(c.x - r * 0.3f, c.y + r * 0.12f), Size(r * 0.6f, r * 0.3f))
            face(Offset(c.x, c.y - r * 0.12f), r)
        }
        3 -> { // star
            val p = Path()
            for (i in 0 until 10) {
                val rad = if (i % 2 == 0) r * 1.15f else r * 0.55f
                val a = (-90.0 + i * 36.0) * PI / 180.0
                val x = c.x + (cos(a) * rad).toFloat()
                val y = c.y + (sin(a) * rad).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            drawPath(p, Color(0xFFFFC21A))
            drawPath(p, Color(0xFFFFE066), style = Stroke(r * 0.12f))
            face(Offset(c.x, c.y + r * 0.08f), r * 0.85f)
        }
        4 -> { // panda
            val white = Color(0xFFFFFFFF); val black = Color(0xFF22212B)
            drawOval(white, Offset(c.x - r * 0.8f, c.y + r * 0.45f), Size(r * 1.6f, r * 1.2f))
            drawOval(black, Offset(c.x - r * 0.95f, c.y + r * 0.6f), Size(r * 0.5f, r * 0.85f))
            drawOval(black, Offset(c.x + r * 0.45f, c.y + r * 0.6f), Size(r * 0.5f, r * 0.85f))
            for (s in listOf(-1f, 1f)) drawCircle(black, r * 0.3f, Offset(c.x + s * r * 0.75f, c.y - r * 0.72f))
            drawCircle(white, r, c)
            for (s in listOf(-1f, 1f)) drawOval(black, Offset(c.x + s * r * 0.34f - r * 0.2f, c.y - r * 0.28f), Size(r * 0.4f, r * 0.5f))
            for (s in listOf(-1f, 1f)) {
                drawCircle(Color.White, r * 0.08f, Offset(c.x + s * r * 0.34f, c.y - r * 0.05f))
            }
            drawCircle(black, r * 0.09f, Offset(c.x, c.y + r * 0.18f))
            drawArc(black, 20f, 140f, false, Offset(c.x - r * 0.14f, c.y + r * 0.18f), Size(r * 0.28f, r * 0.22f), style = Stroke(r * 0.05f, cap = StrokeCap.Round))
            drawCircle(Color(0xFF3F7BFF), r * 0.13f, Offset(c.x, c.y + r * 0.98f))
        }
        else -> { // cat
            val fur = Color(0xFFF6EDF5)
            drawOval(fur, Offset(c.x - r * 0.75f, c.y + r * 0.5f), Size(r * 1.5f, r * 1.1f))
            for (s in listOf(-1f, 1f)) {
                val ear = Path().apply {
                    moveTo(c.x + s * r * 0.9f, c.y - r * 0.2f)
                    lineTo(c.x + s * r * 0.75f, c.y - r * 1.2f)
                    lineTo(c.x + s * r * 0.2f, c.y - r * 0.8f); close()
                }
                drawPath(ear, fur)
                drawPath(ear, Color(0xFFFFB6CF), style = Stroke(r * 0.1f))
            }
            drawCircle(fur, r, c)
            face(Offset(c.x, c.y), r)
            drawCircle(Color(0xFFFF7FA8), r * 0.08f, Offset(c.x, c.y + r * 0.14f))
            for (s in listOf(-1f, 1f)) for (k in -1..1) {
                drawLine(Color(0xAA9A8AA5), Offset(c.x + s * r * 0.5f, c.y + r * 0.2f), Offset(c.x + s * r * 1.1f, c.y + r * 0.2f + k * r * 0.14f), r * 0.025f)
            }
        }
    }
}

/** The claw hanging from its rail. All positions are in dp, as in the claw game. */
@Composable
internal fun ClawGear(modifier: Modifier, railY: Float, prong: Float, clawX: () -> Float, clawY: () -> Float, grab: () -> Float) {
    Canvas(modifier) {
        val d = density
        val ry = railY * d
        // rail
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF2F2F7), Color(0xFF7C7F94)), ry - 5 * d, ry + 5 * d), Offset(6 * d, ry - 5 * d), Size(size.width - 12 * d, 10 * d), CornerRadius(5 * d))
        val cx = clawX() * size.width
        val by = clawY() * d
        // trolley
        drawRoundRect(Color(0xFF2A1B7A), Offset(cx - 20 * d, ry - 9 * d), Size(40 * d, 18 * d), CornerRadius(6 * d))
        drawRoundRect(Color(0xFF8E7BFF), Offset(cx - 20 * d, ry - 9 * d), Size(40 * d, 18 * d), CornerRadius(6 * d), style = Stroke(1.5f * d))
        drawCircle(Color(0xFF6FFFB0), 2.5f * d, Offset(cx - 9 * d, ry))
        drawCircle(Color(0xFFFF6F91), 2.5f * d, Offset(cx + 9 * d, ry))
        // coiled cable
        var y = ry + 9 * d
        var flip = 1f
        while (y < by - 14 * d) {
            drawLine(Color(0xFF3A3F5C), Offset(cx - 4 * d * flip, y), Offset(cx + 4 * d * flip, y + 4 * d), 2.4f * d)
            y += 4 * d; flip = -flip
        }
        drawLine(Color(0xFFD7DAF0), Offset(cx, ry + 9 * d), Offset(cx, by - 12 * d), 1.2f * d)
        val spread = (9f + 25f * (1f - grab())) * d
        val tipY = by + prong * d
        // prongs: the two sides, then one behind
        for (s in listOf(-1f, 0f, 1f)) {
            val back = s == 0f
            val sp = if (back) 0f else s * spread
            val arm = Path().apply {
                moveTo(cx + (if (back) 0f else s * 7 * d), by + 8 * d)
                quadraticBezierTo(cx + sp * 1.15f + (if (back) 0f else s * 6 * d), by + 22 * d, cx + sp * 0.45f, tipY)
            }
            if (back) {
                drawPath(arm, Color(0xFF6B6F8C), style = Stroke(4.5f * d, cap = StrokeCap.Round))
            } else {
                drawPath(arm, Color(0xFF3A3F5C), style = Stroke(6.5f * d, cap = StrokeCap.Round))
                drawPath(arm, Brush.horizontalGradient(listOf(Color(0xFFF7F8FF), Color(0xFF9094B0)), cx - spread, cx + spread), style = Stroke(4.5f * d, cap = StrokeCap.Round))
                drawCircle(Color(0xFFFFD76A), 2.6f * d, Offset(cx + sp * 0.45f, tipY))
            }
        }
        // hub with a gold star
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFF9094B0)), Offset(cx - 4 * d, by - 4 * d), 16 * d), 13 * d, Offset(cx, by))
        drawCircle(Color(0xFF4A2DB0), 8.5f * d, Offset(cx, by))
        val star = Path()
        for (i in 0 until 10) {
            val rad = (if (i % 2 == 0) 6f else 2.6f) * d
            val a = (-90.0 + i * 36.0) * PI / 180.0
            val x = cx + (cos(a) * rad).toFloat()
            val yy = by + (sin(a) * rad).toFloat()
            if (i == 0) star.moveTo(x, yy) else star.lineTo(x, yy)
        }
        star.close()
        drawPath(star, Color(0xFFFFD76A))
    }
}

/** A joystick: drag the ball left or right; it springs back to the middle when you let go. */
@Composable
internal fun Joystick(enabled: Boolean, onStick: (Float) -> Unit, modifier: Modifier = Modifier) {
    var knob by remember { mutableFloatStateOf(0f) }
    Box(
        modifier.size(104.dp).alpha(if (enabled) 1f else 0.55f).pointerInput(enabled) {
            if (enabled) detectDragGestures(
                onDragEnd = { knob = 0f; onStick(0f) },
                onDragCancel = { knob = 0f; onStick(0f) }
            ) { change, _ ->
                change.consume()
                val half = size.width / 2f
                knob = ((change.position.x - half) / (half * 0.6f)).coerceIn(-1f, 1f)
                onStick(knob)
            }
        }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val c = Offset(r, r * 0.95f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF3B2A9A), Color(0xFF150C52)), c, r), r * 0.95f, c)
            drawCircle(Color(0xFF6C4DFF), r * 0.95f, c, style = Stroke(2.5f * density))
            for (s in listOf(-1f, 1f)) {
                val arrow = Path().apply {
                    moveTo(c.x + s * r * 0.82f, c.y); lineTo(c.x + s * r * 0.62f, c.y - r * 0.16f); lineTo(c.x + s * r * 0.62f, c.y + r * 0.16f); close()
                }
                drawPath(arrow, Color(0xFF4FD8FF))
            }
            val kx = c.x + knob * r * 0.42f
            drawLine(Color(0xFF2A1B5E), Offset(c.x, c.y + r * 0.1f), Offset(kx, c.y - r * 0.25f), 9 * density, StrokeCap.Round)
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFD9B8FF), Color(0xFF7B3CFF), Color(0xFF3A1A9A)), Offset(kx - r * 0.1f, c.y - r * 0.5f), r * 0.5f),
                r * 0.34f, Offset(kx, c.y - r * 0.3f)
            )
        }
        Text("Move", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp))
    }
}
