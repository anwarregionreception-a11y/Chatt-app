package com.example.data.remote

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeout

/**
 * "Watch ad, win and earn" in Tic-Tac-Toe: every win against the robot adds [WIN_CENTS] hundredths
 * of a coin to tttEarn/{uid}. Nothing is lost on a loss, and the user claims it into the wallet
 * whenever they like (firestore.rules checks both the +20 per win and the claim).
 */
class CloudTttEarnService {
    private val db = FirebaseFirestore.getInstance()

    fun observe(uid: String): Flow<Live<Long>> =
        db.collection("tttEarn").document(uid).live { doc -> doc.getLong("cents") ?: 0L }

    suspend fun addWin(uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val ref = db.collection("tttEarn").document(uid)
            db.runTransaction { tx ->
                val doc = tx.get(ref)
                if (doc.exists()) {
                    tx.update(ref, mapOf("cents" to (doc.getLong("cents") ?: 0L) + WIN_CENTS, "at" to FieldValue.serverTimestamp()))
                } else {
                    tx.set(ref, mapOf("cents" to WIN_CENTS, "at" to FieldValue.serverTimestamp()))
                }
                Unit
            }.await()
        }
    }

    /** Moves everything earned into the wallet. */
    suspend fun claim(uid: String): Result<Long> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val ref = db.collection("tttEarn").document(uid)
            val wallet = db.collection("wallets").document(uid)
            db.runTransaction { tx ->
                val earned = tx.get(ref).getLong("cents") ?: 0L
                check(earned > 0L) { "Nothing to claim yet" }
                val w = tx.get(wallet)
                val total = (w.getLong("coins") ?: 0L) * 100L + (w.getLong("cents") ?: 0L) + earned
                tx.update(wallet, mapOf("coins" to total / 100L, "cents" to total % 100L))
                tx.update(ref, mapOf("cents" to 0L))
                earned
            }.await()
        }
    }

    companion object {
        const val WIN_CENTS = 20L
    }
}
