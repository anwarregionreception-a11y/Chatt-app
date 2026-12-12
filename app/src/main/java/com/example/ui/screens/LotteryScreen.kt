package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UserEntity
import com.example.data.remote.Live
import com.example.data.remote.LotteryTicket
import com.example.data.remote.LotteryWin
import com.example.data.remote.PastTicket
import com.example.data.remote.TicketState
import com.example.domain.LotteryRules
import com.example.domain.formatCoins

private enum class LotteryPage(val title: String) {
    HOME("Lottery"),
    BOARD("Lottery Ticket"),
    HISTORY("Last Tickets"),
    RULES("Lottery Rules")
}

private val LotteryGold = Color(0xFFFFC94A)
private val OpenGreen = Color(0xFF2FAE6A)
private val MissRed = Color(0xFFE0474C)
private val ClosedBox = Color(0xFF1E2133)

private val price: String get() = formatCoins(LotteryRules.TICKET_PRICE)

/** The Lottery: buy a ticket, choose Left or Right line by line and take the prize in time. */
@Composable
fun LotteryScreen(currentUser: UserEntity, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val uid = currentUser.id
    val state = rememberLive(uid) { viewModel.lottery.observe(uid) }
    val winners = rememberLive("lottery_wins") { viewModel.lottery.observeWinners() }
    var page by rememberSaveable { mutableStateOf(LotteryPage.HOME) }
    var busy by remember { mutableStateOf(false) }
    val ticket = state.data?.value

    fun act(work: suspend (String) -> Result<Any>) {
        if (busy) return
        busy = true
        viewModel.runAction { me -> work(me).also { busy = false } }
    }

    fun play() = act { me ->
        viewModel.lottery.buy(me).onSuccess { page = LotteryPage.BOARD }
    }

    val adPlay = rememberAdPlay("lottery", "Play free") {
        act { me -> viewModel.lottery.buyWithAds(me).onSuccess { page = LotteryPage.BOARD } }
    }

    fun back() {
        if (page == LotteryPage.HOME) onBack() else page = LotteryPage.HOME
    }
    BackHandler(enabled = page != LotteryPage.HOME) { back() }

    ListPage(title = page.title, onBack = { back() }) {
        if (busy) item { LoadingBar() }
        when (page) {
            LotteryPage.HOME -> {
                item {
                    GlowCard(LotteryGold) {
                        Text(
                            "Every ticket has a winning path to " +
                                "${formatCoins(LotteryRules.PRIZES.last())} coins",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "Your coins: ${coinText(currentUser.walletCoins)}",
                            color = LotteryGold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val inPlay = ticket?.state(uid) == TicketState.PLAYING
                        GlowButton(
                            if (inPlay) "Continue your ticket" else "Play  •  $price coin",
                            OpenGreen,
                            enabled = !busy && state.data != null,
                            tag = "lottery_play"
                        ) {
                            if (inPlay) page = LotteryPage.BOARD else play()
                        }
                        if (adPlay != null && !inPlay) {
                            GlowButton(adPlay.label, Color(0xFF00B8D4), enabled = !busy && state.data != null, tag = "lottery_free") {
                                adPlay.run()
                            }
                        }
                        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                }
                item {
                    ShopBlocks(
                        listOf(
                            ShopBlock(
                                "Last Tickets", "🎟️", null, Color(0xFF3AA8FF),
                                note = "Your games", tag = "lottery_history"
                            ),
                            ShopBlock(
                                "Rules", "📜", null, Color(0xFFA24BFF),
                                note = "How to win", tag = "lottery_rules"
                            )
                        )
                    ) { page = if (it == 0) LotteryPage.HISTORY else LotteryPage.RULES }
                }
                winnerList(winners)
            }

            LotteryPage.BOARD -> {
                if (ticket == null) {
                    item {
                        if (state.error != null) Text(state.error)
                        else LoadingBar()
                    }
                } else {
                    item {
                        Board(
                            uid = uid,
                            ticket = ticket,
                            busy = busy,
                            onChoose = { side ->
                                act { me -> viewModel.lottery.pick(me, side, ticket.picks.size) }
                            },
                            onTake = {
                                act { me ->
                                    viewModel.lottery.take(me).map { won ->
                                        "${formatCoins(won)} coins added to your wallet"
                                    }
                                }
                            },
                            onPlayAgain = { play() }
                        )
                    }
                }
            }

            LotteryPage.HISTORY -> history(uid, ticket, state.data != null)

            LotteryPage.RULES -> item { Rules() }
        }
    }
}

private fun LazyListScope.winnerList(winners: Live<List<LotteryWin>>) {
    item {
        Text(
            "LAST WINNERS",
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
    }
    liveStatus(winners, "No winners yet. Be the first!")
    items(winners.data.orEmpty(), key = { it.id }) { win ->
        PersonRow(
            name = win.name,
            subtitle = formatDateTime(win.at),
            onClick = {},
            accent = accentFor(win.uid)
        ) {
            Text("${formatCoins(win.amount)} 🪙", color = LotteryGold, fontWeight = FontWeight.Bold)
        }
    }
}

/** The ten lines of a ticket, the bottom one first to be played. */
@Composable
private fun Board(
    uid: String,
    ticket: LotteryTicket,
    busy: Boolean,
    onChoose: (String) -> Unit,
    onTake: () -> Unit,
    onPlayAgain: () -> Unit
) {
    val state = ticket.state(uid)
    val right = ticket.rightLines(uid)
    val done = ticket.picks.size

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp)) {
            listOf("LEFT", "RIGHT").forEach {
                Text(
                    it,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        for (line in LotteryRules.LINES - 1 downTo 0) {
            val current = state == TicketState.PLAYING && line == done
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Arrow("▶", current)
                listOf(LotteryRules.LEFT, LotteryRules.RIGHT).forEach { side ->
                    val chosen = ticket.picks.getOrNull(line) == side
                    // The line that ended the ticket also shows where the right box was
                    val missedLine = state == TicketState.LOST && line == done - 1
                    val look = when {
                        current -> BoxLook.OPEN
                        chosen && line < right -> BoxLook.WON
                        chosen && missedLine -> BoxLook.MISS
                        missedLine -> BoxLook.WAS_RIGHT
                        else -> BoxLook.CLOSED
                    }
                    LineBox(
                        amount = formatCoins(LotteryRules.PRIZES[line]),
                        look = look,
                        enabled = current && !busy,
                        modifier = Modifier.weight(1f).testTag("lottery_${side}_$line")
                    ) { onChoose(side) }
                }
                Arrow("◀", current)
            }
        }
        Spacer(Modifier.height(4.dp))
        when (state) {
            TicketState.PLAYING -> {
                if (done == 0) {
                    Note("Start at the bottom: choose Left or Right.")
                } else {
                    Note(
                        if (done < LotteryRules.LINES) {
                            "Right! Take your prize, or choose again for " +
                                "${formatCoins(LotteryRules.prize(done + 1))} coins. " +
                                "A wrong choice loses everything."
                        } else "You reached the top prize!"
                    )
                    GlowButton(
                        "Take ${formatCoins(LotteryRules.prize(done))} coins",
                        LotteryGold,
                        enabled = !busy,
                        tag = "lottery_take",
                        onClick = onTake
                    )
                }
            }
            TicketState.LOST -> {
                Note("❌ Wrong side. This ticket is over.")
                GlowButton("Play again  •  $price coin", OpenGreen, !busy, "lottery_again", onPlayAgain)
            }
            TicketState.TAKEN -> {
                Note("🎉 You took ${formatCoins(LotteryRules.prize(done))} coins.")
                GlowButton("Play again  •  $price coin", OpenGreen, !busy, "lottery_again", onPlayAgain)
            }
        }
    }
}

private enum class BoxLook { CLOSED, OPEN, WON, MISS, WAS_RIGHT }

@Composable
private fun Arrow(sign: String, shown: Boolean) {
    Text(
        if (shown) sign else "",
        color = LotteryGold,
        fontSize = 20.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(26.dp)
    )
}

@Composable
private fun LineBox(
    amount: String,
    look: BoxLook,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    val fill = when (look) {
        BoxLook.CLOSED -> ClosedBox
        BoxLook.OPEN -> OpenGreen
        BoxLook.WON -> Color(0xFFFFF4D6)
        BoxLook.MISS -> Color(0xFF3A1C24)
        BoxLook.WAS_RIGHT -> Color.White
    }
    val ink = when (look) {
        BoxLook.CLOSED -> Color.White.copy(alpha = 0.35f)
        BoxLook.OPEN -> Color.White
        BoxLook.WON -> Color(0xFF8A5A00)
        BoxLook.MISS -> MissRed
        BoxLook.WAS_RIGHT -> Color(0xFF1B7A48)
    }
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(fill)
            .then(if (look == BoxLook.MISS) Modifier.border(2.dp, MissRed, shape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (look == BoxLook.MISS) "✖" else amount,
            color = ink,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.fillMaxWidth()
    )
}

private fun LazyListScope.history(uid: String, newest: LotteryTicket?, loaded: Boolean) {
    // The newest ticket joins the list once it is over
    val finished: List<PastTicket> = newest?.let {
        if (it.state(uid) == TicketState.PLAYING) it.past else listOf(it.summary(uid)) + it.past
    }.orEmpty()
    if (finished.isEmpty()) {
        item { Text(if (loaded) "No finished tickets yet." else "Loading...") }
    }
    items(finished, key = { it.number }) { past ->
        PersonRow(
            name = "Ticket #${past.number}",
            subtitle = "${past.lines} right  •  ${formatDateTime(past.at)}",
            onClick = {},
            picture = if (past.won > 0) "🏆" else "❌",
            accent = if (past.won > 0) OpenGreen else MissRed
        ) {
            Text(
                if (past.won > 0) "+${formatCoins(past.won)}" else "0",
                color = if (past.won > 0) LotteryGold else Color.White.copy(alpha = 0.5f),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun Rules() {
    SectionCard(accent = Color(0xFFA24BFF)) {
        listOf(
            "A ticket costs $price coin. It has ${LotteryRules.LINES} lines, each with a Left and a Right box.",
            "Start at the bottom line and choose one side.",
            "Right choice: you win that line's amount. Take it, or go to the next line for a bigger " +
                "amount. Amounts are not added together.",
            "Wrong choice: the ticket is over and nothing is paid.",
            "Each line has one winning side, with an equal (50/50) chance. The system decides it " +
                "newly in every game, at the moment you tap.",
            "Taken coins go to your wallet. An unfinished ticket waits until you come back."
        ).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
    }
    Spacer(Modifier.height(10.dp))
    SectionCard(accent = LotteryGold) {
        Text("Prizes and chances", fontWeight = FontWeight.Bold)
        for (line in LotteryRules.LINES downTo 1) {
            Row {
                Text("Line $line", modifier = Modifier.weight(1f))
                Text(
                    "${formatCoins(LotteryRules.prize(line))} coins",
                    color = LotteryGold,
                    modifier = Modifier.weight(1f)
                )
                Text("1 in ${1 shl line}", textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
    }
}
