package com.example.data.remote

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.util.Date
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

data class CloudGroup(
    val id: String,
    val name: String,
    val description: String,
    val isPublic: Boolean,
    val ownerUid: String,
    val ownerName: String,
    val memberCount: Long,
    val favoriteCount: Long = 0L,
    /** "simple" (no weather), "snow" or "rain". */
    val weather: String = "simple",
    /** The bought background that is active; empty means the free blank background. */
    val bgId: String = "",
    val bgPid: String = "",
    val bgUntil: Long = 0L,
    /** Coins donated to the group, spent only on its backgrounds. */
    val fund: Long = 0L,
    /** Whether everyone may see who donated. */
    val fundPublic: Boolean = false,
    /** Who sees the list of members online: "public", "supervisor" or "off". */
    val onlineView: String = "public"
)

data class GroupPerson(val uid: String, val name: String, val time: Long)

data class GroupChatMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val text: String,
    val sentAt: Long,
    /** The user a greeting or action is meant for; it is highlighted for them. */
    val toId: String = ""
)

/** Wraps a record that may not exist, so that "missing" differs from "still loading". */
data class Maybe<T>(val value: T?)

/**
 * Online groups.
 *
 * Firestore layout (see firestore.rules):
 *   groups/{id}                    -> name, owner, member count
 *   groups/{id}/members/{uid}
 *   groups/{id}/requests/{uid}     -> join requests of private groups
 *   groups/{id}/messages/{id}
 *   groups/{id}/kicks/{uid}        -> moderator kicks
 */
class CloudGroupService(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private val groups = db.collection("groups")

    private fun group(id: String) = groups.document(id)
    private fun member(groupId: String, uid: String) = group(groupId).collection("members").document(uid)
    private fun request(groupId: String, uid: String) = group(groupId).collection("requests").document(uid)

    fun observeGroups(): Flow<Live<List<CloudGroup>>> =
        groups.orderBy("memberCount", Query.Direction.DESCENDING).limit(LIST_LIMIT)
            .live { snapshot -> snapshot.documents.mapNotNull { it.toGroup() } }

    fun observeGroup(id: String): Flow<Live<Maybe<CloudGroup>>> =
        group(id).live { Maybe(it.toGroup()) }

    suspend fun topGroups(): Result<List<CloudGroup>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            groups.orderBy("memberCount", Query.Direction.DESCENDING).limit(10)
                .get().await().documents.mapNotNull { it.toGroup() }
        }
    }

    fun observeMembership(groupId: String, uid: String): Flow<Live<Maybe<GroupPerson>>> =
        member(groupId, uid).live { Maybe(it.toPerson("joinedAt")) }

    fun observeOwnRequest(groupId: String, uid: String): Flow<Live<Maybe<GroupPerson>>> =
        request(groupId, uid).live { Maybe(it.toPerson("at")) }

    fun observeMembers(groupId: String): Flow<Live<List<GroupPerson>>> =
        group(groupId).collection("members").live { snapshot ->
            snapshot.documents.mapNotNull { it.toPerson("joinedAt") }.sortedBy { it.name.lowercase() }
        }

    fun observeRequests(groupId: String): Flow<Live<List<GroupPerson>>> =
        group(groupId).collection("requests").live { snapshot ->
            snapshot.documents.mapNotNull { it.toPerson("at") }.sortedBy { it.time }
        }

    /** Newest first. With [since] above 0, only messages from that time on. */
    fun observeMessages(groupId: String, since: Long = 0L): Flow<Live<List<GroupChatMessage>>> =
        group(groupId).collection("messages")
            .orderBy("sentAt", Query.Direction.DESCENDING)
            // A bound (not a filter), so that my own message shows before the server confirms it
            .let { if (since > 0L) it.endAt(Timestamp(Date(since))) else it }
            .limit(MESSAGE_LIMIT)
            .live { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val sender = doc.getString("senderId")
                    val text = doc.getString("text")
                    if (sender == null || text == null) null
                    else GroupChatMessage(
                        doc.id, sender, doc.getString("senderName").orEmpty(), text, doc.timeOf("sentAt"),
                        doc.getString("toId").orEmpty()
                    )
                }
            }

    /** The end time of a kick, or 0. */
    fun observeKick(groupId: String, uid: String): Flow<Live<Long>> =
        group(groupId).collection("kicks").document(uid).live { it.timeOf("until") }

    /** Creating a group costs [price] coins; the app Owner passes 0. */
    suspend fun createGroup(
        ownerUid: String,
        name: String,
        description: String,
        isPublic: Boolean,
        price: Long,
        crownId: String = ""
    ): Result<String> = cloudCall {
        val cleanName = name.trim()
        val isOwnerFree = price == 0L
        if (!isOwnerFree) GroupNames.problem(cleanName)?.let { error(it) }
        require(cleanName.isNotBlank()) { "Enter the group name" }
        val charge = if (isOwnerFree) 0L else GroupNames.price(cleanName)
        withTimeout(CLOUD_TIMEOUT_MS) {
            val key = cleanName.lowercase()
            if (!isOwnerFree) {
                check(!db.collection("groupNames").document(key).get().await().exists()) { "A group with this name already exists. Try $cleanName- or ${cleanName}_" }
                val clash = groups.get().await().documents.any { it.getString("name").orEmpty().lowercase() == key }
                check(!clash) { "A group with this name already exists. Try $cleanName- or ${cleanName}_" }
            }
            val myName = userName(ownerUid)
            val wallet = db.collection("wallets").document(ownerUid)
            if (charge > 0) {
                val coins = wallet.get().await().getLong("coins") ?: 0L
                check(coins >= charge) { "A group needs $charge coins" }
            }
            val target = groups.document()
            // The group's free crown: kept for life. Skipped when the person has no avatar record yet
            // or already owns that crown.
            val avatarRef = db.collection("avatars").document(ownerUid)
            val crownRef = avatarRef.collection("crowns").document(crownId.ifBlank { "none" })
            val giveCrown = crownId.isNotBlank() && avatarRef.get().await().exists() &&
                !crownRef.get().await().exists()
            db.runBatch { batch ->
                if (giveCrown) {
                    batch.set(
                        crownRef,
                        mapOf("price" to 0L, "at" to FieldValue.serverTimestamp(), "groupId" to target.id)
                    )
                }
                batch.set(
                    target,
                    mapOf(
                        "name" to cleanName,
                        "description" to description.trim().take(200),
                        "isPublic" to isPublic,
                        "ownerUid" to ownerUid,
                        "ownerName" to myName,
                        "memberCount" to 1L,
                        "lastMember" to ownerUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(member(target.id, ownerUid), memberData(myName))
                if (!isOwnerFree) batch.set(db.collection("groupNames").document(key), mapOf("groupId" to target.id))
                if (charge > 0) {
                    batch.update(
                        wallet,
                        mapOf("coins" to FieldValue.increment(-charge), "lastGroupId" to target.id)
                    )
                }
            }.await()
            if (crownId.isNotBlank() && (giveCrown || crownRef.get().await().exists())) {
                runCatching { avatarRef.update("crown", crownId).await() }
            }
            target.id
        }
    }

    /**
     * The Cannon arena is one ordinary public group with a fixed id. The Owner creates it the
     * first time; everyone else joins it.
     */
    suspend fun ensureArena(uid: String): Result<String> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val id = ARENA_ID
            val exists = runCatching { group(id).get().await().exists() }.getOrDefault(false)
            val mine = runCatching { member(id, uid).get().await().exists() }.getOrDefault(false)
            val name = userName(uid)
            if (!exists) {
                check(uid == com.example.data.local.AppConstants.OWNER_UID) { "The Cannon arena is not open yet" }
                db.runBatch { batch ->
                    batch.set(
                        group(id),
                        mapOf(
                            "name" to "Cannon", "description" to "Shoot barrels together",
                            "isPublic" to true, "ownerUid" to uid, "ownerName" to name,
                            "memberCount" to 1L, "lastMember" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.set(member(id, uid), memberData(name))
                }.await()
            } else if (!mine) {
                db.runBatch { batch ->
                    batch.set(member(id, uid), memberData(name))
                    batch.update(group(id), counter(uid, 1))
                }.await()
            }
            id
        }
    }

    suspend fun join(groupId: String, uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val name = userName(uid)
            db.runBatch { batch ->
                batch.set(member(groupId, uid), memberData(name))
                batch.update(group(groupId), counter(uid, 1))
            }.await()
            Unit
        }
    }

    suspend fun requestToJoin(groupId: String, uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            request(groupId, uid).set(
                mapOf("name" to userName(uid), "at" to FieldValue.serverTimestamp())
            ).await()
            Unit
        }
    }

    suspend fun approve(groupId: String, uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val name = userName(uid)
            db.runBatch { batch ->
                batch.delete(request(groupId, uid))
                batch.set(member(groupId, uid), memberData(name))
                batch.update(group(groupId), counter(uid, 1))
            }.await()
            Unit
        }
    }

    suspend fun reject(groupId: String, uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            request(groupId, uid).delete().await()
            Unit
        }
    }

    /** Leaving a group. Kicks are in [CloudModerationService]. */
    /** After a name change, the member record takes the new name. */
    suspend fun syncMemberName(groupId: String, uid: String, name: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("groups").document(groupId).collection("members").document(uid)
                .update("name", name).await()
            Unit
        }
    }

    suspend fun removeMember(groupId: String, uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.runBatch { batch ->
                batch.delete(member(groupId, uid))
                batch.update(group(groupId), counter(uid, -1))
                batch.delete(group(groupId).collection("supervisors").document(uid))
            }.await()
            Unit
        }
    }

    suspend fun sendMessage(
        groupId: String,
        uid: String,
        senderName: String,
        text: String,
        toId: String = ""
    ): Result<Unit> =
        cloudCall {
            val data = mutableMapOf<String, Any>(
                "senderId" to uid,
                "senderName" to senderName,
                "text" to WordFilter.clean(text),
                "sentAt" to FieldValue.serverTimestamp()
            )
            if (toId.isNotBlank()) data["toId"] = toId
            val write = group(groupId).collection("messages").document().set(data)
            // Without internet the write stays queued, so a timeout is not an error.
            withTimeoutOrNull(CLOUD_TIMEOUT_MS) { write.await() }
            Unit
        }

    suspend fun deleteMessage(groupId: String, messageId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            group(groupId).collection("messages").document(messageId).delete().await()
            Unit
        }
    }

    /** Moderator: removes a user from this group's chat for two hours. */
    suspend fun kick(groupId: String, targetUid: String, byUid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            group(groupId).collection("kicks").document(targetUid).set(
                mapOf(
                    "until" to Timestamp(Date(System.currentTimeMillis() + PENALTY_MS)),
                    "by" to byUid
                )
            ).await()
            Unit
        }
    }

    suspend fun wasKicked(groupId: String, uid: String): Result<Boolean> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            group(groupId).collection("kicks").document(uid).get().await().exists()
        }
    }

    private suspend fun userName(uid: String): String =
        db.collection("users").document(uid).get().await().getString("name")
            ?: error("The profile is not saved online yet. Try again shortly.")

    private fun memberData(name: String) =
        mapOf("name" to name, "joinedAt" to FieldValue.serverTimestamp())

    private fun counter(uid: String, step: Long) =
        mapOf("memberCount" to FieldValue.increment(step), "lastMember" to uid)

    private fun DocumentSnapshot.toGroup(): CloudGroup? {
        val name = getString("name") ?: return null
        return CloudGroup(
            id = id,
            name = name,
            description = getString("description").orEmpty(),
            isPublic = getBoolean("isPublic") ?: true,
            ownerUid = getString("ownerUid").orEmpty(),
            ownerName = getString("ownerName").orEmpty(),
            memberCount = getLong("memberCount") ?: 0L,
            favoriteCount = getLong("favoriteCount") ?: 0L,
            weather = getString("weather") ?: "simple",
            onlineView = getString("onlineView") ?: "public",
            bgId = getString("bgId").orEmpty(),
            bgPid = getString("bgPid").orEmpty(),
            bgUntil = timeOf("bgUntil"),
            fund = getLong("fund") ?: 0L,
            fundPublic = getBoolean("fundPublic") ?: false
        )
    }

    private fun DocumentSnapshot.toPerson(timeField: String): GroupPerson? {
        val name = getString("name") ?: return null
        return GroupPerson(id, name, timeOf(timeField))
    }

    companion object {
        const val ARENA_ID = "cannon_arena"
        const val PENALTY_MS = 2L * 60L * 60L * 1000L
        private const val LIST_LIMIT = 200L
        private const val MESSAGE_LIMIT = 100L
    }
}


/** Group name rules: up to 15 characters, no spaces. Letters, digits, - _ = ; an emoji costs more. */
object GroupNames {
    const val MAX = 15
    const val PLAIN_PRICE = 5L
    const val EMOJI_PRICE = 10L
    private val plain = Regex("^[A-Za-z0-9_=-]+$")

    fun isPlain(name: String) = plain.matches(name)
    fun price(name: String) = if (isPlain(name)) PLAIN_PRICE else EMOJI_PRICE

    fun problem(name: String): String? = when {
        name.isBlank() -> "Enter the group name"
        name.any { it.isWhitespace() } -> "No spaces. You can use - _ ="
        name.codePointCount(0, name.length) > MAX -> "At most $MAX characters"
        else -> null
    }
}
