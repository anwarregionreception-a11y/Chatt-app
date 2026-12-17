package com.example.data.remote

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** What the Owner asks for a reward: [ads] videos (0 = not offered), and [days] for a costume. */
data class AdGoal(val key: String, val ads: Long, val days: Long)

/**
 * Rewards that are earned by watching video ads. The Owner sets adGoals/{key} (how many ads); every
 * watched ad adds one to adProgress/{uid}_{key}, which stays saved until the reward is taken.
 * Keys: vault.<id>, spin.free, costume.<id>, item.<id>, gift.<id>, knife, lottery.
 */
class CloudAdGoalService {
    private val db = FirebaseFirestore.getInstance()

    fun observeGoals(): Flow<Live<Map<String, AdGoal>>> =
        db.collection("adGoals").live { snap ->
            snap.documents.associate { d -> d.id to AdGoal(d.id, d.getLong("ads") ?: 0L, d.getLong("days") ?: 0L) }
        }

    /** Ads watched so far: goal key to count. */
    fun observeProgress(uid: String): Flow<Live<Map<String, Long>>> =
        db.collection("adProgress").whereEqualTo("uid", uid).live { snap ->
            snap.documents.associate { d -> d.id.removePrefix(uid + "_") to (d.getLong("count") ?: 0L) }
        }

    suspend fun saveGoal(key: String, ads: Long, days: Long): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("adGoals").document(key).set(mapOf("ads" to ads, "days" to days)).await()
            Unit
        }
    }

    /** The same goal for many rewards at once. */
    suspend fun saveGoals(keys: List<String>, ads: Long, days: Long): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            keys.chunked(400).forEach { part ->
                db.runBatch { b ->
                    part.forEach { b.set(db.collection("adGoals").document(it), mapOf("ads" to ads, "days" to days)) }
                }.await()
            }
        }
    }

    fun progressRef(uid: String, key: String) = db.collection("adProgress").document(uid + "_" + key)
    fun goalRef(key: String) = db.collection("adGoals").document(key)

    /** One more video watched. Returns how many are saved now. */
    suspend fun addAd(uid: String, key: String): Result<Long> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val ref = progressRef(uid, key)
            try { db.runTransaction { tx ->
                val doc = tx.get(ref)
                if (doc.exists()) {
                    val n = (doc.getLong("count") ?: 0L) + 1L
                    tx.update(ref, mapOf("count" to n, "at" to FieldValue.serverTimestamp()))
                    n
                } else {
                    tx.set(ref, mapOf("uid" to uid, "count" to 1L, "at" to FieldValue.serverTimestamp()))
                    1L
                }
            }.await() } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
                // Older rules refuse to read a progress record that does not exist yet: create the first one directly
                if (e.code != com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
                ref.set(mapOf("uid" to uid, "count" to 1L, "at" to FieldValue.serverTimestamp())).await()
                1L
            }
        }
    }
}

/**
 * Inside a transaction: reads the goal and the saved ads (do this before any write) and returns a
 * function that spends them. Fails when there are not enough ads yet.
 */
class AdTicket(val ads: Long, val days: Long, private val spend: () -> Unit) {
    fun spendNow() = spend()

    companion object {
        fun read(
            tx: com.google.firebase.firestore.Transaction, service: CloudAdGoalService, uid: String, key: String
        ): AdTicket {
            val goal = tx.get(service.goalRef(key))
            val ref = service.progressRef(uid, key)
            val progress = tx.get(ref)
            val ads = goal.getLong("ads") ?: 0L
            val have = progress.getLong("count") ?: 0L
            check(ads > 0L) { "This reward is not available with ads" }
            check(have >= ads) { "Watch $ads ads first ($have done)" }
            return AdTicket(ads, goal.getLong("days") ?: 0L) { tx.update(ref, "count", have - ads) }
        }
    }
}
