package com.example.data.remote

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** The city of a person who turned on Find a Match. Only city and country are kept, never coordinates. */
data class MatchPlace(
    val uid: String, val name: String, val city: String, val country: String, val cc: String, val at: Long
)

/**
 * Find a Match (matchPlaces/{uid}). The person chooses to turn it on (18 or older), and only the
 * city and country are stored. Other people search by city; the Owner sees the whole list.
 * Turning it off deletes the document.
 */
class CloudMatchService(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun ref(uid: String) = db.collection("matchPlaces").document(uid)

    private fun com.google.firebase.firestore.DocumentSnapshot.toPlace() = MatchPlace(
        id, getString("name").orEmpty(), getString("city").orEmpty(), getString("country").orEmpty(),
        getString("cc").orEmpty(), getTimestamp("at")?.toDate()?.time ?: 0L
    )

    fun observeMine(uid: String): Flow<Live<MatchPlace?>> = ref(uid).live { d -> if (d.exists()) d.toPlace() else MatchPlace("", "", "", "", "", 0L) }

    /** Saves (or refreshes) the city of [uid]. [adult] must be true: the person said they are 18 or older. */
    suspend fun save(uid: String, name: String, city: String, country: String, cc: String): Result<Unit> = cloudCall {
        require(city.isNotBlank()) { "The city could not be found" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            ref(uid).set(
                mapOf(
                    "name" to name.take(40), "city" to city.take(60), "ck" to city.trim().lowercase().take(60),
                    "country" to country.take(60), "cc" to cc.take(2).uppercase(), "adult" to true,
                    "at" to FieldValue.serverTimestamp()
                )
            ).await()
            Unit
        }
    }

    /** Turns it off and removes the stored city. */
    suspend fun delete(uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { ref(uid).delete().await(); Unit }
    }

    /** People who are in [city] and turned Find a Match on. */
    suspend fun search(city: String): Result<List<MatchPlace>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            db.collection("matchPlaces").whereEqualTo("ck", city.trim().lowercase()).limit(60)
                .get().await().documents.map { it.toPlace() }.sortedByDescending { it.at }
        }
    }

    /** Owner: everybody who turned it on, newest first. */
    suspend fun all(limit: Long): Result<List<MatchPlace>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            db.collection("matchPlaces").orderBy("at", Query.Direction.DESCENDING).limit(limit)
                .get().await().documents.map { it.toPlace() }
        }
    }
}
