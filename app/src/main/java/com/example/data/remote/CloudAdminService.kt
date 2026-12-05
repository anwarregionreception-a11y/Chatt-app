package com.example.data.remote

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.Date

/** One line of the audit log: who did what to whom. */
data class AdminLogEntry(
    val id: String, val byName: String, val action: String, val targetName: String,
    val detail: String, val at: Long
)

/** What the Owner can do to one user from the Users list; every action is written to the audit log. */
class CloudAdminService {
    private val db = FirebaseFirestore.getInstance()
    private val log = db.collection("adminLog")

    /** Writes one audit line. A failure here never blocks the action itself. */
    suspend fun record(byUid: String, byName: String, action: String, targetUid: String, targetName: String, detail: String) {
        runCatching {
            withTimeout(CLOUD_TIMEOUT_MS) {
                log.add(
                    mapOf(
                        "by" to byUid, "byName" to byName.take(40), "action" to action.take(40),
                        "target" to targetUid, "targetName" to targetName.take(40),
                        "detail" to detail.take(200), "at" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    fun observeLog(limit: Long): Flow<Live<List<AdminLogEntry>>> =
        log.orderBy("at", Query.Direction.DESCENDING).limit(limit).live { snapshot ->
            snapshot.documents.map { d ->
                AdminLogEntry(
                    d.id, d.getString("byName").orEmpty(), d.getString("action").orEmpty(),
                    d.getString("targetName").orEmpty(), d.getString("detail").orEmpty(), d.timeOf("at")
                )
            }
        }

    /** Adds (or takes away, with a minus) coins and authority. Never goes below zero. */
    suspend fun changeWallet(uid: String, coins: Long, authority: Long): Result<String> = cloudCall {
        require(coins != 0L || authority != 0L) { "Enter an amount" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            val ref = db.collection("wallets").document(uid)
            db.runTransaction { transaction ->
                val now = transaction.get(ref)
                check(now.exists()) { "This user has no wallet yet" }
                val newCoins = (now.getLong("coins") ?: 0L) + coins
                val newAuthority = (now.getLong("authority") ?: 0L) + authority
                check(newCoins >= 0L && newAuthority >= 0L) { "That would go below zero" }
                transaction.update(ref, mapOf("coins" to newCoins, "authority" to newAuthority))
                "Coins $newCoins, Authority $newAuthority"
            }.await()
        }
    }

    /** Adds or takes away game items. [item] is a Game Shop item id (built-in or one the Owner added). */
    suspend fun changeItem(uid: String, item: String, amount: Long): Result<String> = cloudCall {
        require(amount != 0L) { "Enter an amount" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            val ref = when {
                item in GameShop.CANNON_ITEMS -> db.collection("cannon").document(uid)
                item == "skeleton" || item == "diamond" -> db.collection("gameItems").document(uid)
                else -> db.collection("gameStock").document(uid)
            }
            val builtIn = GameShop.ITEMS.any { it.id == item }
            db.runTransaction { transaction ->
                val now = transaction.get(ref)
                check(now.exists() || !builtIn) { "This user has not opened that game yet" }
                val count = (now.getLong(item) ?: 0L) + amount
                check(count >= 0L) { "That would go below zero" }
                if (now.exists()) transaction.update(ref, item, count)
                else transaction.set(ref, mapOf(item to count), SetOptions.merge())
                "Now $count"
            }.await()
        }
    }

    /** Bans a user from all chat; the Owner can lift it at any time. */
    suspend fun ban(targetUid: String, byUid: String, hours: Long): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("bans").document(targetUid).set(
                mapOf(
                    "until" to Timestamp(Date(System.currentTimeMillis() + hours * 3_600_000L)),
                    "allChat" to true, "by" to byUid, "groupId" to ""
                )
            ).await()
            Unit
        }
    }

    suspend fun unban(targetUid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { db.collection("bans").document(targetUid).delete().await(); Unit }
    }
}
