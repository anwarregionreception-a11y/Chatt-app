package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * GalaxyOra splash. Everything is drawn with Canvas so it needs no pictures, but a transparent PNG
 * dropped into res/drawable-nodpi under one of these names is used instead of the drawing:
 *   splash_girl, splash_robot, splash_castle, splash_planet, splash_logo_g
 * The loading bar shows the real progress (0f..1f) of the app starting up.
 */

private val Gold = Color(0xFFFFC857)
private val GoldDeep = Color(0xFFD58A12)
private val Purple = Color(0xFF813FFF)
private val Blue = Color(0xFF278CFF)

private val goldBrush = Brush.verticalGradient(listOf(Color(0xFFFFF2B0), Gold, GoldDeep))
private val silverBrush = Brush.verticalGradient(listOf(Color.White, Color(0xFFC9CEE8), Color(0xFF8C93B8)))

private class Star(val x: Float, val y: Float, val r: Float, val phase: Float, val speed: Int)

private val stars: List<Star> = run {
    val rnd = java.util.Random(7)
    List(70) { Star(rnd.nextFloat(), rnd.nextFloat() * 0.85f, 0.6f + rnd.nextFloat() * 1.8f, rnd.nextFloat(), 1 + rnd.nextInt(3)) }
}

@Composable
private fun drawableId(name: String): Int {
    val context = LocalContext.current
    return remember(name) { context.resources.getIdentifier(name, "drawable", context.packageName) }
}

@Composable
fun GalaxySplash(progress: Float, status: String, modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "galaxy")
    // One clock for every animation: read only while drawing, so nothing recomposes
    val clock = infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "clock")
    val spin = infinite.animateFloat(0f, 360f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "spin")
    val float = infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(3200), RepeatMode.Reverse), label = "float")
    val glow = infinite.animateFloat(0.45f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "glow")

    val girlId = drawableId("splash_girl")
    val robotId = drawableId("splash_robot")
    val castleId = drawableId("splash_castle")
    val planetId = drawableId("splash_planet")
    val logoId = drawableId("splash_logo_g")

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF04051A), Color(0xFF0B0F3A), Color(0xFF2A1673), Color(0xFF150B3B))))
    ) {
        val w = maxWidth
        val h = maxHeight
        // Background: stars, planets, floating castle island, rock and crystals
        Canvas(Modifier.fillMaxSize()) {
            drawStars(clock)
            if (planetId == 0) drawPlanet(clock, float)
            drawRingedPlanet(float)
            if (castleId == 0) drawCastle(float, glow)
            drawRock()
        }
        if (planetId != 0) {
            Image(
                painterResource(planetId), null,
                Modifier.size(w * 0.5f).offset(w * -0.18f, h * -0.02f)
                    .graphicsLayer { rotationZ = spin.value / 6f; translationY = float.value * 12f }
            )
        }
        if (castleId != 0) {
            Image(
                painterResource(castleId), null, contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = h * 0.24f).size(w * 0.55f, h * 0.3f)
                    .graphicsLayer { translationY = float.value * 8f }
            )
        }
        if (girlId != 0) {
            Image(
                painterResource(girlId), null, contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.BottomStart).padding(bottom = h * 0.16f).size(w * 0.68f, h * 0.38f)
            )
        }

        // Golden G with its crown and orbit
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = h * 0.045f).size(w * 0.5f, h * 0.2f),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                rotate(spin.value * 0.5f) {
                    drawOval(
                        Brush.sweepGradient(listOf(Color.Transparent, Gold, Color(0xFFFFF2B0), Color.Transparent)),
                        topLeft = Offset(0f, size.height * 0.3f), size = Size(size.width, size.height * 0.42f),
                        style = Stroke(5f)
                    )
                }
                drawCrown(size.width / 2f, size.height * 0.04f, size.width * 0.3f)
            }
            if (logoId != 0) {
                Image(
                    painterResource(logoId), null, Modifier.fillMaxSize(0.8f)
                        .graphicsLayer { rotationY = spin.value; cameraDistance = 14f * density }
                )
            } else {
                Text(
                    "G",
                    style = TextStyle(brush = goldBrush, fontSize = (h.value * 0.1f).sp, fontWeight = FontWeight.Black),
                    modifier = Modifier.padding(top = 18.dp)
                        .graphicsLayer { rotationY = spin.value; cameraDistance = 14f * density }
                )
            }
        }

        // Name and promises
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = h * 0.235f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Galaxy", style = TextStyle(brush = silverBrush, fontSize = 46.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic))
                Text("Ora", style = TextStyle(brush = goldBrush, fontSize = 46.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic))
            }
            Text(
                "Chat  ✦  Play  ✦  Connect",
                color = Gold, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "More Than Chat…\nA Complete Universe!",
                color = Color(0xFFFFE9A8), fontSize = 13.sp, fontStyle = FontStyle.Italic, textAlign = TextAlign.Center
            )
        }

        // The mascot floats gently
        if (robotId != 0) {
            Image(
                painterResource(robotId), null,
                Modifier.align(Alignment.BottomEnd).padding(bottom = h * 0.2f, end = w * 0.06f).size(w * 0.38f)
                    .graphicsLayer { translationY = -float.value * 16f }
            )
        } else {
            Canvas(
                Modifier.align(Alignment.BottomEnd).padding(bottom = h * 0.21f, end = w * 0.1f).size(w * 0.3f, w * 0.38f)
                    .graphicsLayer { translationY = -float.value * 16f }
            ) { drawRobot(glow.value) }
        }

        // Loading text, bar, percent
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = h * 0.115f).fillMaxWidth().padding(horizontal = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "$status 🚀",
                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x99070B20)).padding(horizontal = 18.dp, vertical = 6.dp)
            )
            Spacer(Modifier.height(10.dp))
            val p = progress.coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(50)).background(Color(0x66FFFFFF).copy(alpha = 0.12f))) {
                Box(
                    Modifier.fillMaxWidth(p.coerceAtLeast(0.03f)).fillMaxHeight().clip(RoundedCornerShape(50))
                        .background(Brush.horizontalGradient(listOf(Purple, Color(0xFFB86BFF), Gold)))
                )
            }
            Spacer(Modifier.height(4.dp))
            Text("${(p * 100).toInt()}%", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }

        // Five promises
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 14.dp, start = 6.dp, end = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            listOf(
                "🛡️" to "Secure\n& Private", "⚡" to "Ultra Fast\nChat", "🎁" to "Amazing\nGifts",
                "🎮" to "Fun\nGames", "👑" to "Premium\nExperience"
            ).forEach { (icon, label) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(icon, fontSize = 24.sp)
                    Text(label, color = Color(0xFFF5F5FF), fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 12.sp)
                }
            }
        }
    }
}

private fun DrawScope.drawStars(clock: State<Float>) {
    stars.forEach { s ->
        val a = 0.35f + 0.65f * (0.5f + 0.5f * sin(2f * PI.toFloat() * (clock.value * s.speed + s.phase)))
        drawCircle(Color.White.copy(alpha = a), s.r, Offset(s.x * size.width, s.y * size.height))
    }
}

private fun DrawScope.drawPlanet(clock: State<Float>, float: State<Float>) {
    val r = size.width * 0.22f
    val c = Offset(size.width * 0.04f, size.height * 0.1f + float.value * 10f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFB79BFF), Color(0xFF5A3BB0), Color(0xFF1B1250)), c - Offset(r * 0.3f, r * 0.3f), r * 1.4f), r, c)
    // Surface craters drift slowly: that is the rotation
    val drift = clock.value * r * 2f
    for (i in 0 until 7) {
        val x = ((i * 0.37f * r * 2f + drift) % (r * 2f)) - r
        val y = (i * 0.29f % 1f - 0.5f) * r * 1.5f
        if (x * x + y * y < r * r * 0.7f) drawCircle(Color(0x33200A60), r * (0.08f + 0.02f * (i % 3)), c + Offset(x, y))
    }
    drawCircle(Color(0x33B79BFF), r * 1.06f, c, style = Stroke(3f))
}

private fun DrawScope.drawRingedPlanet(float: State<Float>) {
    val c = Offset(size.width * 0.84f, size.height * 0.09f + float.value * 6f)
    val r = size.width * 0.05f
    drawCircle(Brush.radialGradient(listOf(Color(0xFFD9C7FF), Color(0xFF6E4BD0)), c, r), r, c)
    rotate(-18f, c) {
        drawOval(Color(0xFFCDB6FF), c - Offset(r * 2f, r * 0.55f), Size(r * 4f, r * 1.1f), style = Stroke(3f))
    }
}

private fun DrawScope.drawCastle(float: State<Float>, glow: State<Float>) {
    val dy = float.value * 8f
    val baseX = size.width * 0.52f
    val baseY = size.height * 0.46f + dy
    val islandW = size.width * 0.46f
    // Waterfall
    drawRect(Brush.verticalGradient(listOf(Color(0xCC9FD8FF), Color.Transparent), baseY, baseY + size.height * 0.13f),
        Offset(baseX + islandW * 0.38f, baseY), Size(islandW * 0.07f, size.height * 0.13f))
    drawRect(Brush.verticalGradient(listOf(Color(0xCC9FD8FF), Color.Transparent), baseY, baseY + size.height * 0.1f),
        Offset(baseX + islandW * 0.55f, baseY), Size(islandW * 0.05f, size.height * 0.1f))
    // Island underside
    val rock = Path().apply {
        moveTo(baseX, baseY); lineTo(baseX + islandW, baseY)
        lineTo(baseX + islandW * 0.8f, baseY + size.height * 0.05f); lineTo(baseX + islandW * 0.55f, baseY + size.height * 0.07f)
        lineTo(baseX + islandW * 0.25f, baseY + size.height * 0.045f); close()
    }
    drawPath(rock, Brush.verticalGradient(listOf(Color(0xFF3B2F6E), Color(0xFF15103A)), baseY, baseY + size.height * 0.07f))
    // Towers: x, width, height as fractions of the island
    val towers = listOf(
        Triple(0.05f, 0.1f, 0.07f), Triple(0.18f, 0.12f, 0.12f), Triple(0.35f, 0.14f, 0.2f),
        Triple(0.55f, 0.1f, 0.15f), Triple(0.7f, 0.12f, 0.1f), Triple(0.84f, 0.1f, 0.06f)
    )
    towers.forEachIndexed { i, (fx, fw, fh) ->
        val x = baseX + islandW * fx
        val tw = islandW * fw
        val th = size.height * fh
        drawRect(Brush.verticalGradient(listOf(Color(0xFFC9C3F4), Color(0xFF6A63B8)), baseY - th, baseY), Offset(x, baseY - th), Size(tw, th))
        val roof = Path().apply { moveTo(x - tw * 0.1f, baseY - th); lineTo(x + tw / 2f, baseY - th - th * 0.7f); lineTo(x + tw * 1.1f, baseY - th); close() }
        drawPath(roof, Brush.verticalGradient(listOf(Blue, Color(0xFF1B3F9A)), baseY - th * 1.7f, baseY - th))
        // Lit windows pulse
        for (j in 0 until 3) {
            val wy = baseY - th * (0.25f + 0.25f * j)
            val a = (glow.value * (0.7f + 0.3f * sin(i * 1.7f + j))).coerceIn(0f, 1f)
            drawRoundRect(Gold.copy(alpha = a), Offset(x + tw * 0.38f, wy), Size(tw * 0.22f, th * 0.1f), CornerRadius(2f))
        }
    }
    drawCircle(Gold.copy(alpha = 0.10f * glow.value), size.width * 0.2f, Offset(baseX + islandW * 0.5f, baseY - size.height * 0.1f))
}

private fun DrawScope.drawRock() {
    val top = size.height * 0.8f
    val rock = Path().apply {
        moveTo(0f, size.height); lineTo(0f, top + size.height * 0.05f)
        quadraticTo(size.width * 0.25f, top - size.height * 0.02f, size.width * 0.5f, top + size.height * 0.015f)
        quadraticTo(size.width * 0.8f, top - size.height * 0.015f, size.width, top + size.height * 0.04f)
        lineTo(size.width, size.height); close()
    }
    drawPath(rock, Brush.verticalGradient(listOf(Color(0xFF2A2A44), Color(0xFF080A1C)), top, size.height))
    // Crystals
    fun crystal(x: Float, h: Float, w: Float) {
        val b = size.height * 0.93f
        val p = Path().apply { moveTo(x, b); lineTo(x + w * 0.2f, b - h); lineTo(x + w * 0.6f, b - h * 0.8f); lineTo(x + w, b); close() }
        drawPath(p, Brush.verticalGradient(listOf(Color(0xFFE0B8FF), Purple), b - h, b))
    }
    crystal(size.width * 0.01f, size.height * 0.07f, size.width * 0.08f)
    crystal(size.width * 0.07f, size.height * 0.045f, size.width * 0.05f)
    crystal(size.width * 0.88f, size.height * 0.075f, size.width * 0.09f)
    crystal(size.width * 0.82f, size.height * 0.04f, size.width * 0.05f)
}

private fun DrawScope.drawCrown(cx: Float, topY: Float, width: Float) {
    val l = cx - width / 2f
    val h = width * 0.5f
    val p = Path().apply {
        moveTo(l, topY + h); lineTo(l, topY + h * 0.35f); lineTo(l + width * 0.25f, topY + h * 0.65f)
        lineTo(cx, topY); lineTo(l + width * 0.75f, topY + h * 0.65f); lineTo(l + width, topY + h * 0.35f)
        lineTo(l + width, topY + h); close()
    }
    drawPath(p, goldBrush)
    drawCircle(Gold, width * 0.05f, Offset(l, topY + h * 0.3f))
    drawCircle(Gold, width * 0.06f, Offset(cx, topY - width * 0.02f))
    drawCircle(Gold, width * 0.05f, Offset(l + width, topY + h * 0.3f))
    drawCircle(Color(0xFFB86BFF), width * 0.05f, Offset(cx, topY + h * 0.65f))
}

private fun DrawScope.drawRobot(glow: Float) {
    val w = size.width
    val h = size.height
    // Cape
    val cape = Path().apply { moveTo(w * 0.2f, h * 0.5f); lineTo(w * 0.95f, h * 0.72f); lineTo(w * 0.75f, h * 0.92f); lineTo(w * 0.2f, h * 0.8f); close() }
    drawPath(cape, Brush.linearGradient(listOf(Gold, GoldDeep)))
    // Body and feet
    drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color(0xFFC9CEE8))), Offset(w * 0.22f, h * 0.45f), Size(w * 0.5f, h * 0.42f), CornerRadius(w * 0.2f))
    drawRoundRect(Color(0xFF278CFF).copy(alpha = glow), Offset(w * 0.37f, h * 0.55f), Size(w * 0.2f, h * 0.14f), CornerRadius(8f))
    drawCircle(Color(0xFFE8EAF7), w * 0.1f, Offset(w * 0.32f, h * 0.9f))
    drawCircle(Color(0xFFE8EAF7), w * 0.1f, Offset(w * 0.62f, h * 0.9f))
    // Head with visor and smiling eyes
    drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFBFC4E6)), Offset(w * 0.45f, h * 0.2f), w * 0.4f), w * 0.36f, Offset(w * 0.47f, h * 0.27f))
    drawRoundRect(Color(0xFF0A0E2E), Offset(w * 0.2f, h * 0.17f), Size(w * 0.55f, h * 0.2f), CornerRadius(w * 0.1f))
    val eye = Stroke(5f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    drawArc(Blue, 200f, 140f, false, Offset(w * 0.3f, h * 0.2f), Size(w * 0.14f, h * 0.1f), style = eye)
    drawArc(Blue, 200f, 140f, false, Offset(w * 0.52f, h * 0.2f), Size(w * 0.14f, h * 0.1f), style = eye)
    // Star in the raised hand
    drawCircle(Color(0xFFE8EAF7), w * 0.06f, Offset(w * 0.8f, h * 0.38f))
    val star = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) w * 0.12f else w * 0.05f
        val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
        val pt = Offset(w * 0.86f + cos(a) * r, h * 0.27f + sin(a) * r)
        if (i == 0) star.moveTo(pt.x, pt.y) else star.lineTo(pt.x, pt.y)
    }
    star.close()
    drawPath(star, Gold)
}
