package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.LudoGame
import com.example.domain.Ludo
import com.example.ui.Sfx
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TURN_SECONDS = 10

/** The gift table this phone opened with "Play to win gifts" (this phone starts it when it is full or after 60 s). */
private object LudoMatch { var hosting: String = "" }

private val DiceFaces = listOf("", "⚀", "⚁", "⚂", "⚃", "⚄", "⚅")

/** Shows the Ludo video ads the Owner set (Ad Goals, "ludo") and then runs [proceed]. */
@Composable
private fun rememberLudoAdGate(): (proceed: () -> Unit) -> Unit {
    val vm = LocalAppViewModel.current
    val goals = rememberLive("adGoals_ludo") { vm.adGoals.observeGoals() }.data.orEmpty()
    val gate = rememberAdGate(strict = false)
    val n = goals["ludo"]?.ads ?: 0L
    return { proceed ->
        fun step(left: Long) {
            if (left <= 0L) proceed()
            else gate({ step(left - 1) }, { vm.showMessage("No video ad could be shown"); proceed() })
        }
        step(n)
    }
}

/** Ludo: lobby with open tables, and the game itself once a table is chosen. */
@Composable
fun LudoScreen(onBack: () -> Unit) {
    var gid by rememberSaveable { mutableStateOf<String?>(null) }
    val id = gid
    if (id == null) LudoLobby(onBack = onBack, onOpen = { gid = it })
    else {
        BackHandler { gid = null }
        LudoGameView(id, onClose = { gid = null })
    }
}

@Composable
private fun LudoLobby(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val vm = LocalAppViewModel.current
    val me = vm.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val myName = vm.mySettings.collectAsStateWithLifecycle().value?.name.orEmpty().ifBlank { "Player" }
    val lobby = rememberLive("ludo_lobby") { vm.ludo.observeLobby() }
    val invites = rememberLive("ludo_inv_$me") { vm.ludo.observeInvites(me) }.data.orEmpty()
    val adGate = rememberLudoAdGate()
    val scope = rememberCoroutineScope()
    val now = System.currentTimeMillis()
    val all = lobby.data.orEmpty().filter {
        (it.status == "wait" && now - it.at < 30 * 60_000L) || (it.status == "play" && now - it.turnAt < 20 * 60_000L)
    }
    val mine = all.firstOrNull { me in it.seats && it.seatOf(me) !in it.left }

    var mode by rememberSaveable { mutableStateOf(Ludo.QUICK) }
    var max by rememberSaveable { mutableIntStateOf(2) }
    var stake by rememberSaveable { mutableLongStateOf(0L) }
    var watch by rememberSaveable { mutableStateOf(true) }
    var prize by rememberSaveable { mutableStateOf(false) }
    val pager = rememberPagerState { 4 }
    var oneMode by rememberSaveable { mutableStateOf(Ludo.CLASSIC) }
    var showRules by remember { mutableStateOf(false) }
    var showLeague by remember { mutableStateOf(false) }
    var showDice by remember { mutableStateOf(false) }
    LaunchedEffect(pager.currentPage, oneMode) {
        when (pager.currentPage) {
            0 -> { mode = oneMode; max = 2 }
            1 -> { mode = Ludo.TEAM; max = 4 }
            2 -> { mode = Ludo.ARROW; max = 4 }
            else -> { mode = Ludo.MASTER; max = 2 }
        }
    }
    var busy by remember { mutableStateOf(false) }

    fun quickPrize() {
        if (busy) return
        adGate {
            busy = true
            scope.launch {
                vm.ludo.quickPrize(me, myName)
                    .onSuccess { LudoMatch.hosting = it; onOpen(it) }
                    .onFailure { vm.showMessage(it.message ?: "Could not find a gift table") }
                busy = false
            }
        }
    }

    fun create(robots: Boolean) {
        if (busy) return
        adGate {
            busy = true
            scope.launch {
                vm.ludo.create(me, myName, mode, 0L, max, watch, robots, prize = prize && !robots)
                    .onSuccess { LudoMatch.hosting = ""; onOpen(it) }
                    .onFailure { vm.showMessage(it.message ?: "Could not make the table") }
                busy = false
            }
        }
    }
    fun join(g: LudoGame) {
        if (busy) return
        adGate {
            busy = true
            scope.launch {
                vm.ludo.join(me, myName, g.id).onSuccess { onOpen(g.id) }
                    .onFailure { vm.showMessage(it.message ?: "Could not join") }
                busy = false
            }
        }
    }

    if (showRules) LudoRulesDialog { showRules = false }
    if (showDice) LudoDiceDialog { showDice = false }
    if (showLeague) LudoLeagueDialog { showLeague = false }
    ListPage(title = "Ludo", onBack = onBack) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showLeague = true }, modifier = Modifier.weight(1f)) { Text("🏆 League") }
                OutlinedButton(onClick = { showRules = true }, modifier = Modifier.weight(1f)) { Text("📖 Game rules") }
            }
            OutlinedButton(onClick = { showDice = true }, modifier = Modifier.fillMaxWidth()) { Text("🎲 My dice") }
          }
        }
        if (mine != null) item {
            SectionCard {
                Text("Your game is still on", style = MaterialTheme.typography.titleSmall)
                Button(onClick = { onOpen(mine.id) }, modifier = Modifier.fillMaxWidth()) { Text("Back to my game") }
            }
        }
        items(invites, key = { it.id }) { inv ->
            SectionCard {
                Text("${inv.fromName.ifBlank { "A friend" }} invited you to Ludo", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        vm.runAction { vm.ludo.deleteInvite(inv.id) }
                        onOpen(inv.gid)
                    }) { Text("Open table") }
                    OutlinedButton(onClick = { vm.runAction { vm.ludo.deleteInvite(inv.id) } }) { Text("Dismiss") }
                }
            }
        }
        item { LudoModePager(pager) }
        item { LudoPagerDots(pager) }
        item {
            SectionCard {
                Text(Ludo.modeRule(mode), style = MaterialTheme.typography.bodySmall)
                if (pager.currentPage == 0) {
                    Text("Game type", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Ludo.CLASSIC, Ludo.QUICK).forEach { m ->
                            FilterChip(oneMode == m, { oneMode = m }, label = { Text(Ludo.modeName(m), maxLines = 1, softWrap = false) })
                        }
                    }
                }
                if (pager.currentPage >= 2) {
                    Text("Players", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 3, 4).forEach { n -> FilterChip(max == n, { max = n }, label = { Text("$n") }) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Watch my game (viewers can look, not play)", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Switch(watch, { watch = it })
                }
                Button(onClick = { create(true) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Play with robots") }
                OutlinedButton(onClick = { create(false) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Play with friends (open table)")
                }
            }
        }
        val waiting = all.filter { it.status == "wait" && me !in it.seats }
        item { Text("Open tables", style = MaterialTheme.typography.titleMedium) }
        if (waiting.isEmpty()) item { Text(if (lobby.data == null) "Loading..." else "No open tables. Make one!", style = MaterialTheme.typography.bodySmall) }
        items(waiting, key = { "w_" + it.id }) { g ->
            SectionCard {
                Text((if (g.prize) "🎁 " else "") + "${g.names[0]}'s table", fontWeight = FontWeight.Bold)
                Text(
                    "${Ludo.modeName(g.mode)} - " +
                        (if (g.stake == 0L) "free" else "${g.stake} coins") +
                        " - ${g.seats.count { it != "" && it != "x" }}/${g.max} players",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = { join(g) }, enabled = !busy) { Text("Join") }
            }
        }
        val live = all.filter { it.status == "play" && it.watch && me !in it.seats }
        if (live.isNotEmpty()) item { Text("Live games - watch", style = MaterialTheme.typography.titleMedium) }
        items(live, key = { "l_" + it.id }) { g ->
            SectionCard {
                Text(g.names.filterIndexed { i, _ -> g.seats[i] != "" && g.seats[i] != "x" }.joinToString(" vs "), fontWeight = FontWeight.Bold)
                Text(
                    Ludo.modeName(g.mode) + (if (g.stake > 0) " - ${g.stake * g.paid.size} coins pot" else " - free"),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(onClick = { onOpen(g.id) }) { Text("Watch") }
            }
        }
    }
}

@Composable
private fun SeatBadge(
    g: LudoGame, seat: Int, onInfo: (String, String) -> Unit, modifier: Modifier = Modifier,
    timerFrac: Float? = null, autoOn: Boolean = false, onAuto: (() -> Unit)? = null,
    onPos: ((androidx.compose.ui.geometry.Offset) -> Unit)? = null, onGift: (() -> Unit)? = null
) {
    val uid = g.seats[seat]
    if (uid == "x" || uid == "") {
        Box(modifier.size(64.dp), contentAlignment = Alignment.Center) {
            Text(if (uid == "") "open" else "", style = MaterialTheme.typography.labelSmall, color = Galaxy.Muted)
        }
        return
    }
    val mine = g.turn == seat && g.status == "play"
    val gone = seat in g.left
    Column(
        modifier.width(92.dp).alpha(if (gone) 0.4f else 1f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(if (mine) LudoColors[seat].copy(alpha = 0.35f) else Color.Transparent)
                .padding(3.dp)
                .clickable(enabled = uid != "bot") { onInfo(uid, g.names[seat]) }
                .onGloballyPositioned { c ->
                    onPos?.invoke(c.positionInRoot() + androidx.compose.ui.geometry.Offset(c.size.width / 2f, c.size.height / 2f))
                }
        ) {
            if (uid == "bot") {
                Box(Modifier.size(52.dp).clip(CircleShape).background(LudoColors[seat].copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                    Text("🤖", fontSize = 26.sp)
                }
            } else RingedPicture(uid, g.names[seat], 52.dp)
            // the turn timer: a green pie that empties in 10 seconds
            if (timerFrac != null) Canvas(Modifier.matchParentSize()) {
                drawArc(Color(0xAA2ED573), -90f, 360f * timerFrac, true)
            }
            if (onGift != null) LudoGiftBadge(onGift, Modifier.align(Alignment.TopStart))
        }
        if (autoOn) Text(
            "AUTO ✓", Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF7C3AED)).clickable { onAuto?.invoke() }
                .padding(horizontal = 6.dp, vertical = 1.dp),
            color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold
        )
        Text(
            g.names[seat], maxLines = 1, style = MaterialTheme.typography.labelSmall,
            color = LudoColors[seat], fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
        )
        val home = (0 until 4).count { g.tokens[seat * 4 + it] == Ludo.HOME }
        Text("$home/4 home", style = MaterialTheme.typography.labelSmall, color = Galaxy.Muted)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LudoGameView(gid: String, onClose: () -> Unit) {
    val vm = LocalAppViewModel.current
    val me = vm.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val myName = vm.mySettings.collectAsStateWithLifecycle().value?.name.orEmpty().ifBlank { "Player" }
    val live = rememberLive(gid) { vm.ludo.observeGame(gid) }
    val g = live.data
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<Pair<String, String>?>(null) }
    var confirmExit by remember { mutableStateOf(false) }
    var invite by remember { mutableStateOf(false) }
    var pickProxy by remember { mutableStateOf(false) }
    val chatState = remember { LudoChatState() }

    Scaffold(
        containerColor = Galaxy.Navy, contentColor = Galaxy.Text,
        topBar = {
            TopAppBar(
                title = { Text("Ludo") },
                navigationIcon = { TextButton(onClick = onClose) { Text("Back") } },
                actions = {
                    if (g != null && g.status != "done") TextButton(onClick = { confirmExit = true }) { Text("Exit game") }
                }
            )
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                g == null && live.error != null -> Text(live.error.orEmpty(), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                g == null -> LoadingBar()
                else -> GameBody(g, me, myName, onInfo = { u, n -> info = u to n }, onInvite = { invite = true }, onProxy = { pickProxy = true }, onClose = onClose, chat = chatState)
            }
            if (g != null && g.status == "play") LudoChatLayer(g, me, myName, chatState)
        }
    }

    info?.let { (u, n) -> ProfileDialog(uid = u, fallbackName = n, onDismiss = { info = null }, isFriend = false) }

    if (confirmExit && g != null) {
        val playing = g.status == "play"
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Exit game?") },
            text = {
                Text(
                    if (playing && g.stake > 0L) "If you exit now your ${g.stake} coins stay in the pot for the others."
                    else if (!playing && g.stake > 0L) "Your ${g.stake} coins come back to you."
                    else "You leave the table."
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmExit = false
                    scope.launch { vm.ludo.leave(me, gid).onFailure { vm.showMessage(it.message ?: "Could not leave") } }
                    onClose()
                }) { Text("Exit") }
            },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Stay") } }
        )
    }
    if (invite && g != null) InviteDialog(g, me, myName) { invite = false }
    if (pickProxy && g != null) {
        val seat = g.seatOf(me)
        AlertDialog(
            onDismissRequest = { pickProxy = false },
            title = { Text("Let a viewer play for you") },
            text = {
                Column {
                    if (g.watchers.isEmpty()) Text("Nobody is watching yet.")
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        items(g.watchers, key = { it }) { w ->
                            val name = rememberLive(w) { vm.account.observeCard(w) }.data?.name ?: "Viewer"
                            TextButton(onClick = {
                                pickProxy = false
                                scope.launch { vm.ludo.setProxy(gid, seat, w).onSuccess { vm.showMessage("$name plays for you") } }
                            }) { Text(name) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pickProxy = false
                    scope.launch { vm.ludo.setProxy(gid, seat, "") }
                }) { Text("Take my turns back") }
            },
            dismissButton = { TextButton(onClick = { pickProxy = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun InviteDialog(g: LudoGame, me: String, myName: String, onDone: () -> Unit) {
    val vm = LocalAppViewModel.current
    val relations by vm.friendRelations.collectAsStateWithLifecycle()
    val users by vm.allUsers.collectAsStateWithLifecycle()
    val ids = relations.filter { it.status == "ACCEPTED" }.map { if (it.userA == me) it.userB else it.userA }.toSet()
    val friends = users.filter { it.id in ids && it.id != me }.sortedBy { it.name.lowercase() }
    var picked by remember { mutableStateOf(setOf<String>()) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Invite friends to Ludo") },
        text = {
            if (friends.isEmpty()) Text("You have no friends to invite yet.")
            else LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(friends, key = { it.id }) { f ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(f.id in picked, { on -> picked = if (on) picked + f.id else picked - f.id })
                        Text(f.name)
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = picked.isNotEmpty(), onClick = {
                val list = picked.toList()
                onDone()
                vm.runAction { vm.ludo.invite(me, myName, g.id, list).onSuccess { vm.showMessage("Invitation sent") } }
            }) { Text("Send") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } }
    )
}

@Composable
private fun GameBody(
    g: LudoGame, me: String, myName: String,
    onInfo: (String, String) -> Unit, onInvite: () -> Unit, onProxy: () -> Unit, onClose: () -> Unit, chat: LudoChatState
) {
    val vm = LocalAppViewModel.current
    val scope = rememberCoroutineScope()
    val mySeat = g.seatOf(me)
    // Every player sees his own colour at the bottom left (the board turns, the game itself does not change)
    val turns = if (mySeat >= 0) (3 - mySeat + 4) % 4 else 0
    fun seatAt(pos: Int) = (pos - turns + 4) % 4
    val isPlayer = mySeat >= 0 && mySeat !in g.left
    fun giftFor(s: Int): (() -> Unit)? =
        if (isPlayer && g.status == "play" && s != mySeat && g.seats[s] != "" && g.seats[s] != "x") ({ chat.giftTarget = s }) else null
    val canWatch = !isPlayer && me !in g.watchers

    // A viewer is counted once
    LaunchedEffect(g.id, canWatch, g.watch) {
        if (canWatch && g.watch && g.status != "gone") vm.ludo.addWatcher(me, g.id)
    }

    // A gift table opened by "Play to win gifts": this phone starts it (4 players, or 2+ after 60 s)
    val latest by rememberUpdatedState(g)
    LaunchedEffect(g.id) {
        if (!(g.prize && g.host == me && LudoMatch.hosting == g.id)) return@LaunchedEffect
        val begun = System.currentTimeMillis()
        while (true) {
            delay(1000)
            val cur = latest
            if (cur.status != "wait") return@LaunchedEffect
            val seated = cur.seats.count { it != "" && it != "x" }
            if (cur.seats.none { it == "" }) { vm.ludo.start(me, cur.id, false); return@LaunchedEffect }
            if (System.currentTimeMillis() - begun >= 60_000L) {
                if (seated >= 2) vm.ludo.start(me, cur.id, false)
                else {
                    vm.ludo.leave(me, cur.id)
                    vm.showMessage("Nobody joined yet. Try again in a moment.")
                    onClose()
                }
                return@LaunchedEffect
            }
        }
    }

    // The winner of a gift table gets a random gift (once)
    var prizeText by remember(g.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(g.status, g.winnerUid, g.mate) {
        if (g.status == "done" && g.prize && (g.winnerUid == me || (g.mate.isNotEmpty() && g.mate == me))) {
            vm.ludo.claimPrize(me, g.id)
                .onSuccess { w ->
                    prizeText = if (w.ring > 0) {
                        val name = RingStyles.everything.firstOrNull { it.id == w.ring }?.name ?: "Ring ${w.ring}"
                        "$name ring for ${w.days} day" + (if (w.days == 1L) "" else "s")
                    } else w.title
                }
                .onFailure { vm.showMessage(it.message ?: "Could not give the gift") }
        }
    }

    if (g.status == "wait" || g.status == "gone") {
        WaitingRoom(g, me, onInfo, onInvite, onClose)
        return
    }

    val proxyFor = g.proxy[g.turn.toString()]
    val iControl = g.status == "play" && ((g.seats[g.turn] == me && g.turn !in g.left) || proxyFor == me)
    val mover = g.acting()
    val legal = if (g.dice > 0) Ludo.legal(g.tokens, mover, g.dice, g.mode, g.killedBefore(mover)) else emptyList()

    // The robots and idle players are moved by the first human at the table
    val driver = g.driver() == me
    LaunchedEffect(g.id, g.turn, g.dice, g.status, g.turnAt, g.left.size) {
        if (g.status != "play") return@LaunchedEffect
        val seat = g.turn
        val bot = g.seats[seat] == "bot"
        val mineToPlay = iControl
        if (mineToPlay && g.dice > 0 && legal.size == 1) {
            delay(if (LudoGems.count >= 2) 1700L else 600L)
            vm.ludo.moveToken(g.id, seat, legal.first())
            return@LaunchedEffect
        }
        if (bot && driver) {
            delay(1100)
            if (g.dice == 0) vm.ludo.roll(g.id, seat)
            else vm.ludo.moveToken(g.id, seat, Ludo.pick(g.tokens, g.acting(), g.dice, legal, g.mode, g.killedBefore(g.acting())))
            return@LaunchedEffect
        }
        // A player whose phone did not play (left the app) is played by the driver after 16 seconds
        // (tried again after 41 seconds in case the rules still wait that long)
        if (!bot && driver && g.seats[seat] != me) {
            for (after in listOf(16_000L, 41_000L)) {
                val wait = g.turnAt + after - System.currentTimeMillis()
                if (wait > 0) delay(wait)
                val r = if (g.dice == 0) vm.ludo.roll(g.id, seat)
                else vm.ludo.moveToken(g.id, seat, Ludo.pick(g.tokens, g.acting(), g.dice, legal, g.mode, g.killedBefore(g.acting())))
                if (r.isSuccess) break
            }
        }
    }
    // My own turn: 10 seconds to roll, and 10 seconds to move. Miss one and Auto plays for me
    // (on this phone) until I untick the robot box.
    var autoMe by rememberSaveable(g.id) { mutableStateOf(false) }
    var secsLeft by remember { mutableIntStateOf(TURN_SECONDS) }
    val myOwnTurn = isPlayer && g.status == "play" && g.seats[g.turn] == me && g.turn !in g.left
    LaunchedEffect(g.id, g.turn, g.dice, g.status, g.turnAt, autoMe, myOwnTurn) {
        if (!myOwnTurn) return@LaunchedEffect
        if (autoMe) {
            delay(900)
        } else {
            val deadline = System.currentTimeMillis() + TURN_SECONDS * 1000L
            while (true) {
                val left = deadline - System.currentTimeMillis()
                secsLeft = ((left + 999) / 1000).toInt().coerceIn(0, TURN_SECONDS)
                if (left <= 0) break
                delay(200)
            }
            autoMe = true
            return@LaunchedEffect
        }
        if (g.dice == 0) vm.ludo.roll(g.id, g.turn)
        else vm.ludo.moveToken(g.id, g.turn, Ludo.pick(g.tokens, g.acting(), g.dice, legal, g.mode, g.killedBefore(g.acting())))
    }

    // Sounds (a small speaker button turns them off)
    var soundOn by rememberSaveable { mutableStateOf(true) }
    var diceDlg by remember { mutableStateOf(false) }
    var watchersDlg by remember { mutableStateOf(false) }
    val appContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { LudoGems.load(appContext) }
    val gemAd = rememberAdGate(strict = true)
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var turnStart by remember(g.id) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(g.id, g.turn, g.dice, g.turnAt, g.status) { turnStart = System.currentTimeMillis() }
    LaunchedEffect(g.id, g.status) { while (g.status == "play") { tick = System.currentTimeMillis(); delay(100) } }
    fun frac(seat: Int): Float? =
        if (g.status == "play" && g.turn == seat) (1f - (tick - turnStart) / (TURN_SECONDS * 1000f)).coerceIn(0f, 1f) else null
    if (watchersDlg) LudoWatchersDialog(g.watchers) { watchersDlg = false }
    if (diceDlg) LudoDiceDialog { diceDlg = false }
    var seenRolls by remember(g.id) { mutableIntStateOf(g.rolls) }
    LaunchedEffect(g.rolls) {
        if (g.rolls != seenRolls) { seenRolls = g.rolls; if (soundOn) Sfx.ludoRoll() }
    }
    var seenTokens by remember(g.id) { mutableStateOf(g.tokens) }
    LaunchedEffect(g.tokens) {
        val before = seenTokens
        seenTokens = g.tokens
        if (!soundOn || before.size != g.tokens.size || before == g.tokens) return@LaunchedEffect
        var steps = 0
        var killed = false
        var home = false
        g.tokens.forEachIndexed { i, now ->
            val was = before[i]
            if (was != now) {
                if (now == -1 && was >= 0) killed = true
                else {
                    steps = maxOf(steps, if (was < 0) 1 else minOf(kotlin.math.abs(now - was), 6))
                    if (now == 56) home = true
                }
            }
        }
        repeat(steps) { Sfx.ludoStep(); delay(140) }
        if (killed) Sfx.ludoKill()
        if (home) Sfx.ludoHome()
    }
    LaunchedEffect(g.id, g.turn, g.dice, g.status) {
        if (soundOn && myOwnTurn && g.dice == 0) Sfx.ludoTurn()
    }
    // The winner collects the pot once
    LaunchedEffect(g.status, g.claimed, g.claimed2) {
        val mine1 = g.winnerUid == me && !g.claimed
        val mine2 = g.mate.isNotEmpty() && g.mate == me && !g.claimed2
        if (g.status == "done" && g.stake > 0L && (mine1 || mine2)) {
            vm.ludo.claim(me, myName, g.id)
                .onSuccess { vm.showMessage("You won $it coins!") }
                .onFailure { vm.showMessage(it.message ?: "Could not collect the coins") }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val pot = g.stake * g.paid.size
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                Ludo.modeName(g.mode) + " - free", Modifier.weight(1f),
                color = Galaxy.Muted, style = MaterialTheme.typography.labelMedium, maxLines = 1
            )
            Row(
                Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0x33FFFFFF)).clickable { watchersDlg = true }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { Text("👁 ${g.watchers.size}", style = MaterialTheme.typography.labelLarge) }
            Row(
                Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0x33FFFFFF)).padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LudoGemIcon(20.dp)
                Text("${LudoGems.count}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                TextButton(
                    onClick = {
                        gemAd({ LudoGems.add(appContext, 3); vm.showMessage("+3 gems") }, { vm.showMessage("No video ad could be shown") })
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) { Text("+3 ▶", color = Galaxy.Gold, fontWeight = FontWeight.Bold) }
            }
        }
        if (g.mode == Ludo.MASTER) {
            val mine = g.seatOf(me)
            Text(
                if (mine >= 0 && !g.killedBefore(mine)) "🔒 Kill 1 token to unlock Home! (your tokens keep going round until then)"
                else if (mine >= 0) "🔓 Home is open - bring any 1 token home to win"
                else "Quick Master: a seat needs 1 kill before its tokens may enter Home",
                color = Galaxy.Gold, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center
            )
        }
        if (g.mode == Ludo.TEAM) Text("Team A: Red + Yellow   -   Team B: Green + Blue", color = Galaxy.Muted, style = MaterialTheme.typography.labelSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SeatBadge(g, seatAt(0), onInfo, timerFrac = frac(seatAt(0)), autoOn = autoMe && seatAt(0) == mySeat, onAuto = { autoMe = false; vm.showMessage("AUTO is off. If you miss a turn, AUTO turns on again.") }, onPos = { chat.seatPos[seatAt(0)] = it }, onGift = giftFor(seatAt(0)))
            SeatBadge(g, seatAt(1), onInfo, timerFrac = frac(seatAt(1)), autoOn = autoMe && seatAt(1) == mySeat, onAuto = { autoMe = false; vm.showMessage("AUTO is off. If you miss a turn, AUTO turns on again.") }, onPos = { chat.seatPos[seatAt(1)] = it }, onGift = giftFor(seatAt(1)))
        }
        LudoBoard(
            modifier = Modifier.graphicsLayer { rotationZ = turns * 90f },
            tokens = g.tokens, legal = legal.toSet(), tapSeat = if (iControl && g.dice > 0) mover else null,
            arrows = g.mode == Ludo.ARROW,
            locked = if (g.mode == Ludo.MASTER) (0 until 4).filter { g.active(it) && !g.killedBefore(it) }.toSet() else emptySet(),
            onTap = { k -> scope.launch { vm.ludo.moveToken(g.id, g.turn, k).onFailure { vm.showMessage(it.message ?: "") } } }
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SeatBadge(g, seatAt(3), onInfo, timerFrac = frac(seatAt(3)), autoOn = autoMe && seatAt(3) == mySeat, onAuto = { autoMe = false; vm.showMessage("AUTO is off. If you miss a turn, AUTO turns on again.") }, onPos = { chat.seatPos[seatAt(3)] = it }, onGift = giftFor(seatAt(3)))
            if (isPlayer && g.status == "play") LudoChatButtons(chat)
            SeatBadge(g, seatAt(2), onInfo, timerFrac = frac(seatAt(2)), autoOn = autoMe && seatAt(2) == mySeat, onAuto = { autoMe = false; vm.showMessage("AUTO is off. If you miss a turn, AUTO turns on again.") }, onPos = { chat.seatPos[seatAt(2)] = it }, onGift = giftFor(seatAt(2)))
        }

        if (g.status == "done") {
            val winName = if (g.mode == Ludo.TEAM) "Team ${if (g.winner % 2 == 0) "A" else "B"} (${g.names[g.winner]} & ${g.names[Ludo.partner(g.winner)]})"
            else g.names.getOrNull(g.winner).orEmpty()
            SectionCard {
                Text("🏆 $winName wins!", style = MaterialTheme.typography.titleLarge, color = LudoColors.getOrElse(g.winner) { Galaxy.Gold })
                if (g.prize) {
                    val won = g.winnerUid == me || (g.mate.isNotEmpty() && g.mate == me)
                    Text(
                        if (prizeText != null) "🎁 You won: $prizeText" + (if (prizeText!!.contains(" ring for ")) " (find it in Shop > Profile Rings)" else " (added to your account)")
                        else if (won) "🎁 Getting your gift..." else "🎁 This was a gift game",
                        color = Galaxy.Gold, style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (g.stake > 0L) Text(
                    if (g.mode == Ludo.TEAM) "Pot: ${g.stake * g.paid.size} coins, shared by the team (${g.stake * 2} each)"
                    else "Pot: ${g.stake * g.paid.size} coins",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(onClick = onClose) { Text("Back to lobby") }
            }
        } else {
            val turnName = g.names[g.turn]
            if (g.msg.isNotBlank()) Text(g.msg, color = Galaxy.Gold, style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val shown = if (g.dice > 0) g.dice else g.roll
                RollingDice(shown, g.rolls)
                Column {
                    Text(
                        if (iControl) (if (g.dice == 0) "Your turn - roll!" else "Tap a glowing token")
                        else "$turnName is playing...",
                        color = LudoColors[g.turn], fontWeight = FontWeight.Bold
                    )
                    if (iControl && g.dice > 0) {
                        OutlinedButton(
                            onClick = {
                                if (!LudoGems.spend(appContext, 2)) { vm.showMessage("You need 2 gems. Tap +3 ▶ to get gems."); return@OutlinedButton }
                                scope.launch {
                                    vm.ludo.undoRoll(g.id, g.turn).onFailure { LudoGems.add(appContext, 2); vm.showMessage(it.message ?: "Could not undo") }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                        ) { Text("↺ Roll again  (2 "); LudoGemIcon(16.dp); Text(")") }
                    }
                    if (iControl && g.dice == 0) {
                        Button(onClick = { scope.launch { vm.ludo.roll(g.id, g.turn).onFailure { vm.showMessage(it.message ?: "") } } }) {
                            Text("🎲 Roll")
                        }
                    }
                }
            }
            if (isPlayer) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Checkbox(autoMe, { autoMe = it })
                    Text(
                        if (autoMe) "🤖 Auto is playing for you - untick to play yourself"
                        else if (myOwnTurn) "🤖 Auto  (⏱ $secsLeft s)"
                        else "🤖 Auto",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (autoMe) Galaxy.Gold else Galaxy.Muted
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { diceDlg = true }) { Text("🎲 Dice") }
                    TextButton(onClick = { soundOn = !soundOn }) { Text(if (soundOn) "🔊" else "🔇") }
                }
            }
            if (isPlayer && g.watch) OutlinedButton(onClick = onProxy) { Text("Let a viewer play for me") }
            if (!isPlayer) Text("You are watching. Viewers cannot join the game.", color = Galaxy.Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun WaitingRoom(g: LudoGame, me: String, onInfo: (String, String) -> Unit, onInvite: () -> Unit, onClose: () -> Unit) {
    val vm = LocalAppViewModel.current
    val scope = rememberCoroutineScope()
    val isHost = g.host == me
    val joined = g.seats.count { it != "" && it != "x" }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (g.status == "gone") {
            Text("The host closed this table.", color = Galaxy.Text)
            Button(onClick = {
                scope.launch { vm.ludo.leave(me, g.id); onClose() }
            }) { Text("OK" + if (g.stake > 0L && me in g.paid) " (take my ${g.stake} coins back)" else "") }
            return@Column
        }
        Text(
            "${Ludo.modeName(g.mode)} - " + (if (g.stake == 0L) "free" else "${g.stake} coins each"),
            color = Galaxy.Text, style = MaterialTheme.typography.titleMedium
        )
        Text("Waiting for players ($joined/${g.max})", color = Galaxy.Muted)
        for (s in 0 until 4) {
            if (g.seats[s] == "x") continue
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(LudoColors[s]))
                if (g.mode == Ludo.TEAM) Text(if (s % 2 == 0) "Team A" else "Team B", color = Galaxy.Muted, style = MaterialTheme.typography.labelSmall)
                if (g.seats[s] == "") Text("open seat", color = Galaxy.Muted)
                else Row(Modifier.clickable { onInfo(g.seats[s], g.names[s]) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RingedPicture(g.seats[s], g.names[s], 40.dp)
                    Text(g.names[s], color = Galaxy.Text)
                }
            }
        }
        if (isHost) {
            Button(onClick = onInvite, modifier = Modifier.fillMaxWidth()) { Text("📨 Invite friends") }
            if (g.stake == 0L) {
                Button(
                    enabled = !busy, modifier = Modifier.fillMaxWidth(),
                    onClick = { busy = true; scope.launch { vm.ludo.start(me, g.id, true).onFailure { vm.showMessage(it.message ?: "") }; busy = false } }
                ) { Text("Start now (robots fill open seats)") }
            }
            Button(
                enabled = !busy && joined >= 2, modifier = Modifier.fillMaxWidth(),
                onClick = { busy = true; scope.launch { vm.ludo.start(me, g.id, false).onFailure { vm.showMessage(it.message ?: "") }; busy = false } }
            ) { Text(if (g.stake == 0L) "Start with the players here" else "Start") }
        } else Text("The host will start the game.", color = Galaxy.Muted)
        OutlinedButton(
            onClick = { scope.launch { vm.ludo.leave(me, g.id); onClose() } }, modifier = Modifier.fillMaxWidth()
        ) { Text(if (isHost) "Close table" + (if (g.stake > 0L) " (coins come back)" else "") else "Leave table") }
    }
}

/** The dice: it tumbles for a moment each time somebody rolls, then shows the number. */
@Composable
private fun RollingDice(value: Int, rolls: Int) {
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { LudoDice.load(context) }
    var shown by remember { mutableIntStateOf(value) }
    val first = remember { rolls }
    val spinX = remember { androidx.compose.animation.core.Animatable(0f) }
    val spinY = remember { androidx.compose.animation.core.Animatable(0f) }
    val hop = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(rolls) {
        if (rolls == first) { shown = value; return@LaunchedEffect }
        launch { spinX.snapTo(0f); spinX.animateTo(720f, androidx.compose.animation.core.tween(620)) }
        launch { spinY.snapTo(0f); spinY.animateTo(540f, androidx.compose.animation.core.tween(620)) }
        launch {
            hop.animateTo(1.28f, androidx.compose.animation.core.tween(240))
            hop.animateTo(1f, androidx.compose.animation.core.spring(androidx.compose.animation.core.Spring.DampingRatioMediumBouncy))
        }
        repeat(8) { shown = (1..6).random(); delay(75) }
        shown = value
    }
    LaunchedEffect(value) { if (spinX.value == 0f || spinX.value >= 720f) shown = value }
    LudoDiceFace(
        LudoDice.style, shown, 84.dp,
        Modifier.graphicsLayer {
            rotationX = spinX.value; rotationY = spinY.value
            scaleX = hop.value; scaleY = hop.value
            cameraDistance = 16f * density
        }
    )
}


private fun weekStartMillis(): Long {
    val c = java.util.Calendar.getInstance()
    c.firstDayOfWeek = java.util.Calendar.MONDAY
    c.set(java.util.Calendar.HOUR_OF_DAY, 0); c.set(java.util.Calendar.MINUTE, 0)
    c.set(java.util.Calendar.SECOND, 0); c.set(java.util.Calendar.MILLISECOND, 0)
    val back = (c.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7 // Monday = 0
    c.add(java.util.Calendar.DAY_OF_YEAR, -back)
    return c.timeInMillis
}

/** This week's most active Ludo players (Monday to Sunday). The Owner sends the rewards by hand. */
@Composable
internal fun WeeklyLudoBoard() {
    val vm = LocalAppViewModel.current
    val scope = rememberCoroutineScope()
    val me = vm.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val start = remember { weekStartMillis() }
    var rows by remember { mutableStateOf<List<com.example.data.remote.LudoWeekRow>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var byWins by rememberSaveable { mutableStateOf(true) }
    fun load() {
        if (loading) return
        loading = true
        scope.launch {
            vm.ludo.weekBoard(start).onSuccess { rows = it }.onFailure { vm.showMessage(it.message ?: "Could not load the leaderboard") }
            loading = false
        }
    }
    LaunchedEffect(Unit) { load() }
    val daysLeft = (((start + 7 * 86_400_000L) - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0L)
    SectionCard {
        Text("🏆 Weekly Ludo leaderboard", style = MaterialTheme.typography.titleMedium)
        Text(
            "Monday to Sunday ($daysLeft days left). The top players get a reward from the Owner at the end of the week. " +
                "Only finished games with 2 or more real players count.",
            style = MaterialTheme.typography.bodySmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(byWins, { byWins = true }, label = { Text("Most wins") })
            FilterChip(!byWins, { byWins = false }, label = { Text("Most played") })
            OutlinedButton(onClick = { load() }, enabled = !loading) { Text(if (loading) "..." else "Refresh") }
        }
        val list = rows
        if (list == null) Text(if (loading) "Loading..." else "No data yet", style = MaterialTheme.typography.bodySmall)
        else {
            val top = (if (byWins) list.sortedWith(compareByDescending<com.example.data.remote.LudoWeekRow> { it.wins }.thenByDescending { it.played })
                else list.sortedWith(compareByDescending<com.example.data.remote.LudoWeekRow> { it.played }.thenByDescending { it.wins }))
                .filter { if (byWins) it.wins > 0 else it.played > 0 }
            if (top.isEmpty()) Text("No finished games this week yet.", style = MaterialTheme.typography.bodySmall)
            val myRank = top.indexOfFirst { it.uid == me }
            top.take(10).forEachIndexed { i, r ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("#${i + 1}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(34.dp))
                    RingedPicture(r.uid, r.name, 36.dp)
                    Column(Modifier.weight(1f)) {
                        Text(r.name.ifBlank { "Player" }, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text("${r.wins} wins · ${r.played} games", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (myRank >= 0) Text("You are #${myRank + 1} with ${top[myRank].wins} wins, ${top[myRank].played} games", color = Galaxy.Gold, style = MaterialTheme.typography.bodyMedium)
            else if (list.isNotEmpty()) Text("You have no ${if (byWins) "wins" else "games"} this week yet.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
