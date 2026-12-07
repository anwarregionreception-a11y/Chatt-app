package com.example.data.remote

import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** Up to [SLOTS] pictures of a person, and which one is the profile picture. */
class ProfilePics(val pics: List<ByteArray?>, val favourite: Int, val privacy: String = "public") {
    val profile: ByteArray? get() = pics.getOrNull(favourite) ?: pics.firstOrNull { it != null }
}

data class VerifyRequest(val uid: String, val name: String, val userId: String, val note: String)

/**
 * Info pictures (max 5, stored as small pictures in profilePics/{uid}), the Verified badge
 * (verified/{uid}, written by the Owner only) and applications for it (verifyRequests/{uid}).
 */
class CloudProfileMediaService(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    companion object {
        const val SLOTS = 5
    }

    private fun pics(uid: String) = db.collection("profilePics").document(uid)

    fun observePics(uid: String): Flow<Live<ProfilePics>> = pics(uid).live { d ->
        ProfilePics(
            List(SLOTS) { d.getBlob("p$it")?.toBytes() },
            (d.getLong("fav") ?: 0L).toInt().coerceIn(0, SLOTS - 1),
            d.getString("privacy") ?: "public"
        )
    }

    suspend fun savePic(uid: String, slot: Int, bytes: ByteArray, makeProfile: Boolean): Result<Unit> =
        cloudCall {
            require(slot in 0 until SLOTS) { "Choose one of the $SLOTS places" }
            require(bytes.size <= 200_000) { "The picture is too large" }
            withTimeout(CLOUD_TIMEOUT_MS * 3) {
                val data = mutableMapOf<String, Any>("p$slot" to Blob.fromBytes(bytes))
                if (makeProfile) data["fav"] = slot.toLong()
                pics(uid).set(data, SetOptions.merge()).await()
                Unit
            }
        }

    /** Who sees the pictures: "me", "friends" or "public". */
    suspend fun setPrivacy(uid: String, privacy: String): Result<Unit> = cloudCall {
        require(privacy in listOf("me", "friends", "public")) { "Choose who can see" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            pics(uid).set(mapOf("privacy" to privacy), SetOptions.merge()).await()
            Unit
        }
    }

    suspend fun removePic(uid: String, slot: Int): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            pics(uid).update("p$slot", FieldValue.delete()).await()
            Unit
        }
    }

    suspend fun setProfile(uid: String, slot: Int): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            pics(uid).set(mapOf("fav" to slot.toLong()), SetOptions.merge()).await()
            Unit
        }
    }

    // --- Verified badge ---

    fun observeVerified(uid: String): Flow<Live<Boolean>> =
        db.collection("verified").document(uid).live { d -> d.exists() }

    /** Owner only. */
    suspend fun setVerified(uid: String, on: Boolean): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val ref = db.collection("verified").document(uid)
            if (on) ref.set(mapOf("at" to FieldValue.serverTimestamp())).await() else ref.delete().await()
            if (on) db.collection("verifyRequests").document(uid).delete().await()
            Unit
        }
    }

    suspend fun requestVerification(uid: String, name: String, userId: String, note: String): Result<Unit> =
        cloudCall {
            withTimeout(CLOUD_TIMEOUT_MS) {
                db.collection("verifyRequests").document(uid).set(
                    mapOf(
                        "heading" to "Verification",
                        "name" to name.take(50),
                        "userId" to userId.take(20),
                        "note" to note.trim().take(500),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Unit
            }
        }

    fun observeRequests(): Flow<Live<List<VerifyRequest>>> =
        db.collection("verifyRequests").limit(100).live { s ->
            s.documents.map {
                VerifyRequest(
                    it.id, it.getString("name").orEmpty(), it.getString("userId").orEmpty(),
                    it.getString("note").orEmpty()
                )
            }
        }

    suspend fun dismissRequest(uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("verifyRequests").document(uid).delete().await()
            Unit
        }
    }
}
