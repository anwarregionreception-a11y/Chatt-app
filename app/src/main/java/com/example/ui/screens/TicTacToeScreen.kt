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
                    mySeat == null -> Lobby(currentUser, me)
                    mySeat.game.isEmpty() -> Searching(currentUser, me, mySeat)
                    else -> GameView(currentUser, me, mySeat)
                }
            }
        }
    }
}

@Composable
private fun Lobby(currentUser: UserEntity, me: String) {
    val viewModel = LocalAppViewModel.current
    val scope = rememberCoroutineScope()
    var coinMode by remember { mutableStateOf(false) }
    var stake by remember { mutableLongStateOf(CloudTttService.STAKES.first()) }
    var busy by remember { mutableStateOf(false) }
    SectionCard {
        Text("Play against a random player", fontWeight = FontWeight.Bold)
        Text("Choose the game type, then find an opponent. Whoever is waiting at the same time plays with you.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!coinMode, { coinMode = false }, label = { Text("Just for fun") })
            FilterChip(coinMode, { coinMode = true }, label = { Text("With coins") })
        }
        if (coinMode) {
            Text("Each player puts the same coins in. The winner takes all. A draw gives the coins back.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CloudTttService.STAKES.forEach { s ->
                    FilterChip(stake == s, { stake = s }, label = { Text("$s") })
                }
            }
            Text("Your coins: ${coinText(currentUser.walletCoins)}", style = MaterialTheme.typography.bodySmall)
        }
    }
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = {
            if (coinMode && currentUser.walletCoins < stake) {
                viewModel.showMessage("You need $stake coins for this game")
            } else {
                busy = true
                scope.launch {
                    viewModel.ttt.enter(me, currentUser.name, if (coinMode) "coin" else "free", stake)
                        .onFailure { viewModel.showMessage(it.message ?: "Could not start") }
                    busy = false
                }
            }
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (busy) LoadingSpinner(Modifier.size(20.dp), MaterialTheme.colorScheme.onPrimary) else Text("Find an opponent")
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
    Board(g, me, enabled = myTurn && !working) { index -> run { viewModel.ttt.move(me, g, index) } }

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
                onClick = { run { viewModel.ttt.askRematch(me, g) } }, modifier = Modifier.fillMaxWidth()
            ) { Text("Play again") }
            g.rematchBy == me -> Text("Waiting for $opponent to accept…")
            else -> {
                Text("$opponent wants to play again", fontWeight = FontWeight.Bold)
                Button(
                    onClick = {
                        if (g.mode == "coin" && currentUser.walletCoins < g.stake) {
                            viewModel.showMessage("You need ${g.stake} coins for this game")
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
private fun Board(g: TttGame, me: String, enabled: Boolean, onTap: (Int) -> Unit) {
    val line = CloudTttService.LINES.firstOrNull { l ->
        g.board[l[0]].isNotEmpty() && g.board[l[0]] == g.board[l[1]] && g.board[l[1]] == g.board[l[2]]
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
                    val mark = g.board[index]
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
