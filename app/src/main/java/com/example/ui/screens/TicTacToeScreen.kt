package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.UserEntity
import com.example.data.remote.CloudTttService
import com.example.data.remote.TttGame
import com.example.data.remote.TttSeat
import com.example.data.remote.TttStats
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val XColor = Color(0xFF4FC3F7)
private val OColor = Color(0xFFFFB74D)

/** Tic-Tac-Toe against a random player, for fun or for coins. */
@Composable
fun TicTacToeScreen(currentUser: UserEntity, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val me = viewModel.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val seat = rememberLive(me) { viewModel.ttt.observeSeat(me) }
    val stats = rememberLive(me) { viewModel.ttt.observeStats(me) }.data ?: TttStats()
    val mySeat = seat.data?.value
    var robot by remember { mutableStateOf(false) }
    var earn by remember { mutableStateOf(false) }

    ListPage(title = "Tic-Tac-Toe", onBack = onBack) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Wins ${stats.wins}   Draws ${stats.draws}   Losses ${stats.losses}",
                    style = MaterialTheme.typography.titleSmall
                )
                seat.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                when {
                    me.isEmpty() || (seat.data == null && seat.error == null) -> LoadingBar()
                    mySeat == null && robot -> RobotGame { robot = false }
                    mySeat == null && earn -> EarnGame(me) { earn = false }
                    mySeat == null -> Lobby(currentUser, me) { earn = true }
                    mySeat.game.isEmpty() -> Searching(currentUser, me, mySeat)
                    else -> GameView(currentUser, me, mySeat)
                }
            }
        }
    }
}

/** Spinning, bobbing coins that make the game look worth playing. */
@Composable
private fun CoinsBanner() {
    val t by androidx.compose.animation.core.rememberInfiniteTransition(label = "ttt").animateFloat(
        0f, (2 * Math.PI).toFloat(),
        androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(2400, easing = androidx.compose.animation.core.LinearEasing)
        ), label = "t"
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF241B45))
    ) {
        Column(
            modifier = Modifier.padding(14.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                for (i in 0 until 3) {
                    val ph = t + i * 1.4f
                    val big = i == 1
                    Box(
                        modifier = Modifier.graphicsLayer {
                            translationY = (kotlin.math.sin(ph) * 8f).toFloat() * density
                            rotationY = ph * 57.2958f
                            cameraDistance = 12f * density
                            val sc = 1f + 0.08f * kotlin.math.sin(ph * 1.5f).toFloat()
                            scaleX = sc; scaleY = sc
                        }
                    ) { GalaxyPic("gz_coins", if (big) 86.dp else 60.dp) }
                }
            }
            Text("\u2728 Win coins at Tic-Tac-Toe \u2728", color = Color(0xFFFFD76A), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Lobby(currentUser: UserEntity, me: String, onEarn: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val scope = rememberCoroutineScope()
    val adGate = rememberAdGate()
    var choice by remember { mutableStateOf("") } // "", "coin" or "free"
    var stake by remember { mutableLongStateOf(CloudTttService.STAKES.first()) }
    var busy by remember { mutableStateOf(false) }

    fun enter(mode: String) {
        busy = true
        scope.launch {
            viewModel.ttt.enter(me, currentUser.name, mode, stake)
                .onFailure { viewModel.showMessage(it.message ?: "Could not start") }
            busy = false
        }
    }

    CoinsBanner()
    Spacer(Modifier.height(8.dp))
    when (choice) {
        "coin" -> {
            SectionCard {
                Text("\uD83E\uDE99 Play with coins", fontWeight = FontWeight.Bold)
                Text("Each player puts the same coins in. The winner takes all. A draw gives the coins back.", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CloudTttService.STAKES.forEach { s ->
                        FilterChip(stake == s, { stake = s }, label = { Text("$s") })
                    }
                }
                Text("Your coins: ${coinText(currentUser.walletCoins)}", style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    if (currentUser.walletCoins < stake) viewModel.showMessage("You need $stake coins for this game")
                    else enter("coin")
                },
                enabled = !busy, modifier = Modifier.fillMaxWidth()
            ) {
                if (busy) LoadingSpinner(Modifier.size(20.dp), MaterialTheme.colorScheme.onPrimary) else Text("Find an opponent")
            }
            OutlinedButton(onClick = { choice = "" }, modifier = Modifier.fillMaxWidth()) { Text("Back") }
        }
        "free" -> {
            SectionCard {
                Text("\uD83D\uDCFA Play free", fontWeight = FontWeight.Bold)
                Text(
                    "A video ad plays before every new game, win or lose. Nothing to lose here.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(onClick = onEarn, modifier = Modifier.fillMaxWidth()) { Text("\uD83D\uDCFA Watch ad, win and earn (vs robot)") }
            OutlinedButton(
                onClick = {
                    busy = true
                    adGate({ busy = false; enter("free") }) { busy = false; enter("free") }
                },
                enabled = !busy, modifier = Modifier.fillMaxWidth()
            ) {
                if (busy) LoadingSpinner(Modifier.size(20.dp)) else Text("Find a player (just for fun)")
            }
            OutlinedButton(onClick = { choice = "" }, modifier = Modifier.fillMaxWidth()) { Text("Back") }
        }
        else -> {
            Text("How do you want to play?", fontWeight = FontWeight.Bold)
            Button(onClick = { choice = "coin" }, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                Text("\uD83E\uDE99 Play with coins", style = MaterialTheme.typography.titleMedium)
            }
            Button(
                onClick = { choice = "free" }, modifier = Modifier.fillMaxWidth().height(54.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E9E5B))
            ) { Text("\uD83D\uDCFA Play free", style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(4.dp))
            WinnersBoard("ttt")
        }
    }
}

@Composable
private fun Searching(currentUser: UserEntity, me: String, seat: TttSeat) {
    val viewModel = LocalAppViewModel.current
    val scope = rememberCoroutineScope()
    // While waiting: look for a waiting player every few seconds and keep my seat fresh.
    LaunchedEffect(seat.mode, seat.stake) {
        while (true) {
            viewModel.ttt.search(me, currentUser.name, seat.mode, seat.stake)
            delay(4000)
        }
    }
    SectionCard {
        Text("Looking for an opponent…", fontWeight = FontWeight.Bold)
        LoadingBar()
        Text(
            if (seat.mode == "coin") "With coins: ${seat.stake} each" else "Just for fun",
            style = MaterialTheme.typography.bodySmall
        )
    }
    OutlinedButton(
        onClick = { scope.launch { viewModel.ttt.leave(me).onFailure { viewModel.showMessage(it.message ?: "") } } },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Cancel") }
}

@Composable
private fun GameView(currentUser: UserEntity, me: String, seat: TttSeat) {
    val viewModel = LocalAppViewModel.current
    val adGate = rememberAdGate()
    val scope = rememberCoroutineScope()
    val live = rememberLive(seat.game) { viewModel.ttt.observeGame(seat.game) }
    val g = live.data?.value
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var working by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }

    fun run(block: suspend () -> Result<Unit>) {
        if (working) return
        working = true
        scope.launch {
            block().onFailure { viewModel.showMessage(it.message ?: "Failed") }
            working = false
        }
    }

    if (g == null) {
        if (live.data == null && live.error == null) LoadingBar()
        live.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (live.data != null) {
            Text("This game is not available any more.")
            Button(onClick = { scope.launch { viewModel.ttt.leave(me) } }) { Text("Back") }
        }
        return
    }

    // Automatic steps: pay my stake, collect my result, follow a rematch, cancel a game nobody paid for.
    LaunchedEffect(g.id, g.status, g.paid(me)) {
        if (g.status == "play" && g.mode == "coin" && !g.paid(me)) {
            viewModel.ttt.pay(me, g).onFailure { viewModel.showMessage(it.message ?: "Could not pay your stake") }
        }
    }
    LaunchedEffect(g.id, g.status, g.claimed(me)) {
        if (g.status == "done" && !g.claimed(me)) {
            viewModel.ttt.settle(me, g).onFailure { viewModel.showMessage(it.message ?: "Could not save the result") }
                .onSuccess {
                    if (g.mode == "coin" && g.winner == me && g.bothPaid) {
                        viewModel.wins.record(me, currentUser.name, "ttt", "${2 * g.stake} coins", 2 * g.stake * 100L)
                    }
                }
        }
    }
    LaunchedEffect(g.id, g.next) {
        if (g.next.isNotEmpty()) viewModel.ttt.followNext(me, currentUser.name, g)
    }
    LaunchedEffect(g.id, g.status, g.bothPaid) {
        if (g.status == "play" && !g.bothPaid) {
            delay(65_000)
            viewModel.ttt.cancelStale(g)
        }
    }

    val myMark = g.mark(me)
    val opponent = g.opponentName(me).ifBlank { "Opponent" }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("You ($myMark)", fontWeight = FontWeight.Bold, color = if (myMark == "X") XColor else OColor, modifier = Modifier.weight(1f))
            Text("$opponent (${if (myMark == "X") "O" else "X"})", fontWeight = FontWeight.Bold, color = if (myMark == "X") OColor else XColor)
        }
        Text(if (g.mode == "coin") "Playing for ${g.stake} coins each" else "Just for fun", style = MaterialTheme.typography.bodySmall)
    }

    val myTurn = g.status == "play" && g.bothPaid && g.turn == me
    Board(g.board, enabled = myTurn && !working) { index -> run { viewModel.ttt.move(me, g, index) } }

    val waited = if (g.turnAt > 0L) (now - g.turnAt) / 1000 else 0L
    val result: String = when {
        g.status == "done" && g.winner == "cancel" -> "The game was cancelled. Your coins are returned."
        g.status == "done" && g.winner == me -> if (g.mode == "coin") "You won ${2 * g.stake} coins!" else "You won!"
        g.status == "done" && g.winner == "draw" -> if (g.mode == "coin") "Draw. Your ${g.stake} coins are returned." else "Draw."
        g.status == "done" -> if (g.mode == "coin") "You lost ${g.stake} coins." else "You lost."
        !g.bothPaid -> if (g.paid(me)) "Waiting for $opponent to pay…" else "Paying your ${g.stake} coins…"
        myTurn -> "Your turn"
        else -> "Waiting for $opponent… (${(60 - waited).coerceAtLeast(0)} s)"
    }
    Text(result, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

    if (g.status == "play") {
        if (g.bothPaid && g.turn != me && waited > 60) {
            Button(onClick = { run { viewModel.ttt.claimTimeout(me, g) } }, modifier = Modifier.fillMaxWidth()) {
                Text("$opponent is away. Claim the win")
            }
        }
        if (g.bothPaid) {
            OutlinedButton(onClick = { run { viewModel.ttt.resign(me, g) } }, modifier = Modifier.fillMaxWidth()) { Text("Give up") }
        }
    } else {
        when {
            g.winner == "cancel" -> {}
            g.rematchBy.isEmpty() -> Button(
                onClick = {
                    if (g.mode == "free") adGate({ run { viewModel.ttt.askRematch(me, g) } }) { run { viewModel.ttt.askRematch(me, g) } }
                    else run { viewModel.ttt.askRematch(me, g) }
                }, modifier = Modifier.fillMaxWidth()
            ) { Text(if (g.mode == "free") "\uD83D\uDCFA Play again (after an ad)" else "Play again") }
            g.rematchBy == me -> Text("Waiting for $opponent to accept…")
            else -> {
                Text("$opponent wants to play again", fontWeight = FontWeight.Bold)
                Button(
                    onClick = {
                        if (g.mode == "coin" && currentUser.walletCoins < g.stake) {
                            viewModel.showMessage("You need ${g.stake} coins for this game")
                        } else if (g.mode == "free") {
                            adGate({ run { viewModel.ttt.acceptRematch(me, currentUser.name, g) } }) { run { viewModel.ttt.acceptRematch(me, currentUser.name, g) } }
                        } else run { viewModel.ttt.acceptRematch(me, currentUser.name, g) }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Accept") }
            }
        }
        OutlinedButton(
            onClick = { run { viewModel.ttt.leave(me) } },
            enabled = g.claimed(me) && !working,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Back to lobby") }
    }
}

@Composable
private fun Board(board: List<String>, enabled: Boolean, onTap: (Int) -> Unit) {
    val line = CloudTttService.LINES.firstOrNull { l ->
        board[l[0]].isNotEmpty() && board[l[0]] == board[l[1]] && board[l[1]] == board[l[2]]
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (row in 0..2) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (col in 0..2) {
                    val index = row * 3 + col
                    val mark = board[index]
                    val hot = line?.contains(index) == true
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (hot) Color(0x3328C76F) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(2.dp, if (hot) Color(0xFF28C76F) else Color(0x33FFFFFF)),
                        modifier = Modifier
                            .size(92.dp)
                            .clickable(enabled = enabled && mark.isEmpty()) { onTap(index) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                mark, fontSize = 46.sp, fontWeight = FontWeight.Black,
                                color = if (mark == "X") XColor else OColor
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun winnerOf(b: List<String>): String? =
    CloudTttService.LINES.firstOrNull { l -> b[l[0]].isNotEmpty() && b[l[0]] == b[l[1]] && b[l[1]] == b[l[2]] }?.let { b[it[0]] }

private fun minimax(b: MutableList<String>, robotTurn: Boolean, depth: Int): Int {
    when (winnerOf(b)) { "O" -> return 10 - depth; "X" -> return depth - 10 }
    if (b.none { it.isEmpty() }) return 0
    var best = if (robotTurn) -100 else 100
    for (i in 0..8) if (b[i].isEmpty()) {
        b[i] = if (robotTurn) "O" else "X"
        val score = minimax(b, !robotTurn, depth + 1)
        b[i] = ""
        best = if (robotTurn) maxOf(best, score) else minOf(best, score)
    }
    return best
}

/** The robot plays O. Level 0 plays randomly, 1 wins or blocks when it can, 2 never loses. */
private fun robotPick(board: List<String>, level: Int): Int {
    val free = (0..8).filter { board[it].isEmpty() }
    if (level == 0) return free.random()
    if (level == 1) {
        for (mark in listOf("O", "X")) {
            free.firstOrNull { i -> val t = board.toMutableList(); t[i] = mark; winnerOf(t) == mark }?.let { return it }
        }
        return free.random()
    }
    val scored = free.map { i -> val t = board.toMutableList(); t[i] = "O"; i to minimax(t, false, 1) }
    val top = scored.maxOf { it.second }
    return scored.filter { it.second == top }.random().first
}

/** A game against the phone itself: no coins, no waiting, nothing is saved. */
@Composable
private fun RobotGame(onExit: () -> Unit) {
    var level by remember { mutableIntStateOf(1) }
    val board = remember { mutableStateListOf(*Array(9) { "" }) }
    var humanStarts by remember { mutableStateOf(true) }
    var round by remember { mutableIntStateOf(0) }
    var wins by remember { mutableIntStateOf(0) }
    var draws by remember { mutableIntStateOf(0) }
    var losses by remember { mutableIntStateOf(0) }
    val winner = winnerOf(board)
    val over = winner != null || board.none { it.isEmpty() }
    val x = board.count { it == "X" }
    val o = board.count { it == "O" }
    val humanTurn = !over && ((humanStarts && x == o) || (!humanStarts && o == x + 1))
    val robotTurn = !over && !humanTurn

    LaunchedEffect(round, x, o, robotTurn) {
        if (robotTurn) {
            delay(550)
            board[robotPick(board.toList(), level)] = "O"
        }
    }
    LaunchedEffect(round, over) {
        if (over) when (winner) { "X" -> wins++; "O" -> losses++; else -> draws++ }
    }

    SectionCard {
        Text("Against the robot", fontWeight = FontWeight.Bold)
        Text("You are X. Nothing is saved and no coins are used.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Easy", "Medium", "Hard").forEachIndexed { i, name ->
                FilterChip(level == i, { level = i }, label = { Text(name) })
            }
        }
        Text("Wins $wins   Draws $draws   Losses $losses", style = MaterialTheme.typography.bodySmall)
    }
    Board(board, enabled = humanTurn) { board[it] = "X" }
    Text(
        when {
            winner == "X" -> "You won!"
            winner == "O" -> "The robot won."
            over -> "Draw."
            humanTurn -> "Your turn"
            else -> "Robot is thinking…"
        },
        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
    )
    Button(
        onClick = {
            for (i in 0..8) board[i] = ""
            humanStarts = !humanStarts
            round++
        },
        modifier = Modifier.fillMaxWidth()
    ) { Text(if (over) "Play again" else "Restart") }
    OutlinedButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) { Text("Back to lobby") }
}


private fun centsText(cents: Long) = "${cents / 100}.${"%02d".format(cents % 100)}"

/** Watch an ad before every game; every win against the robot earns 0.20 coin, a loss costs nothing. */
@Composable
private fun EarnGame(me: String, onExit: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) {
        var c = context
        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        c as? android.app.Activity
    }
    val configLive = rememberLive("adsConfig_ttt") { viewModel.ads.observeConfig() }
    val config = configLive.data ?: com.example.data.remote.AdsConfig()
    LaunchedEffect(configLive.data, activity) {
        val a = activity
        if (a != null && configLive.data != null) com.example.ads.AdsManager.start(a, config)
    }
    val earned = rememberLive("ttt_earn_$me") { viewModel.tttEarn.observe(me) }.data ?: 0L

    val board = remember { mutableStateListOf(*Array(9) { "" }) }
    var started by remember { mutableStateOf(false) }
    var loadingAd by remember { mutableStateOf(false) }
    var humanStarts by remember { mutableStateOf(true) }
    var round by remember { mutableIntStateOf(0) }
    var counted by remember { mutableStateOf(false) }
    var wins by remember { mutableIntStateOf(0) }
    var losses by remember { mutableIntStateOf(0) }
    val winner = winnerOf(board)
    val over = started && (winner != null || board.none { it.isEmpty() })
    val x = board.count { it == "X" }
    val o = board.count { it == "O" }
    val humanTurn = started && !over && ((humanStarts && x == o) || (!humanStarts && o == x + 1))
    val robotTurn = started && !over && !humanTurn

    LaunchedEffect(round, x, o, robotTurn) {
        if (robotTurn) {
            delay(550)
            board[robotPick(board.toList(), 1)] = "O"
        }
    }
    LaunchedEffect(round, over) {
        if (over && !counted) {
            counted = true
            if (winner == "X") {
                wins++
                viewModel.runAction("+0.20 coin earned") { viewModel.tttEarn.addWin(me) }
            } else if (winner == "O") losses++
        }
    }

    fun begin() {
        for (i in 0..8) board[i] = ""
        if (round > 0) humanStarts = !humanStarts
        round++
        counted = false
        started = true
    }
    fun watchThenPlay() {
        if (loadingAd) return
        val a = activity
        if (a == null) { begin(); return }
        loadingAd = true
        com.example.ads.AdsManager.rewarded(a, config) { ok ->
            loadingAd = false
            if (!ok) viewModel.showMessage("No video ad is available now, the game starts anyway")
            begin()
        }
    }

    SectionCard {
        Text("\uD83D\uDCFA Watch ad, win and earn", fontWeight = FontWeight.Bold)
        Text(
            "A short video plays before every game. Each win against the robot gives 0.20 coin. " +
                "A loss costs you nothing and your earned coins stay safe. Claim them whenever you like.",
            style = MaterialTheme.typography.bodySmall
        )
        Text("Earned and waiting: ${centsText(earned)} coins", fontWeight = FontWeight.Bold)
        if (earned > 0) {
            Button(
                onClick = { viewModel.runAction("Coins added to your wallet") { viewModel.tttEarn.claim(me) } },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Claim ${centsText(earned)} coins") }
        }
        Text("This session: Wins $wins   Losses $losses", style = MaterialTheme.typography.bodySmall)
    }
    Board(board, enabled = humanTurn) { board[it] = "X" }
    Text(
        when {
            !started -> "Watch the video to start"
            winner == "X" -> "You won! +0.20 coin"
            winner == "O" -> "The robot won. Nothing lost."
            over -> "Draw."
            humanTurn -> "Your turn"
            else -> "Robot is thinking\u2026"
        },
        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
    )
    if (!started || over) {
        Button(onClick = { watchThenPlay() }, enabled = !loadingAd, modifier = Modifier.fillMaxWidth()) {
            Text(if (loadingAd) "Loading video\u2026" else if (!started) "\uD83D\uDCFA Watch ad and start" else "\uD83D\uDCFA Watch ad and play again")
        }
    }
    OutlinedButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) { Text("Back to lobby") }
}
