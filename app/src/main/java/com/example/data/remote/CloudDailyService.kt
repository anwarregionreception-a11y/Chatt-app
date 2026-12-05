package com.example.data.remote

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

/** What the Owner sets for the daily check-in: the most of each item one check-in can give (0 = not given). */
data class DailyConfig(val max: Map<String, Long> = emptyMap())

/** One line of today's reward: what it is and how many the user got. */
data class DailyWon(val key: String, val amount: Long)

/**
 * Daily check-in. Once per day (the day changes at 5 am Pakistan time, like the server) every user
 * can collect a random quantity, 1 up to the Owner's maximum, of each item the Owner switched on.
 */
class CloudDailyService {
    private val db = FirebaseFirestore.getInstance()
    private val config = db.collection("dailyConfig").document("main")
    private fun claim(uid: String) = db.collection("dailyClaims").document(uid)

    fun observeConfig(): Flow<Live<DailyConfig>> = config.live { d ->
        DailyConfig(
            ((d.get("max") as? Map<*, *>).orEmpty()).mapNotNull { (k, v) ->
                (k as? String)?.let { key -> (v as? Number)?.toLong()?.let { key to it } }
            }.toMap()
        )
    }

    /** The day of the last check-in, or an empty text. */
    fun observeLastDay(uid: String): Flow<Live<String>> = claim(uid).live { it.getString("day").orEmpty() }

    suspend fun saveConfig(max: Map<String, Long>): Result<Unit> = cloudCall {
        val clean = max.filterValues { it in 1L..10L }
        withTimeout(CLOUD_TIMEOUT_MS) { config.set(mapOf("max" to clean)).await(); Unit }
    }

    /** Collects today's reward. */
    suspend fun collect(uid: String): Result<List<DailyWon>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val max = ((config.get(Source.SERVER).await().get("max") as? Map<*, *>).orEmpty())
                .mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Number)?.toLong()?.let { key to it } } }
                .toMap().filterValues { it in 1L..10L }
            require(max.isNotEmpty()) { "There is no daily reward today" }
            val today = dayKey()
            val last = claim(uid).get(Source.SERVER).await().getString("day").orEmpty()
            require(last != today) { "You already collected today. Come back tomorrow." }
            val won = mutableListOf<DailyWon>()
            for ((key, top) in max) if (!key.startsWith("s_")) won += DailyWon(key, Random.nextLong(1L, top + 1L))
            val shopKeys = max.keys.filter { it.startsWith("s_") }
            val shop = shopKeys.randomOrNull()?.let { key -> DailyWon(key.removePrefix("s_"), Random.nextLong(1L, max.getValue(key) + 1L)) }
            val balls = won.filter { it.key in BALLS }
            if (balls.isNotEmpty()) {
                val ensured = db.collection("cannon").document(uid).get(Source.SERVER).await().exists()
                require(ensured) { "Open the Cannon game once first" }
            }
            val batch = db.batch()
            batch.set(
                claim(uid),
                mapOf("day" to today, "at" to FieldValue.serverTimestamp(), "stock" to (shop?.key ?: ""), "stockN" to (shop?.amount ?: 0L))
            )
            won.firstOrNull { it.key == "coins" }?.let {
                batch.update(db.collection("wallets").document(uid), mapOf("coins" to FieldValue.increment(it.amount), "lastPurchase" to "daily"))
            }
            if (balls.isNotEmpty()) {
                batch.update(
                    db.collection("cannon").document(uid),
                    balls.associate { it.key to FieldValue.increment(it.amount) as Any } + ("bought" to "daily")
                )
            }
            if (shop != null) {
                batch.set(db.collection("gameStock").document(uid), mapOf(shop.key to FieldValue.increment(shop.amount)), SetOptions.merge())
            }
            batch.commit().await()
            won + listOfNotNull(shop).map { DailyWon("s_" + it.key, it.amount) }
        }
    }

    companion object {
        val BALLS = setOf("gold", "fire", "explosive", "green")

        /** The day as the server counts it: UTC plus 5 hours. */
        fun dayKey(): String {
            val c = Calendar.getInstance(TimeZone.getTimeZone("GMT+5"))
            return "${c.get(Calendar.YEAR)}-${c.get(Calendar.MONTH) + 1}-${c.get(Calendar.DAY_OF_MONTH)}"
        }
    }
}
