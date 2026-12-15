package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.absoluteValue

private class ModeCard(val title: String, val line: String, val top: Color, val bottom: Color)

private val ModeCards = listOf(
    ModeCard("1 ON 1", "Two players, one winner", Color(0xFFFFB02E), Color(0xFFB45309)),
    ModeCard("TEAM UP", "You and a friend vs two others", Color(0xFFFF4D6D), Color(0xFF7F1D3A)),
    ModeCard("ARROW", "2 to 4 players, everyone for themselves", Color(0xFF2ED573), Color(0xFF0B6B3A)),
    ModeCard("QUICK MASTER", "Kill first, then go home", Color(0xFF8B5CF6), Color(0xFF3B1E8A))
)

/** The swipeable game-type cards of the Ludo home. */
@Composable
fun LudoModePager(state: PagerState) {
    HorizontalPager(
        state = state, contentPadding = PaddingValues(horizontal = 58.dp), pageSpacing = 12.dp,
        modifier = Modifier.fillMaxWidth().height(210.dp)
    ) { page ->
        val c = ModeCards[page]
        val signed = (state.currentPage - page) + state.currentPageOffsetFraction
        val near = 1f - signed.absoluteValue.coerceIn(0f, 1f)
        Box(
            Modifier.fillMaxSize().padding(vertical = 6.dp)
                .graphicsLayer {
                    val sc = lerp(0.8f, 1f, near)
                    scaleX = sc; scaleY = sc
                    alpha = lerp(0.45f, 1f, near)
                    rotationY = signed * -22f
                    cameraDistance = 14f * density
                }
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(c.top, c.bottom)))
        ) {
            Canvas(Modifier.fillMaxSize()) { drawModeArt(page) }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000))))
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(c.title, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, textAlign = TextAlign.Center)
                Text(c.line, fontSize = 11.sp, color = Color(0xFFFFE8C2), textAlign = TextAlign.Center)
            }
        }
    }
}

/** The dots under the cards. */
@Composable
fun LudoPagerDots(state: PagerState) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        repeat(ModeCards.size) { i ->
            val on = state.currentPage == i
            Box(
                Modifier.padding(3.dp).size(if (on) 18.dp else 8.dp, 8.dp).clip(CircleShape)
                    .background(if (on) Galaxy.Gold else Color(0x55FFFFFF))
            )
        }
    }
}

private fun DrawScope.drawModeArt(page: Int) {
    val w = size.width; val h = size.height
    val u = h / 100f
    val cx = w / 2f
    fun dot(c: Color, x: Float, y: Float, r: Float) = drawCircle(c, r * u, Offset(x, y * u))
    val red = Color(0xFFFF4D6D); val green = Color(0xFF2ED573); val yellow = Color(0xFFFFC312); val blue = Color(0xFF3A86FF)
    when (page) {
        0 -> { // a small board and two dice
            val s = 52f * u
            val left = cx - s / 2f; val top = 8f * u
            val q = s / 2f - 2f * u
            drawRoundRect(Color(0xFFFFF7E6), Offset(left - 4f * u, top - 4f * u), Size(s + 8f * u, s + 8f * u), CornerRadius(10f * u))
            drawRoundRect(red, Offset(left, top), Size(q, q), CornerRadius(6f * u))
            drawRoundRect(green, Offset(left + s - q, top), Size(q, q), CornerRadius(6f * u))
            drawRoundRect(blue, Offset(left, top + s - q), Size(q, q), CornerRadius(6f * u))
            drawRoundRect(yellow, Offset(left + s - q, top + s - q), Size(q, q), CornerRadius(6f * u))
            dot(Color.White, cx, 8f + 26f, 7f)
            rotate(-16f, Offset(cx - 52f * u, 58f * u)) {
                drawRoundRect(Color.White, Offset(cx - 70f * u, 42f * u), Size(32f * u, 32f * u), CornerRadius(7f * u))
                listOf(0.3f to 0.3f, 0.7f to 0.7f).forEach { (a, b) -> drawCircle(Color(0xFFE02B2B), 3.6f * u, Offset(cx - 70f * u + 32f * u * a, 42f * u + 32f * u * b)) }
            }
            rotate(14f, Offset(cx + 54f * u, 60f * u)) {
                drawRoundRect(Color.White, Offset(cx + 38f * u, 44f * u), Size(32f * u, 32f * u), CornerRadius(7f * u))
                listOf(0.25f to 0.25f, 0.5f to 0.5f, 0.75f to 0.75f, 0.25f to 0.75f, 0.75f to 0.25f).forEach { (a, b) ->
                    drawCircle(Color(0xFF2A2236), 3.2f * u, Offset(cx + 38f * u + 32f * u * a, 44f * u + 32f * u * b))
                }
            }
        }
        1 -> { // two teams, linked partners
            val y1 = 24f * u; val y2 = 62f * u
            val dx = 46f * u
            drawLine(Color(0xAAFFFFFF), Offset(cx - dx, y1), Offset(cx - dx, y2), strokeWidth = 5f * u)
            drawLine(Color(0xAAFFFFFF), Offset(cx + dx, y1), Offset(cx + dx, y2), strokeWidth = 5f * u)
            listOf(red to Offset(cx - dx, y1), yellow to Offset(cx - dx, y2), green to Offset(cx + dx, y1), blue to Offset(cx + dx, y2)).forEach { (c, o) ->
                drawCircle(Color.White, 15f * u, o); drawCircle(c, 12f * u, o)
                drawCircle(Color(0x55FFFFFF), 4f * u, Offset(o.x - 4f * u, o.y - 4f * u))
            }
            drawCircle(Color(0xFFFFE8C2), 17f * u, Offset(cx, 43f * u))
            // a plain "VS" made of lines
            val st = 4f * u
            drawLine(Color(0xFF7F1D3A), Offset(cx - 12f * u, 36f * u), Offset(cx - 7f * u, 50f * u), strokeWidth = st)
            drawLine(Color(0xFF7F1D3A), Offset(cx - 2f * u, 36f * u), Offset(cx - 7f * u, 50f * u), strokeWidth = st)
            val v = Path().apply {
                moveTo(cx + 14f * u, 38f * u); lineTo(cx + 5f * u, 38f * u); lineTo(cx + 5f * u, 43f * u)
                lineTo(cx + 14f * u, 43f * u); lineTo(cx + 14f * u, 50f * u); lineTo(cx + 5f * u, 50f * u)
            }
            drawPath(v, Color(0xFF7F1D3A), style = Stroke(st))
        }
        2 -> { // four arrows meeting in the middle
            val r = 34f * u
            listOf(0f to red, 90f to green, 180f to yellow, 270f to blue).forEach { (deg, c) ->
                rotate(deg, Offset(cx, 42f * u)) {
                    val p = Path().apply {
                        moveTo(cx, 42f * u - 10f * u); lineTo(cx - 12f * u, 42f * u - r); lineTo(cx - 5f * u, 42f * u - r)
                        lineTo(cx - 5f * u, 42f * u - r - 12f * u); lineTo(cx + 5f * u, 42f * u - r - 12f * u)
                        lineTo(cx + 5f * u, 42f * u - r); lineTo(cx + 12f * u, 42f * u - r); close()
                    }
                    drawPath(p, c)
                }
            }
            drawCircle(Color.White, 9f * u, Offset(cx, 42f * u)); drawCircle(Color(0xFF0B6B3A), 4f * u, Offset(cx, 42f * u))
        }
        else -> { // lock and star
            val gold = Color(0xFFFFD15C)
            drawArc(gold, 180f, 180f, false, Offset(cx - 18f * u, 14f * u), Size(36f * u, 40f * u), style = Stroke(9f * u))
            drawRoundRect(gold, Offset(cx - 28f * u, 38f * u), Size(56f * u, 42f * u), CornerRadius(9f * u))
            drawCircle(Color(0xFF3B1E8A), 6f * u, Offset(cx, 56f * u))
            drawRoundRect(Color(0xFF3B1E8A), Offset(cx - 2.5f * u, 56f * u), Size(5f * u, 14f * u), CornerRadius(2f * u))
            listOf(-62f, 62f).forEach { d ->
                val star = Offset(cx + d * u, 30f * u)
                listOf(0f, 45f, 90f, 135f).forEach { a ->
                    rotate(a, star) { drawLine(Color(0xFFFFE8C2), Offset(star.x, star.y - 11f * u), Offset(star.x, star.y + 11f * u), strokeWidth = 3.2f * u) }
                }
            }
        }
    }
}

private fun String.bullets(): List<String> = trim().lines().map { it.trim() }.filter { it.isNotEmpty() }

@Composable
fun LudoRulesDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Galaxy.Navy, contentColor = Galaxy.Text) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📖 Ludo rules", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RuleBlock(
                        "How to play",
                        """
                        A 6 opens a token and gives you another roll.
                        Three 6s in a row cancel your turn.
                        Sending an opponent's token home, or bringing a token home, gives another roll.
                        Start squares and stars are safe: tokens there cannot be sent home.
                        You have 10 seconds for each turn. After that Auto plays for you until you untick Auto.
                        """
                    )
                    RuleBlock(
                        "Game types",
                        """
                        1 ON 1: two players. Classic needs all 4 tokens home, Quick needs only 1.
                        TEAM UP: 2 teams of 2. The team wins when all 8 tokens are home.
                        ARROW: 2 to 4 players, everyone plays for themselves, all 4 tokens must reach home.
                        QUICK MASTER: your tokens cannot enter Home until you have killed 1 opponent token. The first token home wins.
                        """
                    )
                    RuleBlock(
                        "Fair play - please read",
                        """
                        Do not use extra accounts to play against yourself or to collect wins. The Owner checks the weekly leaderboard before giving any reward, and cheaters lose their rewards and can be banned.
                        Do not leave a game to avoid losing. A player who leaves is out and the game continues without him.
                        Dice and moves are checked by the game rules on the server, so a changed or hacked app cannot make illegal moves.
                        Do not give your password, OTP or any code to anyone, even if he says he is from the game. Nobody from the team will ask.
                        Do not buy, sell or send coins or items outside the app. Such deals are not protected.
                        If a player cheats or is rude, tell the Owner or a moderator with his name and the game time.
                        Be kind in chat: up to 30 words per message, no bad words, no spam.
                        """
                    )
                    RuleBlock(
                        "Weekly leaderboard",
                        """
                        It counts finished games from Monday to Sunday with 2 or more real players. Games against robots do not count.
                        The Owner sends the rewards to the top players by hand at the end of the week.
                        """
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleBlock(title: String, body: String) {
    SectionCard {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Galaxy.Gold)
        body.bullets().forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
fun LudoLeagueDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Galaxy.Navy, contentColor = Galaxy.Text) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🏆 League", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { WeeklyLudoBoard() }
            }
        }
    }
}
