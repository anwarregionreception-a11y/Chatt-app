package com.example.data.remote

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** A blocked ID. [permanent] blocks stay until the Owner lifts them; otherwise [fine] coins unblock it. */
data class AccountBlock(val permanent: Boolean, val fine: Long, val reason: String)

/**
 * Blocking an ID (blocks/{uid}). The blocked person sees only a block screen. A fined ID can be
 * unblocked by anyone who pays the fine from their own wallet in the blocked person's Info.
 */
class CloudBlockService(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun ref(uid: String) = db.collection("blocks").document(uid)

    fun observe(uid: String): Flow<Live<AccountBlock?>> = ref(uid).live { d ->
        if (d.exists()) {
            AccountBlock(d.getBoolean("permanent") == true, d.getLong("fine") ?: 0L, d.getString("reason").orEmpty())
        } else null
    }

    /** Owner only. [fine] 0 with [permanent] true blocks for good. */
    suspend fun block(uid: String, permanent: Boolean, fine: Long, reason: String): Result<Unit> = cloudCall {
        require(permanent || fine >= 1L) { "Enter the coins to pay for unblocking" }
        require(fine in 0L..1_000_000L) { "Fine: 1 to 1000000 coins" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            ref(uid).set(
                mapOf(
                    "permanent" to permanent, "fine" to if (permanent) 0L else fine,
                    "reason" to reason.trim().take(200), "at" to FieldValue.serverTimestamp()
                )
            ).await()
            Unit
        }
    }

    /** Owner only. */
    suspend fun unblock(uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { ref(uid).delete().await(); Unit }
    }

    /** [payer] pays the fine of [uid] from their own wallet and the block is lifted. */
    suspend fun payFine(payer: String, uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            check(payer != uid) { "Another ID has to pay this fine" }
            val block = ref(uid).get().await()
            check(block.exists()) { "This ID is not blocked" }
            check(block.getBoolean("permanent") != true) { "This block is permanent" }
            val fine = block.getLong("fine") ?: 0L
            val wallet = db.collection("wallets").document(payer)
            val coins = wallet.get(com.google.firebase.firestore.Source.SERVER).await().getLong("coins") ?: 0L
            check(coins >= fine) { "You need $fine coins" }
            db.runBatch { batch ->
                batch.update(wallet, "coins", FieldValue.increment(-fine))
                batch.delete(ref(uid))
            }.await()
            Unit
        }
    }
}
