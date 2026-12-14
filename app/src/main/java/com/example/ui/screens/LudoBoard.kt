package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.util.lerp
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.example.domain.Ludo
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

val LudoColors = listOf(Color(0xFFFF4D6D), Color(0xFF2ED573), Color(0xFFFFC312), Color(0xFF3A86FF))

/** Where token [k] of [seat] at position [p] sits, in board squares (15 x 15). */
private fun spot(seat: Int, p: Int, k: Int): Offset {
    if (p == Ludo.YARD) {
        val bx = if (seat == 1 || seat == 2) 9f else 0f
        val by = if (seat == 2 || seat == 3) 9f else 0f
        val dx = if (k % 2 == 0) 1.5f else 3.5f
        val dy = if (k < 2) 1.5f else 3.5f
        return Offset(bx + dx + 0.5f, by + dy + 0.5f)
    }
    if (p == Ludo.HOME) {
        val o = listOf(Offset(-0.6f, 0f), Offset(0f, -0.6f), Offset(0.6f, 0f), Offset(0f, 0.6f))[seat]
        return Offset(7.5f + o.x + (k - 1.5f) * 0.12f, 7.5f + o.y)
    }
    val (c, r) = when {
        p == Ludo.LOOP -> Ludo.track[Ludo.cellOf(seat, 51)]
        p <= 50 -> Ludo.track[Ludo.cellOf(seat, p)]
        else -> Ludo.column(seat, p)
    }
    return Offset(c + 0.5f, r + 0.5f)
}

/** Like [spot] for a position that is between two squares while a token is walking. */
private fun walkSpot(seat: Int, pf: Float, k: Int): Offset {
    if (pf > 56.5f) return spot(seat, Ludo.LOOP, k)
    val lo = kotlin.math.floor(pf.toDouble()).toInt().coerceIn(-1, 56)
    val hi = (lo + 1).coerceAtMost(56)
    val f = pf - lo
    val a = spot(seat, lo, k)
    val b = spot(seat, hi, k)
    return Offset(lerp(a.x, b.x, f), lerp(a.y, b.y, f))
}

private fun DrawScope.star(center: Offset, radius: Float, color: Color) {
    val path = Path()
    for (i in 0 until 10) {
        val rr = if (i % 2 == 0) radius else radius * 0.45f
        val a = (-90.0 + i * 36.0) * PI / 180.0
        val x = center.x + (cos(a) * rr).toFloat()
        val y = center.y + (sin(a) * rr).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}

/** The GalaxyOra Ludo board. Tap a glowing token to move it when [tapSeat] is the seat that may move. */
@Composable
fun LudoBoard(
    tokens: List<Int>, legal: Set<Int>, tapSeat: Int?, onTap: (Int) -> Unit, modifier: Modifier = Modifier,
    arrows: Boolean = false, locked: Set<Int> = emptySet()
) {
    // Each token walks square by square to its new place (and snaps home when it is sent back)
    val walk = remember { List(16) { Animatable(tokens[it].toFloat()) } }
    tokens.forEachIndexed { i, target ->
        LaunchedEffect(i, target) {
            val a = walk[i]
            if (target < a.value || target == Ludo.YARD || target == Ludo.LOOP) a.snapTo(target.toFloat())
            else a.animateTo(target.toFloat(), tween(((target - a.value) * 130).toInt().coerceIn(160, 1100), easing = LinearEasing))
        }
    }
    val pulse by rememberInfiniteTransition(label = "ludo").animateFloat(
        0.35f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "p"
    )
    Canvas(
        modifier.fillMaxWidth().aspectRatio(1f).pointerInput(tokens, legal, tapSeat) {
            detectTapGestures { pos ->
                val seat = tapSeat ?: return@detectTapGestures
                val cell = size.width / 15f
                var best = -1
                var bestD = cell * 0.9f
                for (k in legal) {
                    val o = spot(seat, tokens[seat * 4 + k], k)
                    val d = hypot(pos.x - o.x * cell, pos.y - o.y * cell)
                    if (d < bestD) { bestD = d; best = k }
                }
                if (best >= 0) onTap(best)
            }
        }
    ) {
        val cell = size.width / 15f
        drawRoundRect(Color(0xFF0B1030), size = size, cornerRadius = CornerRadius(cell))
        // Yards
        for (s in 0 until 4) {
            val bx = if (s == 1 || s == 2) 9f else 0f
            val by = if (s == 2 || s == 3) 9f else 0f
            drawRoundRect(LudoColors[s].copy(alpha = 0.22f), Offset(bx * cell + 3, by * cell + 3), Size(6 * cell - 6, 6 * cell - 6), CornerRadius(cell * 0.8f))
            drawRoundRect(LudoColors[s], Offset(bx * cell + 3, by * cell + 3), Size(6 * cell - 6, 6 * cell - 6), CornerRadius(cell * 0.8f), style = Stroke(3f))
            for (k in 0 until 4) {
                val o = spot(s, Ludo.YARD, k)
                drawCircle(LudoColors[s].copy(alpha = 0.35f), cell * 0.42f, Offset(o.x * cell, o.y * cell))
            }
        }
        // Track squares
        Ludo.track.forEachIndexed { i, (c, r) ->
            val start = Ludo.startCell.indexOf(i)
            val col = if (start >= 0) LudoColors[start].copy(alpha = 0.85f) else Color(0xFF1B2450)
            drawRoundRect(col, Offset(c * cell + 2, r * cell + 2), Size(cell - 4, cell - 4), CornerRadius(cell * 0.2f))
            if (start < 0 && Ludo.isSafe(i)) star(Offset((c + 0.5f) * cell, (r + 0.5f) * cell), cell * 0.32f, Color(0xFFFFE08A))
            if (start >= 0) star(Offset((c + 0.5f) * cell, (r + 0.5f) * cell), cell * 0.28f, Color.White)
        }
        // Arrow squares (Arrow mode)
        if (arrows) for (cellNo in Ludo.arrowCells) {
            val (c, r) = Ludo.track[cellNo]
            val (nc, nr) = Ludo.track[(cellNo + 1) % 52]
            val cx = (c + 0.5f) * cell
            val cy = (r + 0.5f) * cell
            val dx = (nc - c).toFloat()
            val dy = (nr - r).toFloat()
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val ux = dx / len
            val uy = dy / len
            val path = Path().apply {
                moveTo(cx + ux * cell * 0.36f, cy + uy * cell * 0.36f)
                lineTo(cx - ux * cell * 0.25f - uy * cell * 0.3f, cy - uy * cell * 0.25f + ux * cell * 0.3f)
                lineTo(cx - ux * cell * 0.25f + uy * cell * 0.3f, cy - uy * cell * 0.25f - ux * cell * 0.3f)
                close()
            }
            drawRoundRect(Color(0xFF3A2A70), Offset(c * cell + 2, r * cell + 2), Size(cell - 4, cell - 4), CornerRadius(cell * 0.2f))
            drawPath(path, Color(0xFFFFE08A))
        }
        // Home columns
        for (s in 0 until 4) for (p in 51..55) {
            val (c, r) = Ludo.column(s, p)
            drawRoundRect(LudoColors[s].copy(alpha = 0.55f), Offset(c * cell + 2, r * cell + 2), Size(cell - 4, cell - 4), CornerRadius(cell * 0.2f))
        }
        // Quick Master: a padlock on the Home lane of every seat that has not killed yet
        for (s in locked) {
            val (c, r) = Ludo.column(s, 53)
            val cx = (c + 0.5f) * cell
            val cy = (r + 0.5f) * cell
            drawRoundRect(Color.Black.copy(alpha = 0.45f), Offset(cx - cell * 2.5f, cy - cell * 0.5f).let { if (s % 2 == 0) it else Offset(cx - cell * 0.5f, cy - cell * 2.5f) },
                if (s % 2 == 0) Size(cell * 5f, cell) else Size(cell, cell * 5f), CornerRadius(cell * 0.2f))
            drawArc(Color(0xFFFFE08A), 180f, 180f, false, Offset(cx - cell * 0.22f, cy - cell * 0.5f), Size(cell * 0.44f, cell * 0.5f), style = Stroke(cell * 0.09f))
            drawRoundRect(Color(0xFFFFE08A), Offset(cx - cell * 0.3f, cy - cell * 0.12f), Size(cell * 0.6f, cell * 0.42f), CornerRadius(cell * 0.08f))
        }
        // Centre
        val mid = Offset(7.5f * cell, 7.5f * cell)
        for (s in 0 until 4) {
            // seat 0 = left triangle, 1 = top, 2 = right, 3 = bottom
            val tri = when (s) {
                0 -> listOf(Offset(6f, 6f), Offset(6f, 9f))
                1 -> listOf(Offset(6f, 6f), Offset(9f, 6f))
                2 -> listOf(Offset(9f, 6f), Offset(9f, 9f))
                else -> listOf(Offset(6f, 9f), Offset(9f, 9f))
            }
            val path = Path().apply {
                moveTo(mid.x, mid.y); lineTo(tri[0].x * cell, tri[0].y * cell); lineTo(tri[1].x * cell, tri[1].y * cell); close()
            }
            drawPath(path, LudoColors[s])
        }
        // Tokens, sharing a square are spread a little
        val seen = HashMap<Pair<Int, Int>, Int>()
        for (s in 0 until 4) for (k in 0 until 4) {
            val o = walkSpot(s, walk[s * 4 + k].value, k)
            val key = (o.x * 10).toInt() to (o.y * 10).toInt()
            val n = seen.getOrDefault(key, 0)
            seen[key] = n + 1
            val center = Offset(o.x * cell + n * cell * 0.14f, o.y * cell - n * cell * 0.10f)
            val isLegal = s == tapSeat && k in legal
            if (isLegal) drawCircle(Color.White.copy(alpha = pulse), cell * 0.52f, center, style = Stroke(4f))
            drawCircle(Color.Black.copy(alpha = 0.4f), cell * 0.38f, center + Offset(0f, 3f))
            drawCircle(LudoColors[s], cell * 0.36f, center)
            drawCircle(Color.White, cell * 0.36f, center, style = Stroke(3f))
            drawCircle(Color.White.copy(alpha = 0.55f), cell * 0.12f, center - Offset(cell * 0.1f, cell * 0.1f))
        }
    }
}
