package com.example.data.remote

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** One line of the "Last winners" list. [cents] is a coin win in hundredths (0 for an item prize). */
class WinEntry(
    val uid: String, val name: String, val game: String,
    val prize: String, val cents: Long, val best: Long, val at: Long
)

/**
 * Shows who won what before a game starts. winFeed/{uid_game} keeps the latest win of each player
 * per game. It is for show only: the real prizes are paid by the game itself.
 */
class CloudWinService {
    private val db = FirebaseFirestore.getInstance()

    fun observe(game: String): Flow<Live<List<WinEntry>>> =
        db.collection("winFeed").whereEqualTo("game", game).limit(100).live { snap ->
            snap.documents.map { d ->
                WinEntry(
                    d.getString("uid").orEmpty(), d.getString("name").orEmpty(), game,
                    d.getString("prize").orEmpty(), d.getLong("cents") ?: 0L, d.getLong("best") ?: 0L,
                    d.getTimestamp("at")?.toDate()?.time ?: 0L
                )
            }
        }

    suspend fun record(uid: String, name: String, game: String, prize: String, cents: Long): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val ref = db.collection("winFeed").document(uid + "_" + game)
            db.runTransaction { tx ->
                val old = tx.get(ref)
                val best = maxOf(cents, if (old.exists()) old.getLong("best") ?: 0L else 0L)
                val data = mapOf(
                    "uid" to uid, "name" to name.take(40), "game" to game, "prize" to prize.take(40),
                    "cents" to cents, "best" to best, "at" to FieldValue.serverTimestamp()
                )
                if (old.exists()) tx.update(ref, data) else tx.set(ref, data)
                Unit
            }.await()
        }
    }
}
