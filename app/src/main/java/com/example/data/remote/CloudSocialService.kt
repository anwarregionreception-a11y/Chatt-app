package com.example.data.remote

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeout

/** What a user allows others to do. Everybody signed in can read it (it holds no secrets). */
data class PrivacySettings(
    /** Who may send me a private message in a group: friends, public or everyone. */
    val msgFrom: String = "everyone",
    /** Show "seen" ticks on messages I read. */
    val seen: Boolean = true,
    /** Who may give me gifts: friends, everyone or none. */
    val giftsFrom: String = "friends",
    /** Who may invite me to a group: friends, everyone or none. */
    val invitesFrom: String = "friends",
    /** Who may open my friends list: me, friends or public. */
    val friendsView: String = "friends",
    val friendsCount: Long = 0L,
    /** Show "offline since ..." to others. */
    val lastSeenOn: Boolean = true,
    /** Last time the app was open (ms), written by the app itself. */
    val lastSeenMs: Long = 0L
)

data class GroupInvite(
    val id: String,
    val from: String,
    val fromName: String,
    val groupId: String,
    val groupName: String,
    val at: Long
)

data class LoginDevice(val id: String, val model: String, val os: String, val firstAt: Long, val lastAt: Long)

/**
 * Privacy, friend lists, group invitations and login devices (see firestore.rules):
 *   privacy/{uid}                  -> PrivacySettings
 *   friendLists/{uid}              -> ids (accepted friends), view (me / friends / public)
 *   groupInvites/{id}              -> an invitation to one friend
 *   loginDevices/{uid}/items/{id}  -> phones this account was used on
 */
class CloudSocialService {
    private val db = FirebaseFirestore.getInstance()

    fun observePrivacy(uid: String): Flow<Live<PrivacySettings>> =
        db.collection("privacy").document(uid).live { doc ->
            PrivacySettings(
                msgFrom = doc.getString("msgFrom") ?: "everyone",
                seen = doc.getBoolean("seen") ?: true,
                giftsFrom = doc.getString("giftsFrom") ?: "friends",
                invitesFrom = doc.getString("invitesFrom") ?: "friends",
                friendsView = doc.getString("friendsView") ?: "friends",
                friendsCount = doc.getLong("friendsCount") ?: 0L,
                lastSeenOn = doc.getBoolean("lastSeenOn") ?: true,
                lastSeenMs = doc.getLong("lastSeenMs") ?: 0L
            )
        }

    suspend fun privacyOf(uid: String): PrivacySettings = try {
        val doc = withTimeout(CLOUD_TIMEOUT_MS) { db.collection("privacy").document(uid).get().await() }
        PrivacySettings(
            msgFrom = doc.getString("msgFrom") ?: "everyone",
            seen = doc.getBoolean("seen") ?: true,
            giftsFrom = doc.getString("giftsFrom") ?: "friends",
            invitesFrom = doc.getString("invitesFrom") ?: "friends",
            friendsView = doc.getString("friendsView") ?: "friends",
            friendsCount = doc.getLong("friendsCount") ?: 0L,
                lastSeenOn = doc.getBoolean("lastSeenOn") ?: true,
                lastSeenMs = doc.getLong("lastSeenMs") ?: 0L
        )
    } catch (e: Exception) {
        PrivacySettings()
    }

    suspend fun savePrivacy(uid: String, p: PrivacySettings): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.runBatch { batch ->
                batch.set(
                    db.collection("privacy").document(uid),
                    mapOf(
                        "msgFrom" to p.msgFrom, "seen" to p.seen, "giftsFrom" to p.giftsFrom,
                        "invitesFrom" to p.invitesFrom, "friendsView" to p.friendsView,
                        "friendsCount" to p.friendsCount, "lastSeenOn" to p.lastSeenOn
                    ),
                    SetOptions.merge()
                )
                batch.set(db.collection("friendLists").document(uid), mapOf("view" to p.friendsView), SetOptions.merge())
            }.await()
            Unit
        }
    }

    /** Records that the app is open now (shown as "offline since" later). */
    suspend fun touch(uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("privacy").document(uid)
                .set(mapOf("lastSeenMs" to System.currentTimeMillis()), SetOptions.merge()).await()
            Unit
        }
    }

    /** Called with the accepted friends of this user whenever they change. */
    suspend fun publishFriends(uid: String, ids: List<String>): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.runBatch { batch ->
                batch.set(db.collection("friendLists").document(uid), mapOf("ids" to ids), SetOptions.merge())
                batch.set(db.collection("privacy").document(uid), mapOf("friendsCount" to ids.size.toLong()), SetOptions.merge())
            }.await()
            Unit
        }
    }

    fun observeFriendList(uid: String): Flow<Live<List<String>>> =
        db.collection("friendLists").document(uid).live { doc ->
            (doc.get("ids") as? List<*>)?.filterIsInstance<String>().orEmpty()
        }

    fun observeInvites(uid: String): Flow<Live<List<GroupInvite>>> =
        db.collection("groupInvites").whereEqualTo("to", uid).live { snap ->
            snap.documents.mapNotNull { d ->
                val groupId = d.getString("groupId") ?: return@mapNotNull null
                GroupInvite(
                    d.id, d.getString("from").orEmpty(), d.getString("fromName").orEmpty(),
                    groupId, d.getString("groupName").orEmpty(), d.getLong("createdAtMs") ?: 0L
                )
            }.sortedByDescending { it.at }
        }

    /** Invites each friend (that allows it). Returns how many were sent. */
    suspend fun sendInvites(
        from: String, fromName: String, groupId: String, groupName: String, to: List<String>
    ): Result<Int> = cloudCall {
        var sent = 0
        var denied = 0
        for (target in to) {
            val allowed = privacyOf(target).invitesFrom != "none"
            if (!allowed) { denied++; continue }
            try {
                withTimeout(CLOUD_TIMEOUT_MS) {
                    db.collection("groupInvites").document().set(
                        mapOf(
                            "to" to target, "from" to from, "fromName" to fromName,
                            "groupId" to groupId, "groupName" to groupName,
                            "createdAtMs" to System.currentTimeMillis()
                        )
                    ).await()
                }
                sent++
            } catch (e: Exception) {
                denied++
            }
        }
        if (sent == 0 && denied > 0) error("These people do not accept group invitations")
        sent
    }

    suspend fun deleteInvite(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { db.collection("groupInvites").document(id).delete().await(); Unit }
    }

    suspend fun registerDevice(uid: String, deviceId: String, model: String, os: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val ref = db.collection("loginDevices").document(uid).collection("items").document(deviceId)
            val old = ref.get().await()
            val data = mutableMapOf<String, Any>("model" to model, "os" to os, "lastAt" to System.currentTimeMillis())
            data["firstAt"] = old.getLong("firstAt") ?: System.currentTimeMillis()
            ref.set(data).await()
            Unit
        }
    }

    fun observeDevices(uid: String): Flow<Live<List<LoginDevice>>> =
        db.collection("loginDevices").document(uid).collection("items").live { snap ->
            snap.documents.map { d ->
                LoginDevice(
                    d.id, d.getString("model").orEmpty(), d.getString("os").orEmpty(),
                    d.getLong("firstAt") ?: 0L, d.getLong("lastAt") ?: 0L
                )
            }.sortedByDescending { it.lastAt }
        }
}
