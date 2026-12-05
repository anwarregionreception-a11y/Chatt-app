package com.example.data.remote

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlin.random.Random

/** My place in Tic-Tac-Toe: waiting for an opponent (game is empty) or in a game. */
data class TttSeat(val mode: String = "", val stake: Long = 0L, val game: String = "")

data class TttGame(
    val id: String,
    val a: String, val b: String, val aName: String, val bName: String,
    val mode: String, val stake: Long,
    val board: List<String>,
    val x: String, val turn: String,
    val status: String, val winner: String,
    val paidA: Boolean, val paidB: Boolean, val claimedA: Boolean, val claimedB: Boolean,
    val rematchBy: String, val next: String,
    val at: Long, val turnAt: Long
) {
    fun isA(uid: String) = uid == a
    fun opponent(uid: String) = if (uid == a) b else a
    fun opponentName(uid: String) = if (uid == a) bName else aName
    fun mark(uid: String) = if (uid == x) "X" else "O"
    fun paid(uid: String) = if (uid == a) paidA else paidB
    fun claimed(uid: String) = if (uid == a) claimedA else claimedB
    val bothPaid get() = paidA && paidB
}

data class TttStats(val wins: Long = 0L, val draws: Long = 0L, val losses: Long = 0L)

/**
 * Tic-Tac-Toe between two players found at random. A game is a document; the Firestore rules check
 * every move, the stakes (each player pays into the game, the winner collects both) and the
 * timeouts, so a modified app cannot cheat. Needs no server.
 */
class CloudTttService {
    private val db = FirebaseFirestore.getInstance()
    private fun seat(uid: String) = db.collection("tttQueue").document(uid)
    private fun game(id: String) = db.collection("tttGames").document(id)
    private fun wallet(uid: String) = db.collection("wallets").document(uid)
    private fun stats(uid: String) = db.collection("tttStats").document(uid)

    fun observeSeat(uid: String): Flow<Live<Maybe<TttSeat>>> = seat(uid).live { d ->
        Maybe(if (d.exists()) TttSeat(d.getString("mode").orEmpty(), d.getLong("stake") ?: 0L, d.getString("game").orEmpty()) else null)
    }

    fun observeGame(id: String): Flow<Live<Maybe<TttGame>>> = game(id).live { d -> Maybe(d.toGame()) }

    fun observeStats(uid: String): Flow<Live<TttStats>> = stats(uid).live { d ->
        TttStats(d.getLong("wins") ?: 0L, d.getLong("draws") ?: 0L, d.getLong("losses") ?: 0L)
    }

    private fun DocumentSnapshot.toGame(): TttGame? {
        if (!exists()) return null
        return TttGame(
            id = id,
            a = getString("a").orEmpty(), b = getString("b").orEmpty(),
            aName = getString("aName").orEmpty(), bName = getString("bName").orEmpty(),
            mode = getString("mode").orEmpty(), stake = getLong("stake") ?: 0L,
            board = (get("board") as? List<*>).orEmpty().map { it as? String ?: "" }.let { it + List((9 - it.size).coerceAtLeast(0)) { "" } },
            x = getString("x").orEmpty(), turn = getString("turn").orEmpty(),
            status = getString("status").orEmpty(), winner = getString("winner").orEmpty(),
            paidA = getBoolean("paidA") == true, paidB = getBoolean("paidB") == true,
            claimedA = getBoolean("claimedA") == true, claimedB = getBoolean("claimedB") == true,
            rematchBy = getString("rematchBy").orEmpty(), next = getString("next").orEmpty(),
            at = timeOf("at"), turnAt = timeOf("turnAt")
        )
    }

    /** Sits down to wait, then tries to join somebody who is already waiting. */
    suspend fun enter(uid: String, name: String, mode: String, stake: Long): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            require(mode == "free" || mode == "coin") { "Choose a game type" }
            seat(uid).set(
                mapOf("mode" to mode, "stake" to if (mode == "free") 0L else stake, "at" to FieldValue.serverTimestamp(), "game" to "", "name" to name.take(30))
            ).await()
            Unit
        }
    }

    /** Called every few seconds while waiting: keeps my seat fresh and joins a waiting player if there is one. */
    suspend fun search(uid: String, name: String, mode: String, stake: Long): Result<Boolean> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val mine = seat(uid).get(Source.SERVER).await()
            if (!mine.exists() || mine.getString("game").orEmpty().isNotEmpty()) return@withTimeout true
            val myAt = mine.getTimestamp("at")?.toDate()?.time ?: 0L
            val others = db.collection("tttQueue").whereEqualTo("mode", mode).whereEqualTo("stake", stake)
                .limit(10).get(Source.SERVER).await().documents.filter {
                    it.id != uid && it.getString("game").orEmpty().isEmpty() &&
                        myAt - (it.getTimestamp("at")?.toDate()?.time ?: 0L) in -60_000L..40_000L
                }
            var joined = false
            for (other in others.shuffled().take(3)) {
                val gid = db.collection("tttGames").document().id
                val ok = runCatching {
                    db.runTransaction { t ->
                        val w = t.get(seat(other.id))
                        val me = t.get(seat(uid))
                        check(w.exists() && w.getString("game").orEmpty().isEmpty()) { "taken" }
                        check(me.exists() && me.getString("game").orEmpty().isEmpty()) { "matched" }
                        val xFirst = if (Random.nextBoolean()) other.id else uid
                        t.set(
                            game(gid),
                            mapOf(
                                "a" to other.id, "b" to uid,
                                "aName" to (w.getString("name") ?: "Player"), "bName" to name.take(30),
                                "mode" to mode, "stake" to stake,
                                "board" to List(9) { "" },
                                "x" to xFirst, "turn" to xFirst,
                                "status" to "play", "winner" to "",
                                "paidA" to (mode == "free"), "paidB" to (mode == "free"),
                                "claimedA" to false, "claimedB" to false,
                                "at" to FieldValue.serverTimestamp(), "turnAt" to FieldValue.serverTimestamp(),
                                "rematchBy" to "", "next" to "", "prev" to ""
                            )
                        )
                        t.update(seat(other.id), "game", gid)
                        t.set(seat(uid), mapOf("mode" to mode, "stake" to stake, "at" to FieldValue.serverTimestamp(), "game" to gid, "name" to name.take(30)))
                    }.await()
                }.isSuccess
                if (ok) { joined = true; break }
            }
            if (!joined) seat(uid).update("at", FieldValue.serverTimestamp()).await()
            joined
        }
    }

    /** Stops waiting, or leaves a finished game. A game that is not settled yet keeps my seat. */
    suspend fun leave(uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val s = seat(uid).get(Source.SERVER).await()
            val gid = s.getString("game").orEmpty()
            if (gid.isNotEmpty()) {
                val g = game(gid).get(Source.SERVER).await().toGame()
                if (g != null && g.status != "done") error("Leave the game first")
                if (g != null && !g.claimed(uid)) error("Your result is still being saved")
            }
            seat(uid).delete().await()
            Unit
        }
    }

    /** Pays my stake into the game. */
    suspend fun pay(uid: String, g: TttGame): Result<Unit> = cloudCall {
        require(g.mode == "coin" && !g.paid(uid)) { "Nothing to pay" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            val batch = db.batch()
            batch.update(wallet(uid), mapOf("coins" to FieldValue.increment(-g.stake), "lastPurchase" to "ttt"))
            batch.update(game(g.id), if (g.isA(uid)) "paidA" else "paidB", true)
            batch.commit().await()
            Unit
        }
    }

    suspend fun move(uid: String, g: TttGame, index: Int): Result<Unit> = cloudCall {
        require(g.status == "play" && g.bothPaid && g.turn == uid && g.board[index].isEmpty()) { "Not your move" }
        val board = g.board.toMutableList().also { it[index] = g.mark(uid) }
        val won = LINES.any { l -> board[l[0]].isNotEmpty() && board[l[0]] == board[l[1]] && board[l[1]] == board[l[2]] }
        val full = board.all { it.isNotEmpty() }
        val update = mutableMapOf<String, Any>(
            "board" to board, "turn" to g.opponent(uid), "turnAt" to FieldValue.serverTimestamp()
        )
        if (won) { update["status"] = "done"; update["winner"] = uid }
        else if (full) { update["status"] = "done"; update["winner"] = "draw" }
        withTimeout(CLOUD_TIMEOUT_MS) { game(g.id).update(update).await(); Unit }
    }

    /** Gives up the game: the opponent wins. */
    suspend fun resign(uid: String, g: TttGame): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            game(g.id).update(mapOf("status" to "done", "winner" to g.opponent(uid))).await(); Unit
        }
    }

    /** The opponent did not move for a minute: I win. */
    suspend fun claimTimeout(uid: String, g: TttGame): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { game(g.id).update(mapOf("status" to "done", "winner" to uid)).await(); Unit }
    }

    /** The other player never paid: the game is cancelled and a payer gets the stake back. */
    suspend fun cancelStale(g: TttGame): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { game(g.id).update(mapOf("status" to "done", "winner" to "cancel")).await(); Unit }
    }

    /** Collects what the finished game owes me (the pot, the stake back, or nothing) and counts the result. */
    suspend fun settle(uid: String, g: TttGame): Result<Unit> = cloudCall {
        require(g.status == "done" && !g.claimed(uid)) { "Nothing to settle" }
        val owed = when {
            g.mode != "coin" -> 0L
            g.winner == uid -> if (g.bothPaid) 2 * g.stake else 0L
            g.winner == "draw" -> if (g.bothPaid) g.stake else 0L
            g.winner == "cancel" -> if (g.paid(uid)) g.stake else 0L
            else -> 0L
        }
        withTimeout(CLOUD_TIMEOUT_MS) {
            val batch = db.batch()
            if (owed > 0L) batch.update(wallet(uid), mapOf("coins" to FieldValue.increment(owed), "lastPurchase" to "ttt"))
            batch.update(game(g.id), if (g.isA(uid)) "claimedA" else "claimedB", true)
            if (g.winner != "cancel") {
                val field = when (g.winner) { uid -> "wins"; "draw" -> "draws"; else -> "losses" }
                batch.set(stats(uid), mapOf(field to FieldValue.increment(1)), SetOptions.merge())
            }
            batch.commit().await()
            Unit
        }
    }

    suspend fun askRematch(uid: String, g: TttGame): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { game(g.id).update("rematchBy", uid).await(); Unit }
    }

    /** I accept the rematch: a new game starts and the other player moves second where they moved first. */
    suspend fun acceptRematch(uid: String, name: String, g: TttGame): Result<Unit> = cloudCall {
        require(g.rematchBy.isNotEmpty() && g.rematchBy != uid && g.next.isEmpty()) { "No rematch to accept" }
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val gid = db.collection("tttGames").document().id
            val first = if (g.x == g.a) g.b else g.a
            val batch = db.batch()
            batch.set(
                game(gid),
                mapOf(
                    "a" to g.rematchBy, "b" to uid,
                    "aName" to g.opponentName(uid), "bName" to name.take(30),
                    "mode" to g.mode, "stake" to g.stake,
                    "board" to List(9) { "" },
                    "x" to first, "turn" to first,
                    "status" to "play", "winner" to "",
                    "paidA" to (g.mode == "free"), "paidB" to (g.mode == "free"),
                    "claimedA" to false, "claimedB" to false,
                    "at" to FieldValue.serverTimestamp(), "turnAt" to FieldValue.serverTimestamp(),
                    "rematchBy" to "", "next" to "", "prev" to g.id
                )
            )
            batch.update(game(g.id), "next", gid)
            batch.set(seat(uid), mapOf("mode" to g.mode, "stake" to g.stake, "at" to FieldValue.serverTimestamp(), "game" to gid, "name" to name.take(30)))
            batch.commit().await()
            Unit
        }
    }

    /** The other player accepted: my seat follows to the new game. */
    suspend fun followNext(uid: String, name: String, g: TttGame): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            seat(uid).set(mapOf("mode" to g.mode, "stake" to g.stake, "at" to FieldValue.serverTimestamp(), "game" to g.next, "name" to name.take(30))).await()
            Unit
        }
    }

    /** Best players by wins, for the leaderboard. */
    suspend fun topWins(limit: Long = 20): Result<List<Triple<String, String, TttStats>>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            db.collection("tttStats").orderBy("wins", Query.Direction.DESCENDING).limit(limit)
                .get(Source.SERVER).await().documents.map { d ->
                    val name = runCatching { db.collection("users").document(d.id).get().await().getString("name") }.getOrNull()
                        ?.takeIf { it.isNotBlank() } ?: d.id.take(8)
                    Triple(d.id, name, TttStats(d.getLong("wins") ?: 0L, d.getLong("draws") ?: 0L, d.getLong("losses") ?: 0L))
                }
        }
    }

    companion object {
        val STAKES = listOf(1L, 5L, 10L, 50L, 100L)
        val LINES = listOf(
            listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
            listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
            listOf(0, 4, 8), listOf(2, 4, 6)
        )
    }
}
