package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.Canvas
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
                        LudoDiceFace(i, 6, 52.dp)
                        LudoDiceFace(i, 3, 40.dp)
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
        val top = Color(0xFF8CFFB0); val mid = Color(0xFF2ED573); val dark = Color(0xFF0B7A3A)
        fun poly(c: Color, vararg p: Float) {
            val path = Path()
            path.moveTo(p[0] * u, p[1] * u)
            var i = 2
            while (i < p.size) { path.lineTo(p[i] * u, p[i + 1] * u); i += 2 }
            path.close()
            drawPath(path, c)
        }
        poly(mid, 14f, 36f, 30f, 12f, 70f, 12f, 86f, 36f, 50f, 90f)
        poly(top, 30f, 12f, 70f, 12f, 62f, 36f, 38f, 36f)
        poly(Color(0xFF58E58C), 14f, 36f, 30f, 12f, 38f, 36f)
        poly(dark, 62f, 36f, 70f, 12f, 86f, 36f, 50f, 90f)
        poly(Color(0xFF1FB35B), 14f, 36f, 38f, 36f, 50f, 90f)
        poly(Color(0xFF16A04F), 38f, 36f, 62f, 36f, 50f, 90f)
        drawCircle(Color.White.copy(alpha = 0.7f), 3.2f * u, Offset(40f * u, 22f * u))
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
