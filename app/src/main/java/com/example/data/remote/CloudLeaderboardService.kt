package com.example.data.remote

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** The running week of the game leaderboards. Scores are counted from this week's starting point. */
data class WeekInfo(
    val startedAt: Long = 0L,
    val prizes: List<Long> = listOf(0L, 0L, 0L),
    val baseline: Map<String, Long> = emptyMap(),
    val floor: Long = 0L
)

data class GameRank(val uid: String, val name: String, val score: Long, val total: Long)

/**
 * Weekly and all-time leaderboard of the Cannon (barrels won). The week works from a starting
 * point the Owner takes: each player's total at that moment. This week's score is the total now
 * minus that point. Players who were not in the top 100 then are counted from the 100th total.
 */
class CloudLeaderboardService {
    private val db = FirebaseFirestore.getInstance()
    private val weekDoc = db.collection("leaderboardWeek").document("main")

    fun observeWeek(): Flow<Live<WeekInfo>> = weekDoc.live { d ->
        WeekInfo(
            startedAt = d.timeOf("startedAt"),
            prizes = (d.get("prizes") as? List<*>).orEmpty().map { (it as? Number)?.toLong() ?: 0L }
                .let { (it + listOf(0L, 0L, 0L)).take(3) },
            baseline = ((d.get("baseline") as? Map<*, *>).orEmpty()).mapNotNull { (k, v) ->
                (k as? String)?.let { key -> (v as? Number)?.toLong()?.let { key to it } }
            }.toMap(),
            floor = d.getLong("floor") ?: 0L
        )
    }

    private suspend fun cannonTotals(): List<Pair<String, Long>> =
        db.collection("cannon").orderBy("claimed", Query.Direction.DESCENDING).limit(100)
            .get(Source.SERVER).await().documents.map { it.id to (it.getLong("claimed") ?: 0L) }

    private suspend fun nameOf(uid: String): String =
        runCatching { db.collection("users").document(uid).get().await().getString("name") }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: uid.take(8)

    /** Cannon standings: this week (when [week] is true) or all time, top [limit] with names. */
    suspend fun cannon(week: WeekInfo, thisWeek: Boolean, limit: Int = 20): Result<List<GameRank>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val totals = cannonTotals()
            val scored = totals.map { (uid, total) ->
                uid to if (thisWeek) (total - (week.baseline[uid] ?: week.floor)).coerceAtLeast(0L) else total
            }.filter { it.second > 0L }.sortedByDescending { it.second }.take(limit)
            scored.map { (uid, score) -> GameRank(uid, nameOf(uid), score, totals.firstOrNull { it.first == uid }?.second ?: score) }
        }
    }

    suspend fun savePrizes(prizes: List<Long>): Result<Unit> = cloudCall {
        require(prizes.size == 3 && prizes.all { it in 0L..1_000_000L }) { "Prizes: 0 to 1000000 coins" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            weekDoc.set(mapOf("prizes" to prizes), com.google.firebase.firestore.SetOptions.merge()).await(); Unit
        }
    }

    /**
     * Pays the three best of this week (when [pay] is true), then starts a new week. Returns a
     * short report of who was paid.
     */
    suspend fun closeWeek(
        week: WeekInfo, pay: Boolean, admin: CloudAdminService, byUid: String, byName: String
    ): Result<String> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 6) {
            val totals = cannonTotals()
            val report = StringBuilder()
            if (pay) {
                val winners = totals.map { (uid, total) ->
                    uid to (total - (week.baseline[uid] ?: week.floor)).coerceAtLeast(0L)
                }.filter { it.second > 0L }.sortedByDescending { it.second }.take(3)
                winners.forEachIndexed { i, (uid, score) ->
                    val prize = week.prizes.getOrElse(i) { 0L }
                    if (prize > 0L) {
                        val name = nameOf(uid)
                        admin.changeWallet(uid, prize, 0L).onSuccess {
                            admin.record(byUid, byName, "Weekly prize", uid, name, "Place ${i + 1}, $score barrels, $prize coins")
                            report.append("${i + 1}. $name: $prize coins ($score barrels)\n")
                        }.onFailure { report.append("${i + 1}. $name: not paid (${it.message})\n") }
                    }
                }
                if (report.isEmpty()) report.append("Nobody won a prize this week.\n")
            }
            val floor = if (totals.size >= 100) totals.last().second else 0L
            weekDoc.set(
                mapOf(
                    "startedAt" to FieldValue.serverTimestamp(),
                    "prizes" to week.prizes,
                    "baseline" to totals.toMap(),
                    "floor" to floor
                )
            ).await()
            (report.toString() + "A new week has started.").trim()
        }
    }
}
