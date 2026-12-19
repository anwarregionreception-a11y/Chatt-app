package com.example.data.remote

import com.example.domain.UserNames
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withTimeout

data class UserIdRecord(val uid: String, val loginEmail: String?)

/** [cents] are hundredths of a coin (0 to 99) that come from the Crazy Knife game. */
data class Wallet(val coins: Long, val authority: Long, val cents: Long = 0L)

/** Everything the user controls about their profile. Only the user can read it. */
data class PrivateSettings(
    val name: String,
    val country: String = "",
    val mobile: String = "",
    val contactEmail: String = "",
    val showMobile: Boolean = false,
    val showEmail: Boolean = false,
    val showCoins: Boolean = true,
    val allowRequests: Boolean = true,
    val bio: String = "",
    /** "male", "female" or "" when not told. */
    val gender: String = ""
)

/** The profile other users see. Hidden values are simply not stored in it. */
data class UserCard(
    val uid: String,
    val name: String,
    val userId: String,
    val country: String,
    val mobile: String?,
    val email: String?,
    val coins: Long?,
    val authority: Long,
    val createdAt: Long,
    val bio: String,
    val gender: String
)

data class Activity(val groupId: String, val groupName: String, val at: Long)

/**
 * Accounts, User IDs, wallets and profiles.
 *
 * Firestore layout (see firestore.rules):
 *   userids/{id}     -> uid, optional loginEmail
 *   owned/{uid}      -> the User ID of an account
 *   private/{uid}    -> settings
 *   wallets/{uid}    -> coins and authority
 *   users/{uid}      -> public profile
 *   activity/{uid}   -> public group the user is in now
 */
class CloudAccountService {
    private val db = FirebaseFirestore.getInstance()
    private val users = db.collection("users")

    private fun wallet(uid: String) = db.collection("wallets").document(uid)

    // --- User IDs ---

    private val idCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** The User ID (the username) of an account, read once and remembered. "" when it is not known. */
    suspend fun userIdOf(uid: String): String {
        idCache[uid]?.let { return it }
        val found = try {
            withTimeout(CLOUD_TIMEOUT_MS) { users.document(uid).get().await().getString("userId").orEmpty() }
        } catch (e: Exception) { "" }
        if (found.isNotBlank()) idCache[uid] = found
        return found
    }

    suspend fun findUserId(id: String): Result<UserIdRecord?> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val doc = db.collection("userids").document(id.lowercase()).get().await()
            val uid = doc.getString("uid")
            if (uid == null) null else UserIdRecord(uid, doc.getString("loginEmail"))
        }
    }

    /** Whether this account already has a Username (Google accounts get theirs right after the first sign-in). */
    suspend fun hasUserId(uid: String): Result<Boolean> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { db.collection("owned").document(uid).get().await().exists() }
    }

    suspend fun claimUserId(uid: String, id: String, loginEmail: String?): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val target = db.collection("userids").document(id.lowercase())
            if (target.get().await().exists()) error("User ID already taken")
            val record = mutableMapOf<String, Any>("uid" to uid)
            if (loginEmail != null) record["loginEmail"] = loginEmail
            db.runBatch { batch ->
                batch.set(target, record)
                batch.set(db.collection("owned").document(uid), mapOf("userId" to id))
            }.await()
            // The public counter on the login screen. It must never stop a registration.
            runCatching {
                db.runBatch { batch ->
                    batch.set(db.collection("statsCounted").document(uid), mapOf("at" to FieldValue.serverTimestamp()))
                    batch.set(
                        db.collection("stats").document("users"),
                        mapOf("count" to FieldValue.increment(1L)),
                        com.google.firebase.firestore.SetOptions.merge()
                    )
                }.await()
            }
            Unit
        }
    }

    /** The number of registered users, shown on the login screen. */
    fun observeUserCount(): Flow<Live<Long>> =
        db.collection("stats").document("users").live { it.getLong("count") ?: 0L }

    /** Owner only: counts the accounts again and fixes the public counter. */
    suspend fun recountUsers(): Result<Long> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val total = db.collection("owned").count()
                .get(com.google.firebase.firestore.AggregateSource.SERVER).await().count
            db.collection("stats").document("users").set(mapOf("count" to total)).await()
            total
        }
    }

    /** A null [loginEmail] turns off "login with User ID" for an email account. */
    suspend fun setLoginEmail(uid: String, id: String, loginEmail: String?): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val record = mutableMapOf<String, Any>("uid" to uid)
            if (loginEmail != null) record["loginEmail"] = loginEmail
            db.collection("userids").document(id).set(record).await()
            Unit
        }
    }

    fun observeUserIdRecord(id: String): Flow<Live<UserIdRecord>> =
        db.collection("userids").document(id).live {
            UserIdRecord(it.getString("uid").orEmpty(), it.getString("loginEmail"))
        }

    /** Emits the User ID of the account, or "" when none has been chosen. */
    fun observeOwnUserId(uid: String): Flow<Live<String>> = callbackFlow {
        val document = db.collection("owned").document(uid)
        val registration = document.addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
            if (error != null) {
                trySend(Live<String>(error = readableCloudError(error)))
            } else if (doc != null && (doc.exists() || !doc.metadata.isFromCache)) {
                // An empty cache must not be mistaken for "no User ID".
                trySend(Live(doc.getString("userId").orEmpty()))
            }
        }
        awaitClose { registration.remove() }
    }

    // --- Settings ---

    /** Creates the settings on first use, taking over values from an older public profile. */
    suspend fun ensureSettings(uid: String, name: String, email: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val document = db.collection("private").document(uid)
            if (!document.get().await().exists()) {
                val old = users.document(uid).get().await()
                val settings = PrivateSettings(
                    name = old.getString("name") ?: name,
                    contactEmail = email,
                    showCoins = old.getBoolean("showCoins") ?: true
                )
                document.set(settings.toMap()).await()
            }
            Unit
        }
    }

    fun observeSettings(uid: String): Flow<Live<PrivateSettings>> = callbackFlow {
        val registration = db.collection("private").document(uid).addSnapshotListener { doc, error ->
            if (error != null) {
                trySend(Live<PrivateSettings>(error = readableCloudError(error)))
            } else if (doc != null) {
                val name = doc.getString("name")
                if (name != null) {
                    trySend(
                        Live(
                            PrivateSettings(
                                name = name,
                                country = doc.getString("country").orEmpty(),
                                mobile = doc.getString("mobile").orEmpty(),
                                contactEmail = doc.getString("contactEmail").orEmpty(),
                                showMobile = doc.getBoolean("showMobile") ?: false,
                                showEmail = doc.getBoolean("showEmail") ?: false,
                                showCoins = doc.getBoolean("showCoins") ?: true,
                                allowRequests = doc.getBoolean("allowRequests") ?: true,
                                bio = doc.getString("bio").orEmpty(),
                                gender = doc.getString("gender").orEmpty()
                            )
                        )
                    )
                }
            }
        }
        awaitClose { registration.remove() }
    }

    suspend fun saveSettings(uid: String, settings: PrivateSettings): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("private").document(uid).set(settings.toMap()).await()
            Unit
        }
    }

    /**
     * The person who invited a new user gets 1 coin, once per new account (referrals/{newUid} can
     * only be created once; firestore.rules checks the coin in the same write). Wrong ids are ignored.
     */
    suspend fun claimReferral(uid: String, referrerUserId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val key = referrerUserId.trim().lowercase()
            val referrer = db.collection("userids").document(key).get().await().getString("uid")
                ?: error("Referral User ID not found")
            check(referrer != uid) { "You cannot refer yourself" }
            db.runBatch { batch ->
                batch.set(
                    db.collection("referrals").document(uid),
                    mapOf("referrer" to referrer, "at" to FieldValue.serverTimestamp())
                )
                batch.update(wallet(referrer), "coins", FieldValue.increment(1L))
            }.await()
            Unit
        }
    }

    /** Saved once at registration; the profile lets the person change it later. */
    suspend fun setGender(uid: String, gender: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val document = db.collection("private").document(uid)
            // The profile record is created by the session start; wait for it
            var tries = 0
            while (!document.get().await().exists() && tries < 10) {
                kotlinx.coroutines.delay(500L)
                tries++
            }
            document.update("gender", gender).await()
            Unit
        }
    }

    private fun PrivateSettings.toMap(): Map<String, Any> = mapOf(
        "name" to name.take(50),
        "country" to country,
        "mobile" to mobile.take(20),
        "contactEmail" to contactEmail.take(100),
        "showMobile" to showMobile,
        "showEmail" to showEmail,
        "showCoins" to showCoins,
        "allowRequests" to allowRequests,
        "bio" to bio.take(150),
        "gender" to gender
    )

    /** Changes the info name. It is free and can be done any number of times. */
    suspend fun changeName(uid: String, newName: String): Result<Unit> = cloudCall {
        val clean = newName.trim()
        UserNames.problem(clean)?.let { error(it) }
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val userRef = db.collection("users").document(uid)
            val privateRef = db.collection("private").document(uid)
            db.runBatch { batch ->
                batch.update(privateRef, "name", clean)
                batch.update(
                    userRef,
                    mapOf(
                        "name" to clean,
                        "nameLower" to clean.lowercase(),
                        "keywords" to searchKeywords(clean)
                    )
                )
            }.await()
            Unit
        }
    }

    /**
     * Changes the Username (User ID). It costs 1 coin, taken in the same batch. The old key is
     * released, the new lowercase key is claimed, and firestore.rules checks all of it together.
     */
    suspend fun changeUserId(uid: String, newId: String): Result<Unit> = cloudCall {
        val display = newId.trim()
        com.example.domain.UserIds.changeProblem(display)?.let { error(it) }
        val key = display.lowercase()
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val ownedDoc = db.collection("owned").document(uid).get().await()
            val oldDisplay = ownedDoc.getString("userId").orEmpty()
            check(oldDisplay.isNotEmpty()) { "Choose a User ID first" }
            val oldKey = oldDisplay.lowercase()
            check(oldDisplay != display) { "This is already your Username" }
            check(oldKey != key) { "Changing only capital/small letters is not allowed. Choose a new Username" }
            val target = db.collection("userids").document(key)
            check(!target.get().await().exists()) { "This Username is already taken" }
            val walletRef = wallet(uid)
            val coins = walletRef.get().await().getLong("coins") ?: 0L
            check(coins >= 1L) { "Changing your Username needs 1 coin" }
            val oldRef = db.collection("userids").document(oldKey)
            val old = oldRef.get().await()
            val authEmail = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email
            val record = mutableMapOf<String, Any>("uid" to uid)
            val oldLogin = old.getString("loginEmail")
            if (oldLogin != null) {
                record["loginEmail"] = oldLogin
            } else if (authEmail != null && com.example.domain.UserIds.isSynthetic(authEmail)) {
                record["loginEmail"] = authEmail
            }
            db.runBatch { batch ->
                batch.set(target, record)
                batch.delete(oldRef)
                batch.set(db.collection("owned").document(uid), mapOf("userId" to display))
                batch.set(
                    db.collection("userIdChanges").document(uid),
                    mapOf("userId" to display, "at" to FieldValue.serverTimestamp())
                )
                batch.update(walletRef, "coins", FieldValue.increment(-1L))
            }.await()
            idCache.remove(uid)
            Unit
        }
    }

    // --- Wallet ---

    suspend fun ensureWallet(uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            if (!wallet(uid).get().await().exists()) {
                wallet(uid).set(mapOf("coins" to 50L, "authority" to 1L)).await()
            }
            Unit
        }
    }

    /** Only server-confirmed balances are emitted. */
    fun observeWallet(uid: String): Flow<Live<Wallet>> = callbackFlow {
        val registration = wallet(uid).addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
            if (error != null) {
                trySend(Live<Wallet>(error = readableCloudError(error)))
            } else if (doc != null && doc.exists() &&
                !doc.metadata.isFromCache && !doc.metadata.hasPendingWrites()
            ) {
                trySend(
                    Live(
                        Wallet(
                            doc.getLong("coins") ?: 0L, doc.getLong("authority") ?: 0L,
                            doc.getLong("cents") ?: 0L
                        )
                    )
                )
            }
        }
        awaitClose { registration.remove() }
    }

    suspend fun investAuthority(uid: String, amount: Long): Result<Unit> = cloudCall {
        require(amount > 0) { "Enter the number of coins" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.runTransaction { transaction ->
                val doc = transaction.get(wallet(uid))
                val coins = doc.getLong("coins") ?: 0L
                if (coins >= amount) {
                    transaction.update(
                        wallet(uid),
                        mapOf(
                            "coins" to coins - amount,
                            "authority" to (doc.getLong("authority") ?: 0L) + amount
                        )
                    )
                }
                coins >= amount
            }.await().also { enough -> check(enough) { "Not enough coins" } }
            Unit
        }
    }

    suspend fun claimAdReward(uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val last = wallet(uid).get().await().getTimestamp("lastAdAt")?.toDate()?.time
            if (last != null) {
                val wait = last + AD_COOLDOWN_MS - System.currentTimeMillis()
                check(wait <= 0) { "Next ad reward in ${wait / 60_000 + 1} minutes" }
            }
            wallet(uid).update(
                mapOf("coins" to FieldValue.increment(1), "lastAdAt" to FieldValue.serverTimestamp())
            ).await()
            Unit
        }
    }

    /** Owner only. */
    suspend fun setWallet(uid: String, coins: Long, authority: Long): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            // Merged, so the hundredths from the knife game are kept
            wallet(uid).set(mapOf("coins" to coins, "authority" to authority), SetOptions.merge()).await()
            Unit
        }
    }

    // --- Public profiles ---

    /** Writes the public profile. Writes only when something changed. */
    suspend fun publishCard(
        uid: String,
        loginEmail: String?,
        settings: PrivateSettings,
        wallet: Wallet,
        userId: String,
        registeredAt: Long,
        keywords: List<String>
    ): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val document = users.document(uid)
            val current = document.get().await()
            val name = settings.name.take(50).ifBlank { "User" }
            val data = mutableMapOf<String, Any>(
                "name" to name,
                "nameLower" to name.lowercase().take(50),
                "keywords" to keywords,
                "userId" to userId,
                "country" to settings.country,
                "showCoins" to settings.showCoins,
                "allowRequests" to settings.allowRequests,
                "authorityCoins" to wallet.authority,
                "createdAt" to registeredAt
            )
            if (settings.showCoins) data["coins"] = wallet.coins
            // Left out while empty, so that profiles without them keep working
            if (settings.bio.isNotBlank()) data["bio"] = settings.bio.trim().take(150)
            if (settings.gender.isNotBlank()) data["gender"] = settings.gender
            if (settings.showMobile && settings.mobile.isNotBlank()) data["mobile"] = settings.mobile.take(20)
            if (settings.showEmail && settings.contactEmail.isNotBlank()) {
                data["email"] = settings.contactEmail.take(100)
            }
            if (current.data != data) {
                val batch = db.batch()
                batch.set(document, data)
                if (!current.exists() && loginEmail != null) {
                    batch.set(
                        db.collection("emails").document(loginEmail.lowercase()),
                        mapOf("uid" to uid)
                    )
                }
                batch.commit().await()
            }
            Unit
        }
    }

    fun observeCard(uid: String): Flow<Live<UserCard>> = callbackFlow {
        val registration = users.document(uid).addSnapshotListener { doc, error ->
            if (error != null) {
                trySend(Live<UserCard>(error = readableCloudError(error)))
            } else if (doc != null) {
                val card = doc.toCard()
                if (card != null) trySend(Live(card))
                else if (!doc.metadata.isFromCache) trySend(Live<UserCard>(error = "Profile not found"))
            }
        }
        awaitClose { registration.remove() }
    }

    suspend fun loadCard(uid: String): Result<UserCard> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            users.document(uid).get().await().toCard() ?: error("Profile not found")
        }
    }

    /** All users, or the users of one country. */
    suspend fun listUsers(country: String, limit: Long): Result<List<UserCard>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            // Sorting a filtered list on the server would need an extra index, so it is done here.
            val query = if (country.isBlank()) users.orderBy("nameLower")
            else users.whereEqualTo("country", country)
            query.limit(limit).get().await().documents
                .mapNotNull { it.toCard() }
                .sortedBy { it.name.lowercase() }
        }
    }

    suspend fun countUsers(country: String): Result<Long> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val query: Query = if (country.isBlank()) users else users.whereEqualTo("country", country)
            query.count().get(AggregateSource.SERVER).await().count
        }
    }

    suspend fun topAuthority(): Result<List<UserCard>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            users.orderBy("authorityCoins", Query.Direction.DESCENDING).limit(10)
                .get().await().documents.mapNotNull { it.toCard() }
        }
    }

    /** The place by authority in the whole app, 1 for the most. Equal amounts share a place. */
    suspend fun authorityRank(authority: Long): Result<Long> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            users.whereGreaterThan("authorityCoins", authority)
                .count().get(AggregateSource.SERVER).await().count + 1
        }
    }

    private fun DocumentSnapshot.toCard(): UserCard? {
        val name = getString("name") ?: return null
        return UserCard(
            uid = id,
            name = name,
            userId = getString("userId").orEmpty(),
            country = getString("country").orEmpty(),
            mobile = getString("mobile"),
            email = getString("email"),
            coins = if (getBoolean("showCoins") == true) getLong("coins") else null,
            authority = getLong("authorityCoins") ?: 0L,
            createdAt = getLong("createdAt") ?: 0L,
            bio = getString("bio").orEmpty(),
            gender = getString("gender").orEmpty()
        )
    }

    // --- Current group ---

    suspend fun setActivity(uid: String, groupId: String, groupName: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("activity").document(uid).set(
                mapOf("groupId" to groupId, "groupName" to groupName, "at" to FieldValue.serverTimestamp())
            ).await()
            Unit
        }
    }

    fun clearActivity(uid: String) {
        db.collection("activity").document(uid).delete()
    }

    fun observeActivity(uid: String): Flow<Live<Activity>> =
        db.collection("activity").document(uid).live { doc ->
            Activity(
                doc.getString("groupId").orEmpty(),
                doc.getString("groupName").orEmpty(),
                doc.timeOf("at")
            )
        }

    companion object {
        const val AD_COOLDOWN_MS = 60L * 60L * 1000L
        const val ACTIVITY_WINDOW_MS = 11L * 60L * 1000L
    }
}
