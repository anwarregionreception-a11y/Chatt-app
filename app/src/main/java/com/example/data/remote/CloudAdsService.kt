package com.example.data.remote

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** What the Owner published for ads (adsConfig/main). Ids are blank until the Owner sets them. */
data class AdsConfig(
    val enabled: Boolean = true,
    /** "admob", "unity" or "both" (AdMob first). */
    val network: String = "admob",
    val testMode: Boolean = true,
    val admobInterstitial: String = "ca-app-pub-7831188627251300/7120824886",
    val admobRewarded: String = "ca-app-pub-7831188627251300/4163876091",
    val admobBanner: String = "ca-app-pub-7831188627251300/8817049931",
    val unityGameId: String = "",
    val unityInterstitial: String = "",
    val unityRewarded: String = "",
    /** Video ads for the Daily Check-in and the Premium wheel (own ad unit, else the rewarded one). */
    val admobCheckin: String = "",
    val unityCheckin: String = ""
) {
    val useAdmob: Boolean get() = network == "admob" || network == "both"
    val useUnity: Boolean get() = network == "unity" || network == "both"
}

/** A task ad the Owner published: open the link, then complete it for 1 coin (once per person). */
data class AdTask(val id: String, val title: String, val description: String, val url: String, val enabled: Boolean)

/** Videos and tasks of one person, and the time of the last one. */
data class AdStats(val videos: Long = 0L, val tasks: Long = 0L, val lastAt: Long = 0L, val doneTasks: Set<String> = emptySet())

/**
 * Ads. Every 3 watched video ads give 1 coin, every task gives 1 coin. firestore.rules checks the
 * counters (adStats/{uid}) and the coin in the same write, and that at least 20 seconds passed.
 */
class CloudAdsService(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    companion object {
        const val VIDEOS_PER_COIN = 3
        const val GAP_MS = 20_000L
    }

    private val config = db.collection("adsConfig").document("main")
    private fun stats(uid: String) = db.collection("adStats").document(uid)

    fun observeConfig(): Flow<Live<AdsConfig>> = config.live { d ->
        AdsConfig(
            enabled = d.getBoolean("enabled") ?: true,
            network = d.getString("network") ?: "admob",
            testMode = d.getBoolean("testMode") ?: true,
            admobInterstitial = d.getString("admobInterstitial")?.takeIf { it.isNotBlank() } ?: "ca-app-pub-7831188627251300/7120824886",
            admobRewarded = d.getString("admobRewarded")?.takeIf { it.isNotBlank() } ?: "ca-app-pub-7831188627251300/4163876091",
            admobBanner = d.getString("admobBanner")?.takeIf { it.isNotBlank() } ?: "ca-app-pub-7831188627251300/8817049931",
            unityGameId = d.getString("unityGameId").orEmpty(),
            unityInterstitial = d.getString("unityInterstitial").orEmpty(),
            unityRewarded = d.getString("unityRewarded").orEmpty(),
            admobCheckin = d.getString("admobCheckin").orEmpty(),
            unityCheckin = d.getString("unityCheckin").orEmpty()
        )
    }

    suspend fun saveConfig(c: AdsConfig): Result<Unit> = cloudCall {
        require(c.network in listOf("admob", "unity", "both")) { "Choose AdMob, Unity or both" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            config.set(
                mapOf(
                    "enabled" to c.enabled, "network" to c.network, "testMode" to c.testMode,
                    "admobInterstitial" to c.admobInterstitial.trim().take(80),
                    "admobRewarded" to c.admobRewarded.trim().take(80),
                    "admobBanner" to c.admobBanner.trim().take(80),
                    "unityGameId" to c.unityGameId.trim().take(40),
                    "unityInterstitial" to c.unityInterstitial.trim().take(60),
                    "unityRewarded" to c.unityRewarded.trim().take(60),
                    "admobCheckin" to c.admobCheckin.trim().take(80),
                    "unityCheckin" to c.unityCheckin.trim().take(60)
                )
            ).await()
            Unit
        }
    }

    fun observeStats(uid: String): Flow<Live<AdStats>> = stats(uid).live { d ->
        AdStats(
            d.getLong("videos") ?: 0L, d.getLong("tasks") ?: 0L,
            d.getTimestamp("lastAt")?.toDate()?.time ?: 0L
        )
    }

    fun observeDone(uid: String): Flow<Live<Set<String>>> =
        stats(uid).collection("done").live { s -> s.documents.map { it.id }.toSet() }

    /** Creates the counters once, when the person opens the Ads screen. */
    suspend fun ensureStats(uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            if (!stats(uid).get().await().exists()) {
                stats(uid).set(mapOf("videos" to 0L, "tasks" to 0L, "lastAt" to FieldValue.serverTimestamp())).await()
            }
            Unit
        }
    }

    private suspend fun checkGap(uid: String): Long {
        val doc = stats(uid).get(com.google.firebase.firestore.Source.SERVER).await()
        check(doc.exists()) { "Try again in a moment" }
        val last = doc.getTimestamp("lastAt")?.toDate()?.time ?: 0L
        val wait = last + GAP_MS - System.currentTimeMillis()
        check(wait <= 0) { "Please wait ${wait / 1000 + 1} seconds for the next one" }
        return doc.getLong("videos") ?: 0L
    }

    /** A video was watched to the end. Returns true when it was the 3rd one and gave a coin. */
    suspend fun videoWatched(uid: String): Result<Boolean> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val videos = checkGap(uid)
            val coin = (videos + 1) % VIDEOS_PER_COIN == 0L
            db.runBatch { batch ->
                batch.update(stats(uid), mapOf("videos" to videos + 1, "lastAt" to FieldValue.serverTimestamp()))
                if (coin) {
                    batch.update(
                        db.collection("wallets").document(uid),
                        mapOf("coins" to FieldValue.increment(1L), "lastPurchase" to "ads")
                    )
                }
            }.await()
            coin
        }
    }

    /** Owner only: who invited the most accounts, as (referrer uid, accounts). Look for cheating here. */
    suspend fun loadReferralCounts(): Result<List<Pair<String, Int>>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            db.collection("referrals").limit(1000).get().await().documents
                .mapNotNull { it.getString("referrer") }
                .groupingBy { it }.eachCount()
                .toList().sortedByDescending { it.second }.take(30)
        }
    }

    // ------------------------------------------------------------ Tasks

    fun observeTasks(): Flow<Live<List<AdTask>>> =
        db.collection("adTasks").live { s ->
            s.documents.mapNotNull { d ->
                val title = d.getString("title") ?: return@mapNotNull null
                AdTask(d.id, title, d.getString("description").orEmpty(), d.getString("url").orEmpty(), d.getBoolean("enabled") ?: true)
            }.sortedBy { it.title.lowercase() }
        }

    /** The task was done: 1 coin, once per task. */
    suspend fun completeTask(uid: String, taskId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            checkGap(uid)
            val doc = stats(uid).get(com.google.firebase.firestore.Source.SERVER).await()
            val tasks = doc.getLong("tasks") ?: 0L
            check(!stats(uid).collection("done").document(taskId).get().await().exists()) { "You already did this task" }
            db.runBatch { batch ->
                batch.set(stats(uid).collection("done").document(taskId), mapOf("at" to FieldValue.serverTimestamp()))
                batch.update(
                    stats(uid),
                    mapOf("tasks" to tasks + 1, "lastTask" to taskId, "lastAt" to FieldValue.serverTimestamp())
                )
                batch.update(
                    db.collection("wallets").document(uid),
                    mapOf("coins" to FieldValue.increment(1L), "lastPurchase" to "ads")
                )
            }.await()
            Unit
        }
    }

    suspend fun saveTask(id: String?, title: String, description: String, url: String, enabled: Boolean): Result<Unit> =
        cloudCall {
            require(title.isNotBlank()) { "Enter the task title" }
            require(url.startsWith("http")) { "The link must start with http" }
            withTimeout(CLOUD_TIMEOUT_MS) {
                val ref = if (id == null) db.collection("adTasks").document() else db.collection("adTasks").document(id)
                ref.set(
                    mapOf(
                        "title" to title.trim().take(60), "description" to description.trim().take(200),
                        "url" to url.trim().take(300), "enabled" to enabled
                    )
                ).await()
                Unit
            }
        }

    suspend fun deleteTask(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { db.collection("adTasks").document(id).delete().await(); Unit }
    }
}
