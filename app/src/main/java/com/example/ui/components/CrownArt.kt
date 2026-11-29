package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import com.example.domain.CrownStyle

private const val DRAWING_W = 100f
private const val DRAWING_H = 70f

/** Draws [style] with its top left corner at ([left], [top]), [width] pixels wide. */
fun DrawScope.drawCrown(style: CrownStyle, left: Float, top: Float, width: Float) {
    val unit = width / DRAWING_W
    val light = Color(style.light)
    val dark = Color(style.dark)
    // A very dark crown needs a light edge to be seen on the dark stage
    val edge = if (dark.luminance() < 0.02f) light else Color(0xFF281908)
    val metal = Brush.verticalGradient(
        listOf(light, dark),
        startY = top,
        endY = top + DRAWING_H * unit
    )
    style.shape.parts.forEach { points ->
        val path = Path()
        path.moveTo(left + points[0] * unit, top + points[1] * unit)
        for (i in 2 until points.size step 2) {
            path.lineTo(left + points[i] * unit, top + points[i + 1] * unit)
        }
        path.close()
        drawPath(path, metal)
        drawPath(path, edge, style = Stroke(width = unit * 1.4f))
    }
    val gem = Color(style.gem)
    style.shape.gems.forEach { jewel ->
        val centre = Offset(left + jewel.x * unit, top + jewel.y * unit)
        val radius = jewel.radius * unit
        drawCircle(gem, radius, centre)
        drawCircle(Color.White.copy(alpha = 0.8f), radius, centre, style = Stroke(width = unit * 0.8f))
        drawCircle(
            Color.White,
            radius * 0.28f,
            Offset(centre.x - radius * 0.32f, centre.y - radius * 0.32f)
        )
    }
}

/** A crown on its own, as large as fits in the middle of [modifier]. */
@Composable
fun CrownPicture(style: CrownStyle, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val width = minOf(size.width, size.height * DRAWING_W / DRAWING_H) * 0.94f
        val height = width * DRAWING_H / DRAWING_W
        drawCrown(style, (size.width - width) / 2f, (size.height - height) / 2f, width)
    }
}
