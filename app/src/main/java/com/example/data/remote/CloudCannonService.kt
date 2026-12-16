package com.example.data.remote

import com.example.domain.CannonConfig
import com.example.domain.CannonPrize
import com.example.domain.CannonRules
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withTimeout

/** The barrels everybody shoots at (cannonBoard/main). */
data class CannonBoard(
    val alive: List<Long>,
    val next: Long,
    val special: Long,
    val specialHits: Long,
    val layout: List<Long>,
    val born: Long,
    val rev: Long
)

/** A user's balls and running shot, together with the shared barrels. */
data class CannonState(
    /** Balls and Green Lights the user has. */
    val stock: Map<String, Long>,
    val buys: Long,
    val shots: Long,
    /** Barrels won so far. */
    val claimed: Long,
    /** The ball of the last shot. */
    val ball: String,
    /** Barrels the last shot may still win, the Silver Star not counted. */
    val left: Long,
    val silverLeft: Long,
    /** The nine numbered barrels on the board. */
    val alive: List<Long>,
    val next: Long,
    /** The armored one among them, or 0. */
    val special: Long,
    val specialHits: Long,
    val specialShot: Long,
    /** Where the barrels stand, ten places; -1 is the Silver Star, 0 an empty place. */
    val layout: List<Long>,
    val born: Long,
    /** The user's own changes and the board's changes; each only grows. */
    val userRev: Long,
    val boardRev: Long
) {
    /** Grows with every change, so that an older state is never shown after a newer one. */
    val rev: Long get() = userRev + boardRev

    fun count(ball: String): Long = stock[ball] ?: 0L
}

/**
 * Cannon game (see firestore.rules):
 *   cannonConfig/main -> ball prices and barrel rewards, written by the Owner
 *   cannon/{uid}      -> the user's balls and shots
 *   cannonBoard/main  -> the barrels, the same for every player
 * Every change is one transaction: a ball is paid for, a shot uses one ball, and each barrel
 * that breaks is replaced and its reward is given in the same write. When several players hit
 * the same barrel only the first transaction wins it; the others are told it is gone.
 */
class CloudCannonService {
    private val db = FirebaseFirestore.getInstance()
    private val config = db.collection("cannonConfig").document("main")

    private val shared = db.collection("cannonBoard").document("main")

    /** The newest confirmed board seen by [observe]; used by changes that do not touch it. */
    @Volatile
    private var mirror: CannonBoard? = null

    private fun game(uid: String) = db.collection("cannon").document(uid)
    private fun wallet(uid: String) = db.collection("wallets").document(uid)

    private suspend fun <T> timed(block: suspend () -> T): Result<T> =
        cloudCall { withTimeout(CLOUD_TIMEOUT_MS) { block() } }

    private fun DocumentSnapshot.prizes(field: String): List<CannonPrize> =
        (get(field) as? List<*>).orEmpty().mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            CannonPrize(
                type = map["t"] as? String ?: return@mapNotNull null,
                id = map["id"] as? String ?: "",
                amount = map["n"] as? Long ?: 0L
            )
        }

    private fun DocumentSnapshot.toConfig(): CannonConfig {
        val prices = (get("price") as? Map<*, *>).orEmpty()
        return CannonConfig(
            prices = CannonRules.SHOP.associateWith { prices[it] as? Long ?: 0L },
            barrel = prizes(CannonRules.NORMAL),
            armored = prizes(CannonRules.ARMORED),
            goldArmored = prizes(CannonRules.GOLD_ARMORED)
        )
    }

    private fun DocumentSnapshot.longs(field: String): List<Long> =
        (get(field) as? List<*>).orEmpty().filterIsInstance<Long>()

    private fun DocumentSnapshot.toBoard(): CannonBoard? {
        if (!exists()) return null
        val next = getLong("next") ?: return null
        val born = getTimestamp("born")?.toDate()?.time ?: return null
        return CannonBoard(
            alive = longs("alive"),
            next = next,
            special = getLong("sp") ?: 0L,
            specialHits = getLong("spHits") ?: 0L,
            layout = longs("layout"),
            born = born,
            rev = getLong("rev") ?: 0L
        )
    }

    private fun DocumentSnapshot.toState(board: CannonBoard): CannonState? {
        if (!exists()) return null
        return CannonState(
            stock = CannonRules.SHOP.associateWith { getLong(it) ?: 0L },
            buys = getLong("buys") ?: 0L,
            shots = getLong("shots") ?: 0L,
            claimed = getLong("claimed") ?: 0L,
            ball = getString("ball").orEmpty(),
            left = getLong("left") ?: 0L,
            silverLeft = getLong("silverLeft") ?: 0L,
            alive = board.alive,
            next = board.next,
            special = board.special,
            specialHits = board.specialHits,
            specialShot = getLong("spShot") ?: 0L,
            layout = board.layout,
            born = board.born,
            userRev = getLong("rev") ?: 0L,
            boardRev = board.rev
        )
    }

    /** The value is null until the Owner has saved the game once. */
    fun observeConfig(): Flow<Live<Maybe<CannonConfig>>> =
        config.live { Maybe(if (it.exists()) it.toConfig() else null) }

    /** The game as saved on the server; the value is null before the first visit. */
    fun observe(uid: String): Flow<Live<Maybe<CannonState>>> = callbackFlow {
        var mine: DocumentSnapshot? = null
        var barrels: DocumentSnapshot? = null
        fun publish() {
            val user = mine
            val board = barrels
            if (user == null || board == null) return
            val parsed = board.toBoard()
            mirror = parsed
            // What a barrel holds depends on the exact server time, so no local guess is shown
            trySend(Live(Maybe(if (parsed != null) user.toState(parsed) else null)))
        }

        fun DocumentSnapshot.confirmed() = !metadata.isFromCache && !metadata.hasPendingWrites()
        val first = game(uid).addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
            if (error != null) {
                trySend(Live<Maybe<CannonState>>(error = readableCloudError(error)))
            } else if (doc != null && doc.confirmed()) {
                mine = doc
                publish()
            }
        }
        val second = shared.addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
            if (error != null) {
                trySend(Live<Maybe<CannonState>>(error = readableCloudError(error)))
            } else if (doc != null && doc.confirmed()) {
                barrels = doc
                publish()
            }
        }
        awaitClose {
            first.remove()
            second.remove()
        }
    }

    /** Creates the user's record on the first visit, and the shared barrels if nobody has yet. */
    suspend fun ensure(uid: String): Result<Unit> = timed {
        if (!game(uid).get(Source.SERVER).await().exists()) {
            val zero = listOf(
                CannonRules.GOLD, CannonRules.FIRE, CannonRules.EXPLOSIVE, CannonRules.GREEN, "buys", "shots",
                "claimed", "qty", "left", "silverLeft", "spShot", "taken", "paidCoins", "paidAuth",
                "paidKnife", "rev"
            ).associateWith { 0L }
            game(uid).set(
                zero + mapOf(
                    "ball" to "",
                    "bought" to "",
                    "gift" to "",
                    "giftItem" to "",
                    "at" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        db.runTransaction { transaction ->
            if (!transaction.get(shared).exists()) {
                transaction.set(
                    shared,
                    mapOf(
                        "alive" to CannonRules.START_BARRELS,
                        "next" to CannonRules.START_BARRELS.size + 1L,
                        "sp" to CannonRules.START_SPECIAL,
                        "spHits" to 0L,
                        "layout" to CannonRules.START_LAYOUT,
                        "born" to FieldValue.serverTimestamp(),
                        "rev" to 0L
                    )
                )
            }
            true
        }.await()
        Unit
    }

    /**
     * One transaction on the user's game; [step] returns an error text or the new state. Only a
     * change of the barrels ([withBoard]) reads them in the transaction, so that shots and
     * purchases of different players do not hold each other up.
     */
    private suspend fun change(
        uid: String,
        withBoard: Boolean = false,
        step: (Transaction, CannonState) -> Pair<String, CannonState?>
    ): Result<CannonState> = timed {
        var problem = ""
        val state = db.runTransaction { transaction ->
            val user = transaction.get(game(uid))
            val board = if (withBoard) transaction.get(shared).toBoard() else mirror
            val current = if (board != null) user.toState(board) else null
            val (error, after) = if (current == null) "Open the Cannon game again" to null
            else step(transaction, current)
            problem = error
            after ?: current
        }.await()
        check(problem.isEmpty()) { problem }
        checkNotNull(state) { "Open the Cannon game again" }
    }

    private fun fail(message: String): Pair<String, CannonState?> = message to null

    /** Buys [quantity] of a ball or Green Light at the Owner's price. */
    suspend fun buy(uid: String, ball: String, quantity: Long): Result<CannonState> =
        change(uid) { transaction, state ->
            val setup = transaction.get(config)
            val money = transaction.get(wallet(uid))
            val price = if (setup.exists()) setup.toConfig().price(ball) else 0L
            val cost = price * quantity
            val coins = money.getLong("coins") ?: 0L
            when {
                ball !in CannonRules.SHOP || quantity !in 1L..CannonRules.MAX_BUY -> fail("This cannot be bought")
                price < 1L -> fail("The Owner has not set this price yet")
                coins < cost -> fail("Not enough coins. You need: $cost")
                else -> {
                    val buys = state.buys + 1L
                    val count = state.count(ball) + quantity
                    transaction.update(
                        wallet(uid),
                        mapOf("coins" to coins - cost, "lastPurchase" to "cannon/$buys")
                    )
                    transaction.update(
                        game(uid),
                        mapOf(
                            ball to count, "bought" to ball, "qty" to quantity,
                            "buys" to buys, "rev" to state.userRev + 1L
                        )
                    )
                    "" to state.copy(
                        stock = state.stock + (ball to count), buys = buys, userRev = state.userRev + 1L
                    )
                }
            }
        }

    /** One ball or Green Light earned with video ads. */
    suspend fun buyWithAds(uid: String, ball: String): Result<CannonState> {
        val ads = CloudAdGoalService()
        return change(uid) { transaction, state ->
            if (ball !in CannonRules.SHOP) return@change fail("This cannot be given")
            val ticket = AdTicket.read(transaction, ads, uid, "item.$ball")
            val buys = state.buys + 1L
            val count = state.count(ball) + 1L
            transaction.update(
                game(uid),
                mapOf(ball to count, "bought" to "ad_$ball", "qty" to 1L, "buys" to buys, "rev" to state.userRev + 1L)
            )
            ticket.spendNow()
            "" to state.copy(stock = state.stock + (ball to count), buys = buys, userRev = state.userRev + 1L)
        }
    }

    /** Uses one ball (and one Green Light) and opens the shot. */
    private fun roundDoc(round: Long) = db.collection("cannonRounds").document(round.toString())

    /**
     * My shot joins the draw of [round] as a ticket. With a Green Light the Green Light is used up
     * in the same write (it is gone even if another ticket is drawn). [pressAt] is when it was
     * pressed: among Green Light tickets the earliest wins.
     */
    suspend fun enterDraw(
        uid: String, round: Long, ball: String, green: Boolean, pressAt: Long, known: CannonState? = null
    ): Result<CannonState?> {
        val ticket = roundDoc(round).collection("tickets").document(uid)
        val data = mapOf(
            "ball" to ball, "green" to green, "pressAt" to pressAt, "at" to FieldValue.serverTimestamp()
        )
        if (!green) return timed { ticket.set(data).await(); null }
        // One trip to the server: the Green Light is spent together with the ticket (no read first)
        if (known != null && known.count(CannonRules.GREEN) >= 1L) {
            val left = known.count(CannonRules.GREEN) - 1L
            val fast = timed {
                val batch = db.batch()
                batch.set(ticket, data)
                batch.update(game(uid), mapOf(CannonRules.GREEN to left, "gRound" to round, "rev" to known.userRev + 1L))
                batch.commit().await()
                known.copy(stock = known.stock + (CannonRules.GREEN to left), userRev = known.userRev + 1L)
            }
            if (fast.isSuccess) return fast.map { it }
        }
        return change(uid) { transaction, state ->
            if (state.count(CannonRules.GREEN) < 1L) {
                fail("You don't have a Green Light.")
            } else {
                transaction.set(ticket, data)
                val left = state.count(CannonRules.GREEN) - 1L
                transaction.update(
                    game(uid),
                    mapOf(CannonRules.GREEN to left, "gRound" to round, "rev" to state.userRev + 1L)
                )
                "" to state.copy(
                    stock = state.stock + (CannonRules.GREEN to left), userRev = state.userRev + 1L
                )
            }
        }.map { it }
    }

    /** The result of a draw: who may shoot in that round. */
    data class Draw(val winner: String, val name: String, val ball: String, val green: Boolean, val used: Boolean)

    /**
     * Picks the one shot of [round]: tickets that used a Green Light come first; among them the
     * smallest hash of round and user wins. Everybody who looks computes the same answer; the first
     * to write it wins and the others read it.
     */
    suspend fun draw(round: Long): Result<Draw> = timed {
        val doc = roundDoc(round)
        // both reads at the same time
        val (first, ticketList) = kotlinx.coroutines.coroutineScope {
            val a = async { doc.get(Source.SERVER).await() }
            val b = async { runCatching { doc.collection("tickets").get(Source.SERVER).await().documents }.getOrDefault(emptyList()) }
            a.await() to b.await()
        }
        var snapshot = first
        if (!snapshot.exists()) {
            val tickets = ticketList
            check(tickets.isNotEmpty()) { "Nobody shot in this round" }
            val green = tickets.filter { it.getBoolean("green") == true }
            // Green Light tickets come first, the earliest press wins; otherwise a random one
            val pick = if (green.isNotEmpty()) {
                green.minWith(compareBy({ it.getLong("pressAt") ?: Long.MAX_VALUE }, { ticketHash(round, it.id) }))
            } else tickets.minByOrNull { ticketHash(round, it.id) }!!
            val won = mapOf(
                "winner" to pick.id, "ball" to (pick.getString("ball") ?: ""),
                "green" to (pick.getBoolean("green") == true), "used" to false,
                "at" to FieldValue.serverTimestamp()
            )
            val saved = runCatching { doc.set(won).await() }.isSuccess
            if (saved) {
                return@timed Draw(pick.id, "", won["ball"] as String, won["green"] as Boolean, false)
            }
            snapshot = doc.get(Source.SERVER).await()
        }
        check(snapshot.exists()) { "The draw could not be saved" }
        Draw(
            snapshot.getString("winner").orEmpty(), "", snapshot.getString("ball").orEmpty(),
            snapshot.getBoolean("green") == true, snapshot.getBoolean("used") == true
        )
    }

    private fun ticketHash(round: Long, uid: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest("$round:$uid".toByteArray())
            .joinToString("") { "%02x".format(it) }

    /** The drawn shot is fired. The Green Light was already used up when the ticket was sent. */
    suspend fun shoot(uid: String, ball: String, green: Boolean, round: Long): Result<CannonState> =
        change(uid) { transaction, state ->
            val drawn = transaction.get(roundDoc(round))
            when {
                !drawn.exists() || drawn.getString("winner") != uid -> fail("Your shot was not drawn.")
                drawn.getBoolean("used") == true -> fail("This draw was already used.")
                drawn.getString("ball") != ball || (drawn.getBoolean("green") == true) != green ->
                    fail("Your shot does not match the draw.")
                ball !in CannonRules.BALLS -> fail("Load your ball.")
                state.count(ball) < 1L -> fail("You don't have ${CannonRules.ballName(ball)}.")
                else -> {
                    val stock = state.stock.toMutableMap()
                    stock[ball] = state.count(ball) - 1L
                    val left = CannonRules.shotClaims(ball)
                    transaction.update(roundDoc(round), "used", true)
                    transaction.update(
                        game(uid),
                        mapOf(
                            ball to stock.getValue(ball),
                            "ball" to ball,
                            "left" to left,
                            "silverLeft" to 1L,
                            "shots" to state.shots + 1L,
                            "at" to FieldValue.serverTimestamp(),
                            "rRound" to round,
                            "rev" to state.userRev + 1L
                        )
                    )
                    "" to state.copy(
                        stock = stock, ball = ball, left = left, silverLeft = 1L,
                        shots = state.shots + 1L, userRev = state.userRev + 1L
                    )
                }
            }
        }

    /** One more crack in the armored barrel. */
    suspend fun crack(uid: String, serial: Long): Result<CannonState> =
        change(uid, withBoard = true) { transaction, state ->
            val kind = CannonRules.specialKind(state.born, serial)
            if (serial != state.special || state.left < 1L || state.specialShot == state.shots ||
                !CannonRules.cracks(state.ball, kind) || state.specialHits >= CannonRules.CRACKS_TO_BREAK - 1
            ) {
                fail("This barrel cannot be cracked now")
            } else {
                val hits = state.specialHits + 1L
                transaction.update(
                    game(uid),
                    mapOf("spShot" to state.shots, "left" to state.left - 1L, "rev" to state.userRev + 1L)
                )
                transaction.update(shared, mapOf("spHits" to hits, "rev" to state.boardRev + 1L))
                "" to state.copy(
                    specialHits = hits, specialShot = state.shots, left = state.left - 1L,
                    userRev = state.userRev + 1L, boardRev = state.boardRev + 1L
                )
            }
        }

    /** The barrel [serial] breaks: its reward is given and a new barrel takes its number. */
    suspend fun claim(uid: String, serial: Long): Result<Pair<CannonState, CannonPrize>> {
        var won: CannonPrize? = null
        return change(uid, withBoard = true) { transaction, state ->
            // All reads come before the first write
            val setup = transaction.get(config)
            val money = transaction.get(wallet(uid))
            val prize = if (setup.exists()) {
                CannonRules.prize(setup.toConfig(), state.born, state.special, serial)
            } else null
            // An armored barrel opens at once for some balls, otherwise on the third hit
            val kind = CannonRules.specialKind(state.born, serial)
            val armoredShut = serial == state.special && !(
                CannonRules.breaksAtOnce(state.ball, kind) ||
                    (CannonRules.cracks(state.ball, kind) &&
                        state.specialHits == CannonRules.CRACKS_TO_BREAK - 1 && state.specialShot != state.shots)
                )
            if (serial !in state.alive) {
                fail("Another player won this barrel first.")
            } else if (state.left < 1L || armoredShut) {
                fail("This barrel cannot be won now")
            } else if (prize == null) {
                fail("The Owner has not set the barrel rewards yet")
            } else {
                val coins = if (prize.type == "coin") prize.amount else 0L
                val authority = if (prize.type == "star") (CannonRules.STARS[prize.id] ?: 0L) * CannonRules.starTimes(state.ball) else 0L
                val knives = if (prize.type == "item" && prize.id == CannonRules.KNIFE) prize.amount else 0L
                val knifeDoc = db.collection("knife").document(uid)
                val tokens = if (knives > 0L) transaction.get(knifeDoc).getLong("tokens") else null
                val giftName = if (prize.type == "gift") {
                    transaction.get(db.collection("gifts").document(prize.id)).getString("name")
                } else null
                if (knives > 0L && tokens == null) {
                    fail("Open Crazy Knife once, then shoot again")
                } else if (prize.type == "gift" && giftName == null) {
                    fail("This gift is no longer in the shop. Please tell the Owner.")
                } else {
                    val stock = state.stock.toMutableMap()
                    if (prize.type == "item" && prize.id in CannonRules.SHOP) {
                        stock[prize.id] = state.count(prize.id) + prize.amount
                    }
                    val alive = state.alive - serial + state.next
                    val special = CannonRules.specialAfter(state.born, state.special, serial, state.next)
                    val hits = if (serial == state.special) 0L else state.specialHits
                    val update = mutableMapOf<String, Any>(
                        "taken" to serial,
                        "left" to state.left - 1L,
                        "claimed" to state.claimed + 1L,
                        "paidCoins" to coins,
                        "paidAuth" to authority,
                        "paidKnife" to knives,
                        "rev" to state.userRev + 1L
                    )
                    CannonRules.SHOP.forEach { update[it] = stock[it] ?: 0L }
                    if (giftName != null) {
                        val gift = db.collection("ownedGifts").document()
                        update["gift"] = gift.id
                        update["giftItem"] = prize.id
                        transaction.set(
                            gift,
                            mapOf(
                                "holder" to uid, "itemId" to prize.id, "name" to giftName,
                                "price" to 0L, "at" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    transaction.update(game(uid), update)
                    transaction.update(
                        shared,
                        mapOf(
                            "alive" to alive, "next" to state.next + 1L, "sp" to special,
                            "spHits" to hits, "rev" to state.boardRev + 1L
                        )
                    )
                    if (coins > 0L || authority > 0L) pay(transaction, uid, money, coins, authority)
                    if (knives > 0L) transaction.update(knifeDoc, "tokens", (tokens ?: 0L) + knives)
                    won = prize
                    "" to state.copy(
                        stock = stock, alive = alive, next = state.next + 1L, left = state.left - 1L,
                        claimed = state.claimed + 1L, special = special, specialHits = hits,
                        userRev = state.userRev + 1L, boardRev = state.boardRev + 1L
                    )
                }
            }
        }.map { it to checkNotNull(won) }
    }

    /** The Silver Star barrel: once for each shot. */
    suspend fun claimSilver(uid: String): Result<Pair<CannonState, CannonPrize>> {
        val prize = CannonPrize("star", CannonRules.SILVER, 1L)
        return change(uid) { transaction, state ->
            val money = transaction.get(wallet(uid))
            if (state.silverLeft < 1L) {
                fail("The Silver Star cannot be won now")
            } else {
                val authority = CannonRules.STARS.getValue(CannonRules.SILVER) * CannonRules.starTimes(state.ball)
                transaction.update(
                    game(uid),
                    mapOf(
                        "taken" to -1L, "silverLeft" to 0L, "claimed" to state.claimed + 1L,
                        "paidCoins" to 0L, "paidAuth" to authority, "paidKnife" to 0L,
                        "rev" to state.userRev + 1L
                    )
                )
                pay(transaction, uid, money, 0L, authority)
                "" to state.copy(silverLeft = 0L, claimed = state.claimed + 1L, userRev = state.userRev + 1L)
            }
        }.map { it to prize }
    }


    // ------------------------------------------------------------ fast saving of one shot

    /** One thing a shot won: kind is "claim" (a barrel breaks), "crack" or "silver". */
    class ClaimItem(val kind: String, val serial: Long)

    class ClaimResult(val ok: Boolean, val prize: CannonPrize? = null, val error: String = "")

    /** One planned change: what it does on the phone and how to write it. */
    private class Step(
        val error: String = "",
        val prize: CannonPrize? = null,
        val after: CannonState? = null,
        val write: ((WriteBatch) -> Unit)? = null
    ) {
        val ok: Boolean get() = error.isEmpty() && write != null
    }

    private fun knifeDoc(uid: String) = db.collection("knife").document(uid)

    private fun planCrack(uid: String, state: CannonState, serial: Long): Step {
        val kind = CannonRules.specialKind(state.born, serial)
        if (serial != state.special || state.left < 1L || state.specialShot == state.shots ||
            !CannonRules.cracks(state.ball, kind) || state.specialHits >= CannonRules.CRACKS_TO_BREAK - 1
        ) return Step(error = "This barrel cannot be cracked now")
        val hits = state.specialHits + 1L
        return Step(
            after = state.copy(
                specialHits = hits, specialShot = state.shots, left = state.left - 1L,
                userRev = state.userRev + 1L, boardRev = state.boardRev + 1L
            ),
            write = { batch ->
                batch.update(
                    game(uid),
                    mapOf("spShot" to state.shots, "left" to state.left - 1L, "rev" to state.userRev + 1L)
                )
                batch.update(shared, mapOf("spHits" to hits, "rev" to state.boardRev + 1L))
            }
        )
    }

    private fun planSilver(uid: String, state: CannonState): Step {
        if (state.silverLeft < 1L) return Step(error = "The Silver Star cannot be won now")
        val authority = CannonRules.STARS.getValue(CannonRules.SILVER) * CannonRules.starTimes(state.ball)
        return Step(
            prize = CannonPrize("star", CannonRules.SILVER, 1L),
            after = state.copy(silverLeft = 0L, claimed = state.claimed + 1L, userRev = state.userRev + 1L),
            write = { batch ->
                batch.update(
                    game(uid),
                    mapOf(
                        "taken" to -1L, "silverLeft" to 0L, "claimed" to state.claimed + 1L,
                        "paidCoins" to 0L, "paidAuth" to authority, "paidKnife" to 0L,
                        "rev" to state.userRev + 1L
                    )
                )
                batch.update(wallet(uid), mapOf("authority" to FieldValue.increment(authority)))
            }
        )
    }

    private fun planClaim(
        uid: String, state: CannonState, serial: Long, setup: CannonConfig?, knifeKnown: Boolean,
        giftName: (String) -> String?
    ): Step {
        val prize = if (setup != null) CannonRules.prize(setup, state.born, state.special, serial) else null
        val kind = CannonRules.specialKind(state.born, serial)
        val armoredShut = serial == state.special && !(
            CannonRules.breaksAtOnce(state.ball, kind) ||
                (CannonRules.cracks(state.ball, kind) &&
                    state.specialHits == CannonRules.CRACKS_TO_BREAK - 1 && state.specialShot != state.shots)
            )
        if (serial !in state.alive) return Step(error = "Another player won this barrel first.")
        if (state.left < 1L || armoredShut) return Step(error = "This barrel cannot be won now")
        if (prize == null) return Step(error = "The Owner has not set the barrel rewards yet")
        val coins = if (prize.type == "coin") prize.amount else 0L
        val authority = if (prize.type == "star") (CannonRules.STARS[prize.id] ?: 0L) * CannonRules.starTimes(state.ball) else 0L
        val knives = if (prize.type == "item" && prize.id == CannonRules.KNIFE) prize.amount else 0L
        val name = if (prize.type == "gift") giftName(prize.id) else null
        if (knives > 0L && !knifeKnown) return Step(error = "Open Crazy Knife once, then shoot again")
        if (prize.type == "gift" && name == null) {
            return Step(error = "This gift is no longer in the shop. Please tell the Owner.")
        }
        val stock = state.stock.toMutableMap()
        if (prize.type == "item" && prize.id in CannonRules.SHOP) stock[prize.id] = state.count(prize.id) + prize.amount
        val alive = state.alive - serial + state.next
        val special = CannonRules.specialAfter(state.born, state.special, serial, state.next)
        val hits = if (serial == state.special) 0L else state.specialHits
        val giftRef = if (name != null) db.collection("ownedGifts").document() else null
        val update = mutableMapOf<String, Any>(
            "taken" to serial, "left" to state.left - 1L, "claimed" to state.claimed + 1L,
            "paidCoins" to coins, "paidAuth" to authority, "paidKnife" to knives,
            "rev" to state.userRev + 1L
        )
        CannonRules.SHOP.forEach { update[it] = stock[it] ?: 0L }
        if (giftRef != null) {
            update["gift"] = giftRef.id
            update["giftItem"] = prize.id
        }
        return Step(
            prize = prize,
            after = state.copy(
                stock = stock, alive = alive, next = state.next + 1L, left = state.left - 1L,
                claimed = state.claimed + 1L, special = special, specialHits = hits,
                userRev = state.userRev + 1L, boardRev = state.boardRev + 1L
            ),
            write = { batch ->
                batch.update(game(uid), update)
                batch.update(
                    shared,
                    mapOf(
                        "alive" to alive, "next" to state.next + 1L, "sp" to special,
                        "spHits" to hits, "rev" to state.boardRev + 1L
                    )
                )
                if (giftRef != null) {
                    batch.set(
                        giftRef,
                        mapOf(
                            "holder" to uid, "itemId" to prize.id, "name" to name, "price" to 0L,
                            "at" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (coins > 0L || authority > 0L) {
                    batch.update(
                        wallet(uid),
                        mapOf("coins" to FieldValue.increment(coins), "authority" to FieldValue.increment(authority))
                    )
                }
                if (knives > 0L) batch.update(knifeDoc(uid), "tokens", FieldValue.increment(knives))
            }
        )
    }

    /**
     * Saves everything one shot won in one go. Everything the steps need is read at once, each step
     * is worked out on the phone, and all the writes are sent together, in order, without waiting
     * for each other. The rules check every write exactly as before. A write that is refused (the
     * board moved on, say) is done again the slow way, so the answer is always the server's.
     */
    suspend fun claimMany(uid: String, items: List<ClaimItem>): Result<Pair<CannonState, List<ClaimResult>>> =
        timed {
            val reads = coroutineScope {
                listOf(
                    async { game(uid).get(Source.SERVER).await() },
                    async { shared.get(Source.SERVER).await() },
                    async { config.get().await() },
                    async { knifeDoc(uid).get().await() }
                ).awaitAll()
            }
            val board = reads[1].toBoard() ?: error("Open the Cannon game again")
            val start = reads[0].toState(board) ?: error("Open the Cannon game again")
            val setup = if (reads[2].exists()) reads[2].toConfig() else null
            val knifeKnown = reads[3].getLong("tokens") != null

            fun plan(giftName: (String) -> String?): List<Step> {
                var state = start
                return items.map { item ->
                    val step = when (item.kind) {
                        "crack" -> planCrack(uid, state, item.serial)
                        "silver" -> planSilver(uid, state)
                        else -> planClaim(uid, state, item.serial, setup, knifeKnown, giftName)
                    }
                    if (step.ok) state = step.after ?: state
                    step
                }
            }
            val wanted = linkedSetOf<String>()
            plan { id -> wanted += id; "?" }
            val names = coroutineScope {
                wanted.map { id ->
                    async { id to runCatching { db.collection("gifts").document(id).get().await().getString("name") }.getOrNull() }
                }.awaitAll().toMap()
            }
            val steps = plan { names[it] }

            // All writes leave together; the server takes them one after another
            val sent = steps.map { step ->
                if (step.ok) db.batch().also { step.write!!(it) }.commit() else null
            }
            val results = arrayOfNulls<ClaimResult>(items.size)
            var latest = start
            steps.forEachIndexed { i, step ->
                if (!step.ok) {
                    results[i] = ClaimResult(false, error = step.error)
                } else {
                    val saved = runCatching { sent[i]!!.await() }.isSuccess
                    if (saved) {
                        results[i] = ClaimResult(true, step.prize)
                        latest = step.after ?: latest
                    }
                }
            }
            // A refused write is done again with the server's own numbers
            items.forEachIndexed { i, item ->
                if (results[i] != null) return@forEachIndexed
                when (item.kind) {
                    "crack" -> crack(uid, item.serial).fold(
                        onSuccess = { latest = it; results[i] = ClaimResult(true) },
                        onFailure = { results[i] = ClaimResult(false, error = it.message ?: "Could not save") }
                    )
                    "silver" -> claimSilver(uid).fold(
                        onSuccess = { latest = it.first; results[i] = ClaimResult(true, it.second) },
                        onFailure = { results[i] = ClaimResult(false, error = it.message ?: "Could not save") }
                    )
                    else -> claim(uid, item.serial).fold(
                        onSuccess = { latest = it.first; results[i] = ClaimResult(true, it.second) },
                        onFailure = { results[i] = ClaimResult(false, error = it.message ?: "Could not save") }
                    )
                }
            }
            latest to results.map { it ?: ClaimResult(false, error = "Could not save") }
        }

    private fun pay(transaction: Transaction, uid: String, money: DocumentSnapshot, coins: Long, authority: Long) {
        transaction.update(
            wallet(uid),
            mapOf(
                "coins" to (money.getLong("coins") ?: 0L) + coins,
                "authority" to (money.getLong("authority") ?: 0L) + authority
            )
        )
    }

    /** Remembers where the barrels stand after a shot; every player sees the same places. */
    suspend fun saveLayout(layout: List<Long>): Result<Unit> = timed {
        require(layout.size == CannonRules.START_LAYOUT.size) { "Wrong board" }
        shared.update("layout", layout).await()
        Unit
    }

    // ------------------------------------------------------------ Owner

    suspend fun saveConfig(setup: CannonConfig): Result<Unit> = timed {
        require(setup.isReady) { "Set every price and add at least one reward to each list" }
        fun List<CannonPrize>.saved() = map { mapOf("t" to it.type, "id" to it.id, "n" to it.amount) }
        config.set(
            mapOf(
                "price" to CannonRules.SHOP.associateWith { setup.price(it) },
                CannonRules.NORMAL to setup.barrel.saved(),
                CannonRules.ARMORED to setup.armored.saved(),
                CannonRules.GOLD_ARMORED to setup.goldArmored.saved()
            )
        ).await()
        Unit
    }
}
