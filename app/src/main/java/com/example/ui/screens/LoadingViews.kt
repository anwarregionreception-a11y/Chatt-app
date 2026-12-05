package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.RoyalGold

/**
 * The app's loading animation for a list or a page: three gold dots that rise and glow in turn.
 * It replaces the plain stretched progress line everywhere.
 */
@Composable
fun LoadingBar(modifier: Modifier = Modifier.fillMaxWidth()) {
    val transition = rememberInfiniteTransition(label = "loading dots")
    Row(
        modifier = modifier.height(40.dp).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { i ->
            val wave by transition.animateFloat(
                initialValue = 0f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(
                    animation = keyframes {
                        durationMillis = 1050
                        0f at (i * 150) using LinearEasing
                        1f at (i * 150 + 250) using LinearEasing
                        0f at (i * 150 + 550) using LinearEasing
                    },
                    repeatMode = RepeatMode.Restart
                ),
                label = "dot $i"
            )
            Canvas(Modifier.padding(horizontal = 6.dp).size(14.dp)) {
                val r = size.minDimension / 2f * (0.55f + 0.45f * wave)
                val c = Offset(size.width / 2f, size.height / 2f - 4.dp.toPx() * wave)
                drawCircle(RoyalGold.copy(alpha = 0.25f + 0.2f * wave), radius = r * 1.7f, center = c)
                drawCircle(
                    Brush.radialGradient(listOf(ChampagneGold, RoyalGold), center = c, radius = r),
                    radius = r, center = c
                )
            }
        }
    }
}

/** A small round loading animation for a button or a corner: a gold comet that spins around a ring. */
@Composable
fun LoadingSpinner(modifier: Modifier = Modifier.size(28.dp), color: Color = RoyalGold) {
    val transition = rememberInfiniteTransition(label = "loading ring")
    val angle by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "angle"
    )
    Canvas(modifier) {
        val stroke = (size.minDimension / 8f).coerceAtLeast(2f)
        val inset = stroke / 2f
        val box = Size(size.width - stroke, size.height - stroke)
        drawArc(color.copy(alpha = 0.18f), 0f, 360f, false, Offset(inset, inset), box, style = Stroke(stroke))
        rotate(angle) {
            drawArc(
                Brush.sweepGradient(listOf(color.copy(alpha = 0f), color)),
                0f, 270f, false, Offset(inset, inset), box,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
    }
}
