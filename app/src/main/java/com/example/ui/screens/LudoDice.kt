package com.example.ui.screens

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.max
import kotlin.math.sqrt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The dice the player can choose (kept on this phone). Everybody sees the table with the dice he chose. */
object LudoDice {
    val names = listOf("Nebula", "Jade Dragon", "Lava Rock", "Ice Crystal", "Royal Gold")
    var style by mutableIntStateOf(0)
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        style = try { context.getSharedPreferences("ludo_dice", Context.MODE_PRIVATE).getInt("style", 0).coerceIn(0, names.lastIndex) } catch (_: Exception) { 0 }
    }

    fun choose(context: Context, i: Int) {
        style = i.coerceIn(0, names.lastIndex)
        try { context.getSharedPreferences("ludo_dice", Context.MODE_PRIVATE).edit().putInt("style", style).apply() } catch (_: Exception) {}
    }
}

private class DiceLook(val top: Color, val bottom: Color, val edge: Color, val side: Color)

private val Looks = listOf(
    DiceLook(Color(0xFF3B2A8F), Color(0xFF0F0A33), Color(0xFF8FE9FF), Color(0xFF07041E)),
    DiceLook(Color(0xFF2FBF71), Color(0xFF0B5A37), Color(0xFFFFD66B), Color(0xFF063A22)),
    DiceLook(Color(0xFF4A4350), Color(0xFF17131C), Color(0xFFFF8A3D), Color(0xFF0A080D)),
    DiceLook(Color(0xFFBFF3FF), Color(0xFF4AA3E8), Color(0xFFFFFFFF), Color(0xFF2B6FB0)),
    DiceLook(Color(0xFFFFE9A0), Color(0xFFC27D08), Color(0xFF6B3F00), Color(0xFF7A4A00))
)

private val PipSpots = mapOf(
    1 to listOf(50f to 50f),
    2 to listOf(27f to 27f, 73f to 73f),
    3 to listOf(27f to 27f, 50f to 50f, 73f to 73f),
    4 to listOf(27f to 27f, 73f to 27f, 27f to 73f, 73f to 73f),
    5 to listOf(27f to 27f, 73f to 27f, 50f to 50f, 27f to 73f, 73f to 73f),
    6 to listOf(30f to 25f, 70f to 25f, 30f to 50f, 70f to 50f, 30f to 75f, 70f to 75f)
)

private fun DrawScope.pip(style: Int, x: Float, y: Float, u: Float) {
    val c = Offset(x * u, y * u)
    when (style) {
        0 -> { // glowing star
            drawCircle(Color(0x557FF3FF), 15f * u, c)
            val p = Path()
            for (i in 0 until 8) {
                val a = PI / 4 * i - PI / 2
                val r = (if (i % 2 == 0) 13f else 4.4f) * u
                val px = c.x + (r * cos(a)).toFloat(); val py = c.y + (r * sin(a)).toFloat()
                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close()
            drawPath(p, Color(0xFF7FF3FF)); drawCircle(Color.White, 3.4f * u, c)
        }
        1 -> { // gold coin with a square hole
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF0A8), Color(0xFFD49A1A)), c, 12f * u), 12f * u, c)
            drawCircle(Color(0xFF7A4A00), 12f * u, c, style = Stroke(1.8f * u))
            drawRect(Color(0xFF0B5A37), Offset(c.x - 4f * u, c.y - 4f * u), Size(8f * u, 8f * u))
        }
        2 -> { // glowing ember
            drawCircle(Color(0x44FF7A1A), 17f * u, c)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE27A), Color(0xFFFF7A1A), Color(0xFFD12A0A)), c, 13f * u), 13f * u, c)
        }
        3 -> { // ice crystal
            fun hex(r: Float): Path = Path().apply {
                for (i in 0 until 6) {
                    val a = PI / 3 * i
                    val px = c.x + (r * cos(a)).toFloat(); val py = c.y + (r * sin(a)).toFloat()
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(hex(13f * u), Color.White); drawPath(hex(13f * u), Color(0xFF2F7FD0), style = Stroke(1.8f * u))
            drawPath(hex(6f * u), Color(0xFF8FD8FF))
        }
        else -> { // ruby
            val r = 14f * u
            val gem = Path().apply {
                moveTo(c.x, c.y - r); lineTo(c.x + r * 0.85f, c.y); lineTo(c.x, c.y + r); lineTo(c.x - r * 0.85f, c.y); close()
            }
            drawPath(gem, Brush.radialGradient(listOf(Color(0xFFFF7A8A), Color(0xFFB0102A)), c, r))
            drawPath(gem, Color(0xFF5A0010), style = Stroke(1.8f * u))
            val sh = Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r * 0.3f, c.y - r * 0.1f); lineTo(c.x, c.y + r * 0.1f); lineTo(c.x - r * 0.3f, c.y - r * 0.1f); close() }
            drawPath(sh, Color.White.copy(alpha = 0.45f))
        }
    }
}

/** One dice: a bevelled block with the chosen look and the number shown by pips. */
@Composable
fun LudoDiceFace(style: Int, value: Int, size: Dp, modifier: Modifier = Modifier) {
    val look = Looks[style.coerceIn(0, Looks.lastIndex)]
    val n = if (value in 1..6) value else 6
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 100f
        val depth = 6f * u
        val face = this.size.minDimension - depth
        val corner = CornerRadius(18f * u)
        // the thickness of the dice and its shadow
        drawRoundRect(Color(0x55000000), Offset(depth * 0.6f, depth * 1.2f), Size(face, face), corner)
        drawRoundRect(look.side, Offset(depth, depth), Size(face, face), corner)
        drawRoundRect(Brush.linearGradient(listOf(look.top, look.bottom), Offset.Zero, Offset(face, face)), Offset.Zero, Size(face, face), corner)
        drawRoundRect(look.edge.copy(alpha = 0.7f), Offset.Zero, Size(face, face), corner, style = Stroke(2.4f * u))
        drawRoundRect(Color.White.copy(alpha = 0.18f), Offset(3f * u, 3f * u), Size(face - 6f * u, face * 0.42f), CornerRadius(15f * u))
        // pips are laid out on the face part only (0..100 of the face)
        val fu = face / 100f
        PipSpots.getValue(n).forEach { (x, y) -> pip(style, x, y, fu) }
    }
}

/** The dice picker. Changing to another dice shows a video ad first. */
@Composable
fun LudoDiceDialog(onDismiss: () -> Unit) {
    val vm = LocalAppViewModel.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val gate = rememberAdGate(strict = false)
    LaunchedEffect(Unit) { LudoDice.load(context) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🎲 My dice") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pick the dice you like. Changing the dice shows a short video ad.", style = MaterialTheme.typography.bodySmall)
                LudoDice.names.forEachIndexed { i, name ->
                    val on = LudoDice.style == i
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(if (on) Color(0x33FFD76A) else Color(0x18FFFFFF))
                            .border(if (on) 2.dp else 0.dp, if (on) Galaxy.Gold else Color.Transparent, RoundedCornerShape(14.dp))
                            .clickable {
                                if (on) return@clickable
                                gate({ LudoDice.choose(context, i); vm.showMessage("$name dice is ready") }, {
                                    LudoDice.choose(context, i); vm.showMessage("No video ad could be shown - dice changed")
                                })
                            }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LudoCube(i, 5, 0, 62.dp)
                        LudoCube(i, 3, 0, 46.dp)
                        Text(name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        if (on) Text("In use", color = Galaxy.Gold, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}


/** Gems: earned by watching a video ad, spent to undo a dice roll. Kept on this phone. */
object LudoGems {
    var count by mutableIntStateOf(4)
    private var loaded = false
    private fun prefs(c: Context) = c.getSharedPreferences("ludo_gems", Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        count = try {
            val p = prefs(c)
            if (p.contains("n")) p.getInt("n", 4).coerceAtLeast(0) else 4
        } catch (_: Exception) { 4 }
    }

    private fun save(c: Context) { try { prefs(c).edit().putInt("n", count).apply() } catch (_: Exception) {} }
    fun add(c: Context, n: Int) { count += n; save(c) }
    fun spend(c: Context, n: Int): Boolean { if (count < n) return false; count -= n; save(c); return true }
}

@Composable
fun LudoGemIcon(size: Dp) {
    Canvas(Modifier.size(size)) {
        val u = this.size.minDimension / 100f
        fun poly(c: Color, vararg p: Float) {
            val path = Path()
            path.moveTo(p[0] * u, p[1] * u)
            var i = 2
            while (i < p.size) { path.lineTo(p[i] * u, p[i + 1] * u); i += 2 }
            path.close()
            drawPath(path, c)
            drawPath(path, Color(0xFF0B6B35), style = Stroke(1.8f * u, join = StrokeJoin.Round))
        }
        drawCircle(Color(0x332ED573), 49f * u, Offset(50f * u, 52f * u))
        // crown
        poly(Color(0xFF6EF0A4), 20f, 36f, 35f, 14f, 42f, 36f)
        poly(Color(0xFF2ED573), 80f, 36f, 65f, 14f, 58f, 36f)
        poly(Color(0xFFC9FFDB), 35f, 14f, 65f, 14f, 58f, 36f, 42f, 36f)
        // pavilion
        poly(Color(0xFF1FB35B), 20f, 36f, 42f, 36f, 50f, 92f)
        poly(Color(0xFF3BE381), 42f, 36f, 58f, 36f, 50f, 92f)
        poly(Color(0xFF0E8A45), 58f, 36f, 80f, 36f, 50f, 92f)
        // shine
        drawLine(Color.White.copy(alpha = 0.85f), Offset(43f * u, 20f * u), Offset(50f * u, 20f * u), strokeWidth = 3.4f * u, cap = StrokeCap.Round)
        fun sparkle(cx: Float, cy: Float, r: Float) {
            val p = Path()
            p.moveTo(cx * u, (cy - r) * u); p.lineTo((cx + r * 0.28f) * u, (cy - r * 0.28f) * u)
            p.lineTo((cx + r) * u, cy * u); p.lineTo((cx + r * 0.28f) * u, (cy + r * 0.28f) * u)
            p.lineTo(cx * u, (cy + r) * u); p.lineTo((cx - r * 0.28f) * u, (cy + r * 0.28f) * u)
            p.lineTo((cx - r) * u, cy * u); p.lineTo((cx - r * 0.28f) * u, (cy - r * 0.28f) * u); p.close()
            drawPath(p, Color.White)
        }
        sparkle(84f, 14f, 11f); sparkle(14f, 22f, 7f)
    }
}

// ---------------------------------------------------------------- the 3D dice

private class V3(val x: Float, val y: Float, val z: Float)
private fun rotX(v: V3, a: Float): V3 { val c = cos(a); val s = sin(a); return V3(v.x, v.y * c - v.z * s, v.y * s + v.z * c) }
private fun rotY(v: V3, a: Float): V3 { val c = cos(a); val s = sin(a); return V3(v.x * c + v.z * s, v.y, -v.x * s + v.z * c) }
private fun rotZ(v: V3, a: Float): V3 { val c = cos(a); val s = sin(a); return V3(v.x * c - v.y * s, v.x * s + v.y * c, v.z) }
private fun add(a: V3, b: V3, kb: Float = 1f, c: V3? = null, kc: Float = 0f) =
    V3(a.x + b.x * kb + (c?.x ?: 0f) * kc, a.y + b.y * kb + (c?.y ?: 0f) * kc, a.z + b.z * kb + (c?.z ?: 0f) * kc)

private class FaceDef(val n: V3, val u: V3, val v: V3)
private val CubeFaces = mapOf(
    1 to FaceDef(V3(0f, 0f, 1f), V3(1f, 0f, 0f), V3(0f, 1f, 0f)),
    6 to FaceDef(V3(0f, 0f, -1f), V3(-1f, 0f, 0f), V3(0f, 1f, 0f)),
    2 to FaceDef(V3(0f, 1f, 0f), V3(1f, 0f, 0f), V3(0f, 0f, -1f)),
    5 to FaceDef(V3(0f, -1f, 0f), V3(1f, 0f, 0f), V3(0f, 0f, 1f)),
    3 to FaceDef(V3(1f, 0f, 0f), V3(0f, 0f, -1f), V3(0f, 1f, 0f)),
    4 to FaceDef(V3(-1f, 0f, 0f), V3(0f, 0f, 1f), V3(0f, 1f, 0f))
)

/** Turns the cube so that the face with [value] looks at the player. */
private fun faceUp(p: V3, value: Int): V3 = when (value) {
    6 -> rotY(p, PI.toFloat())
    2 -> rotX(p, (PI / 2).toFloat())
    5 -> rotX(p, (-PI / 2).toFloat())
    3 -> rotY(p, (-PI / 2).toFloat())
    4 -> rotY(p, (PI / 2).toFloat())
    else -> p
}

private fun pipOutline(style: Int): List<Pair<Float, Float>> = when (style) {
    0 -> (0 until 8).map { i -> val a = PI / 4 * i - PI / 2; val r = if (i % 2 == 0) 1f else 0.36f; (r * cos(a)).toFloat() to (r * sin(a)).toFloat() }
    3 -> (0 until 6).map { i -> val a = PI / 3 * i; cos(a).toFloat() to sin(a).toFloat() }
    4 -> listOf(0f to -1f, 0.85f to 0f, 0f to 1f, -0.85f to 0f)
    else -> (0 until 14).map { i -> val a = PI * 2 / 14 * i; cos(a).toFloat() to sin(a).toFloat() }
}

private val PipColors = listOf(Color(0xFF7FF3FF), Color(0xFFFFD66B), Color(0xFFFF8A2B), Color(0xFFFFFFFF), Color(0xFFD61F45))
private val PipInner = listOf(Color.White, Color(0xFF5A3A00), Color(0xFFFFE27A), Color(0xFF8FD8FF), Color(0xFFFF8A9A))

/**
 * A real 3D dice (a cube that tumbles in the air). It turns by itself when [rollKey] changes and then stops
 * with [value] looking at you. Give [onClick] to make it the "tap to roll" dice.
 */
@Composable
fun LudoCube(
    style: Int, value: Int, rollKey: Int, size: Dp, modifier: Modifier = Modifier,
    hint: Boolean = false, onClick: (() -> Unit)? = null
) {
    val look = Looks[style.coerceIn(0, Looks.lastIndex)]
    val v = value.coerceIn(1, 6)
    val first = remember { rollKey }
    val progress = remember { Animatable(1f) }
    val hop = remember { Animatable(0f) }
    var spin by remember { mutableStateOf(floatArrayOf(0f, 0f, 0f)) }
    LaunchedEffect(rollKey) {
        if (rollKey == first) return@LaunchedEffect
        val turns = { (1.5f + Math.random().toFloat() * 1.5f) * 2f * PI.toFloat() * (if (Math.random() < 0.5) 1f else -1f) }
        spin = floatArrayOf(turns(), turns(), turns())
        progress.snapTo(0f)
        launch { hop.snapTo(0f); hop.animateTo(1f, tween(900, easing = LinearEasing)) }
        progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    val idle = rememberInfiniteTransition(label = "idle")
    val wobble by idle.animateFloat(-1f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "w")
    val glow by idle.animateFloat(0.25f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "g")
    Canvas(
        modifier.size(size).then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
    ) {
        val s = this.size.minDimension
        val cx = s / 2f
        val rest = 1f - progress.value
        val hopY = -kotlin.math.sin(PI * hop.value).toFloat() * s * 0.18f
        val cy = s * 0.5f + hopY
        val k = s * 0.255f
        val wob = if (hint) wobble * 0.10f else 0f
        if (hint) {
            drawRoundRect(
                Color(0xFFFFE04A).copy(alpha = 0.35f + 0.5f * glow), Offset(1f, 1f), Size(s - 2f, s - 2f),
                androidx.compose.ui.geometry.CornerRadius(s * 0.2f), style = Stroke(s * 0.045f)
            )
        }
        // the shadow on the floor
        drawOval(Color(0x44000000), Offset(cx - s * 0.30f, s * 0.84f - hopY * 0.2f), Size(s * 0.60f, s * 0.09f))
        val tiltX = -0.14f - 0.36f * rest + wob; val tiltY = 0.10f + 0.52f * rest
        fun place(p: V3): V3 {
            var q = faceUp(p, v)
            q = rotX(rotY(rotZ(q, spin[2] * rest), spin[1] * rest), spin[0] * rest)
            q = rotY(q, tiltY)
            q = rotX(q, tiltX)
            return q
        }
        fun proj(q: V3): Offset { val f = 5f / (5f - q.z); return Offset(cx + q.x * f * k, cy - q.y * f * k) }
        val light = V3(-0.35f, 0.6f, 0.72f)
        val ll = sqrt(light.x * light.x + light.y * light.y + light.z * light.z)
        class Vis(val value: Int, val z: Float, val b: Float)
        val vis = ArrayList<Vis>()
        for ((fv, def) in CubeFaces) {
            val nr = place(def.n)
            if (nr.z <= 0.02f) continue
            val b = max(0f, (nr.x * light.x + nr.y * light.y + nr.z * light.z) / ll)
            vis.add(Vis(fv, nr.z, b))
        }
        vis.sortBy { it.z }
        for (f in vis) {
            val def = CubeFaces.getValue(f.value)
            fun pt(a: Float, b: Float) = proj(place(add(def.n, def.u, a, def.v, b)))
            fun poly(scale: Float): Path {
                val c = listOf(pt(scale, scale), pt(-scale, scale), pt(-scale, -scale), pt(scale, -scale))
                return Path().apply { moveTo(c[0].x, c[0].y); lineTo(c[1].x, c[1].y); lineTo(c[2].x, c[2].y); lineTo(c[3].x, c[3].y); close() }
            }
            val face = lerp(look.bottom, look.top, (0.25f + 0.75f * f.b).coerceIn(0f, 1f))
            val rim = lerp(face, look.edge, 0.38f)
            val round = Stroke(k * 0.30f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val p1 = poly(0.86f)
            drawPath(p1, rim); drawPath(p1, rim, style = round)
            val p2 = poly(0.8f)
            drawPath(p2, face); drawPath(p2, face, style = Stroke(k * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(p2, Color.White.copy(alpha = 0.10f * f.b))
            // the pips
            val shape = pipOutline(style)
            val spots = PipSpots.getValue(f.value)
            for ((sx, sy) in spots) {
                val a = (sx - 50f) / 50f * 0.62f
                val bb = -(sy - 50f) / 50f * 0.62f
                val rp = 0.17f
                fun shapePath(scale: Float): Path {
                    val path = Path()
                    shape.forEachIndexed { i, (dx, dy) ->
                        val o = proj(place(add(def.n, def.u, a + dx * rp * scale, def.v, bb + dy * rp * scale)))
                        if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                    }
                    path.close()
                    return path
                }
                if (style == 0 || style == 2) drawPath(shapePath(1.55f), PipColors[style].copy(alpha = 0.28f))
                drawPath(shapePath(1f), PipColors[style])
                drawPath(shapePath(0.45f), PipInner[style])
            }
        }
    }
}

/** Who is watching the game (the eye): picture and name of every viewer. */
@Composable
fun LudoWatchersDialog(uids: List<String>, onDismiss: () -> Unit) {
    val auth = remember { com.example.data.remote.CloudAuthService() }
    var names by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(uids) {
        val out = HashMap<String, String>()
        uids.forEach { u -> out[u] = auth.fetchProfile(u).getOrNull()?.name.orEmpty(); names = HashMap(out) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("👁 Watching (${uids.size})") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (uids.isEmpty()) Text("Nobody is watching yet.", style = MaterialTheme.typography.bodySmall)
                uids.take(40).forEach { u ->
                    val n = names[u].orEmpty().ifBlank { "Player" }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RingedPicture(u, n, 40.dp)
                        Text(n, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
