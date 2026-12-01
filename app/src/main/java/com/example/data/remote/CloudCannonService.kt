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
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withTimeout

/** A user's balls, the barrels on the board and the running shot. */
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
    /** Grows with every change, so that an older state is never shown after a newer one. */
    val rev: Long
) {
    fun count(ball: String): Long = stock[ball] ?: 0L
}

/**
 * Cannon game (see firestore.rules):
 *   cannonConfig/main -> ball prices and barrel rewards, written by the Owner
 *   cannon/{uid}      -> the user's balls and board
 * Every change is one transaction: a ball is paid for, a shot uses one ball, and each barrel
 * that breaks is replaced and its reward is given in the same write.
 */
class CloudCannonService {
    private val db = FirebaseFirestore.getInstance()
    private val config = db.collection("cannonConfig").document("main")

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

    private fun DocumentSnapshot.toState(): CannonState? {
        val next = getLong("next") ?: return null
        val born = getTimestamp("born")?.toDate()?.time ?: return null
        return CannonState(
            stock = CannonRules.SHOP.associateWith { getLong(it) ?: 0L },
            buys = getLong("buys") ?: 0L,
            shots = getLong("shots") ?: 0L,
            claimed = getLong("claimed") ?: 0L,
            ball = getString("ball").orEmpty(),
            left = getLong("left") ?: 0L,
            silverLeft = getLong("silverLeft") ?: 0L,
            alive = longs("alive"),
            next = next,
            special = getLong("sp") ?: 0L,
            specialHits = getLong("spHits") ?: 0L,
            specialShot = getLong("spShot") ?: 0L,
            layout = longs("layout"),
            born = born,
            rev = getLong("rev") ?: 0L
        )
    }

    /** The value is null until the Owner has saved the game once. */
    fun observeConfig(): Flow<Live<Maybe<CannonConfig>>> =
        config.live { Maybe(if (it.exists()) it.toConfig() else null) }

    /** The game as saved on the server; the value is null before the first visit. */
    fun observe(uid: String): Flow<Live<Maybe<CannonState>>> = callbackFlow {
        val registration = game(uid).addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
            if (error != null) {
                trySend(Live<Maybe<CannonState>>(error = readableCloudError(error)))
            } else if (doc != null && !doc.metadata.isFromCache && !doc.metadata.hasPendingWrites()) {
                // What a barrel holds depends on the exact server time, so no local guess is shown
                trySend(Live(Maybe(doc.toState())))
            }
        }
        awaitClose { registration.remove() }
    }

    /** Creates the user's board on the first visit. */
    suspend fun ensure(uid: String): Result<Unit> = timed {
        if (!game(uid).get(Source.SERVER).await().exists()) {
            val zero = listOf(
                CannonRules.GOLD, CannonRules.FIRE, CannonRules.EXPLOSIVE, CannonRules.GREEN, "buys", "shots",
                "claimed", "qty", "left", "silverLeft", "spHits", "spShot", "taken", "paidCoins", "paidAuth",
                "paidKnife", "rev"
            ).associateWith { 0L }
            game(uid).set(
                zero + mapOf(
                    "ball" to "",
                    "bought" to "",
                    "gift" to "",
                    "giftItem" to "",
                    "alive" to CannonRules.START_BARRELS,
                    "next" to CannonRules.START_BARRELS.size + 1L,
                    "sp" to CannonRules.START_SPECIAL,
                    "layout" to CannonRules.START_LAYOUT,
                    "born" to FieldValue.serverTimestamp(),
                    "at" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    /** One transaction on the user's game; [step] returns an error text or the new state. */
    private suspend fun change(
        uid: String,
        step: (Transaction, CannonState) -> Pair<String, CannonState?>
    ): Result<CannonState> = timed {
        var problem = ""
        val state = db.runTransaction { transaction ->
            val current = transaction.get(game(uid)).toState()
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
                ball !in CannonRules.SHOP || quantity !in CannonRules.PACKS -> fail("This cannot be bought")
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
                            "buys" to buys, "rev" to state.rev + 1L
                        )
                    )
                    "" to state.copy(
                        stock = state.stock + (ball to count), buys = buys, rev = state.rev + 1L
                    )
                }
            }
        }

    /** Uses one ball (and one Green Light) and opens the shot. */
    suspend fun shoot(uid: String, ball: String, green: Boolean): Result<CannonState> =
        change(uid) { transaction, state ->
            when {
                ball !in CannonRules.BALLS -> fail("Load your ball.")
                state.count(ball) < 1L -> fail("You don't have ${CannonRules.ballName(ball)}.")
                green && state.count(CannonRules.GREEN) < 1L -> fail("You don't have a Green Light.")
                else -> {
                    val stock = state.stock.toMutableMap()
                    stock[ball] = state.count(ball) - 1L
                    if (green) stock[CannonRules.GREEN] = state.count(CannonRules.GREEN) - 1L
                    val left = CannonRules.shotClaims(ball)
                    transaction.update(
                        game(uid),
                        mapOf(
                            ball to stock.getValue(ball),
                            CannonRules.GREEN to (stock[CannonRules.GREEN] ?: 0L),
                            "ball" to ball,
                            "left" to left,
                            "silverLeft" to 1L,
                            "shots" to state.shots + 1L,
                            "at" to FieldValue.serverTimestamp(),
                            "rev" to state.rev + 1L
                        )
                    )
                    "" to state.copy(
                        stock = stock, ball = ball, left = left, silverLeft = 1L,
                        shots = state.shots + 1L, rev = state.rev + 1L
                    )
                }
            }
        }

    /** One more crack in the armored barrel. */
    suspend fun crack(uid: String, serial: Long): Result<CannonState> =
        change(uid) { transaction, state ->
            val kind = CannonRules.specialKind(state.born, serial)
            if (serial != state.special || state.left < 1L || state.specialShot == state.shots ||
                !CannonRules.cracks(state.ball, kind) || state.specialHits >= CannonRules.CRACKS_TO_BREAK - 1
            ) {
                fail("This barrel cannot be cracked now")
            } else {
                val hits = state.specialHits + 1L
                transaction.update(
                    game(uid),
                    mapOf(
                        "spHits" to hits, "spShot" to state.shots,
                        "left" to state.left - 1L, "rev" to state.rev + 1L
                    )
                )
                "" to state.copy(
                    specialHits = hits, specialShot = state.shots, left = state.left - 1L, rev = state.rev + 1L
                )
            }
        }

    /** The barrel [serial] breaks: its reward is given and a new barrel takes its number. */
    suspend fun claim(uid: String, serial: Long): Result<Pair<CannonState, CannonPrize>> {
        var won: CannonPrize? = null
        return change(uid) { transaction, state ->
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
            if (serial !in state.alive || state.left < 1L || armoredShut) {
                fail("This barrel cannot be won now")
            } else if (prize == null) {
                fail("The Owner has not set the barrel rewards yet")
            } else {
                val coins = if (prize.type == "coin") prize.amount else 0L
                val authority = if (prize.type == "star") CannonRules.STARS[prize.id] ?: 0L else 0L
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
                        "alive" to alive,
                        "next" to state.next + 1L,
                        "left" to state.left - 1L,
                        "claimed" to state.claimed + 1L,
                        "sp" to special,
                        "spHits" to hits,
                        "paidCoins" to coins,
                        "paidAuth" to authority,
                        "paidKnife" to knives,
                        "rev" to state.rev + 1L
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
                    if (coins > 0L || authority > 0L) pay(transaction, uid, money, coins, authority)
                    if (knives > 0L) transaction.update(knifeDoc, "tokens", (tokens ?: 0L) + knives)
                    won = prize
                    "" to state.copy(
                        stock = stock, alive = alive, next = state.next + 1L, left = state.left - 1L,
                        claimed = state.claimed + 1L, special = special, specialHits = hits,
                        rev = state.rev + 1L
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
                val authority = CannonRules.STARS.getValue(CannonRules.SILVER)
                transaction.update(
                    game(uid),
                    mapOf(
                        "taken" to -1L, "silverLeft" to 0L, "claimed" to state.claimed + 1L,
                        "paidCoins" to 0L, "paidAuth" to authority, "paidKnife" to 0L,
                        "rev" to state.rev + 1L
                    )
                )
                pay(transaction, uid, money, 0L, authority)
                "" to state.copy(silverLeft = 0L, claimed = state.claimed + 1L, rev = state.rev + 1L)
            }
        }.map { it to prize }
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

    /** Remembers where the barrels stand after a shot. */
    suspend fun saveLayout(uid: String, layout: List<Long>): Result<Unit> = timed {
        require(layout.size == CannonRules.START_LAYOUT.size) { "Wrong board" }
        game(uid).update("layout", layout).await()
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
