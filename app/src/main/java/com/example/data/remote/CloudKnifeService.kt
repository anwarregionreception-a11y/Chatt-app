package com.example.data.remote

import com.example.domain.KnifeRules
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeout

/** A user's Crazy Knife tokens and the game that is running ([passed] levels done in it). */
data class KnifeState(val tokens: Long = 0L, val passed: Int = 0, val active: Boolean = false)

/**
 * knife/{uid} holds the tokens and the running game. Every change is checked by firestore.rules:
 * a token is paid for (or won in the spin), a game uses one token, levels are counted one by one
 * and "Collect" pays only the amount of the passed level, once.
 */
class CloudKnifeService {
    private val db = FirebaseFirestore.getInstance()

    private fun game(uid: String) = db.collection("knife").document(uid)
    private fun wallet(uid: String) = db.collection("wallets").document(uid)

    /** The last "game lost" write; a new game waits for it. */
    private var losing: Task<Void>? = null

    private suspend fun <T> timed(block: suspend () -> T): Result<T> =
        cloudCall { withTimeout(CLOUD_TIMEOUT_MS) { block() } }

    private fun DocumentSnapshot.state() = KnifeState(
        tokens = getLong("tokens") ?: 0L,
        passed = (getLong("level") ?: 0L).toInt(),
        active = getBoolean("active") ?: false
    )

    fun observe(uid: String): Flow<Live<KnifeState>> = game(uid).live { it.state() }

    /** Creates the empty record the first time. */
    suspend fun ensure(uid: String): Result<Unit> = timed {
        if (!game(uid).get(Source.SERVER).await().exists()) {
            game(uid).set(
                mapOf("tokens" to 0L, "level" to 0L, "active" to false, "at" to FieldValue.serverTimestamp())
            ).await()
        }
        Unit
    }

    suspend fun buyToken(uid: String): Result<Unit> {
        ensure(uid).onFailure { return Result.failure(it) }
        return timed {
            val enough = db.runTransaction { transaction ->
                val money = transaction.get(wallet(uid))
                val tokens = transaction.get(game(uid)).getLong("tokens") ?: 0L
                val total = (money.getLong("coins") ?: 0L) * 100L + (money.getLong("cents") ?: 0L)
                val left = total - KnifeRules.TOKEN_PRICE
                if (left >= 0) {
                    transaction.update(wallet(uid), mapOf("coins" to left / 100L, "cents" to left % 100L))
                    transaction.update(game(uid), "tokens", tokens + 1L)
                }
                left >= 0
            }.await()
            check(enough) { "Not enough coins. A token costs 0.50 coin." }
        }
    }

    /** One token earned with video ads. */
    suspend fun tokenWithAds(uid: String): Result<Unit> {
        ensure(uid).onFailure { return Result.failure(it) }
        val ads = CloudAdGoalService()
        return timed {
            db.runTransaction { transaction ->
                val ticket = AdTicket.read(transaction, ads, uid, "knife")
                val tokens = transaction.get(game(uid)).getLong("tokens") ?: 0L
                transaction.update(game(uid), "tokens", tokens + 1L)
                ticket.spendNow()
            }.await()
            Unit
        }
    }

    /** Uses one token and starts a new game at level 1. */
    suspend fun start(uid: String): Result<Unit> = timed {
        losing?.let { task ->
            losing = null
            task.await()
        }
        val problem = db.runTransaction { transaction ->
            val current = transaction.get(game(uid)).state()
            when {
                current.active -> "A game is already running"
                current.tokens < 1 -> "You have no token"
                else -> {
                    transaction.update(
                        game(uid),
                        mapOf(
                            "tokens" to current.tokens - 1L, "level" to 0L, "active" to true,
                            "at" to FieldValue.serverTimestamp()
                        )
                    )
                    ""
                }
            }
        }.await()
        check(problem.isEmpty()) { problem }
    }

    /** Records that [level] of the running game was passed. Safe to call again after an error. */
    suspend fun passLevel(uid: String, level: Int): Result<Unit> {
        var result = savePassed(uid, level)
        if (result.isFailure) {
            // The server refuses two levels within one second
            delay(1_200L)
            result = savePassed(uid, level)
        }
        return result
    }

    private suspend fun savePassed(uid: String, level: Int): Result<Unit> = timed {
        val saved = db.runTransaction { transaction ->
            val current = transaction.get(game(uid)).state()
            when {
                !current.active -> false
                current.passed >= level -> true
                else -> {
                    transaction.update(
                        game(uid),
                        mapOf("level" to level.toLong(), "at" to FieldValue.serverTimestamp())
                    )
                    true
                }
            }
        }.await()
        check(saved) { "This game has already ended" }
    }

    /**
     * Ends the running game without a reward (a knife was hit). Not awaited: without internet
     * the change is kept and sent later.
     */
    fun lose(uid: String) {
        losing = game(uid).update("active", false)
    }

    /** Pays the reward of the passed level into the wallet and ends the game. */
    suspend fun collect(uid: String): Result<Long> = timed {
        val paid = db.runTransaction { transaction ->
            val current = transaction.get(game(uid)).state()
            val money = transaction.get(wallet(uid))
            val reward = KnifeRules.reward(current.passed)
            if (current.active && reward > 0) {
                val total = (money.getLong("coins") ?: 0L) * 100L +
                    (money.getLong("cents") ?: 0L) + reward
                transaction.update(wallet(uid), mapOf("coins" to total / 100L, "cents" to total % 100L))
                transaction.update(game(uid), "active", false)
                reward
            } else 0L
        }.await()
        check(paid > 0) { "There is nothing to collect" }
        paid
    }
}
