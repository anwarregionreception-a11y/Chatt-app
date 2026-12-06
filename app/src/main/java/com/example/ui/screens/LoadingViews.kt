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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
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

/**
 * The app's rocket. It flies once round its glowing ring, then the astronaut jumps off with a
 * flip and lands standing on the rocket again. Used for the 2 second welcome and for groups.
 */
@Composable
fun RocketLoader(modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 160.dp) {
    val transition = rememberInfiniteTransition(label = "rocket")
    val t by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "t"
    )
    val flight = (t / 0.58f).coerceIn(0f, 1f)
    val smooth = flight * flight * (3f - 2f * flight)
    val angle = smooth * 2f * Math.PI.toFloat()
    val jump = ((t - 0.62f) / 0.34f).coerceIn(0f, 1f)
    val landing = if (jump > 0.86f) kotlin.math.sin((jump - 0.86f) / 0.14f * Math.PI.toFloat()) * 0.05f else 0f
    androidx.compose.foundation.layout.Box(modifier.size(size)) {
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize().graphicsLayer {
                translationX = kotlin.math.sin(angle) * 0.17f * this.size.width
                translationY = (1f - kotlin.math.cos(angle)) * 0.07f * this.size.height + landing * this.size.height * 0.5f
                rotationZ = kotlin.math.sin(angle) * 7f
                val depth = 1f - 0.07f * (1f - kotlin.math.cos(angle)) / 2f
                scaleX = depth
                scaleY = depth * (1f - landing)
            }
        ) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(com.rabbta.chatapp.v1.R.drawable.rocket_base),
                contentDescription = null, modifier = Modifier.fillMaxSize()
            )
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(com.rabbta.chatapp.v1.R.drawable.rocket_astro),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val up = 4f * jump * (1f - jump)
                    translationY = -0.34f * up * this.size.height
                    val ease = jump * jump * (3f - 2f * jump)
                    rotationZ = -360f * ease
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.42f)
                }
            )
        }
    }
}
