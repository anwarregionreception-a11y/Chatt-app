package com.example.data.remote

import com.google.firebase.Timestamp
import com.google.firebase.firestore.AggregateField
import com.google.firebase.firestore.AggregateSource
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
            val field = if (item == "spin") "count" else item
            val ref = when {
                item == "spin" -> db.collection("spinTokens").document(uid)
                item in GameShop.CANNON_ITEMS -> db.collection("cannon").document(uid)
                item == "skeleton" || item == "diamond" -> db.collection("gameItems").document(uid)
                else -> db.collection("gameStock").document(uid)
            }
            val builtIn = GameShop.ITEMS.any { it.id == item }
            db.runTransaction { transaction ->
                val now = transaction.get(ref)
                check(now.exists() || !builtIn) { "This user has not opened that game yet" }
                val count = (now.getLong(field) ?: 0L) + amount
                check(count >= 0L) { "That would go below zero" }
                if (now.exists()) transaction.update(ref, field, count)
                else transaction.set(ref, mapOf(field to count), SetOptions.merge())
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

    data class WalletRow(val uid: String, val name: String, val coins: Long, val authority: Long)

    /** The richest users first, with their names. One query for the wallets, then one small read per name. */
    suspend fun topWallets(limit: Long = 30): Result<List<WalletRow>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val snap = db.collection("wallets")
                .orderBy("coins", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(limit).get(com.google.firebase.firestore.Source.SERVER).await()
            snap.documents.map { d ->
                val name = try { db.collection("users").document(d.id).get().await().getString("name") } catch (e: Exception) { null }
                WalletRow(d.id, name?.takeIf { it.isNotBlank() } ?: d.id.take(8),
                    d.getLong("coins") ?: 0L, d.getLong("authority") ?: 0L)
            }
        }
    }

    /** Totals for the Statistics screen. Each is one cheap counting query, not one read per document. */
    suspend fun stats(): Result<List<Pair<String, String>>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            suspend fun count(name: String): Long =
                db.collection(name).count().get(AggregateSource.SERVER).await().count
            // One aggregate per field: several fields in one query would need a composite index.
            suspend fun total(name: String, field: String): Long =
                (db.collection(name).aggregate(AggregateField.sum(field))
                    .get(AggregateSource.SERVER).await().get(AggregateField.sum(field)) as? Number)?.toLong() ?: 0L
            // A number that cannot be counted (for example a missing index) shows a short note, the rest still load.
            suspend fun safe(f: suspend () -> Long): String = try {
                f().toString()
            } catch (e: Exception) {
                val m = e.message.orEmpty()
                if (m.contains("index", true)) "needs an index (see Firebase console)" else "unavailable"
            }
            listOf(
                "Wallets (users)" to safe { count("wallets") },
                "Coins held by users" to safe { total("wallets", "coins") },
                "Authority held by users" to safe { total("wallets", "authority") },
                "Gifts owned" to safe { count("ownedGifts") },
                "Cannon shots fired" to safe { total("cannon", "shots") },
                "Cannon barrels won" to safe { total("cannon", "claimed") },
                "Cannon draws held" to safe { count("cannonRounds") },
                "Open reports" to safe { count("reports") },
                "Top-up orders waiting" to safe { count("topups") },
                "Bans on file" to safe { count("bans") },
                "Staff" to safe { count("staff") }
            )
        }
    }

    /**
     * Gives coins and/or authority to every user, in batches. The Owner's phone does the work, so
     * it takes a moment and the screen must stay open. [progress] gets the number done so far.
     */
    suspend fun giveEveryone(coins: Long, authority: Long, progress: (Int) -> Unit): Result<Int> = cloudCall {
        require(coins >= 0L && authority >= 0L && (coins > 0L || authority > 0L)) { "Enter an amount" }
        var done = 0
        var last: com.google.firebase.firestore.DocumentSnapshot? = null
        while (true) {
            var query = db.collection("wallets").orderBy(com.google.firebase.firestore.FieldPath.documentId()).limit(400)
            if (last != null) query = query.startAfter(last)
            val page = withTimeout(CLOUD_TIMEOUT_MS) { query.get(com.google.firebase.firestore.Source.SERVER).await() }
            if (page.isEmpty) break
            val batch = db.batch()
            page.documents.forEach { d ->
                batch.update(
                    d.reference,
                    mapOf(
                        "coins" to FieldValue.increment(coins),
                        "authority" to FieldValue.increment(authority)
                    )
                )
            }
            withTimeout(CLOUD_TIMEOUT_MS) { batch.commit().await() }
            done += page.size()
            progress(done)
            last = page.documents.last()
            if (page.size() < 400) break
        }
        done
    }
}
