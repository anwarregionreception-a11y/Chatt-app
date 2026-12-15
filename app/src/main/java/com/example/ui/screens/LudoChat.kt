package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.example.data.remote.LudoChatMsg
import com.example.data.remote.LudoGame
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The 10 GalaxyOra reactions. They are drawn by the app itself (no normal emoji characters). */
val LudoReactionNames = listOf("Donkey", "Tomato Bomb", "Muqqa", "Flower", "Crown", "Ghost", "Rocket", "Haha", "Fire Dice", "Sleepy")

@Composable
fun LudoReactionArt(id: Int, size: Dp, wobble: Boolean = false) {
    val rot = if (wobble) {
        val t = rememberInfiniteTransition(label = "wob")
        t.animateFloat(-9f, 9f, infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse), label = "r").value
    } else 0f
    Canvas(Modifier.size(size).graphicsLayer { rotationZ = rot }) { drawReaction(id) }
}

private fun DrawScope.drawReaction(id: Int) {
    val u = size.minDimension / 100f
    fun o(x: Float, y: Float) = Offset(x * u, y * u)
    fun oval(c: Color, cx: Float, cy: Float, rx: Float, ry: Float, deg: Float = 0f) =
        rotate(deg, o(cx, cy)) { drawOval(c, o(cx - rx, cy - ry), Size(2 * rx * u, 2 * ry * u)) }
    fun dot(c: Color, cx: Float, cy: Float, r: Float) = drawCircle(c, r * u, o(cx, cy))
    fun line(c: Color, x1: Float, y1: Float, x2: Float, y2: Float, w: Float) =
        drawLine(c, o(x1, y1), o(x2, y2), strokeWidth = w * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    fun poly(c: Color, vararg p: Float) {
        val path = Path()
        path.moveTo(p[0] * u, p[1] * u)
        var i = 2
        while (i < p.size) { path.lineTo(p[i] * u, p[i + 1] * u); i += 2 }
        path.close()
        drawPath(path, c)
    }
    val ink = Color(0xFF2A2236)
    when (id) {
        0 -> { // Donkey
            oval(Color(0xFF8A8FA8), 28f, 24f, 9f, 22f, -20f); oval(Color(0xFFF2A7C3), 28f, 25f, 4.5f, 14f, -20f)
            oval(Color(0xFF8A8FA8), 72f, 24f, 9f, 22f, 20f); oval(Color(0xFFF2A7C3), 72f, 25f, 4.5f, 14f, 20f)
            oval(Color(0xFF8A8FA8), 50f, 52f, 28f, 32f)
            poly(Color(0xFF4B3A5A), 40f, 22f, 50f, 12f, 60f, 22f, 50f, 30f)
            oval(Color(0xFFE9E3F2), 50f, 74f, 19f, 14f)
            dot(ink, 43f, 74f, 2.6f); dot(ink, 57f, 74f, 2.6f)
            dot(Color.White, 39f, 48f, 7f); dot(Color.White, 61f, 48f, 7f)
            dot(ink, 40f, 49f, 3.4f); dot(ink, 60f, 49f, 3.4f)
            drawArc(ink, 20f, 120f, false, o(42f, 78f), Size(16f * u, 9f * u), style = Stroke(2f * u))
        }
        1 -> { // Tomato bomb
            line(Color(0xFF7A4B2A), 56f, 28f, 70f, 12f, 4f)
            dot(Color(0xFFFFC53D), 72f, 10f, 6f); dot(Color(0xFFFF6B35), 72f, 10f, 3.2f)
            line(Color(0xFFFFC53D), 82f, 4f, 78f, 8f, 2f); line(Color(0xFFFFC53D), 64f, 2f, 67f, 6f, 2f)
            dot(Color(0xFFE02B2B), 48f, 62f, 32f)
            dot(Color(0xFFFF5A4D), 38f, 52f, 9f)
            oval(Color(0xFF3FAE4A), 38f, 32f, 12f, 5f, -25f); oval(Color(0xFF3FAE4A), 58f, 32f, 12f, 5f, 25f)
            oval(Color(0xFF3FAE4A), 48f, 29f, 6f, 8f)
            oval(Color.White.copy(alpha = 0.55f), 36f, 48f, 4f, 7f, 30f)
        }
        2 -> { // Muqqa (fist)
            val skin = Color(0xFFF2B880); val edge = Color(0xFFB9764A)
            drawRoundRect(skin, o(26f, 44f), Size(50f * u, 40f * u), androidx.compose.ui.geometry.CornerRadius(10f * u))
            listOf(35f, 47f, 59f, 70f).forEach { x -> dot(skin, x, 44f, 8.5f); dot(edge.copy(alpha = 0.0f), x, 44f, 8.5f) }
            listOf(41f, 53f, 64f).forEach { x -> line(edge, x, 38f, x, 56f, 1.6f) }
            oval(Color(0xFFE9A46C), 38f, 70f, 16f, 8f, -12f)
            drawRoundRect(Color(0xFFFFD15C), o(26f, 78f), Size(50f * u, 9f * u), androidx.compose.ui.geometry.CornerRadius(4f * u))
            // impact star
            listOf(0f, 45f, 90f, 135f).forEach { d ->
                rotate(d, o(84f, 20f)) { drawLine(Color(0xFFFFC53D), o(84f, 8f), o(84f, 32f), strokeWidth = 4f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round) }
            }
            dot(Color(0xFFFF6B35), 84f, 20f, 5f)
        }
        3 -> { // Flower
            line(Color(0xFF3FAE4A), 50f, 54f, 50f, 94f, 5f)
            oval(Color(0xFF59C466), 36f, 76f, 13f, 6f, -30f); oval(Color(0xFF59C466), 64f, 68f, 13f, 6f, 30f)
            for (k in 0 until 6) {
                val a = Math.toRadians((k * 60).toDouble())
                oval(Color(0xFFFF7EB6), 50f + (17 * Math.cos(a)).toFloat(), 36f + (17 * Math.sin(a)).toFloat(), 11f, 11f)
            }
            dot(Color(0xFFFFD15C), 50f, 36f, 10f); dot(Color(0xFFFF9F1C), 47f, 33f, 3f)
        }
        4 -> { // Crown
            poly(Color(0xFFFFC53D), 20f, 74f, 16f, 32f, 36f, 52f, 50f, 22f, 64f, 52f, 84f, 32f, 80f, 74f)
            drawRoundRect(Color(0xFFE59A00), o(20f, 70f), Size(60f * u, 14f * u), androidx.compose.ui.geometry.CornerRadius(4f * u))
            dot(Color(0xFFE02B2B), 50f, 62f, 5f); dot(Color(0xFF2B8CE0), 32f, 62f, 4f); dot(Color(0xFF2BE07A), 68f, 62f, 4f)
            dot(Color.White, 16f, 30f, 4f); dot(Color.White, 50f, 20f, 4f); dot(Color.White, 84f, 30f, 4f)
        }
        5 -> { // Ghost
            val body = Path()
            body.moveTo(22f * u, 90f * u); body.lineTo(22f * u, 46f * u)
            body.arcTo(androidx.compose.ui.geometry.Rect(o(22f, 16f), Size(56f * u, 60f * u)), 180f, 180f, false)
            body.lineTo(78f * u, 90f * u); body.lineTo(67f * u, 80f * u); body.lineTo(56f * u, 90f * u)
            body.lineTo(45f * u, 80f * u); body.lineTo(34f * u, 90f * u); body.close()
            drawPath(body, Color(0xFFEDEBFF))
            oval(ink, 40f, 46f, 4.5f, 7f); oval(ink, 60f, 46f, 4.5f, 7f)
            oval(Color(0xFF8B5CF6), 50f, 63f, 6f, 8f)
            dot(Color(0xFFFFA6C9).copy(alpha = 0.8f), 31f, 58f, 4.5f); dot(Color(0xFFFFA6C9).copy(alpha = 0.8f), 69f, 58f, 4.5f)
        }
        6 -> { // Rocket
            rotate(35f, o(50f, 50f)) {
                poly(Color(0xFFFF7A1A), 42f, 86f, 50f, 104f, 58f, 86f)
                poly(Color(0xFFFFD15C), 45f, 86f, 50f, 98f, 55f, 86f)
                poly(Color(0xFFE02B2B), 30f, 76f, 40f, 54f, 40f, 80f)
                poly(Color(0xFFE02B2B), 70f, 76f, 60f, 54f, 60f, 80f)
                drawRoundRect(Color(0xFFF4F4FF), o(38f, 28f), Size(24f * u, 60f * u), androidx.compose.ui.geometry.CornerRadius(12f * u))
                poly(Color(0xFFE02B2B), 38f, 36f, 50f, 8f, 62f, 36f)
                dot(Color(0xFF2B8CE0), 50f, 52f, 7f); dot(Color.White.copy(alpha = 0.6f), 48f, 50f, 2.4f)
            }
        }
        7 -> { // Haha
            dot(Color(0xFFFFC53D), 50f, 50f, 40f)
            drawArc(ink, 200f, 140f, false, o(24f, 30f), Size(20f * u, 16f * u), style = Stroke(3.5f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            drawArc(ink, 200f, 140f, false, o(56f, 30f), Size(20f * u, 16f * u), style = Stroke(3.5f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            drawArc(Color(0xFF7A1F2B), 0f, 180f, true, o(27f, 46f), Size(46f * u, 36f * u))
            oval(Color(0xFFFF7D8A), 50f, 74f, 11f, 6f)
            poly(Color.White, 33f, 50f, 67f, 50f, 65f, 55f, 35f, 55f)
            drawCircle(Color(0xFF4DB7FF), 4f * u, o(18f, 52f)); drawCircle(Color(0xFF4DB7FF), 4f * u, o(82f, 52f))
        }
        8 -> { // Fire dice
            poly(Color(0xFFFF6B35), 56f, 4f, 72f, 30f, 86f, 22f, 82f, 52f, 60f, 40f)
            poly(Color(0xFFFFC53D), 62f, 20f, 72f, 36f, 78f, 34f, 76f, 48f, 64f, 40f)
            rotate(-14f, o(46f, 62f)) {
                drawRoundRect(Color(0xFFF7F7FF), o(18f, 34f), Size(56f * u, 56f * u), androidx.compose.ui.geometry.CornerRadius(12f * u))
                drawRoundRect(Color(0xFFB8B3D6), o(18f, 34f), Size(56f * u, 56f * u), androidx.compose.ui.geometry.CornerRadius(12f * u), style = Stroke(2f * u))
                listOf(30f to 46f, 62f to 46f, 46f to 62f, 30f to 78f, 62f to 78f).forEach { (x, y) -> dot(Color(0xFFE02B2B), x, y, 5f) }
            }
        }
        else -> { // Sleepy moon
            val a = Path().apply { addOval(androidx.compose.ui.geometry.Rect(o(14f, 20f), Size(64f * u, 64f * u))) }
            val b = Path().apply { addOval(androidx.compose.ui.geometry.Rect(o(36f, 12f), Size(60f * u, 60f * u))) }
            drawPath(Path.combine(PathOperation.Difference, a, b), Color(0xFFFFD76A))
            dot(ink, 30f, 54f, 2.4f)
            drawArc(ink, 20f, 140f, false, o(24f, 58f), Size(12f * u, 8f * u), style = Stroke(2f * u))
            val z = Color(0xFF8B5CF6)
            val w = 3.4f
            line(z, 70f, 24f, 84f, 24f, w); line(z, 84f, 24f, 70f, 38f, w); line(z, 70f, 38f, 84f, 38f, w)
            line(z, 58f, 8f, 66f, 8f, 2.6f); line(z, 66f, 8f, 58f, 16f, 2.6f); line(z, 58f, 16f, 66f, 16f, 2.6f)
            dot(Color(0xFFFFD76A), 20f, 12f, 2.5f); dot(Color(0xFFFFD76A), 88f, 62f, 2.5f)
        }
    }
}

val LudoGiftNames = listOf("Tomato", "Egg", "Bomb", "Rose", "Chappal", "Cake")
private const val GIFT_BASE = 10

private val QuickPhrases = listOf(
    "Please don't kill", "Play fast", "I will eat you", "You are good", "Well played", "Today is your day",
    "Hehehe", "Unlucky", "Thanks", "Yeah", "Sorry!", "Good game",
    "Oops", "Today is my day", "All the best", "Hi", "Hello", "Nice move"
)

/** The things you can throw at another player (drawn by the app). */
@Composable
fun LudoGiftArt(kind: Int, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { drawGift(kind) }
}

private fun DrawScope.drawGift(kind: Int) {
    val u = size.minDimension / 100f
    fun o(x: Float, y: Float) = Offset(x * u, y * u)
    fun oval(c: Color, cx: Float, cy: Float, rx: Float, ry: Float, deg: Float = 0f) =
        rotate(deg, o(cx, cy)) { drawOval(c, o(cx - rx, cy - ry), Size(2 * rx * u, 2 * ry * u)) }
    fun dot(c: Color, cx: Float, cy: Float, r: Float) = drawCircle(c, r * u, o(cx, cy))
    fun line(c: Color, x1: Float, y1: Float, x2: Float, y2: Float, w: Float) =
        drawLine(c, o(x1, y1), o(x2, y2), strokeWidth = w * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    when (kind) {
        0 -> { // tomato
            dot(Color(0xFFE02B2B), 50f, 58f, 34f); dot(Color(0xFFFF5A4D), 38f, 46f, 9f)
            oval(Color(0xFF3FAE4A), 36f, 28f, 13f, 5.5f, -25f); oval(Color(0xFF3FAE4A), 64f, 28f, 13f, 5.5f, 25f)
            oval(Color(0xFF3FAE4A), 50f, 25f, 6f, 9f)
        }
        1 -> { // egg
            oval(Color(0xFFFFF1D6), 50f, 54f, 27f, 36f, 12f); oval(Color(0xFFFFFFFF).copy(alpha = 0.7f), 40f, 40f, 6f, 11f, 12f)
            dot(Color(0xFFE2C79A), 58f, 66f, 2.4f); dot(Color(0xFFE2C79A), 46f, 74f, 2f); dot(Color(0xFFE2C79A), 62f, 52f, 1.8f)
        }
        2 -> { // bomb
            line(Color(0xFF8A5A2B), 56f, 34f, 70f, 18f, 5f)
            dot(Color(0xFFFFC53D), 74f, 14f, 7f); dot(Color(0xFFFF6B35), 74f, 14f, 3.6f)
            dot(Color(0xFF2A2236), 46f, 62f, 32f);             oval(Color(0xFF6B5F8A), 34f, 48f, 8f, 5f, -30f)
            drawRoundRect(Color(0xFF55486F), o(40f, 28f), Size(14f * u, 9f * u), androidx.compose.ui.geometry.CornerRadius(3f * u))
        }
        3 -> { // rose
            line(Color(0xFF3FAE4A), 50f, 56f, 50f, 96f, 5f)
            oval(Color(0xFF59C466), 36f, 80f, 12f, 5.5f, -35f); oval(Color(0xFF59C466), 64f, 74f, 12f, 5.5f, 35f)
            dot(Color(0xFFB5122E), 50f, 36f, 27f); dot(Color(0xFFD61F45), 50f, 36f, 21f)
            dot(Color(0xFFB5122E), 50f, 36f, 13f); dot(Color(0xFFE63D63), 50f, 36f, 8f)
            drawArc(Color(0xFF7A0A1E), 200f, 220f, false, o(40f, 26f), Size(20f * u, 20f * u), style = Stroke(2.2f * u))
        }
        4 -> { // chappal (slipper)
            oval(Color(0xFF8A5A2B), 50f, 56f, 24f, 38f, -18f); oval(Color(0xFFE0B27A), 50f, 54f, 20f, 34f, -18f)
            rotate(-18f, o(50f, 50f)) {
                drawArc(Color(0xFFE02B2B), 190f, 160f, false, o(30f, 30f), Size(40f * u, 32f * u), style = Stroke(9f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                dot(Color(0xFFFFD15C), 50f, 46f, 4f)
            }
        }
        else -> { // cake
            drawRoundRect(Color(0xFFF4C27A), o(18f, 52f), Size(64f * u, 32f * u), androidx.compose.ui.geometry.CornerRadius(8f * u))
            drawRoundRect(Color(0xFFFFFFFF), o(18f, 52f), Size(64f * u, 9f * u), androidx.compose.ui.geometry.CornerRadius(5f * u))
            oval(Color(0xFFFF8FC8), 50f, 50f, 33f, 10f)
            oval(Color(0xFFFFB3DA), 50f, 47f, 28f, 7f)
            line(Color(0xFF8A5A2B), 50f, 38f, 50f, 24f, 2.2f)
            dot(Color(0xFFE02B2B), 50f, 36f, 7f); dot(Color(0xFFFF6B6B), 48f, 34f, 2.4f)
            line(Color(0xFFFFC53D), 32f, 40f, 32f, 28f, 3f); line(Color(0xFF6EE7FF), 68f, 40f, 68f, 28f, 3f)
            dot(Color(0xFFFFC53D), 32f, 26f, 2.4f); dot(Color(0xFF6EE7FF), 68f, 26f, 2.4f)
        }
    }
}

/** What is left where the thing hit: splat, explosion, petals. [t] goes from 0 to 1. */
private fun DrawScope.drawImpact(kind: Int, t: Float) {
    val u = size.minDimension / 100f
    val c = Offset(size.width / 2f, size.height / 2f)
    val grow = 0.55f + 0.45f * (t * 3f).coerceAtMost(1f)
    val fade = if (t < 0.55f) 1f else (1f - (t - 0.55f) / 0.45f).coerceIn(0f, 1f)
    val base = when (kind) {
        0 -> Color(0xFFD62020); 1 -> Color(0xFFFFC53D); 2 -> Color(0xFFFF7A1A); 3 -> Color(0xFFFF7EB6); 4 -> Color(0xFFFFD15C); else -> Color(0xFFFFB3DA)
    }.copy(alpha = fade)
    val core = when (kind) {
        1 -> Color(0xFFFFFFFF); 2 -> Color(0xFFFFF3B0); 4 -> Color.White; 5 -> Color.White; else -> base
    }.copy(alpha = fade)
    when (kind) {
        2, 4 -> { // explosion / pow: spiky star
            val p = Path()
            for (i in 0 until 16) {
                val a = PI * 2 / 16 * i
                val r = (if (i % 2 == 0) 46f else 22f) * u * grow
                val x = c.x + (r * cos(a)).toFloat(); val y = c.y + (r * sin(a)).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            drawPath(p, base); drawCircle(core, 16f * u * grow, c)
        }
        3 -> { // petals and hearts floating up
            for (i in 0 until 9) {
                val a = PI * 2 / 9 * i
                val r = 34f * u * grow
                drawCircle(base, 7f * u, Offset(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat() - 10f * u * t))
            }
            drawCircle(Color(0xFFD61F45).copy(alpha = fade), 12f * u * grow, c)
        }
        else -> { // splat: big blob with drops
            drawCircle(base, 24f * u * grow, c)
            for (i in 0 until 9) {
                val a = PI * 2 / 9 * i + 0.3
                val r = (30f + (i % 3) * 8f) * u * grow
                drawCircle(base, (5f + (i % 2) * 3f) * u, Offset(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat()))
            }
            drawCircle(core.copy(alpha = fade * 0.5f), 9f * u * grow, Offset(c.x - 6f * u, c.y - 6f * u))
            // drips
            drawRoundRect(base, Offset(c.x - 4f * u, c.y), Size(8f * u, 30f * u * grow), androidx.compose.ui.geometry.CornerRadius(4f * u))
        }
    }
}

class LudoChatLine(val name: String, val text: String)

class LudoChatState {
    var chatOpen by mutableStateOf(false)
    var emojiOpen by mutableStateOf(false)
    /** The seat that is being given a gift (the gift picker is open), or -1. */
    var giftTarget by mutableIntStateOf(-1)
    /** Where each seat's picture is on the screen (centre, in root coordinates). */
    val seatPos = mutableStateMapOf<Int, Offset>()
    val history = mutableStateListOf<LudoChatLine>()
}

@Composable
fun LudoChatButtons(state: LudoChatState) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFFFFC53D)).clickable { state.emojiOpen = true }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) { LudoReactionArt(0, 20.dp); Text("EMOJI", color = Color(0xFF241A00), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp) }
        Text(
            "CHAT", Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFF7C3AED)).clickable { state.chatOpen = true }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp
        )
    }
}

/** The small gift box on another player's picture. */
@Composable
fun LudoGiftBadge(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(22.dp).clip(CircleShape).background(Color(0xDD1B1530)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(15.dp)) {
            val u = size.minDimension / 100f
            drawRoundRect(Color(0xFFFF4D6D), Offset(12f * u, 40f * u), Size(76f * u, 50f * u), androidx.compose.ui.geometry.CornerRadius(8f * u))
            drawRoundRect(Color(0xFFFF8FA8), Offset(8f * u, 28f * u), Size(84f * u, 20f * u), androidx.compose.ui.geometry.CornerRadius(6f * u))
            drawRect(Color(0xFFFFD15C), Offset(44f * u, 28f * u), Size(12f * u, 62f * u))
            drawCircle(Color(0xFFFFD15C), 11f * u, Offset(38f * u, 20f * u)); drawCircle(Color(0xFFFFD15C), 11f * u, Offset(62f * u, 20f * u))
        }
    }
}

private class Pop(val key: Long, val msg: LudoChatMsg)
private class Fly(val key: Long, val kind: Int, val from: Int, val to: Int)

/** Chat bubbles, reactions and thrown gifts of the table. A bubble stays for 3 seconds. */
@Composable
fun LudoChatLayer(g: LudoGame, me: String, myName: String, state: LudoChatState, modifier: Modifier = Modifier) {
    val vm = LocalAppViewModel.current
    val scope = rememberCoroutineScope()
    val pops = remember(g.id) { mutableStateListOf<Pop>() }
    val flies = remember(g.id) { mutableStateListOf<Fly>() }
    var counter by remember(g.id) { mutableLongStateOf(0L) }
    val chatOpen = state.chatOpen
    val emojiOpen = state.emojiOpen
    val turns = g.seatOf(me).let { if (it >= 0) (3 - it + 4) % 4 else 0 }
    var lastSent by remember { mutableLongStateOf(0L) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val density = androidx.compose.ui.platform.LocalDensity.current.density

    LaunchedEffect(g.id) {
        vm.ludo.observeChat(g.id).collect { m ->
            counter++
            if (m.emoji >= GIFT_BASE) {
                flies.add(Fly(counter, m.emoji - GIFT_BASE, m.seat, m.to))
            } else {
                val p = Pop(counter, m)
                pops.removeAll { it.msg.uid == m.uid }
                pops.add(p)
                if (m.emoji < 0 && m.text.isNotBlank()) { state.history.add(LudoChatLine(m.name, m.text)); if (state.history.size > 40) state.history.removeAt(0) }
                launch { delay(3000); pops.remove(p) }
            }
        }
    }

    fun send(text: String, emoji: Int, to: Int = -1) {
        val now = System.currentTimeMillis()
        if (now - lastSent < 1500L) { vm.showMessage("Wait a moment before sending again"); return }
        lastSent = now
        val seat = g.seatOf(me).coerceAtLeast(0)
        scope.launch { vm.ludo.sendChat(g.id, me, myName, seat, text, emoji, to).onFailure { vm.showMessage(it.message ?: "Could not send") } }
    }

    Box(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        // bubbles above the picture of the sender
        pops.toList().forEach { p ->
            key(p.key) {
                val pos = state.seatPos[p.msg.seat]
                val color = LudoColors.getOrElse(p.msg.seat) { Galaxy.Gold }
                val scale = remember { Animatable(0.4f) }
                LaunchedEffect(Unit) { scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }
                val fallback = when ((p.msg.seat + turns) % 4) {
                    0 -> Alignment.TopStart; 1 -> Alignment.TopEnd; 3 -> Alignment.BottomStart; else -> Alignment.BottomEnd
                }
                val mod = if (pos != null) Modifier.offset { IntOffset((pos.x - origin.x).toInt(), (pos.y - origin.y - 34f * density).toInt()) }
                    .graphicsLayer { translationX = -size.width / 2f; translationY = -size.height.toFloat() }
                else Modifier.align(fallback).padding(top = 74.dp, bottom = 64.dp)
                Column(
                    mod.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
                        .widthIn(max = 200.dp).clip(RoundedCornerShape(14.dp))
                        .background(Color(0xE61B1530)).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(p.msg.name, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    if (p.msg.emoji >= 0) LudoReactionArt(p.msg.emoji, 60.dp, wobble = true)
                    else Text(p.msg.text, color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 5, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // thrown gifts: they fly from the sender to the target and hit
        flies.toList().forEach { f ->
            key(f.key) {
                val prog = remember { Animatable(0f) }
                var hit by remember { mutableStateOf(false) }
                val impact = remember { Animatable(0f) }
                val a = state.seatPos[f.from]; val b = state.seatPos[f.to]
                LaunchedEffect(Unit) {
                    prog.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
                    hit = true
                    impact.animateTo(1f, tween(1100, easing = LinearEasing))
                    flies.remove(f)
                }
                if (a != null && b != null) {
                    val pxSize = 46f * density
                    if (!hit) {
                        val t = prog.value
                        val x = a.x + (b.x - a.x) * t - origin.x
                        val y = a.y + (b.y - a.y) * t - origin.y - (120f * density) * sin(PI * t).toFloat()
                        LudoGiftArt(
                            f.kind, 46.dp,
                            Modifier.offset { IntOffset((x - pxSize / 2f).toInt(), (y - pxSize / 2f).toInt()) }
                                .graphicsLayer { rotationZ = 540f * t; val s = 1.1f - 0.35f * t; scaleX = s; scaleY = s }
                        )
                    } else {
                        val big = 92f * density
                        val t = impact.value
                        Canvas(
                            Modifier.size(92.dp).offset { IntOffset((b.x - origin.x - big / 2f).toInt(), (b.y - origin.y - big / 2f).toInt()) }
                        ) { drawImpact(f.kind, t) }
                    }
                } else LaunchedEffect(Unit) { flies.remove(f) }
            }
        }
    }

    if (chatOpen) {
        var text by remember { mutableStateOf("") }
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.size
        AlertDialog(
            onDismissRequest = { state.chatOpen = false },
            title = { Text("Chat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Abuse or harassment in chat can get you banned from chat.", style = MaterialTheme.typography.labelSmall, color = Galaxy.Gold)
                    Column(Modifier.fillMaxWidth().heightIn(min = 60.dp, max = 150.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x22FFFFFF)).verticalScroll(rememberScrollState()).padding(8.dp)) {
                        if (state.history.isEmpty()) Text("No messages yet.", style = MaterialTheme.typography.bodySmall, color = Galaxy.Muted)
                        state.history.forEach { Text("${it.name}: ${it.text}", style = MaterialTheme.typography.bodySmall) }
                    }
                    OutlinedTextField(
                        text, { text = it.take(250) }, modifier = Modifier.fillMaxWidth(), minLines = 1, maxLines = 3,
                        placeholder = { Text("Tap here to type (up to 30 words)") }
                    )
                    Text(
                        "$words / 30 words", style = MaterialTheme.typography.labelSmall,
                        color = if (words > 30) MaterialTheme.colorScheme.error else Galaxy.Muted
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = words in 1..30, onClick = { send(text.trim(), -1); state.chatOpen = false }) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = { state.chatOpen = false }) { Text("Close") } }
        )
    }

    if (emojiOpen) {
        AlertDialog(
            onDismissRequest = { state.emojiOpen = false },
            title = { Text("Quick chat") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    QuickPhrases.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { ph ->
                                Box(
                                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF3A1C66))
                                        .clickable { send(ph, -1); state.emojiOpen = false }.padding(4.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text(ph, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    for (row in 0 until 2) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            for (c in 0 until 5) {
                                val id = row * 5 + c
                                Column(
                                    Modifier.clip(RoundedCornerShape(10.dp)).clickable { send("", id); state.emojiOpen = false }.padding(2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    LudoReactionArt(id, 40.dp)
                                    Text(LudoReactionNames[id], fontSize = 9.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { state.emojiOpen = false }) { Text("Close") } }
        )
    }

    val target = state.giftTarget
    if (target >= 0) {
        AlertDialog(
            onDismissRequest = { state.giftTarget = -1 },
            title = { Text("Give a gift to ${g.names.getOrNull(target).orEmpty()}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (row in 0 until 2) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            for (c in 0 until 3) {
                                val id = row * 3 + c
                                Column(
                                    Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x22FFFFFF))
                                        .clickable { send("", GIFT_BASE + id, target); state.giftTarget = -1 }.padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    LudoGiftArt(id, 52.dp)
                                    Text(LudoGiftNames[id], fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { state.giftTarget = -1 }) { Text("Cancel") } }
        )
    }
}
