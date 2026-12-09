package com.example.data.remote

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.Date
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** A donor: what they gave in US dollars and whether the VIP title is running. */
data class Donor(
    val uid: String,
    val name: String,
    val userId: String,
    val usd: Double,
    val vipUntil: Long,
    val permanent: Boolean
) {
    fun isVip(now: Long = System.currentTimeMillis()): Boolean = permanent || vipUntil > now
}

data class VipApplication(
    val uid: String,
    val name: String,
    val userId: String,
    val country: String,
    val amount: String,
    val methods: String,
    val createdAt: Long
)

/** Who holds the VIP title right now, for badges, rings and the stage. */
object VipDirectory {
    val active = MutableStateFlow<Set<String>>(emptySet())
    fun isVip(uid: String?): Boolean = uid != null && uid in active.value
}

/** Donations, the VIP title and VIP applications (see firestore.rules: donors, vipApplications). */
class CloudDonationService {
    private val db = FirebaseFirestore.getInstance()

    private suspend fun <T> timed(block: suspend () -> T): Result<T> =
        cloudCall { withTimeout(CLOUD_TIMEOUT_MS) { block() } }

    private fun DocumentSnapshot.toDonor() = Donor(
        uid = id,
        name = getString("name").orEmpty(),
        userId = getString("userId").orEmpty(),
        usd = getDouble("usd") ?: 0.0,
        vipUntil = getTimestamp("vipUntil")?.toDate()?.time ?: 0L,
        permanent = getBoolean("permanent") == true
    )

    /** Everyone who donated, the highest first. */
    fun observeDonors(): Flow<Live<List<Donor>>> =
        db.collection("donors").live { snap ->
            snap.documents.map { it.toDonor() }.sortedByDescending { it.usd }
        }

    fun observeDonor(uid: String): Flow<Live<Donor?>> =
        db.collection("donors").document(uid).live { if (it.exists()) it.toDonor() else null }

    /** Owner only: sets what a donor gave in total. Reaching 1 million makes the title permanent. */
    suspend fun setDonation(uid: String, name: String, userId: String, usd: Double): Result<Unit> = timed {
        require(usd >= 0.0 && usd <= 1_000_000_000.0) { "Enter an amount in dollars" }
        val data = mutableMapOf<String, Any>(
            "name" to name.take(50), "userId" to userId.take(20),
            "usd" to usd, "updatedAt" to FieldValue.serverTimestamp()
        )
        if (usd >= PERMANENT_USD) data["permanent"] = true
        db.collection("donors").document(uid).set(data, SetOptions.merge()).await()
        Unit
    }

    /** Owner only: VIP for one week from now. */
    suspend fun giveWeek(uid: String, name: String, userId: String): Result<Unit> = timed {
        db.collection("donors").document(uid).set(
            mapOf(
                "name" to name.take(50), "userId" to userId.take(20),
                "vipUntil" to Timestamp(Date(System.currentTimeMillis() + WEEK_MS)),
                "permanent" to false, "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
        Unit
    }

    suspend fun makePermanent(uid: String, name: String, userId: String): Result<Unit> = timed {
        db.collection("donors").document(uid).set(
            mapOf(
                "name" to name.take(50), "userId" to userId.take(20),
                "permanent" to true, "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
        Unit
    }

    suspend fun takeVip(uid: String): Result<Unit> = timed {
        db.collection("donors").document(uid).set(
            mapOf(
                "vipUntil" to Timestamp(Date(0L)), "permanent" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
        Unit
    }

    suspend fun removeDonor(uid: String): Result<Unit> = timed {
        db.collection("donors").document(uid).delete().await()
        Unit
    }

    // --- Applications ---

    suspend fun apply(
        uid: String, name: String, userId: String, country: String, amount: String, methods: String
    ): Result<Unit> = timed {
        db.collection("vipApplications").document(uid).set(
            mapOf(
                "name" to name.trim().take(60), "userId" to userId.take(20),
                "country" to country.trim().take(60), "amount" to amount.trim().take(40),
                "methods" to methods.trim().take(200), "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }

    fun observeApplications(): Flow<Live<List<VipApplication>>> =
        db.collection("vipApplications").live { snap ->
            snap.documents.map {
                VipApplication(
                    it.id, it.getString("name").orEmpty(), it.getString("userId").orEmpty(),
                    it.getString("country").orEmpty(), it.getString("amount").orEmpty(),
                    it.getString("methods").orEmpty(), it.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                )
            }.sortedByDescending { it.createdAt }
        }

    suspend fun deleteApplication(uid: String): Result<Unit> = timed {
        db.collection("vipApplications").document(uid).delete().await()
        Unit
    }

    companion object {
        const val PERMANENT_USD = 1_000_000.0
        const val WEEK_MS = 7L * 24 * 60 * 60 * 1000
        const val VIP_DETAILS =
            "The VIP title is a thank-you for people who donate to help families in need.\n\n" +
            "Benefits\n" +
            "• A shining gold ring around your Info picture.\n" +
            "• An animated \"VIP appeared in your Group\" announcement whenever you enter a group.\n" +
            "• Automatic Supervisor powers in every group of the app, now and in groups created later, for as long as you hold the title.\n" +
            "• A place on the Donation leaderboard in Rating. The more you donate, the higher you rank.\n\n" +
            "How it works\n" +
            "• You donate through one of the payment methods the Owner accepts and the Owner records your amount in US dollars.\n" +
            "• The title lasts one week. Donating again renews it.\n" +
            "• A total donation of 1,000,000 US dollars makes the title permanent.\n" +
            "• Your donation record is kept by the Owner. The Owner can raise or lower the recorded amount, and give or take the title."
    }
}
