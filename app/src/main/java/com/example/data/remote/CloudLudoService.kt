package com.example.data.remote

import com.example.domain.Ludo
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** One Ludo table. Seats hold a User ID, "bot", "" (open) or "x" (not used). */
class LudoGame(
    val id: String, val host: String, val mode: String, val stake: Long, val max: Int,
    val seats: List<String>, val names: List<String>, val paid: List<String>,
    val tokens: List<Int>, val turn: Int, val dice: Int, val roll: Int, val rollSeat: Int, val sixes: Int,
    val status: String, val winner: Int, val winnerUid: String, val claimed: Boolean,
    val proxy: Map<String, String>, val watchers: List<String>, val left: List<Int>,
    val watch: Boolean, val at: Long, val turnAt: Long, val msg: String,
    val rolls: Int = 0, val mate: String = "", val claimed2: Boolean = false, val prize: Boolean = false, val kills: Int = 0
) {
    /** Quick Master: this seat has killed at least once, so its Home lane is open. */
    fun killedBefore(seat: Int): Boolean = mode != Ludo.MASTER || (kills shr seat) and 1 == 1
    /** The seat whose tokens move now (the partner's when the roller has finished in Team Up). */
    fun acting(): Int = Ludo.acting(tokens, turn, mode)
    fun playing(s: Int) = seats[s] != "" && seats[s] != "x"
    fun active(s: Int) = playing(s) && s !in left
    val activeList: List<Boolean> get() = (0 until 4).map { active(it) }
    fun humans() = (0 until 4).filter { active(it) && seats[it] != "bot" }
    fun seatOf(uid: String) = seats.indexOf(uid)
    /** The seat that moves the robots and idle players: the first human still in the game. */
    fun driver(): String? = humans().firstOrNull()?.let { seats[it] }
}

class LudoChatMsg(val id: String, val uid: String, val name: String, val seat: Int, val text: String, val emoji: Int, val at: Long, val to: Int = -1)

class LudoWeekRow(val uid: String, val name: String, val played: Int, val wins: Int)

class LudoInvite(val id: String, val gid: String, val from: String, val fromName: String, val at: Long)

/**
 * Online Ludo. ludoGames/{id} holds a table (see firestore.rules); the coins of a stake game
 * leave the wallet when a player sits and the winner collects the pot with [claim].
 */
class CloudLudoService {
    private val db = FirebaseFirestore.getInstance()
    private fun games() = db.collection("ludoGames")

    @Suppress("UNCHECKED_CAST")
    private fun DocumentSnapshot.toGame(): LudoGame? {
        if (!exists()) return null
        fun strs(k: String) = (get(k) as? List<*>)?.map { it?.toString().orEmpty() }.orEmpty()
        fun ints(k: String) = (get(k) as? List<*>)?.map { (it as? Number)?.toInt() ?: 0 }.orEmpty()
        val seats = strs("seats").let { if (it.size == 4) it else listOf("", "x", "", "x") }
        val names = strs("names").let { if (it.size == 4) it else List(4) { "" } }
        val tokens = ints("tokens").let { if (it.size == 16) it else Ludo.freshTokens() }
        return LudoGame(
            id, getString("host").orEmpty(), getString("mode") ?: Ludo.QUICK, getLong("stake") ?: 0L,
            (getLong("max") ?: 2L).toInt(), seats, names, strs("paid"), tokens,
            (getLong("turn") ?: 0L).toInt(), (getLong("dice") ?: 0L).toInt(), (getLong("roll") ?: 0L).toInt(),
            (getLong("rollSeat") ?: 0L).toInt(), (getLong("sixes") ?: 0L).toInt(),
            getString("status") ?: "wait", (getLong("winner") ?: -1L).toInt(), getString("winnerUid").orEmpty(),
            getBoolean("claimed") ?: false,
            (get("proxy") as? Map<String, Any?>)?.mapValues { it.value?.toString().orEmpty() }.orEmpty(),
            strs("watchers"), ints("left"), getBoolean("watch") ?: true,
            getTimestamp("at")?.toDate()?.time ?: 0L, getTimestamp("turnAt")?.toDate()?.time ?: 0L,
            getString("msg").orEmpty(), (getLong("rolls") ?: 0L).toInt(), getString("mate").orEmpty(),
            getBoolean("claimed2") ?: false, getBoolean("prize") ?: false, (getLong("kills") ?: 0L).toInt()
        )
    }

    fun observeGame(id: String): Flow<Live<LudoGame?>> = games().document(id).live { it.toGame() }

    /** Tables that wait for players or are being played. */
    fun observeLobby(): Flow<Live<List<LudoGame>>> =
        games().whereIn("status", listOf("wait", "play")).limit(60).live { snap ->
            snap.documents.mapNotNull { it.toGame() }.sortedByDescending { it.at }
        }

    private fun wallet(uid: String) = db.collection("wallets").document(uid)

    private fun nextActiveSeat(g: LudoGame, from: Int, left: List<Int>): Int {
        val act = (0 until 4).map { g.playing(it) && it !in left }
        return Ludo.nextSeat(from, act)
    }

    /** Makes a table. A stake game takes the host's stake at once. Returns the table id. */
    suspend fun create(
        uid: String, name: String, mode: String, stake: Long, max: Int, watch: Boolean, robotsNow: Boolean,
        prize: Boolean = false
    ): Result<String> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            require(max in 2..4) { "2 to 4 players" }
            require(mode in listOf(Ludo.QUICK, Ludo.CLASSIC, Ludo.TEAM, Ludo.ARROW, Ludo.MASTER)) { "Unknown game type" }
            require(mode != Ludo.TEAM || max == 4) { "Team Up needs 4 players" }
            require(stake == 0L || stake == 1L) { "The stake is 1 coin" }
            require(stake == 0L || !robotsNow) { "Robots only play for fun" }
            require(!prize || (!robotsNow && stake == 0L)) { "A gift game is for real players only" }
            val ref = games().document()
            val seats = MutableList(4) { "x" }
            val openSeats = when (max) { 2 -> listOf(0, 2); 3 -> listOf(0, 1, 2); else -> listOf(0, 1, 2, 3) }
            openSeats.forEach { seats[it] = "" }
            seats[0] = uid
            val names = MutableList(4) { "" }
            names[0] = name.take(30)
            if (robotsNow) openSeats.forEach { if (seats[it] == "") { seats[it] = "bot"; names[it] = "Robot ${it + 1}" } }
            val playNow = robotsNow
            val data = hashMapOf<String, Any>(
                "host" to uid, "mode" to mode, "stake" to stake, "max" to max.toLong(),
                "seats" to seats, "names" to names, "paid" to (if (stake > 0L) listOf(uid) else emptyList<String>()),
                "tokens" to Ludo.freshTokens().map { it.toLong() },
                "turn" to 0L, "dice" to 0L, "roll" to 0L, "rollSeat" to 0L, "sixes" to 0L,
                "status" to (if (playNow) "play" else "wait"), "winner" to -1L, "winnerUid" to "", "claimed" to false,
                "proxy" to emptyMap<String, String>(), "watchers" to emptyList<String>(), "left" to emptyList<Long>(),
                "watch" to watch, "at" to FieldValue.serverTimestamp(), "turnAt" to FieldValue.serverTimestamp(), "msg" to "",
                "rolls" to 0L, "mate" to "", "claimed2" to false
            )
            if (prize) data["prize"] = true
            if (mode == Ludo.MASTER) data["kills"] = 0L
            db.runTransaction { tx ->
                if (stake > 0L) debit(tx, uid, ref.id, stake)
                tx.set(ref, data)
                null
            }.await()
            ref.id
        }
    }

    private fun debit(tx: com.google.firebase.firestore.Transaction, uid: String, gid: String, stake: Long) {
        val w = tx.get(wallet(uid))
        val coins = w.getLong("coins") ?: 0L
        check(coins >= stake) { "You need $stake coins" }
        tx.update(wallet(uid), mapOf("coins" to coins - stake, "lastPurchase" to "ludo/$gid"))
    }

    private fun credit(tx: com.google.firebase.firestore.Transaction, uid: String, gid: String, amount: Long, walletSnap: DocumentSnapshot) {
        tx.update(wallet(uid), mapOf("coins" to (walletSnap.getLong("coins") ?: 0L) + amount, "lastPurchase" to "ludo", "lastGroupId" to gid))
    }

    suspend fun join(uid: String, name: String, gid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val ref = games().document(gid)
            db.runTransaction { tx ->
                val g = tx.get(ref).toGame() ?: error("Table not found")
                check(g.status == "wait") { "This table already started" }
                check(uid !in g.seats) { "You are already on this table" }
                val i = g.seats.indexOf("")
                check(i >= 0) { "The table is full" }
                if (g.stake > 0L) debit(tx, uid, gid, g.stake)
                val seats = g.seats.toMutableList().also { it[i] = uid }
                val names = g.names.toMutableList().also { it[i] = name.take(30) }
                val upd = hashMapOf<String, Any>("seats" to seats, "names" to names)
                if (g.stake > 0L) upd["paid"] = g.paid + uid
                tx.update(ref, upd)
                null
            }.await()
            Unit
        }
    }

    /** Host: begins the game. Open seats stay empty (stake games) or get robots (free games). */
    suspend fun start(uid: String, gid: String, robots: Boolean): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val ref = games().document(gid)
            db.runTransaction { tx ->
                val g = tx.get(ref).toGame() ?: error("Table not found")
                check(g.host == uid && g.status == "wait") { "Only the host can start" }
                val seats = g.seats.toMutableList()
                val names = g.names.toMutableList()
                for (i in 0 until 4) if (seats[i] == "") {
                    if (robots && g.stake == 0L) { seats[i] = "bot"; names[i] = "Robot ${i + 1}" } else seats[i] = "x"
                }
                check(seats.count { it != "x" } >= 2) { "Wait for at least one more player or add robots" }
                check(g.mode != Ludo.TEAM || seats.none { it == "x" }) { "Team Up needs all 4 players" }
                val first = seats.indexOfFirst { it != "x" }
                tx.update(
                    ref, mapOf(
                        "seats" to seats, "names" to names, "status" to "play", "turn" to first.toLong(),
                        "dice" to 0L, "sixes" to 0L, "turnAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
            Unit
        }
    }

    // One write at a time per table state: a tap and the auto player can both fire from the same
    // snapshot, and a second write from stale state would be refused (or roll twice).
    private val inFlight = java.util.Collections.synchronizedSet(HashSet<String>())

    private suspend fun fastWrite(g: LudoGame, op: String, upd: Map<String, Any>): Result<Unit> {
        val key = "${g.id}:${g.rolls}:${g.dice}:${g.turn}:${g.tokens.hashCode()}:$op"
        if (!inFlight.add(key)) return Result.failure(Exception(""))
        return try {
            // update() shows in the local snapshot at once (no wait for the server), unlike a transaction
            withTimeout(CLOUD_TIMEOUT_MS * 2) { games().document(g.id).update(upd).await() }
            Result.success(Unit)
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            Result.failure(Exception("No answer from the server. Check your internet."))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val m = readableCloudError(e)
            Result.failure(Exception(if (m.startsWith("Permission denied")) "Move refused ($op). Tap again." else m))
        } finally { inFlight.remove(key) }
    }

    /** Rolls for whoever's turn it is, from the table state the player sees. */
    suspend fun roll(g: LudoGame): Result<Int> {
        if (g.status != "play" || g.dice != 0) return Result.failure(Exception(""))
        val d = (1..6).random()
        val sixes = if (d == 6) g.sixes + 1 else 0
        val legal = Ludo.legal(g.tokens, g.acting(), d, g.mode, g.killedBefore(g.acting()))
        val upd = hashMapOf<String, Any>(
            "roll" to d.toLong(), "rollSeat" to g.turn.toLong(), "rolls" to (g.rolls + 1).toLong(), "turnAt" to FieldValue.serverTimestamp()
        )
        when {
            sixes >= 3 || legal.isEmpty() -> {
                upd["turn"] = nextActiveSeat(g, g.turn, g.left).toLong()
                upd["dice"] = 0L; upd["sixes"] = 0L
                upd["msg"] = if (sixes >= 3) "${g.names[g.turn]}: three 6s, turn lost" else "${g.names[g.turn]}: no move"
            }
            else -> { upd["dice"] = d.toLong(); upd["sixes"] = sixes.toLong(); upd["msg"] = "" }
        }
        return fastWrite(g, "roll", upd).map { d }
    }

    /** Takes back the dice just rolled (it is then rolled again). Only before a token has moved. */
    suspend fun undoRoll(g: LudoGame): Result<Unit> {
        if (g.status != "play" || g.dice <= 0) return Result.failure(Exception("Too late to undo"))
        return fastWrite(
            g, "undo", mapOf(
                "dice" to 0L, "sixes" to (if (g.dice == 6) maxOf(0, g.sixes - 1) else g.sixes).toLong(),
                "msg" to "", "turnAt" to FieldValue.serverTimestamp()
            )
        )
    }

    /** Moves token [k] of the seat whose turn it is. */
    suspend fun moveToken(g: LudoGame, k: Int): Result<Unit> {
        if (g.status != "play" || g.dice <= 0) return Result.failure(Exception(""))
        val mover = g.acting()
        if (k !in Ludo.legal(g.tokens, mover, g.dice, g.mode, g.killedBefore(mover))) return Result.failure(Exception("That token cannot move"))
        val m = Ludo.move(g.tokens, mover, k, g.dice, g.mode, g.killedBefore(mover))
        val upd = hashMapOf<String, Any>(
            "tokens" to m.tokens.map { it.toLong() }, "dice" to 0L, "turnAt" to FieldValue.serverTimestamp(),
            "msg" to (if (m.killed) "${g.names[g.turn]} sent a token home!" else if (m.home) "${g.names[g.turn]} reached home!" else "")
        )
        if (g.mode == Ludo.MASTER && m.killed && !g.killedBefore(mover)) upd["kills"] = (g.kills or (1 shl mover)).toLong()
        if (Ludo.won(m.tokens, g.turn, g.mode)) {
            upd["status"] = "done"; upd["winner"] = g.turn.toLong(); upd["winnerUid"] = g.seats[g.turn]
            upd["mate"] = if (g.mode == Ludo.TEAM) g.seats[Ludo.partner(g.turn)] else ""
            upd["msg"] = if (g.mode == Ludo.TEAM) "${g.names[g.turn]} & ${g.names[Ludo.partner(g.turn)]} win!" else "${g.names[g.turn]} wins!"
        } else if (!(g.dice == 6 || m.killed || m.home)) {
            upd["turn"] = nextActiveSeat(g, g.turn, g.left).toLong(); upd["sixes"] = 0L
        }
        return fastWrite(g, "move", upd)
    }

    /** Leaves a table. Waiting: the seat (and stake) is given back. Playing: the stake stays in the pot. */
    suspend fun leave(uid: String, gid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val ref = games().document(gid)
            db.runTransaction { tx ->
                val g = tx.get(ref).toGame() ?: error("Table not found")
                val wsnap = if (g.stake > 0L && uid in g.paid && g.status != "play" && g.status != "done") tx.get(wallet(uid)) else null
                val seat = g.seatOf(uid)
                when (g.status) {
                    "wait", "gone" -> {
                        if (seat < 0 && uid !in g.paid) return@runTransaction null
                        val seats = g.seats.toMutableList()
                        val names = g.names.toMutableList()
                        var status = g.status
                        if (seat >= 0) { seats[seat] = ""; names[seat] = "" }
                        if (uid == g.host && g.status == "wait") status = "gone"
                        val paid = g.paid - uid
                        if (wsnap != null) credit(tx, uid, gid, g.stake, wsnap)
                        tx.update(ref, mapOf("seats" to seats, "names" to names, "paid" to paid, "status" to status))
                    }
                    "play" -> {
                        if (seat < 0) return@runTransaction null
                        val left = g.left + seat
                        val remaining = (0 until 4).filter { g.playing(it) && it !in left }
                        val humansLeft = remaining.filter { g.seats[it] != "bot" }
                        val upd = hashMapOf<String, Any>(
                            "left" to left.map { it.toLong() }, "turnAt" to FieldValue.serverTimestamp(),
                            "msg" to "${g.names[seat]} left the game"
                        )
                        if (g.mode == Ludo.TEAM) {
                            val w = (seat + 1) % 4
                            upd["status"] = "done"; upd["winner"] = w.toLong(); upd["winnerUid"] = g.seats[w]
                            upd["mate"] = g.seats[Ludo.partner(w)]
                        } else if (humansLeft.size <= 1) {
                            val w = humansLeft.firstOrNull() ?: remaining.firstOrNull() ?: seat
                            upd["status"] = "done"; upd["winner"] = w.toLong(); upd["winnerUid"] = g.seats[w]
                        } else if (g.turn == seat) {
                            upd["turn"] = nextActiveSeat(g, seat, left).toLong(); upd["dice"] = 0L; upd["sixes"] = 0L
                        }
                        tx.update(ref, upd)
                    }
                }
                null
            }.await()
            Unit
        }
    }

    /** The winner takes the pot (and a stake game is written to the winners list). */
    suspend fun claim(uid: String, name: String, gid: String): Result<Long> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val ref = games().document(gid)
            val pot = db.runTransaction { tx ->
                val g = tx.get(ref).toGame() ?: error("Table not found")
val first = g.winnerUid == uid && !g.claimed
                val second = g.mate == uid && g.mate.isNotEmpty() && !g.claimed2
                check(g.status == "done" && (first || second)) { "Nothing to collect" }
                val pot = if (g.mode == Ludo.TEAM) g.stake * 2 else g.stake * g.paid.size
                if (pot > 0L) {
                    val w = tx.get(wallet(uid))
                    credit(tx, uid, gid, pot, w)
                }
                tx.update(ref, if (first) "claimed" else "claimed2", true)
                pot
            }.await()
            if (pot > 0L) CloudWinService().record(uid, name, "ludo", "$pot coins", pot * 100L)
            pot
        }
    }

    suspend fun addWatcher(uid: String, gid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { games().document(gid).update("watchers", FieldValue.arrayUnion(uid)).await(); Unit }
    }

    /** A player lets a viewer play their seat ([viewer] empty = take it back). */
    suspend fun setProxy(gid: String, seat: Int, viewer: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { games().document(gid).update("proxy.$seat", viewer).await(); Unit }
    }

    fun observeInvites(uid: String): Flow<Live<List<LudoInvite>>> =
        db.collection("ludoInvites").whereEqualTo("to", uid).live { snap ->
            snap.documents.mapNotNull { d ->
                val gid = d.getString("gid") ?: return@mapNotNull null
                LudoInvite(d.id, gid, d.getString("from").orEmpty(), d.getString("fromName").orEmpty(),
                    d.getTimestamp("at")?.toDate()?.time ?: 0L)
            }.filter { System.currentTimeMillis() - it.at < 30 * 60_000L }.sortedByDescending { it.at }
        }

    suspend fun invite(from: String, fromName: String, gid: String, to: List<String>): Result<Int> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            db.runBatch { b ->
                to.forEach { t ->
                    b.set(db.collection("ludoInvites").document("${gid}_$t"), mapOf(
                        "to" to t, "from" to from, "fromName" to fromName.take(30), "gid" to gid,
                        "at" to FieldValue.serverTimestamp()
                    ))
                }
            }.await()
            to.size
        }
    }

    suspend fun deleteInvite(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { db.collection("ludoInvites").document(id).delete().await(); Unit }
    }

    // ---------------------------------------------------------------- Gift games

    /** A gift the Owner chose: a ring (ring + days) or a set of items (title + grants), with its chance. */
    class LudoPrize(
        val id: String, val kind: String, val ring: Int, val days: Long, val weight: Long,
        val title: String, val grants: Map<String, Long>
    )

    fun observePrizes(): Flow<Live<List<LudoPrize>>> =
        db.collection("ludoPrizes").live { snap ->
            snap.documents.map { d ->
                val grants = (d.get("grants") as? Map<*, *>).orEmpty().mapNotNull { (k, v) ->
                    val n = (v as? Number)?.toLong() ?: return@mapNotNull null
                    (k as? String)?.let { it to n }
                }.toMap()
                LudoPrize(
                    d.id, d.getString("kind") ?: "ring", d.id.toIntOrNull() ?: 0, d.getLong("days") ?: 1L,
                    (d.getLong("weight") ?: 1L).coerceAtLeast(1L), d.getString("title").orEmpty(), grants
                )
            }.sortedBy { it.id }
        }

    suspend fun setPrize(ring: Int, days: Long, weight: Long): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            require(ring in 1..55) { "Ring 1 to 55" }
            require(days >= 1L) { "At least 1 day" }
            require(weight >= 1L) { "Chance must be 1 or more" }
            db.collection("ludoPrizes").document(ring.toString()).set(mapOf("days" to days, "weight" to weight)).await()
            Unit
        }
    }

    /** A prize of items (keys, balls, tokens, authority, gifts, costumes...) - the same items a Deal can hold. */
    suspend fun addItemPrize(title: String, grants: Map<String, Long>, weight: Long): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            require(title.isNotBlank()) { "Give the gift a name" }
            require(grants.isNotEmpty()) { "Choose what the winner gets" }
            require(weight >= 1L) { "Chance must be 1 or more" }
            val id = "d_" + java.lang.Long.toString(System.currentTimeMillis(), 36)
            db.collection("ludoPrizes").document(id).set(
                mapOf("kind" to "deal", "title" to title.take(40), "grants" to grants, "weight" to weight)
            ).await()
            Unit
        }
    }

    suspend fun removePrize(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { db.collection("ludoPrizes").document(id).delete().await(); Unit }
    }

    private suspend fun waitingPrizeTables(uid: String): List<LudoGame> {
        val cutoff = System.currentTimeMillis() - 3 * 60_000L
        return games().whereEqualTo("status", "wait").whereEqualTo("prize", true).limit(20).get().await()
            .documents.mapNotNull { it.toGame() }
            .filter { (it.at == 0L || it.at > cutoff) && uid !in it.seats && "" in it.seats }
            .sortedBy { it.id }
    }

    /**
     * "Play to win gifts": sits at a waiting gift table, or opens one (Arrow, 4 players, each for
     * themselves). Two people who open a table at the same moment end up at the same one.
     */
    suspend fun quickPrize(uid: String, name: String): Result<String> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 5) {
            for (t in waitingPrizeTables(uid)) {
                if (join(uid, name, t.id).isSuccess) return@withTimeout t.id
            }
            val mine = create(uid, name, Ludo.ARROW, 0L, 4, true, false, prize = true).getOrThrow()
            kotlinx.coroutines.delay(3000)
            val other = waitingPrizeTables(uid).firstOrNull { it.id < mine }
            val me = games().document(mine).get().await().toGame()
            if (other != null && me != null && me.seats.count { it != "" && it != "x" } == 1) {
                if (join(uid, name, other.id).isSuccess) {
                    leave(uid, mine)
                    return@withTimeout other.id
                }
            }
            mine
        }
    }

    /** What a winner got: a ring ([ring] > 0, for [days]) or items (named [title]). */
    class PrizeWin(val ring: Int, val days: Long, val title: String = "")

    /** A winner of a finished gift table gets one random gift of the Owner's list (once per game). */
    suspend fun claimPrize(uid: String, gid: String): Result<PrizeWin> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 4) {
            val winId = "${gid}_$uid"
            val win = db.collection("ludoWins").document(winId)
            val old = win.get().await()
            if (old.exists()) {
                val dealId = old.getString("deal")
                if (dealId != null) {
                    // items: make sure the deal was really taken (it may have failed the first time)
                    if (!db.collection("dealBuys").document("${uid}_$dealId").get().await().exists()) {
                        CloudDealService().buy(uid, dealId).getOrThrow()
                    }
                    val title = db.collection("deals").document(dealId).get().await().getString("title").orEmpty()
                    return@withTimeout PrizeWin(0, 0L, title)
                }
                return@withTimeout PrizeWin((old.getLong("ring") ?: 0L).toInt(), old.getLong("days") ?: 0L)
            }
            val list = db.collection("ludoPrizes").get().await().documents.filter { it.getString("kind") == "deal" }
            check(list.isNotEmpty()) { "The Owner has not chosen gifts yet" }
            val weights = list.map { (it.getLong("weight") ?: 1L).coerceAtLeast(1L) }
            var roll = (1..weights.sum().toInt()).random()
            var index = list.lastIndex
            for (n in list.indices) { roll -= weights[n].toInt(); if (roll <= 0) { index = n; break } }
            val pick = list[index]
            if (pick.getString("kind") == "deal") {
                val dealId = "L_$winId"
                val grants = (pick.get("grants") as? Map<*, *>).orEmpty()
                val title = pick.getString("title").orEmpty()
                db.runTransaction { tx ->
                    check(!tx.get(win).exists()) { "Already collected" }
                    tx.set(win, mapOf("gid" to gid, "uid" to uid, "prize" to pick.id, "deal" to dealId, "at" to FieldValue.serverTimestamp()))
                    tx.set(
                        db.collection("deals").document(dealId), mapOf(
                            "title" to title, "kind" to "other", "price" to 0L, "salePrice" to 0L, "enabled" to true,
                            "grants" to grants, "until" to 0L, "at" to System.currentTimeMillis(), "win" to winId
                        )
                    )
                    null
                }.await()
                CloudDealService().buy(uid, dealId).getOrThrow()
                return@withTimeout PrizeWin(0, 0L, title)
            }
            val ring = pick.id.toIntOrNull() ?: error("Bad gift")
            val days = pick.getLong("days") ?: 1L
            val buy = db.collection("avatars").document(uid).collection("ringBuys").document(winId)
            db.runTransaction { tx ->
                check(!tx.get(win).exists()) { "Already collected" }
                tx.set(win, mapOf("gid" to gid, "uid" to uid, "ring" to ring.toLong(), "days" to days, "at" to FieldValue.serverTimestamp()))
                tx.set(buy, mapOf("itemId" to ring.toLong(), "price" to 0L, "days" to days, "boughtAt" to FieldValue.serverTimestamp()))
                null
            }.await()
            PrizeWin(ring, days)
        }
    }

    private var boardAt = 0L
    private var boardSince = 0L
    private var boardRows: List<LudoWeekRow> = emptyList()

    /**
     * Games finished since [since] (the start of this week), counted per real player. A game counts when it is done,
     * had 2 or more real players and was really played (10+ dice rolls). Kept for 3 minutes to save reads.
     */
    suspend fun weekBoard(since: Long): Result<List<LudoWeekRow>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            if (boardSince == since && System.currentTimeMillis() - boardAt < 180_000L) return@withTimeout boardRows
            val docs = games().whereGreaterThanOrEqualTo("at", com.google.firebase.Timestamp(java.util.Date(since)))
                .limit(2000).get().await().documents
            val played = HashMap<String, Int>(); val wins = HashMap<String, Int>(); val names = HashMap<String, String>()
            for (d in docs) {
                val g = d.toGame() ?: continue
                if (g.status != "done" || g.rolls < 10) continue
                val humans = (0 until 4).filter { g.playing(it) && g.seats[it] != "bot" }
                if (humans.size < 2) continue
                humans.forEach { s ->
                    val u = g.seats[s]
                    played[u] = (played[u] ?: 0) + 1
                    if (g.names[s].isNotBlank()) names[u] = g.names[s]
                }
                if (g.winnerUid.isNotEmpty()) wins[g.winnerUid] = (wins[g.winnerUid] ?: 0) + 1
                if (g.mate.isNotEmpty()) wins[g.mate] = (wins[g.mate] ?: 0) + 1
            }
            boardRows = played.keys.map { LudoWeekRow(it, names[it].orEmpty(), played[it] ?: 0, wins[it] ?: 0) }
            boardSince = since; boardAt = System.currentTimeMillis()
            boardRows
        }
    }

    /** New chat messages and reactions of a table (only those sent while this phone is in the game). */
    fun observeChat(gid: String): Flow<LudoChatMsg> = callbackFlow {
        val start = System.currentTimeMillis()
        val reg = db.collection("ludoChat").whereEqualTo("gid", gid).addSnapshotListener { snap, _ ->
            snap?.documentChanges?.forEach { ch ->
                if (ch.type == com.google.firebase.firestore.DocumentChange.Type.ADDED) {
                    val d = ch.document
                    val at = d.getTimestamp("at", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
                    if (at >= start - 4000L) {
                        trySend(
                            LudoChatMsg(
                                d.id, d.getString("uid").orEmpty(), d.getString("name").orEmpty(),
                                (d.getLong("seat") ?: 0L).toInt(), d.getString("text").orEmpty(), (d.getLong("emoji") ?: -1L).toInt(), at, (d.getLong("to") ?: -1L).toInt()
                            )
                        )
                    }
                }
            }
        }
        awaitClose { reg.remove() }
    }

    /** A chat line (emoji = -1) or one of the 10 reactions (text empty). */
    suspend fun sendChat(gid: String, uid: String, name: String, seat: Int, text: String, emoji: Int, to: Int = -1): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("ludoChat").add(
                mapOf(
                    "gid" to gid, "uid" to uid, "name" to name.take(40), "seat" to seat.toLong(),
                    "text" to text.take(250), "emoji" to emoji.toLong(), "to" to to.toLong(), "at" to FieldValue.serverTimestamp()
                )
            ).await()
            Unit
        }
    }
}
