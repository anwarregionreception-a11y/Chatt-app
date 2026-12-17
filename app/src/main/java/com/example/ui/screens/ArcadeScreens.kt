@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.Gift
import com.example.data.remote.VaultInfo
import com.example.data.remote.VaultPlay
import com.example.data.remote.VaultPrize
import com.example.domain.VaultRules
import com.example.ui.Sfx
import kotlin.math.roundToLong
import kotlin.random.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * Claw Machine and Basketball. Both run on the Aqua Vault records (claw01..., hoop01...): the Owner
 * sets the price and the prizes, paying and winning are checked by the same firestore.rules, and
 * the result comes from the server time of the play, so the phone cannot pick it. The animation
 * only shows that result.
 */
object Arcade {
    const val CLAW = "claw"
    const val HOOP = "hoop"
    const val WHEEL = "wheel"
    fun title(game: String) = when (game) { CLAW -> "Claw Machine"; WHEEL -> "Premium Wheel of Fortune"; else -> "Basketball" }
    fun emoji(game: String) = when (game) { CLAW -> "🧸"; WHEEL -> "🎡"; else -> "🏀" }
}

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun winPercent(v: VaultInfo): Int =
    if (v.prizes.isEmpty()) 0 else v.prizes.count { it.kind != VaultRules.NONE } * 100 / v.prizes.size

// ------------------------------------------------------------------------------------ Effects

/** Chasing bulbs round the edge of a machine. */
@Composable
private fun CabinetLights(modifier: Modifier, on: Color, off: Color) {
    val t by rememberInfiniteTransition(label = "lights").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "t"
    )
    Canvas(modifier) {
        val r = 3.dp.toPx()
        val gap = 18.dp.toPx()
        val m = 7.dp.toPx()
        val w = size.width - 2 * m
        val h = size.height - 2 * m
        val n = (2 * (w + h) / gap).toInt()
        for (i in 0 until n) {
            val d = i * gap
            val p = when {
                d < w -> Offset(m + d, m)
                d < w + h -> Offset(m + w, m + (d - w))
                d < 2 * w + h -> Offset(m + w - (d - w - h), m + h)
                else -> Offset(m, m + h - (d - 2 * w - h))
            }
            val lit = ((i - (t * n).toInt()) % 3 + 3) % 3 == 0
            drawCircle(if (lit) on else off.copy(alpha = 0.35f), if (lit) r * 1.25f else r, p)
        }
    }
}

/** Slowly twinkling stars for the background. */
@Composable
private fun Twinkles(modifier: Modifier, count: Int = 26) {
    val t by rememberInfiniteTransition(label = "stars").animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "s"
    )
    Canvas(modifier) {
        for (i in 0 until count) {
            val x = ((i * 53) % 97) / 97f * size.width
            val y = ((i * 31) % 89) / 89f * size.height
            val a = 0.15f + 0.6f * (0.5f + 0.5f * sin(t + i))
            drawCircle(Color.White.copy(alpha = a), (0.6f + (i % 3) * 0.5f).dp.toPx(), Offset(x, y))
        }
    }
}

/** A burst of coloured paper; [progress] runs from 0 to 1. */
@Composable
private fun Confetti(progress: Float, modifier: Modifier) {
    if (progress <= 0f || progress >= 1f) return
    val colors = listOf(Color(0xFFFFD76A), Color(0xFFEC407A), Color(0xFF4FC3F7), Color(0xFF66BB6A), Color(0xFFFF7043))
    Canvas(modifier) {
        for (i in 0 until 44) {
            val angle = ((i * 137.5f) % 360f) * (PI / 180.0)
            val speed = (110f + (i * 37) % 190) * density
            val x = size.width / 2 + cos(angle).toFloat() * speed * progress
            val y = size.height * 0.4f + sin(angle).toFloat() * speed * progress * 0.8f + 380f * density * progress * progress
            drawCircle(colors[i % 5].copy(alpha = 1f - progress), (2.5f + (i % 3) * 1.5f).dp.toPx(), Offset(x, y))
        }
    }
}

/** Cheering crowd along the bottom while [progress] runs from 0 to 1. */
@Composable
private fun Audience(progress: Float, modifier: Modifier) {
    if (progress <= 0f || progress >= 1f) return
    val faces = listOf("\uD83D\uDE4C", "\uD83D\uDC4F", "\uD83E\uDD73", "\uD83D\uDE0D", "\uD83D\uDC4F", "\uD83D\uDE4C", "\uD83E\uDD29")
    Box(modifier) {
        Text(
            "\uD83D\uDC4F Wah! Congratulations! \uD83D\uDC4F",
            color = Color(0xFFFFD76A), fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center)
        )
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            faces.forEachIndexed { i, f ->
                val hop = abs(sin(progress * 38f + i * 0.9f))
                Text(f, fontSize = 26.sp, modifier = Modifier.offset(y = (-18f * hop).dp))
            }
        }
    }
}

/** Every prize of the machines, floating and turning so people want to play. */
@Composable
private fun RewardsBanner(prizes: List<VaultPrize>, gifts: List<Gift>, title: String = "Win these rewards!") {
    val distinct = prizes.filter { it.kind != VaultRules.NONE }
        .distinctBy { Triple(it.kind, it.itemId, if (it.kind == VaultRules.COINS) it.amount else 0L) }
    if (distinct.isEmpty()) return
    val t by rememberInfiniteTransition(label = "rewards").animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "r"
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF241B45))
    ) {
        Box {
            Twinkles(Modifier.matchParentSize(), 18)
            Column(
                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("\u2728 $title \u2728", color = Color(0xFFFFD76A), style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    distinct.forEachIndexed { i, prize ->
                        val phase = t + i * 0.9f
                        val bob = (sin(phase) * 6f).toFloat()
                        val scale = 1f + 0.08f * sin(phase * 1.3f).toFloat()
                        Box(
                            modifier = Modifier.graphicsLayer {
                                translationY = bob * density
                                scaleX = scale; scaleY = scale
                                rotationY = (sin(phase * 0.8f) * 25f).toFloat()
                                cameraDistance = 12f * density
                            }
                        ) { PrizeChip(prize, gifts, 54.dp) }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------ Lobby

@Composable
fun ArcadeLobbyScreen(game: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val viewModel = LocalAppViewModel.current
    val vaults = rememberLive("arcade_lobby") { viewModel.vaults.observeVaults() }
    val gifts = rememberLive("arcade_lobby_gifts") { viewModel.gifts.observeShop() }.data.orEmpty()
    val shown = vaults.data.orEmpty().filter { it.enabled && it.id.startsWith(game) }.sortedBy { it.id }
    val goals = rememberLive("arcade_goals") { viewModel.adGoals.observeGoals() }.data.orEmpty()

    ListPage(title = Arcade.title(game), onBack = onBack) {
        if (vaults.error != null) item { Text(vaults.error, color = MaterialTheme.colorScheme.error) }
        if (vaults.data == null && vaults.error == null) item { LoadingBar() }
        if (vaults.data != null && shown.isEmpty()) item { Text("No machine is ready yet. The Owner will add them soon.") }
        if (shown.isNotEmpty()) item { RewardsBanner(shown.flatMap { it.prizes }, gifts) }
        item { WinnersBoard(game) }
        items(shown, key = { it.id }) { machine ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onOpen(machine.id) },
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E2438))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Arcade.emoji(game), fontSize = 28.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(machine.name, style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text("Win chance ${winPercent(machine)}%", style = MaterialTheme.typography.bodySmall, color = Color(0xFFB8C0D8))
                        }
                        Text("${priceText(machine.priceCents)} coin", color = Color(0xFFFFD76A))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        machine.prizes.filter { it.kind != VaultRules.NONE }.forEach { PrizeChip(it, gifts, 38.dp) }
                    }
                    val goalAds = goals["vault." + machine.id]?.ads ?: 0L
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onOpen(machine.id) }, modifier = Modifier.weight(1f)) {
                            Text("\u25B6 Play (${priceText(machine.priceCents)} coin)")
                        }
                        if (goalAds > 0L) {
                            OutlinedButton(onClick = { onOpen(machine.id) }, modifier = Modifier.weight(1f)) {
                                Text("\uD83D\uDCFA Free ($goalAds ad${if (goalAds > 1) "s" else ""})")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArcadeResult(won: VaultPlay, gifts: List<Gift>, onDismiss: () -> Unit) {
    val lost = won.kind == VaultRules.NONE
    val vm = LocalAppViewModel.current
    val meId = vm.currentUserId.collectAsStateWithLifecycle().value
    val meName = vm.currentUser.collectAsStateWithLifecycle().value?.name
    LaunchedEffect(won) {
        val game = listOf("hoop", "claw", "wheel").firstOrNull { won.vaultId.startsWith(it) }
        if (!lost && game != null && meId != null && meName != null) {
            vm.wins.record(meId, meName, game, prizeName(VaultPrize(won.kind, won.amount, won.itemId), gifts), 0L)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (lost) "Not this time" else "Congratulations!", color = Color(0xFFFFD76A)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                if (lost) {
                    Text("You did not win a prize. Try again!", textAlign = TextAlign.Center)
                } else {
                    val prize = VaultPrize(won.kind, won.amount, won.itemId)
                    PrizeChip(prize, gifts, 88.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(prizeName(prize, gifts), style = MaterialTheme.typography.titleMedium)
                    Text(
                        when (won.kind) {
                            VaultRules.AUTHORITY -> "Your authority went up."
                            VaultRules.GIFT -> "The gift is now in your Info."
                            else -> "This is now in your Info > Game items."
                        },
                        style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center
                    )
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("OK") } }
    )
}

/** Lets the crowd cheer for a moment before the result box covers the machine. */
@Composable
private fun DelayedResult(won: VaultPlay, gifts: List<Gift>, onDismiss: () -> Unit) {
    var show by remember(won) { mutableStateOf(won.kind == VaultRules.NONE) }
    LaunchedEffect(won) {
        if (!show) { kotlinx.coroutines.delay(2000); show = true }
    }
    if (show) ArcadeResult(won, gifts, onDismiss)
}

/** Price, coins and the buttons that every machine shares. */
@Composable
private fun rememberVaultAdPlay(machine: VaultInfo, me: String, setBusy: (Boolean) -> Unit): AdPlay? {
    val vm = LocalAppViewModel.current
    val scope = rememberCoroutineScope()
    return rememberAdPlay("vault." + machine.id, "Free play") {
        setBusy(true)
        scope.launch {
            vm.vaults.open(me, machine, "ad").onFailure { vm.showMessage(it.message ?: "Could not start") }
            setBusy(false)
        }
    }
}

@Composable
private fun PlayBar(
    machine: VaultInfo,
    coinsText: String?,
    ready: Boolean,
    busy: Boolean,
    otherPending: Boolean,
    actionLabel: String,
    onPlay: () -> Unit,
    onAction: () -> Unit,
    onPlayFree: (() -> Unit)? = null,
    freeLabel: String = "Watch a video - play free (once an hour)",
    onCollectOther: () -> Unit
) {
    if (otherPending) {
        SectionCard {
            Text("A prize from another game is still waiting for you.")
            GameButton("Collect that prize first", GoldButton, Modifier.fillMaxWidth(), enabled = !busy, height = 50.dp, fontSize = 16, textColor = Color(0xFF4A2A00), onClick = onCollectOther)
        }
        return
    }
    if (!ready) {
        GameButton(
            "\u25B6  Play - ${priceText(machine.priceCents)} coin", GreenButton,
            Modifier.fillMaxWidth(), enabled = !busy, height = 62.dp, fontSize = 24, onClick = onPlay
        )
        if (onPlayFree != null && !otherPending) {
            GameButton(
                "\uD83C\uDFAC  $freeLabel", PurpleButton, Modifier.fillMaxWidth(),
                enabled = !busy, height = 50.dp, fontSize = 15, onClick = onPlayFree
            )
        }
    } else {
        GameButton(actionLabel, GoldButton, Modifier.fillMaxWidth(), enabled = !busy, height = 62.dp, fontSize = 24, textColor = Color(0xFF4A2A00), onClick = onAction)
    }
    InfoPills(winPercent(machine), coinsText)
}

// ------------------------------------------------------------------------------------ Claw

// ------------------------------------------------------------------------------------ Claw controls

@Composable
private fun ClawPrizeStrip(prizes: List<VaultPrize>, gifts: List<Gift>) {
    val distinct = prizes.filter { it.kind != VaultRules.NONE }
        .distinctBy { Triple(it.kind, it.itemId, if (it.kind == VaultRules.COINS) it.amount else 0L) }
    if (distinct.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2B1B7A), Color(0xFF1A1050))))
            .border(2.dp, Color(0x886C4DFF), RoundedCornerShape(22.dp))
            .horizontalScroll(rememberScrollState()).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) { distinct.forEach { PrizeChip(it, gifts, 54.dp) } }
}

/** Joystick, the big Grab button and Play / Free play, like a real machine's panel. */
@Composable
private fun ClawDeck(
    machine: VaultInfo,
    coinsText: String?,
    ready: Boolean,
    busy: Boolean,
    otherPending: Boolean,
    onStick: (Float) -> Unit,
    freeLabel: String,
    onPlayFree: (() -> Unit)?,
    onPlay: () -> Unit,
    onAction: () -> Unit,
    onCollectOther: () -> Unit
) {
    if (otherPending) {
        SectionCard {
            Text("A prize from another game is still waiting for you.")
            GameButton("Collect that prize first", GoldButton, Modifier.fillMaxWidth(), enabled = !busy, height = 50.dp, fontSize = 16, textColor = Color(0xFF4A2A00), onClick = onCollectOther)
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF3B1FA8), Color(0xFF1B0F5E))))
                .border(2.dp, Color(0x886C4DFF), RoundedCornerShape(26.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Joystick(enabled = ready && !busy, onStick = onStick)
                GameButton(
                    "GRAB", GoldButton, Modifier.weight(1f), enabled = ready && !busy, height = 84.dp,
                    fontSize = 28, textColor = Color(0xFF5A2D00), onClick = onAction
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GameButton(
                    freeLabel.ifBlank { "Free play" }, PurpleButton, Modifier.weight(1f),
                    enabled = !ready && !busy && onPlayFree != null, height = 48.dp, fontSize = 13,
                    onClick = { onPlayFree?.invoke() }
                )
                GameButton(
                    "Play - ${priceText(machine.priceCents)} Coin", GreenButton, Modifier.weight(1f),
                    enabled = !ready && !busy, height = 48.dp, fontSize = 14, onClick = onPlay
                )
            }
        }
        InfoPills(winPercent(machine), coinsText)
    }
}

private const val CAB_H = 330f
private const val RAIL_Y = 22f
private const val PRONG = 36f
private const val ITEM = 40f
private const val CLAW_HOME = 36f

private fun itemCx(i: Int, n: Int, w: Float) = w * (0.2f + 0.77f * (i + 0.5f) / n)
private fun itemCenterY(i: Int, n: Int) = CAB_H - 14f - ITEM / 2 - (if (n > 6 && i % 2 == 1) 34f else 0f)

@Composable
fun ClawScreen(id: String, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val me = viewModel.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val vaults = rememberLive("arcade_machines") { viewModel.vaults.observeVaults() }
    val machine = vaults.data.orEmpty().firstOrNull { it.id == id }
    val gifts = rememberLive("arcade_gifts") { viewModel.gifts.observeShop() }.data.orEmpty()
    val play = rememberLive(me) { viewModel.vaults.observePlay(me) }.data
    val wallet = rememberLive(me) { viewModel.account.observeWallet(me) }.data
    val scope = rememberCoroutineScope()

    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<VaultPlay?>(null) }
    val clawX = remember { Animatable(0.5f) }
    val clawY = remember { Animatable(CLAW_HOME) }
    val grab = remember { Animatable(0f) }
    val dropFall = remember { Animatable(0f) }
    var carried by remember { mutableIntStateOf(-1) }
    var released by remember { mutableIntStateOf(-1) }
    var gone by remember { mutableIntStateOf(-1) }
    var swapA by remember { mutableIntStateOf(-1) }
    var swapB by remember { mutableIntStateOf(-1) }
    val swapT = remember { Animatable(0f) }
    var releasedCx by remember { mutableFloatStateOf(0f) }
    var releasedTop by remember { mutableFloatStateOf(0f) }
    var releasedSlot by remember { mutableIntStateOf(0) }
    var widthDp by remember { mutableFloatStateOf(340f) }
    val confetti = remember { Animatable(0f) }
    var stick by remember { mutableFloatStateOf(0f) }
    val bob by rememberInfiniteTransition(label = "bob").animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "b"
    )
    LaunchedEffect(result) {
        val r = result
        if (r != null && r.kind != VaultRules.NONE) {
            Sfx.win(); Sfx.clap()
            confetti.snapTo(0f)
            confetti.animateTo(1f, tween(2400, easing = LinearEasing))
        } else if (r != null) Sfx.lose()
    }

    val ready = play != null && !play.claimed && play.vaultId == id
    val otherPending = play != null && !play.claimed && play.vaultId != id

    // the joystick moves the claw while it is held to one side
    LaunchedEffect(ready, busy) {
        if (!ready || busy) return@LaunchedEffect
        var last = 0L
        while (true) {
            val now = withFrameMillis { it }
            val dt = if (last == 0L) 16L else now - last
            last = now
            if (abs(stick) > 0.05f) clawX.snapTo((clawX.value + stick * dt * 0.00065f).coerceIn(0.2f, 0.97f))
        }
    }

    fun drop() {
        val m = machine ?: return
        if (!ready || busy || m.prizes.isEmpty()) return
        busy = true
        scope.launch {
            val pending = async { viewModel.vaults.claim(me) }
            clawY.animateTo(110f, tween(650))
            val res = pending.await()
            if (res.isFailure) {
                clawY.animateTo(CLAW_HOME, tween(500))
                busy = false
                viewModel.showMessage(res.exceptionOrNull()?.message ?: "Could not collect the prize")
                return@launch
            }
            val won = res.getOrThrow()
            val n = m.prizes.size
            var idx = VaultRules.prizeIndex(won.atMillis, n)
            val shown = m.prizes.getOrNull(idx)
            if (shown == null || shown.kind != won.kind || shown.itemId != won.itemId) {
                idx = m.prizes.indexOfFirst { it.kind == won.kind && it.itemId == won.itemId }.takeIf { it >= 0 } ?: idx.coerceIn(0, n - 1)
            }
            // The claw stays where the player put it: the prize it gets moves under the claw
            var near = 0
            for (k in 0 until n) if (abs(itemCx(k, n, widthDp) - clawX.value * widthDp) < abs(itemCx(near, n, widthDp) - clawX.value * widthDp)) near = k
            if (near != idx) {
                swapA = idx; swapB = near
                swapT.snapTo(0f)
                launch { swapT.animateTo(1f, tween(450)) }
            }
            clawY.animateTo(itemCenterY(near, n) - PRONG, tween(650))
            grab.animateTo(1f, tween(350))
            Sfx.grab()
            carried = idx
            if (won.kind != VaultRules.NONE) {
                clawY.animateTo(CLAW_HOME, tween(800))
                clawX.animateTo(0.1f, tween(700))
                grab.animateTo(0f, tween(300))
                gone = idx
                carried = -1
            } else {
                clawY.animateTo(clawY.value - 70f, tween(500))
                releasedCx = clawX.value * widthDp
                releasedTop = clawY.value + PRONG - ITEM / 2
                releasedSlot = near
                grab.animateTo(0f, tween(250))
                carried = -1
                released = idx
                dropFall.snapTo(0f)
                dropFall.animateTo(1f, tween(450))
                released = -1
                clawY.animateTo(CLAW_HOME, tween(600))
            }
            result = won
        }
    }

    ListPage(title = machine?.name ?: Arcade.title(Arcade.CLAW), onBack = onBack) {
        if (vaults.error != null) item { Text(vaults.error, color = MaterialTheme.colorScheme.error) }
        if (vaults.data != null && (machine == null || !machine.enabled)) item { Text("This machine is closed for now.") }
        if (machine == null) return@ListPage
        item {
            val steer = ready && !busy
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth().height(CAB_H.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(4.dp, Brush.verticalGradient(listOf(Color(0xFFB388FF), Color(0xFF4FC3F7), Color(0xFF7B3CFF))), RoundedCornerShape(20.dp))
                    .pointerInput(steer) {
                        if (steer) detectTapGestures { pos ->
                            val x = (pos.x / size.width).coerceIn(0.2f, 0.97f)
                            scope.launch { clawX.snapTo(x) }
                        }
                    }
                    .pointerInput(steer) {
                        if (steer) detectHorizontalDragGestures { change, _ ->
                            val x = (change.position.x / size.width).coerceIn(0.2f, 0.97f)
                            scope.launch { clawX.snapTo(x) }
                        }
                    }
            ) {
                val w = maxWidth.value
                LaunchedEffect(w) { widthDp = w }
                ClawBackdrop(Modifier.fillMaxSize(), bob)
                Twinkles(Modifier.fillMaxSize(), 18)
                Box(
                    Modifier
                        .offset(x = 6.dp, y = (CAB_H - 64f).dp)
                        .size(width = (w * 0.17f).dp, height = 58.dp)
                        .background(Color(0x33FFFFFF), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) { Text("CHUTE", fontSize = 10.sp, color = Color.White.copy(alpha = 0.7f)) }

                val n = machine.prizes.size
                machine.prizes.forEachIndexed { i, prize ->
                    Box(
                        Modifier.offset {
                            val cx: Float
                            val top: Float
                            when {
                                gone == i -> { cx = -2000f; top = -2000f }
                                carried == i -> { cx = clawX.value * w; top = clawY.value + PRONG - ITEM / 2 }
                                released == i -> {
                                    cx = releasedCx
                                    top = mix(releasedTop, itemCenterY(releasedSlot, n) - ITEM / 2, dropFall.value)
                                }
                                else -> {
                                    val other = if (i == swapA) swapB else if (i == swapB) swapA else i
                                    val t = if (other == i) 0f else swapT.value
                                    cx = mix(itemCx(i, n, w), itemCx(other, n, w), t)
                                    top = mix(itemCenterY(i, n), itemCenterY(other, n), t) - ITEM / 2 + 2.5f * sin(bob + i)
                                }
                            }
                            IntOffset((cx - ITEM / 2).dp.roundToPx(), top.dp.roundToPx())
                        }
                    ) { PrizeChip(prize, gifts, ITEM.dp) }
                }

                ClawGear(Modifier.fillMaxSize(), RAIL_Y, PRONG, { clawX.value }, { clawY.value }, { grab.value })
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.linearGradient(listOf(Color(0x22FFFFFF), Color.Transparent, Color.Transparent, Color(0x11FFFFFF)))
                    )
                )
                CabinetLights(Modifier.fillMaxSize(), Color(0xFFFFD76A), Color(0xFF7B3CFF))
                Confetti(confetti.value, Modifier.fillMaxSize())
                Audience(confetti.value, Modifier.fillMaxSize())
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0x99200F66))
                    .border(1.dp, Color(0x886C4DFF), RoundedCornerShape(22.dp)).padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("\u2139\uFE0F ", fontSize = 14.sp)
                Text(
                    if (ready) "Move the claw and grab your prize!" else "Press Play, then guide the claw over a prize.",
                    color = Color.White, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                )
            }
        }
        item { ClawPrizeStrip(machine.prizes, gifts) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val adPlay = rememberVaultAdPlay(machine, me) { busy = it }
                ClawDeck(
                    machine = machine,
                    coinsText = wallet?.let { "${it.coins}.${"%02d".format(it.cents)}" },
                    ready = ready, busy = busy, otherPending = otherPending,
                    onStick = { stick = it },
                    freeLabel = adPlay?.label ?: "",
                    onPlayFree = adPlay?.run,
                    onPlay = {
                        busy = true
                        scope.launch {
                            viewModel.vaults.open(me, machine, VaultRules.COINS)
                                .onFailure { viewModel.showMessage(it.message ?: "Could not start") }
                            busy = false
                        }
                    },
                    onAction = { drop() },
                    onCollectOther = {
                        busy = true
                        scope.launch {
                            viewModel.vaults.claim(me)
                                .onSuccess { result = it }
                                .onFailure { viewModel.showMessage(it.message ?: "Could not collect") }
                            if (result == null) busy = false
                        }
                    }
                )
            }
        }
    }

    result?.let { won ->
        DelayedResult(won, gifts) {
            result = null
            gone = -1
            swapA = -1; swapB = -1
            busy = false
            scope.launch { clawX.animateTo(0.5f, tween(400)) }
        }
    }
}

// ------------------------------------------------------------------------------------ Basketball

private const val HOOP_H = 380f
private const val HOOP_Y = 130f
private const val RIM = 46f
private const val BALL = 52f

@Composable
fun HoopScreen(id: String, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val me = viewModel.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val vaults = rememberLive("arcade_machines") { viewModel.vaults.observeVaults() }
    val machine = vaults.data.orEmpty().firstOrNull { it.id == id }
    val gifts = rememberLive("arcade_gifts") { viewModel.gifts.observeShop() }.data.orEmpty()
    val play = rememberLive(me) { viewModel.vaults.observePlay(me) }.data
    val wallet = rememberLive(me) { viewModel.account.observeWallet(me) }.data
    val scope = rememberCoroutineScope()
    val adGate = rememberAdGate(strict = true)

    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<VaultPlay?>(null) }
    var flying by remember { mutableStateOf(false) }
    var ballCx by remember { mutableFloatStateOf(0f) }
    var ballCy by remember { mutableFloatStateOf(0f) }
    var ballScale by remember { mutableFloatStateOf(1f) }
    var ballRot by remember { mutableFloatStateOf(0f) }
    var widthDp by remember { mutableFloatStateOf(340f) }
    val confetti = remember { Animatable(0f) }
    val cheer = remember { Animatable(0f) }
    val netSway = remember { Animatable(0f) }
    val idle by rememberInfiniteTransition(label = "idle").animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "i"
    )
    LaunchedEffect(result) {
        val r = result
        if (r != null && r.kind != VaultRules.NONE) {
            Sfx.clap()
            confetti.snapTo(0f)
            confetti.animateTo(1f, tween(2400, easing = LinearEasing))
        } else if (r != null) { Sfx.thud(); Sfx.lose() }
    }

    val ready = play != null && !play.claimed && play.vaultId == id
    val otherPending = play != null && !play.claimed && play.vaultId != id

    fun shoot(dx: Float) {
        if (!ready || busy) return
        busy = true
        Sfx.click()
        scope.launch {
            val pending = async { viewModel.vaults.claim(me) }
            val hx = widthDp / 2f
            val sx = hx
            val sy = HOOP_H - 60f
            val ax = hx + (dx / 6f).coerceIn(-40f, 40f)
            val ay = HOOP_Y - 80f
            flying = true
            ballCx = sx; ballCy = sy; ballScale = 1f
            animate(0f, 1f, animationSpec = tween(650, easing = LinearEasing)) { p, _ ->
                val e = 1f - (1f - p) * (1f - p)
                ballCx = mix(sx, ax, p); ballCy = mix(sy, ay, e)
                ballScale = 1f - 0.35f * e; ballRot = 200f * p
            }
            val res = pending.await()
            if (res.isFailure) {
                animate(0f, 1f, animationSpec = tween(450, easing = LinearEasing)) { p, _ ->
                    ballCy = mix(ay, HOOP_H + 30f, p * p)
                }
                flying = false
                busy = false
                viewModel.showMessage(res.exceptionOrNull()?.message ?: "Could not collect the prize")
                return@launch
            }
            val won = res.getOrThrow()
            if (won.kind != VaultRules.NONE) {
                animate(0f, 1f, animationSpec = tween(450, easing = LinearEasing)) { p, _ ->
                    ballCx = mix(ax, hx, p); ballCy = mix(ay, HOOP_Y, p * p)
                    ballScale = 0.65f - 0.05f * p; ballRot = 200f + 120f * p
                }
                Sfx.swish()
                launch { cheer.snapTo(0f); cheer.animateTo(1f, tween(3600, easing = LinearEasing)) }
                launch { netSway.snapTo(0f); netSway.animateTo(1f, tween(1100, easing = LinearEasing)) }
                animate(0f, 1f, animationSpec = tween(520, easing = LinearEasing)) { p, _ ->
                    ballCx = hx; ballCy = mix(HOOP_Y, HOOP_H + 20f, p * p)
                }
            } else {
                val side = when {
                    dx > 8f -> 1f
                    dx < -8f -> -1f
                    won.atMillis % 2L == 0L -> 1f
                    else -> -1f
                }
                val tx = hx + side * RIM
                val ty = HOOP_Y - 6f
                animate(0f, 1f, animationSpec = tween(450, easing = LinearEasing)) { p, _ ->
                    ballCx = mix(ax, tx, p); ballCy = mix(ay, ty, p * p)
                    ballScale = 0.65f - 0.05f * p; ballRot = 200f + 100f * p
                }
                animate(0f, 1f, animationSpec = tween(700, easing = LinearEasing)) { p, _ ->
                    ballCx = tx + side * 110f * p
                    ballCy = ty - 60f * 4f * p * (1f - p) + (HOOP_H + 30f - ty) * p * p
                    ballRot = 300f + 260f * p
                }
            }
            result = won
        }
    }

    ListPage(title = machine?.name ?: Arcade.title(Arcade.HOOP), onBack = onBack) {
        if (vaults.error != null) item { Text(vaults.error, color = MaterialTheme.colorScheme.error) }
        if (vaults.data != null && (machine == null || !machine.enabled)) item { Text("This game is closed for now.") }
        if (machine == null) return@ListPage
        item {
            val steer = ready && !busy
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth().height(HOOP_H.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(3.dp, Brush.horizontalGradient(listOf(Color(0xFFFFD76A), Color(0xFFFF7043), Color(0xFFB388FF), Color(0xFF4FC3F7))), RoundedCornerShape(20.dp))
                    .pointerInput(steer) {
                        if (steer) {
                            var total = Offset.Zero
                            detectDragGestures(
                                onDragStart = { total = Offset.Zero },
                                onDragEnd = { if (total.y < -60f) shoot(total.x / density) },
                                onDragCancel = {}
                            ) { _, drag -> total += drag }
                        }
                    }
            ) {
                val w = maxWidth.value
                LaunchedEffect(w) { widthDp = w }
                val hx = w / 2f
                val swayNow = run { val p = netSway.value; if (p <= 0f || p >= 1f) 0f else sin(p * 38f) * (1f - p) }
                HoopArena(Modifier.fillMaxSize(), idle, cheer.value, hx, HOOP_Y, 84f)
                HoopLayer(Modifier.fillMaxSize(), hx, HOOP_Y, RIM, 0f, front = false)
                Box(
                    Modifier
                        .offset {
                            val cx = if (flying) ballCx else hx
                            val cy = if (flying) ballCy else HOOP_H - 60f - 10f * abs(sin(idle))
                            IntOffset((cx - BALL / 2).dp.roundToPx(), (cy - BALL / 2).dp.roundToPx())
                        }
                        .size(BALL.dp)
                        .graphicsLayer {
                            val sc = if (flying) ballScale else 1f
                            scaleX = sc; scaleY = sc
                        },
                    contentAlignment = Alignment.Center
                ) { Ball3D(BALL.dp, if (flying) ballRot else 0f) }
                HoopLayer(Modifier.fillMaxSize(), hx, HOOP_Y, RIM, swayNow, front = true)
                val c = cheer.value
                if (c > 0f && c < 0.85f) {
                    val pop = 1f + 0.12f * sin(c * 30f)
                    Text(
                        "\uD83C\uDF89 SCORE! \uD83C\uDF89", color = Color(0xFFFFD76A), fontSize = 30.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                        style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xFF7B1FA2), Offset(0f, 4f), 8f)),
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 150.dp).graphicsLayer { scaleX = pop; scaleY = pop }
                    )
                }
                Confetti(confetti.value, Modifier.fillMaxSize())
                if (!flying) {
                    Text(
                        if (ready) "\u2B06 Swipe up to shoot" else "Press Play first",
                        color = Color.White.copy(alpha = if (ready) 0.55f + 0.45f * sin(idle * 2f) else 0.8f), fontSize = 14.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
                    )
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val adPlay = rememberVaultAdPlay(machine, me) { busy = it }
                PlayBar(
                    machine = machine,
                    coinsText = wallet?.let { "${it.coins}.${"%02d".format(it.cents)}" },
                    ready = ready, busy = busy, otherPending = otherPending,
                    actionLabel = "Shoot",
                    onPlay = {
                        busy = true
                        scope.launch {
                            viewModel.vaults.open(me, machine, VaultRules.COINS)
                                .onFailure { viewModel.showMessage(it.message ?: "Could not start") }
                            busy = false
                        }
                    },
                    onAction = { shoot(0f) },
                    freeLabel = adPlay?.label ?: "",
                    onPlayFree = adPlay?.run,
                    onCollectOther = {
                        busy = true
                        scope.launch {
                            viewModel.vaults.claim(me)
                                .onSuccess { result = it }
                                .onFailure { viewModel.showMessage(it.message ?: "Could not collect") }
                            if (result == null) busy = false
                        }
                    }
                )
                RewardsBanner(machine.prizes, gifts, "Prizes you can win")
            }
        }
    }

    result?.let { won ->
        DelayedResult(won, gifts) {
            result = null
            flying = false
            busy = false
        }
    }
}


// ------------------------------------------------------------------------------------ Premium wheel

private val WHEEL_COLORS = listOf(
    Color(0xFF5A0F2E), Color(0xFFC9A227), Color(0xFF0B3D2E), Color(0xFFE8D48B),
    Color(0xFF2B0A4A), Color(0xFFB8860B), Color(0xFF12122A), Color(0xFFF5E6A8)
)

/** The Premium Wheel of Fortune. Price and prizes come from the Owner's records (wheel01...). */
@Composable
fun WheelScreen(id: String, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val me = viewModel.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val vaults = rememberLive("arcade_machines") { viewModel.vaults.observeVaults() }
    val machine = vaults.data.orEmpty().firstOrNull { it.id == id }
    val gifts = rememberLive("arcade_gifts") { viewModel.gifts.observeShop() }.data.orEmpty()
    val play = rememberLive(me) { viewModel.vaults.observePlay(me) }.data
    val wallet = rememberLive(me) { viewModel.account.observeWallet(me) }.data
    val scope = rememberCoroutineScope()
    val adGate = rememberAdGate(strict = true)

    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<VaultPlay?>(null) }
    val rotation = remember { Animatable(0f) }
    val confetti = remember { Animatable(0f) }
    val glow by rememberInfiniteTransition(label = "glow").animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "g"
    )
    LaunchedEffect(result) {
        val r = result
        if (r != null && r.kind != VaultRules.NONE) {
            Sfx.win(); Sfx.clap()
            confetti.snapTo(0f)
            confetti.animateTo(1f, tween(2400, easing = LinearEasing))
        } else if (r != null) Sfx.lose()
    }
    val ready = play != null && !play.claimed && play.vaultId == id
    val otherPending = play != null && !play.claimed && play.vaultId != id

    fun spin() {
        val m = machine ?: return
        if (!ready || busy || m.prizes.isEmpty()) return
        busy = true
        Sfx.click()
        scope.launch {
            val pending = async { viewModel.vaults.claim(me) }
            rotation.animateTo(rotation.value + 360f, tween(700, easing = LinearEasing))
            val res = pending.await()
            if (res.isFailure) {
                busy = false
                viewModel.showMessage(res.exceptionOrNull()?.message ?: "Could not collect the prize")
                return@launch
            }
            val won = res.getOrThrow()
            val n = m.prizes.size
            var idx = VaultRules.prizeIndex(won.atMillis, n)
            val shown = m.prizes.getOrNull(idx)
            if (shown == null || shown.kind != won.kind || shown.itemId != won.itemId) {
                idx = m.prizes.indexOfFirst { it.kind == won.kind && it.itemId == won.itemId }.takeIf { it >= 0 } ?: idx.coerceIn(0, n - 1)
            }
            val slice = 360f / n
            val wobble = (Random.nextFloat() - 0.5f) * slice * 0.6f
            val target = kotlin.math.ceil(rotation.value / 360f) * 360f + 6 * 360f - (idx + 0.5f) * slice + wobble
            rotation.animateTo(target, tween(5200, easing = FastOutSlowInEasing))
            result = won
        }
    }

    ListPage(title = machine?.name ?: Arcade.title(Arcade.WHEEL), onBack = onBack) {
        if (vaults.error != null) item { Text(vaults.error, color = MaterialTheme.colorScheme.error) }
        if (vaults.data != null && (machine == null || !machine.enabled)) item { Text("This wheel is closed for now.") }
        if (machine == null) return@ListPage
        item {
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF1A0B2E), Color(0xFF0A0614), Color(0xFF2B1240))))
                    .border(3.dp, Brush.horizontalGradient(listOf(Color(0xFFFFE08A), Color(0xFFB8860B), Color(0xFFFFE08A))), RoundedCornerShape(24.dp))
                    .padding(vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Twinkles(Modifier.matchParentSize(), 40)
                val side = (maxWidth - 36.dp).coerceAtMost(340.dp)
                val n = machine.prizes.size.coerceAtLeast(1)
                Box(Modifier.size(side + 22.dp), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.size(side).align(Alignment.BottomCenter).graphicsLayer { rotationZ = rotation.value }) {
                        Canvas(Modifier.fillMaxSize()) {
                            val r = size.minDimension / 2
                            val c = Offset(r, r)
                            val slice = 360f / n
                            for (i in 0 until n) {
                                drawArc(
                                    WHEEL_COLORS[i % WHEEL_COLORS.size], -90f + i * slice, slice, true,
                                    Offset(c.x - r * 0.93f, c.y - r * 0.93f), Size(r * 1.86f, r * 1.86f)
                                )
                                val a = (-90f + i * slice) * (PI / 180.0)
                                drawLine(
                                    Color(0xFFFFE08A), c,
                                    Offset(c.x + cos(a).toFloat() * r * 0.93f, c.y + sin(a).toFloat() * r * 0.93f), 2.dp.toPx()
                                )
                            }
                            // Gold rim with studs
                            drawCircle(Brush.sweepGradient(listOf(Color(0xFFFFE08A), Color(0xFFB8860B), Color(0xFFFFE08A), Color(0xFFB8860B), Color(0xFFFFE08A))), r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.14f))
                            val studs = 24
                            for (k in 0 until studs) {
                                val a = k * 2 * PI / studs
                                val lit = (k + (glow * 3).toInt()) % 2 == 0
                                drawCircle(
                                    if (lit) Color.White else Color(0xFFFFD76A),
                                    r * 0.028f,
                                    Offset(c.x + cos(a).toFloat() * r * 0.93f, c.y + sin(a).toFloat() * r * 0.93f)
                                )
                            }
                        }
                        // Prizes on their slices
                        machine.prizes.forEachIndexed { i, prize ->
                            val a = ((i + 0.5f) * 360f / n - 90f) * (PI / 180.0)
                            val rr = side.value / 2f
                            val chip = (rr * 0.36f).coerceAtMost(54f)
                            val dist = rr * 0.62f
                            Box(
                                Modifier
                                    .offset {
                                        IntOffset(
                                            (rr + cos(a).toFloat() * dist - chip / 2).dp.roundToPx(),
                                            (rr + sin(a).toFloat() * dist - chip / 2).dp.roundToPx()
                                        )
                                    }
                                    .size(chip.dp)
                                    .graphicsLayer { rotationZ = (i + 0.5f) * 360f / n }
                            ) { PrizeChip(prize, gifts, chip.dp) }
                        }
                        // Jewel hub
                        Box(
                            Modifier.align(Alignment.Center).size(side * 0.17f)
                                .background(Brush.radialGradient(listOf(Color(0xFFFFF3C4), Color(0xFFB8860B))), androidx.compose.foundation.shape.CircleShape)
                                .border(3.dp, Color(0xFF5A3A00), androidx.compose.foundation.shape.CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text("\uD83D\uDC8E", fontSize = 18.sp) }
                    }
                    // Pointer
                    Canvas(Modifier.size(34.dp, 40.dp).align(Alignment.TopCenter)) {
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(size.width / 2, size.height); lineTo(0f, 0f); lineTo(size.width, 0f); close()
                        }
                        drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFD32F2F))))
                    }
                }
                Confetti(confetti.value, Modifier.matchParentSize())
                Audience(confetti.value, Modifier.matchParentSize())
            }
        }
        item {
            Text(
                "Pay the price, then spin. Whatever the pointer stops on is yours.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val adPlay = rememberVaultAdPlay(machine, me) { busy = it }
                PlayBar(
                    machine = machine,
                    coinsText = wallet?.let { "${it.coins}.${"%02d".format(it.cents)}" },
                    ready = ready, busy = busy, otherPending = otherPending,
                    actionLabel = "SPIN the wheel",
                    onPlay = {
                        busy = true
                        scope.launch {
                            viewModel.vaults.open(me, machine, VaultRules.COINS)
                                .onFailure { viewModel.showMessage(it.message ?: "Could not start") }
                            busy = false
                        }
                    },
                    onAction = { spin() },
                    freeLabel = adPlay?.label ?: "",
                    onPlayFree = adPlay?.run,
                    onCollectOther = {
                        busy = true
                        scope.launch {
                            viewModel.vaults.claim(me)
                                .onSuccess { result = it }
                                .onFailure { viewModel.showMessage(it.message ?: "Could not collect") }
                            if (result == null) busy = false
                        }
                    }
                )
            }
        }
    }

    result?.let { won ->
        DelayedResult(won, gifts) {
            result = null
            busy = false
        }
    }
}

// ------------------------------------------------------------------------------------ Owner

/** Owner panel: the machines of one game. Name, price, on/off and up to ten entries (gifts and plush toys). */
@Composable
fun ArcadeAdmin(game: String) {
    val viewModel = LocalAppViewModel.current
    val live = rememberLive("admin_arcade_$game") { viewModel.vaults.observeVaults() }
    val byId = live.data.orEmpty().associateBy { it.id }
    val gifts = rememberLive("admin_arcade_gifts_$game") { viewModel.gifts.observeShop() }.data.orEmpty()
    var openSlot by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard {
            Text(Arcade.title(game), style = MaterialTheme.typography.titleMedium)
            Text(
                "There are ${VaultRules.ARCADE_SLOTS} machines. For each one set the name, the price and up to ${VaultRules.ARCADE_PRIZES} entries. " +
                    "A player wins what one random entry holds. Add \"Nothing (plush toy)\" entries to make losing possible: " +
                    "for example 6 gifts and 4 plush toys give a 60% win chance.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (live.error != null) Text(live.error, color = MaterialTheme.colorScheme.error)
        for (number in 1..VaultRules.ARCADE_SLOTS) {
            val id = VaultRules.arcadeId(game, number)
            ArcadeSlot(
                game = game, id = id, number = number, machine = byId[id], gifts = gifts,
                expanded = openSlot == id, onToggle = { openSlot = if (openSlot == id) null else id }
            )
        }
    }
}

@Composable
private fun ArcadeSlot(
    game: String, id: String, number: Int, machine: VaultInfo?, gifts: List<Gift>,
    expanded: Boolean, onToggle: () -> Unit
) {
    val viewModel = LocalAppViewModel.current
    var name by remember(machine?.name) { mutableStateOf(machine?.name ?: "${Arcade.title(game)} $number") }
    var price by remember(machine?.priceCents) { mutableStateOf(machine?.let { priceText(it.priceCents) } ?: "1.00") }
    var enabled by remember(machine?.enabled) { mutableStateOf(machine?.enabled ?: false) }
    var prizes by remember(machine?.prizes) { mutableStateOf(machine?.prizes.orEmpty()) }
    var picking by remember { mutableStateOf<Int?>(null) }

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onToggle() },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(Arcade.emoji(game), fontSize = 26.sp)
            Column(modifier = Modifier.weight(1f)) {
                Text("${Arcade.title(game)} $number", style = MaterialTheme.typography.titleSmall)
                Text(
                    when {
                        machine == null -> "Not ready yet"
                        machine.enabled -> "${machine.name} • ${priceText(machine.priceCents)} coin • on"
                        else -> "${machine.name} • off"
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(if (expanded) "▲" else "▼")
        }
        if (expanded) {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(30) }, label = { Text("Name") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = price, onValueChange = { price = it.filter { c -> c.isDigit() || c == '.' }.take(8) },
                label = { Text("Price per play (coins, e.g. 3.99)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            val real = prizes.count { it.kind != VaultRules.NONE }
            Text(
                "Entries (at most ${VaultRules.ARCADE_PRIZES}). Win chance: " +
                    (if (prizes.isEmpty()) "0" else (real * 100 / prizes.size).toString()) + "%",
                style = MaterialTheme.typography.labelLarge
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (index in 0 until VaultRules.ARCADE_PRIZES) {
                    val prize = prizes.getOrNull(index)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (prize != null) PrizeChip(prize, gifts, 52.dp)
                        else OutlinedButton(onClick = { picking = index }, modifier = Modifier.size(52.dp), contentPadding = PaddingValues(0.dp)) {
                            Text("+")
                        }
                        if (prize != null) {
                            Row {
                                TextButton(onClick = { picking = index }, contentPadding = PaddingValues(4.dp)) { Text("Change") }
                                TextButton(
                                    onClick = { prizes = prizes.filterIndexed { i, _ -> i != index } },
                                    contentPadding = PaddingValues(4.dp)
                                ) { Text("X") }
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (enabled) "On (users can see it)" else "Off", modifier = Modifier.weight(1f))
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            Button(
                onClick = {
                    val cents = ((price.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                    if (enabled && real == 0) {
                        viewModel.showMessage("Add at least one real prize to turn it on")
                    } else {
                        viewModel.runAction("Saved") {
                            viewModel.vaults.saveVault(
                                id, name, cents, 0L, 0L, enabled, prizes, null, VaultRules.ARCADE_PRIZES
                            )
                        }
                    }
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save") }
            if (machine != null) {
                OutlinedButton(onClick = {
                    viewModel.runAction("Removed") { viewModel.vaults.deleteVault(id) }
                }, modifier = Modifier.fillMaxWidth()) { Text("Remove this machine") }
            }
        }
    }

    picking?.let { index ->
        PrizePicker(
            gifts = gifts,
            onDismiss = { picking = null },
            allowNone = true,
            onPick = { prize ->
                prizes = if (index < prizes.size) prizes.mapIndexed { i, old -> if (i == index) prize else old }
                else (prizes + prize).take(VaultRules.ARCADE_PRIZES)
                picking = null
            }
        )
    }
}
