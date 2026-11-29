package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.domain.TeleportKind
import com.example.domain.TeleportStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

const val TELEPORT_MS = 1700

/** How visible a person is while the teleport is at [progress] (0 away, 1 here). */
fun shownAt(progress: Float): Float = ((progress - 0.45f) / 0.55f).coerceIn(0f, 1f)

/** A fixed "random" number from 0 to 1 for the particle [index]. */
private fun scatter(index: Int, salt: Int): Float = ((index * 73 + salt * 41) % 101) / 100f

/** One frame of a teleport over an avatar; the drawing area is the avatar's place. */
fun DrawScope.drawTeleport(style: TeleportStyle, progress: Float) {
    val p = progress.coerceIn(0f, 1f)
    val fade = if (p < 0.6f) 1f else (1f - p) / 0.4f
    val main = Color(style.color)
    val second = Color(style.second)
    when (style.kind) {
        TeleportKind.RINGS -> rings(p, fade, main, second)
        TeleportKind.SPARKS -> sparks(p, fade, main, second)
        TeleportKind.SPIRAL -> spiral(p, fade, main, second)
        TeleportKind.PORTAL -> portal(p, fade, main, second)
        TeleportKind.LIGHTNING -> lightning(p, fade, main, second)
    }
}

private fun DrawScope.beam(p: Float, color: Color, alpha: Float) {
    val width = size.width * 0.55f * sin((p * PI).toFloat())
    drawRect(
        color = color.copy(alpha = alpha.coerceIn(0f, 1f)),
        topLeft = Offset((size.width - width) / 2f, 0f),
        size = Size(width, size.height)
    )
}

/** An oval around the vertical middle line, at height [y]. */
private fun DrawScope.ring(y: Float, width: Float, color: Color, thickness: Float) {
    drawOval(
        color = color,
        topLeft = Offset((size.width - width) / 2f, y),
        size = Size(width, size.height * 0.07f),
        style = Stroke(width = thickness)
    )
}

/** A four-pointed star. */
private fun DrawScope.star(center: Offset, radius: Float, color: Color) {
    val thin = radius * 0.22f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + thin, center.y - thin)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + thin, center.y + thin)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - thin, center.y + thin)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - thin, center.y - thin)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.rings(p: Float, fade: Float, main: Color, second: Color) {
    beam(p, main, 0.35f * fade)
    for (i in 0..3) {
        val rise = (p * 1.6f - i * 0.18f).coerceIn(0f, 1f)
        val color = if (i % 2 == 0) main else second
        ring(size.height * (0.88f - rise * 0.8f), size.width * 0.8f, color.copy(alpha = 0.9f * fade), size.width * 0.025f)
    }
}

private fun DrawScope.sparks(p: Float, fade: Float, main: Color, second: Color) {
    beam(p, main, 0.18f * fade)
    for (i in 0 until 34) {
        val rise = (p * 1.5f - scatter(i, 1) * 0.5f).coerceIn(0f, 1f)
        if (rise <= 0f) continue
        val x = size.width * (0.08f + 0.84f * scatter(i, 2))
        val y = size.height * (0.95f - rise * (0.45f + 0.5f * scatter(i, 3)))
        val twinkle = 0.65f + 0.35f * sin(p * 28f + i)
        val radius = size.width * (0.03f + 0.07f * scatter(i, 4)) * twinkle
        val color = if (i % 2 == 0) main else second
        star(Offset(x, y), radius, color.copy(alpha = fade))
    }
    ring(size.height * 0.88f, size.width * (0.35f + 0.55f * p), main.copy(alpha = 0.8f * fade), size.width * 0.02f)
}

private fun DrawScope.spiral(p: Float, fade: Float, main: Color, second: Color) {
    beam(p, main, 0.16f * fade)
    val head = (p * 1.5f).coerceAtMost(1f)
    for (strand in 0..1) {
        val color = if (strand == 0) main else second
        for (i in 0 until 40) {
            val up = head * i / 39f
            val turn = up * 4f * PI.toFloat() + p * 7f + strand * PI.toFloat()
            val x = size.width / 2f + cos(turn) * size.width * 0.42f
            val y = size.height * (0.92f - up * 0.82f)
            // Dots at the back of the turn are smaller and weaker
            val near = (sin(turn) + 1f) / 2f
            drawCircle(
                color = color.copy(alpha = fade * (0.35f + 0.65f * near)),
                radius = size.width * (0.018f + 0.026f * near),
                center = Offset(x, y)
            )
        }
    }
}

private fun DrawScope.portal(p: Float, fade: Float, main: Color, second: Color) {
    val open = sin((p * PI).toFloat())
    val width = size.width * 0.95f * open
    val height = size.height * 0.9f * (0.4f + 0.6f * open)
    val top = (size.height - height) / 2f
    val corner = Offset((size.width - width) / 2f, top)
    drawOval(color = main.copy(alpha = 0.55f * fade), topLeft = corner, size = Size(width, height))
    // Arcs that circle the gate
    for (i in 0..2) {
        val shrink = 1f - i * 0.18f
        val ringSize = Size(width * shrink, height * shrink)
        drawArc(
            color = second.copy(alpha = fade),
            startAngle = p * 720f * (if (i % 2 == 0) 1 else -1) + i * 110f,
            sweepAngle = 230f,
            useCenter = false,
            topLeft = Offset((size.width - ringSize.width) / 2f, (size.height - ringSize.height) / 2f),
            size = ringSize,
            style = Stroke(width = size.width * 0.035f, cap = StrokeCap.Round)
        )
    }
    for (i in 0 until 14) {
        val turn = i / 14f * 2f * PI.toFloat() + p * 9f
        val reach = 0.35f + 0.25f * scatter(i, 5)
        drawCircle(
            color = second.copy(alpha = fade * open),
            radius = size.width * 0.022f,
            center = Offset(
                size.width / 2f + cos(turn) * size.width * reach,
                size.height / 2f + sin(turn) * size.height * reach
            )
        )
    }
}

private fun DrawScope.lightning(p: Float, fade: Float, main: Color, second: Color) {
    // The bolts change their shape a few times while they strike
    val frame = (p * 12f).toInt()
    val flash = if (frame % 2 == 0) 1f else 0.55f
    beam(p, main, 0.22f * fade * flash)
    val reach = (p * 2.4f).coerceAtMost(1f) * size.height * 0.9f
    for (bolt in 0..2) {
        var x = size.width * (0.2f + 0.3f * bolt)
        val path = Path().apply { moveTo(x, 0f) }
        val steps = 7
        for (step in 1..steps) {
            x = size.width * (0.2f + 0.3f * bolt) + (scatter(step + bolt * 11, frame) - 0.5f) * size.width * 0.34f
            path.lineTo(x, reach * step / steps)
        }
        val color = if (bolt == 1) second else main
        drawPath(path, color.copy(alpha = 0.35f * fade * flash), style = Stroke(width = size.width * 0.1f, cap = StrokeCap.Round))
        drawPath(path, color.copy(alpha = fade * flash), style = Stroke(width = size.width * 0.028f, cap = StrokeCap.Round))
    }
    for (i in 0..1) {
        val spread = ((p - 0.25f - i * 0.15f) * 1.8f).coerceIn(0f, 1f)
        if (spread > 0f) {
            ring(size.height * 0.88f, size.width * (0.3f + 0.7f * spread), second.copy(alpha = fade), size.width * 0.03f)
        }
    }
}
