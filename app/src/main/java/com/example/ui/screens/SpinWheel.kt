package com.example.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.domain.SpinReward
import kotlin.math.cos
import kotlin.math.sin

private class Slice(val picture: String, val text: String, val color: Color)

private fun slice(reward: SpinReward): Slice = when (reward) {
    SpinReward.THREE_COINS -> Slice("\uD83D\uDCB0", "3 Coins", Color(0xFFFFA000))
    SpinReward.ONE_STAR -> Slice("\u2B50", "1 Star", Color(0xFF2F86FF))
    SpinReward.TRY_LATER -> Slice("\u23F3", "Try later", Color(0xFF5D6B82))
    SpinReward.THREE_STARS -> Slice("\uD83C\uDF1F", "3 Stars", Color(0xFF8E44F0))
    SpinReward.KNIFE_TOKEN -> Slice("\uD83D\uDD2A", "Token", Color(0xFFF0434F))
    SpinReward.ONE_COIN -> Slice("\uD83E\uDE99", "1 Coin", Color(0xFF14B28C))
}

/** The prize wheel: slice 0 is at the top at rest and the others follow clockwise. */
@Composable
fun SpinWheel(rotation: () -> Float, spinning: Boolean) {
    // The lamps on the rim change places, quickly while the wheel turns
    val lamps by rememberInfiniteTransition(label = "lamps").animateFloat(
        initialValue = 0f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(if (spinning) 300 else 1400, easing = LinearEasing)),
        label = "lamp"
    )
    Canvas(
        modifier = Modifier
            .widthIn(max = 340.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics { contentDescription = "Spin wheel" }
    ) {
        val radius = size.minDimension / 2f
        val rim = radius * 0.93f
        val face = radius * 0.83f
        // Glow, golden rim and its lamps
        drawCircle(
            Brush.radialGradient(listOf(Color(0x99FFD76A), Color.Transparent), center, radius),
            radius
        )
        drawCircle(
            Brush.sweepGradient(
                listOf(Color(0xFFFFE9A8), Color(0xFFC8860A), Color(0xFFFFD34D), Color(0xFFB57607), Color(0xFFFFE9A8)),
                center
            ),
            rim
        )
        for (i in 0 until 18) {
            val angle = Math.toRadians(i * 20.0)
            val spot = center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * ((rim + face) / 2f)
            val lit = (i + lamps.toInt()) % 2 == 0
            drawCircle(if (lit) Color.White else Color(0xFF8A3B00), radius * 0.026f, spot)
        }
        rotate(rotation()) {
            val topLeft = center - Offset(face, face)
            val box = Size(face * 2f, face * 2f)
            SpinReward.WHEEL.forEachIndexed { index, reward ->
                val look = slice(reward)
                val start = -120f + index * 60f
                drawArc(
                    Brush.radialGradient(
                        listOf(lerp(look.color, Color.White, 0.35f), look.color, lerp(look.color, Color.Black, 0.3f)),
                        center, face
                    ),
                    start, 60f, useCenter = true, topLeft = topLeft, size = box
                )
                drawArc(
                    Color(0xFFFFE9A8), start, 60f, useCenter = true, topLeft = topLeft, size = box,
                    style = Stroke(width = radius * 0.012f)
                )
                rotate(index * 60f) { label(look, face) }
            }
        }
        // Middle button
        drawCircle(Color(0x66000000), radius * 0.2f, center + Offset(0f, radius * 0.015f))
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFFFF3C4), Color(0xFFE09A0E)), center, radius * 0.2f),
            radius * 0.18f
        )
        drawCircle(Color(0xFF7A4B00), radius * 0.18f, style = Stroke(width = radius * 0.015f))
        write("\u2605", center.x, center.y + radius * 0.07f, radius * 0.2f, Color(0xFFB02A37))
        // Fixed pointer at the top
        val pointer = Path().apply {
            moveTo(center.x - radius * 0.1f, center.y - radius * 0.99f)
            lineTo(center.x + radius * 0.1f, center.y - radius * 0.99f)
            lineTo(center.x, center.y - radius * 0.72f)
            close()
        }
        drawPath(pointer, Color(0xFFFF2D55))
        drawPath(pointer, Color.White, style = Stroke(width = radius * 0.018f))
    }
}

/** Picture and name of the slice that lies at the top. */
private fun DrawScope.label(look: Slice, face: Float) {
    write(look.picture, center.x, center.y - face * 0.64f, face * 0.2f, Color.White)
    write(look.text, center.x, center.y - face * 0.44f, face * 0.11f, Color.White)
}

private fun DrawScope.write(text: String, x: Float, y: Float, height: Float, color: Color) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        textSize = height
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        setShadowLayer(height * 0.12f, 0f, height * 0.06f, 0x99000000.toInt())
    }
    drawIntoCanvas { it.nativeCanvas.drawText(text, x, y, paint) }
}
