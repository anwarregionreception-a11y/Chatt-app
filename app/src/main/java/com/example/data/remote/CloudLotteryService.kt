package com.example.data.remote

import com.example.domain.LotteryRules
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withTimeout

enum class TicketState { PLAYING, LOST, TAKEN }

/** A finished ticket: [lines] right choices, [won] hundredths of a coin paid. */
data class PastTicket(val number: Long, val lines: Int, val won: Long, val at: Long)

/** A user's newest ticket. [picks] are the chosen sides from the bottom line upwards. */
data class LotteryTicket(
    val number: Long,
    val picks: List<String>,
    /** False once the prize was taken. */
    val active: Boolean,
    val at: Long,
    val past: List<PastTicket>
) {
    fun state(uid: String): TicketState = when {
        !active -> TicketState.TAKEN
        // Earlier choices were right, or no further one could have been saved
        picks.isEmpty() ||
            picks.last() == LotteryRules.winningSide(uid, number, picks.size, at) -> TicketState.PLAYING
        else -> TicketState.LOST
    }

    /** How many choices were right. */
    fun rightLines(uid: String): Int =
        if (state(uid) == TicketState.LOST) picks.size - 1 else picks.size

    fun summary(uid: String): PastTicket {
        val won = if (state(uid) == TicketState.TAKEN) LotteryRules.prize(picks.size) else 0L
        return PastTicket(number, rightLines(uid), won, at)
    }
}

data class LotteryWin(val id: String, val uid: String, val name: String, val amount: Long, val at: Long)

/**
 * lottery/{uid} holds the newest ticket and lotteryWins/{uid_ticket} the prizes that were taken.
 * firestore.rules check every change: a ticket is paid for, choices are saved one by one, only a
 * right choice can be followed by another one or by "Take", and a prize is paid once.
 */
class CloudLotteryService {
    private val db = FirebaseFirestore.getInstance()
    private val wins = db.collection("lotteryWins")

    private fun ticket(uid: String) = db.collection("lottery").document(uid)
    private fun wallet(uid: String) = db.collection("wallets").document(uid)

    private suspend fun <T> timed(block: suspend () -> T): Result<T> =
        cloudCall { withTimeout(CLOUD_TIMEOUT_MS) { block() } }

    private fun DocumentSnapshot.toTicket(): LotteryTicket? {
        val number = getLong("ticket") ?: return null
        val past = (get("past") as? List<*>).orEmpty().mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            PastTicket(
                number = map["n"] as? Long ?: return@mapNotNull null,
                lines = (map["lines"] as? Long ?: 0L).toInt(),
                won = map["won"] as? Long ?: 0L,
                at = map["at"] as? Long ?: 0L
            )
        }
        return LotteryTicket(
            number = number,
            picks = (get("picks") as? List<*>).orEmpty().filterIsInstance<String>(),
            active = getBoolean("active") ?: false,
            at = timeOf("at"),
            past = past
        )
    }

    /** The newest ticket as saved on the server; the value is null before the first one. */
    fun observe(uid: String): Flow<Live<Maybe<LotteryTicket>>> = callbackFlow {
        val registration = ticket(uid).addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
            if (error != null) {
                trySend(Live<Maybe<LotteryTicket>>(error = readableCloudError(error)))
            } else if (doc != null && !doc.metadata.isFromCache && !doc.metadata.hasPendingWrites()) {
                // The winning side depends on the exact server time, so no local guess is shown
                trySend(Live(Maybe(doc.toTicket())))
            }
        }
        awaitClose { registration.remove() }
    }

    fun observeWinners(): Flow<Live<List<LotteryWin>>> =
        wins.orderBy("at", Query.Direction.DESCENDING).limit(WINNERS_SHOWN).live { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                LotteryWin(
                    id = doc.id,
                    uid = doc.getString("uid") ?: return@mapNotNull null,
                    name = doc.getString("name").orEmpty(),
                    amount = doc.getLong("amount") ?: 0L,
                    at = doc.timeOf("at")
                )
            }
        }

    /** Pays for a new ticket. The one before moves to the list of last tickets. */
    suspend fun buy(uid: String): Result<Unit> = timed {
        val problem = db.runTransaction { transaction ->
            val money = transaction.get(wallet(uid))
            val current = transaction.get(ticket(uid)).toTicket()
            val total = (money.getLong("coins") ?: 0L) * 100L + (money.getLong("cents") ?: 0L)
            val left = total - LotteryRules.TICKET_PRICE
            when {
                current != null && current.state(uid) == TicketState.PLAYING ->
                    "You already have a ticket in play"
                left < 0 -> "Not enough coins. A ticket costs 0.60 coin."
                else -> {
                    transaction.update(wallet(uid), mapOf("coins" to left / 100L, "cents" to left % 100L))
                    val past = if (current == null) emptyList()
                    else (listOf(current.summary(uid)) + current.past).take(PAST_KEPT)
                    transaction.set(
                        ticket(uid),
                        mapOf(
                            "ticket" to (current?.number ?: 0L) + 1L,
                            "picks" to emptyList<String>(),
                            "active" to true,
                            "at" to FieldValue.serverTimestamp(),
                            "past" to past.map {
                                mapOf("n" to it.number, "lines" to it.lines.toLong(), "won" to it.won, "at" to it.at)
                            }
                        )
                    )
                    ""
                }
            }
        }.await()
        check(problem.isEmpty()) { problem }
    }

    /** A ticket earned with video ads. */
    suspend fun buyWithAds(uid: String): Result<Unit> = timed {
        val ads = CloudAdGoalService()
        val problem = db.runTransaction { transaction ->
            val ticketGoal = AdTicket.read(transaction, ads, uid, "lottery")
            val current = transaction.get(ticket(uid)).toTicket()
            if (current != null && current.state(uid) == TicketState.PLAYING) {
                "You already have a ticket in play"
            } else {
                val past = if (current == null) emptyList()
                else (listOf(current.summary(uid)) + current.past).take(PAST_KEPT)
                transaction.set(
                    ticket(uid),
                    mapOf(
                        "ticket" to (current?.number ?: 0L) + 1L,
                        "picks" to emptyList<String>(),
                        "active" to true,
                        "at" to FieldValue.serverTimestamp(),
                        "past" to past.map {
                            mapOf("n" to it.number, "lines" to it.lines.toLong(), "won" to it.won, "at" to it.at)
                        }
                    )
                )
                ticketGoal.spendNow()
                ""
            }
        }.await()
        check(problem.isEmpty()) { problem }
    }

    /** Saves the choice for the next line; [done] is the number of lines already chosen. */
    suspend fun pick(uid: String, side: String, done: Int): Result<Unit> = timed {
        val saved = db.runTransaction { transaction ->
            val current = transaction.get(ticket(uid)).toTicket()
            if (current != null && current.state(uid) == TicketState.PLAYING &&
                current.picks.size == done && done < LotteryRules.LINES
            ) {
                transaction.update(
                    ticket(uid),
                    mapOf("picks" to current.picks + side, "at" to FieldValue.serverTimestamp())
                )
                true
            } else false
        }.await()
        check(saved) { "This line was already played" }
    }

    /** Pays the prize into the wallet, ends the ticket and adds the user to the last winners. */
    suspend fun take(uid: String): Result<Long> = timed {
        val paid = db.runTransaction { transaction ->
            val current = transaction.get(ticket(uid)).toTicket()
            val money = transaction.get(wallet(uid))
            val name = transaction.get(db.collection("users").document(uid)).getString("name").orEmpty()
            if (current != null && current.state(uid) == TicketState.PLAYING && current.picks.isNotEmpty()) {
                val prize = LotteryRules.prize(current.picks.size)
                val total = (money.getLong("coins") ?: 0L) * 100L + (money.getLong("cents") ?: 0L) + prize
                transaction.update(wallet(uid), mapOf("coins" to total / 100L, "cents" to total % 100L))
                transaction.update(ticket(uid), "active", false)
                transaction.set(
                    wins.document("${uid}_${current.number}"),
                    mapOf("uid" to uid, "name" to name, "amount" to prize, "at" to FieldValue.serverTimestamp())
                )
                prize
            } else 0L
        }.await()
        check(paid > 0) { "There is nothing to take" }
        paid
    }

    private companion object {
        const val PAST_KEPT = 20
        const val WINNERS_SHOWN = 5L
    }
}
