package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.domain.AuthorityEngine
import com.example.domain.BadgeType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val GEMS_IN_ROW = 14

/** Only the top diamond can be held more than four times; more than this are not drawn. */
private const val MOST_OF_A_KIND = 8

/** Every gem and star a person holds, one picture each, overlapping like a collection. */
@Composable
fun AuthorityGemRow(authorityCoins: Long, modifier: Modifier = Modifier) {
    val pictures = AuthorityEngine.coinsToBadges(authorityCoins)
        .flatMap { held -> List(minOf(held.count, MOST_OF_A_KIND)) { held.badge } }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        pictures.chunked(GEMS_IN_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy((-13).dp)) {
                row.forEach { GemPicture(it, Modifier.size(32.dp)) }
            }
        }
    }
}

/** One gem or star, drawn in its colour. */
@Composable
fun GemPicture(type: BadgeType, modifier: Modifier = Modifier) {
    // The black gem is listed in grey, but drawn dark
    val color = if (type == BadgeType.BLACK_GEM) Color(0xFF3B4252) else badgeColor(type)
    Canvas(modifier = modifier.semantics { contentDescription = type.displayName }) {
        if (type.isGem) drawGem(color) else drawStar(color, filled = type != BadgeType.OUTLINE_STAR)
    }
}

private fun DrawScope.drawGem(color: Color) {
    fun shape(vararg points: Pair<Float, Float>) = Path().apply {
        points.forEachIndexed { index, (x, y) ->
            if (index == 0) moveTo(x * size.width, y * size.height)
            else lineTo(x * size.width, y * size.height)
        }
        close()
    }
    val whole = shape(0.25f to 0.14f, 0.75f to 0.14f, 0.98f to 0.40f, 0.50f to 0.92f, 0.02f to 0.40f)
    drawPath(
        whole,
        Brush.verticalGradient(listOf(lerp(color, Color.White, 0.4f), lerp(color, Color.Black, 0.25f)))
    )
    // The cut faces
    drawPath(
        shape(0.25f to 0.14f, 0.50f to 0.14f, 0.34f to 0.40f, 0.02f to 0.40f),
        Color.White.copy(alpha = 0.3f)
    )
    drawPath(shape(0.34f to 0.40f, 0.66f to 0.40f, 0.50f to 0.92f), Color.White.copy(alpha = 0.2f))
    drawPath(shape(0.66f to 0.40f, 0.98f to 0.40f, 0.50f to 0.92f), Color.Black.copy(alpha = 0.18f))
    // A dark edge keeps overlapping gems apart
    drawPath(whole, lerp(color, Color.Black, 0.55f), style = Stroke(width = 1.dp.toPx()))
}

private fun DrawScope.drawStar(color: Color, filled: Boolean) {
    val centre = Offset(size.width / 2f, size.height * 0.54f)
    val outer = size.minDimension * 0.47f
    val star = Path().apply {
        for (point in 0 until 10) {
            val angle = -PI / 2 + point * PI / 5
            val radius = if (point % 2 == 0) outer else outer * 0.48f
            val x = centre.x + (radius * cos(angle)).toFloat()
            val y = centre.y + (radius * sin(angle)).toFloat()
            if (point == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    if (filled) {
        drawPath(
            star,
            Brush.verticalGradient(listOf(lerp(color, Color.White, 0.45f), lerp(color, Color.Black, 0.15f)))
        )
        drawPath(star, lerp(color, Color.Black, 0.5f), style = Stroke(width = 1.dp.toPx()))
    } else {
        drawPath(star, Color(0xFF151520))
        drawPath(star, color, style = Stroke(width = 2.dp.toPx()))
    }
}
