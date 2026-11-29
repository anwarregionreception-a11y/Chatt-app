package com.example.data.remote

import com.example.data.local.AppConstants
import com.example.domain.AuthorityEngine
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import java.util.Date
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeout

/** A supervisor of a group and what the group owner lets them do. */
data class Supervisor(
    val uid: String,
    val name: String,
    val kick: Boolean,
    val black: Boolean,
    val white: Boolean
)

data class BlackEntry(val uid: String, val name: String, val until: Long)

/** [kicks] counts kicks by supervisors; the third one moves the user to the blacklist. */
data class WhiteEntry(val uid: String, val name: String, val kicks: Long)

/**
 * Supervisors, kicks, blacklist and whitelist of a group (see firestore.rules):
 *   groups/{id}/supervisors/{uid}   -> name, kick, black, white
 *   groups/{id}/blacklist/{uid}     -> cannot enter until the date (15 days)
 *   groups/{id}/whitelist/{uid}     -> may come back after a kick
 *   groups/{id}/removed/{uid}       -> kicked; may join again after an hour
 */
class CloudModerationService {
    private val db = FirebaseFirestore.getInstance()

    private fun group(id: String) = db.collection("groups").document(id)
    private fun inGroup(groupId: String, list: String, uid: String) =
        group(groupId).collection(list).document(uid)

    // --- Supervisors ---

    fun observeSupervisors(groupId: String): Flow<Live<List<Supervisor>>> =
        group(groupId).collection("supervisors").live { snapshot ->
            snapshot.documents.map { doc ->
                Supervisor(
                    doc.id,
                    doc.getString("name").orEmpty(),
                    doc.getBoolean("kick") ?: false,
                    doc.getBoolean("black") ?: false,
                    doc.getBoolean("white") ?: false
                )
            }.sortedBy { it.name.lowercase() }
        }

    /** Appoints a supervisor, or changes their permissions. Group owner only. */
    suspend fun saveSupervisor(groupId: String, supervisor: Supervisor): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            if (FirebaseAuth.getInstance().currentUser?.uid != AppConstants.OWNER_UID) {
                check(AuthorityEngine.canBeSupervisor(levelOf(supervisor.uid))) {
                    "A supervisor needs Authority Level 2"
                }
            }
            // The name must be the one the member joined with
            val member = inGroup(groupId, "members", supervisor.uid).get().await()
            check(member.exists()) { "Yeh user group ka member nahi hai" }
            inGroup(groupId, "supervisors", supervisor.uid).set(
                mapOf(
                    "name" to (member.getString("name") ?: supervisor.name).take(50),
                    "kick" to supervisor.kick,
                    "black" to supervisor.black,
                    "white" to supervisor.white
                )
            ).await()
            Unit
        }
    }

    suspend fun demote(groupId: String, uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            inGroup(groupId, "supervisors", uid).delete().await()
            Unit
        }
    }

    // --- Lists ---

    fun observeBlacklist(groupId: String): Flow<Live<List<BlackEntry>>> =
        group(groupId).collection("blacklist").live { snapshot ->
            snapshot.documents.map {
                BlackEntry(it.id, it.getString("name").orEmpty(), it.timeOf("until"))
            }.sortedBy { it.name.lowercase() }
        }

    fun observeWhitelist(groupId: String): Flow<Live<List<WhiteEntry>>> =
        group(groupId).collection("whitelist").live { snapshot ->
            snapshot.documents.map {
                WhiteEntry(it.id, it.getString("name").orEmpty(), it.getLong("kicks") ?: 0L)
            }.sortedBy { it.name.lowercase() }
        }

    /** When the user's own blacklisting ends, or 0. */
    fun observeOwnBlacklist(groupId: String, uid: String): Flow<Live<Long>> =
        inGroup(groupId, "blacklist", uid).live { it.timeOf("until") }

    /** When a kicked user may join again, or 0. */
    fun observeOwnRemoval(groupId: String, uid: String): Flow<Live<Long>> =
        inGroup(groupId, "removed", uid).live { it.timeOf("until") }

    fun observeOwnWhitelist(groupId: String, uid: String): Flow<Live<Boolean>> =
        inGroup(groupId, "whitelist", uid).live { it.exists() }

    // --- Actions ---

    /**
     * Removes a member. [asOwner] is true for the group owner and the app Owner, whose kicks
     * are not counted against whitelisted users. Returns a message saying what happened.
     */
    suspend fun kick(
        groupId: String,
        targetUid: String,
        targetName: String,
        byUid: String,
        asOwner: Boolean
    ): Result<String> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val member = inGroup(groupId, "members", targetUid)
            check(member.get(Source.SERVER).await().exists()) { "Yeh user group mein nahi hai" }
            val white = inGroup(groupId, "whitelist", targetUid).get(Source.SERVER).await()
            val kicks = (white.getLong("kicks") ?: 0L) + 1L
            val batch = db.batch()
            batch.delete(member)
            batch.update(group(groupId), counter(targetUid))
            if (asOwner) batch.delete(inGroup(groupId, "supervisors", targetUid))
            val message = when {
                !white.exists() -> {
                    batch.set(
                        inGroup(groupId, "removed", targetUid),
                        mapOf("until" to after(REJOIN_WAIT_MS), "by" to byUid)
                    )
                    "$targetName kick ho gaya. 1 ghante tak dobara join nahi kar sakta."
                }
                asOwner -> "$targetName kick ho gaya. Whitelist mein hai, dobara aa sakta hai."
                kicks >= MAX_WHITE_KICKS -> {
                    checkMayBlacklist(targetUid, asOwner)
                    batch.delete(white.reference)
                    batch.set(inGroup(groupId, "blacklist", targetUid), blackData(targetName, byUid))
                    "$targetName 3 dafa kick hua: ab 15 din ke liye blacklist mein hai."
                }
                else -> {
                    batch.update(white.reference, "kicks", kicks)
                    "$targetName kick hua ($kicks/3). Whitelist mein hai, dobara aa sakta hai."
                }
            }
            batch.commit().await()
            message
        }
    }

    /** Keeps a user out of the group for 15 days and removes them from it. */
    suspend fun blacklist(
        groupId: String,
        targetUid: String,
        targetName: String,
        byUid: String,
        asOwner: Boolean
    ): Result<String> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            checkMayBlacklist(targetUid, asOwner)
            val white = inGroup(groupId, "whitelist", targetUid).get(Source.SERVER).await()
            check(asOwner || !white.exists()) {
                "Yeh user whitelist mein hai. Pehle whitelist se hatayen."
            }
            val member = inGroup(groupId, "members", targetUid)
            val isMember = member.get(Source.SERVER).await().exists()
            val batch = db.batch()
            batch.set(inGroup(groupId, "blacklist", targetUid), blackData(targetName, byUid))
            if (white.exists()) batch.delete(white.reference)
            if (isMember) {
                batch.delete(member)
                batch.update(group(groupId), counter(targetUid))
                if (asOwner) {
                    batch.delete(inGroup(groupId, "supervisors", targetUid))
                }
            }
            batch.commit().await()
            "$targetName 15 din ke liye blacklist ho gaya"
        }
    }

    suspend fun removeFromBlacklist(groupId: String, uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            inGroup(groupId, "blacklist", uid).delete().await()
            Unit
        }
    }

    /** Permanent until removed. Also lifts a blacklisting or a recent kick. */
    suspend fun whitelist(
        groupId: String,
        targetUid: String,
        targetName: String,
        byUid: String,
        mayUnblock: Boolean
    ): Result<String> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val white = inGroup(groupId, "whitelist", targetUid)
            check(!white.get(Source.SERVER).await().exists()) { "Yeh pehle se whitelist mein hai" }
            val black = inGroup(groupId, "blacklist", targetUid)
            val removed = inGroup(groupId, "removed", targetUid)
            val blackDoc = black.get(Source.SERVER).await()
            val blocked = blackDoc.timeOf("until") > System.currentTimeMillis()
            check(mayUnblock || !blocked) { "Yeh blacklist mein hai. Pehle blacklist se hatana hoga." }
            val isRemoved = removed.get(Source.SERVER).await().exists()
            val batch = db.batch()
            batch.set(
                white,
                mapOf(
                    "name" to targetName.take(50),
                    "kicks" to 0L,
                    "by" to byUid,
                    "at" to FieldValue.serverTimestamp()
                )
            )
            if (blackDoc.exists() && mayUnblock) batch.delete(black)
            if (isRemoved) batch.delete(removed)
            batch.commit().await()
            "$targetName whitelist mein add ho gaya"
        }
    }

    suspend fun removeFromWhitelist(groupId: String, uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            inGroup(groupId, "whitelist", uid).delete().await()
            Unit
        }
    }

    /** The level shown on the user's public card. */
    private suspend fun levelOf(uid: String): Int = AuthorityEngine.getLevel(
        db.collection("users").document(uid).get(Source.SERVER).await().getLong("authorityCoins") ?: 0L
    )

    private suspend fun checkMayBlacklist(targetUid: String, asOwner: Boolean) {
        check(asOwner || !AuthorityEngine.onlyOwnerCanBlacklist(levelOf(targetUid))) {
            "Only the group owner can blacklist a Level 15 or higher user"
        }
    }

    private fun counter(uid: String) =
        mapOf("memberCount" to FieldValue.increment(-1), "lastMember" to uid)

    private fun blackData(name: String, byUid: String) = mapOf(
        "name" to name.take(50),
        "until" to after(BLACKLIST_MS),
        "by" to byUid,
        "at" to FieldValue.serverTimestamp()
    )

    private fun after(duration: Long) = Timestamp(Date(System.currentTimeMillis() + duration))

    companion object {
        const val BLACKLIST_MS = 15L * 24L * 60L * 60L * 1000L
        const val REJOIN_WAIT_MS = 60L * 60L * 1000L
        private const val MAX_WHITE_KICKS = 3L
    }
}
