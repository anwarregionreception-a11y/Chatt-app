package com.example.data.remote

import com.example.domain.AuthorityEngine
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeout

private const val MINUTE_MS = 60_000L

/** An authority kick, or the punishment ([kind] "punish") of an unfair one. */
data class AuthorityKick(
    val by: String,
    val byName: String,
    val level: Int,
    val minutes: Long,
    val at: Long,
    val kind: String
) {
    val until: Long get() = at + minutes * MINUTE_MS
    val isPunishment: Boolean get() = kind == "punish"
}

/** A kicked user's complaint. [status] is open, ignored, protected or punished. */
data class Complaint(
    val id: String,
    val groupId: String,
    val groupName: String,
    val kicker: String,
    val kickerName: String,
    val kicked: String,
    val kickedName: String,
    val level: Int,
    val kickedAt: Timestamp,
    val status: String,
    val at: Long
)

/**
 * What authority levels may do inside a group (the limits are enforced by firestore.rules):
 *   powers/{uid}                      -> when the user last kicked or muted
 *   groups/{id}/akicks/{uid}          -> authority kicks and punishments
 *   groups/{id}/chatbans/{ownerUid}   -> the group owner muted by Level 14+
 *   groups/{id}/passes/{uid}          -> one hour entry of a blacklisted Level 16
 *   groups/{id}/unfair/{uid}          -> unfair kicks counted against a kicker
 *   complaints/{id}                   -> complaints, read by the group owner
 */
class CloudPowerService {
    private val db = FirebaseFirestore.getInstance()
    private val complaints = db.collection("complaints")

    private fun group(id: String) = db.collection("groups").document(id)
    private fun inGroup(groupId: String, list: String, uid: String) =
        group(groupId).collection(list).document(uid)

    fun observeKick(groupId: String, uid: String): Flow<Live<Maybe<AuthorityKick>>> =
        inGroup(groupId, "akicks", uid).live { Maybe(kickFrom(it)) }

    /** When the user's mute in this group ends, or 0. */
    fun observeMute(groupId: String, uid: String): Flow<Live<Long>> =
        inGroup(groupId, "chatbans", uid).live { doc ->
            val at = doc.timeOf("at")
            if (at == 0L) 0L else at + (doc.getLong("minutes") ?: 0L) * MINUTE_MS
        }

    /** When the user's visitor pass ends, or 0. */
    fun observePass(groupId: String, uid: String): Flow<Live<Long>> =
        inGroup(groupId, "passes", uid).live { doc ->
            val at = doc.timeOf("at")
            if (at == 0L) 0L else at + PASS_MS
        }

    /** Removes [targetUid] from the group for as long as the kicker's level allows. */
    suspend fun kick(groupId: String, targetUid: String, byUid: String): Result<String> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val level = levelOf(byUid)
            val minutes = AuthorityEngine.kickDurationMinutes(level)
            check(minutes > 0) { "Kicking needs Authority Level 3" }
            val powers = db.collection("powers").document(byUid)
            val last = powers.get(Source.SERVER).await().timeOf("lastKickAt")
            checkWaiting("kick", last, AuthorityEngine.kickCooldownMinutes(level).toLong())
            val me = inGroup(groupId, "members", byUid).get(Source.SERVER).await()
            check(me.exists()) { "You must be in the same group" }
            val target = inGroup(groupId, "members", targetUid).get(Source.SERVER).await()
            check(target.exists()) { "This user is not in the group" }
            check(!inGroup(groupId, "supervisors", targetUid).get(Source.SERVER).await().exists()) {
                "Supervisors cannot be kicked with authority powers"
            }
            val name = target.getString("name").orEmpty()
            db.runBatch { batch ->
                batch.set(
                    powers,
                    mapOf(
                        "lastKickAt" to FieldValue.serverTimestamp(),
                        "lastKickGroup" to groupId,
                        "lastKickUser" to targetUid,
                        "lastKickLevel" to level.toLong()
                    ),
                    SetOptions.merge()
                )
                batch.set(
                    inGroup(groupId, "akicks", targetUid),
                    mapOf(
                        "name" to name,
                        "by" to byUid,
                        "byName" to me.getString("name").orEmpty(),
                        "level" to level.toLong(),
                        "minutes" to minutes.toLong(),
                        "at" to FieldValue.serverTimestamp(),
                        "kind" to "authority"
                    )
                )
                batch.delete(target.reference)
                batch.update(group(groupId), counter(targetUid))
            }.await()
            "$name was kicked for ${AuthorityEngine.formatDurationMinutes(minutes)}"
        }
    }

    /** Level 14 and above: stops the group owner chatting in this group for some hours. */
    suspend fun muteOwner(groupId: String, ownerUid: String, byUid: String): Result<String> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val level = levelOf(byUid)
            val hours = AuthorityEngine.ownerChatBanHours(level)
            check(hours > 0) { "Muting the owner needs Authority Level 14" }
            val powers = db.collection("powers").document(byUid)
            val last = powers.get(Source.SERVER).await().timeOf("lastBanAt")
            checkWaiting("mute", last, AuthorityEngine.ownerChatBanCooldownHours(level) * 60L)
            val me = inGroup(groupId, "members", byUid).get(Source.SERVER).await()
            check(me.exists()) { "You must be in the same group" }
            check(inGroup(groupId, "members", ownerUid).get(Source.SERVER).await().exists()) {
                "The owner is not in the group"
            }
            val mute = inGroup(groupId, "chatbans", ownerUid)
            val old = mute.get(Source.SERVER).await()
            val oldUntil = old.timeOf("at") + (old.getLong("minutes") ?: 0L) * MINUTE_MS
            check(!old.exists() || oldUntil <= System.currentTimeMillis()) { "The owner is already muted" }
            db.runBatch { batch ->
                batch.set(
                    powers,
                    mapOf(
                        "lastBanAt" to FieldValue.serverTimestamp(),
                        "lastBanGroup" to groupId,
                        "lastBanLevel" to level.toLong()
                    ),
                    SetOptions.merge()
                )
                batch.set(
                    mute,
                    mapOf(
                        "by" to byUid,
                        "byName" to me.getString("name").orEmpty(),
                        "level" to level.toLong(),
                        "minutes" to hours * 60L,
                        "at" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            "The owner is muted in this group for $hours hours"
        }
    }

    /** Level 16: pays for one hour inside a group that blacklisted them. */
    suspend fun buyPass(groupId: String, uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val price = AuthorityEngine.PASS_PRICE
            val wallet = db.collection("wallets").document(uid)
            val coins = wallet.get(Source.SERVER).await().getLong("coins") ?: 0L
            check(coins >= price) { "Not enough coins. You need: $price" }
            db.runBatch { batch ->
                batch.set(inGroup(groupId, "passes", uid), mapOf("at" to FieldValue.serverTimestamp()))
                batch.update(
                    wallet,
                    mapOf(
                        "coins" to FieldValue.increment(-price),
                        "lastPurchase" to "pass/$groupId/$uid"
                    )
                )
            }.await()
            Unit
        }
    }

    // ------------------------------------------------------------ Complaints

    /** The kicked user sends the group owner a complaint about their latest authority kick. */
    suspend fun fileComplaint(groupId: String, uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val kick = inGroup(groupId, "akicks", uid).get(Source.SERVER).await()
            check(kick.getString("kind") == "authority") { "There is no kick to complain about" }
            val kickedAt = kick.getTimestamp("at") ?: error("The kick has no time yet")
            val id = "${groupId}_${uid}_${kickedAt.seconds * 1000L + kickedAt.nanoseconds / 1_000_000}"
            val mine = complaints.whereEqualTo("kicked", uid).get(Source.SERVER).await()
            check(mine.documents.none { it.id == id }) { "You already sent this complaint" }
            val place = group(groupId).get(Source.SERVER).await()
            complaints.document(id).set(
                mapOf(
                    "groupId" to groupId,
                    "groupName" to place.getString("name").orEmpty(),
                    "groupOwner" to place.getString("ownerUid").orEmpty(),
                    "kicker" to kick.getString("by").orEmpty(),
                    "kickerName" to kick.getString("byName").orEmpty(),
                    "kicked" to uid,
                    "kickedName" to kick.getString("name").orEmpty(),
                    "level" to (kick.getLong("level") ?: 0L),
                    "kickedAt" to kickedAt,
                    "status" to "open",
                    "at" to FieldValue.serverTimestamp()
                )
            ).await()
            Unit
        }
    }

    /** The complaints about kicks in the groups this user owns, newest first. */
    fun observeComplaints(ownerUid: String): Flow<Live<List<Complaint>>> =
        complaints.whereEqualTo("groupOwner", ownerUid).limit(COMPLAINT_LIMIT)
            .live { snapshot ->
                snapshot.documents.mapNotNull { complaintFrom(it) }.sortedByDescending { it.at }
            }

    /** The last 10 chat lines up to the kick, oldest first. Read from the group chat itself. */
    suspend fun evidence(complaint: Complaint): Result<List<GroupChatMessage>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            group(complaint.groupId).collection("messages")
                .orderBy("sentAt", Query.Direction.DESCENDING)
                .startAt(complaint.kickedAt)
                .limit(EVIDENCE_LINES)
                .get().await().documents.mapNotNull { doc ->
                    val sender = doc.getString("senderId") ?: return@mapNotNull null
                    GroupChatMessage(
                        doc.id, sender, doc.getString("senderName").orEmpty(),
                        doc.getString("text").orEmpty(), doc.timeOf("sentAt")
                    )
                }.reversed()
        }
    }

    suspend fun ignore(complaintId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            complaints.document(complaintId)
                .update(mapOf("status" to "ignored", "resolvedAt" to FieldValue.serverTimestamp())).await()
            Unit
        }
    }

    /**
     * The group owner judges a kick unfair. The kicker's level protects them a few times;
     * after that they are kicked out of the group for 24 hours.
     */
    suspend fun judgeUnfair(complaint: Complaint, byUid: String): Result<String> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val record = inGroup(complaint.groupId, "unfair", complaint.kicker)
            val count = (record.get(Source.SERVER).await().getLong("count") ?: 0L) + 1
            val allowed = AuthorityEngine.unfairKickImmunityCount(complaint.level)
            val punish = count > allowed
            val member = inGroup(complaint.groupId, "members", complaint.kicker)
            val isMember = member.get(Source.SERVER).await().exists()
            val owner = group(complaint.groupId).get(Source.SERVER).await()
            check(!punish || complaint.kicker != owner.getString("ownerUid")) {
                "The group owner cannot be punished"
            }
            db.runBatch { batch ->
                batch.set(
                    record,
                    mapOf(
                        "count" to count,
                        "lastComplaint" to complaint.id,
                        "at" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    complaints.document(complaint.id),
                    mapOf(
                        "status" to if (punish) "punished" else "protected",
                        "resolvedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (punish) {
                    batch.set(
                        inGroup(complaint.groupId, "akicks", complaint.kicker),
                        mapOf(
                            "name" to complaint.kickerName,
                            "by" to byUid,
                            "byName" to owner.getString("ownerName").orEmpty(),
                            "level" to complaint.level.toLong(),
                            "minutes" to PUNISH_MINUTES,
                            "at" to FieldValue.serverTimestamp(),
                            "kind" to "punish",
                            "complaint" to complaint.id
                        )
                    )
                    if (isMember) {
                        batch.delete(member)
                        batch.update(group(complaint.groupId), counter(complaint.kicker))
                    }
                }
            }.await()
            if (punish) "${complaint.kickerName} was kicked out for 24 hours"
            else "${complaint.kickerName}'s level protects this one ($count of $allowed). No punishment."
        }
    }

    // ------------------------------------------------------------ Helpers

    private suspend fun levelOf(uid: String): Int = AuthorityEngine.getLevel(
        db.collection("wallets").document(uid).get(Source.SERVER).await().getLong("authority") ?: 0L
    )

    private fun checkWaiting(action: String, last: Long, minutes: Long) {
        val left = last + minutes * MINUTE_MS - System.currentTimeMillis()
        check(last == 0L || left <= 0L) {
            val wait = ((left + MINUTE_MS - 1) / MINUTE_MS).toInt()
            "Your next $action is available in ${AuthorityEngine.formatDurationMinutes(wait)}"
        }
    }

    private fun counter(uid: String) =
        mapOf("memberCount" to FieldValue.increment(-1), "lastMember" to uid)

    private fun complaintFrom(doc: DocumentSnapshot): Complaint? {
        val groupId = doc.getString("groupId") ?: return null
        val kickedAt = doc.getTimestamp("kickedAt") ?: return null
        return Complaint(
            id = doc.id,
            groupId = groupId,
            groupName = doc.getString("groupName").orEmpty(),
            kicker = doc.getString("kicker").orEmpty(),
            kickerName = doc.getString("kickerName").orEmpty(),
            kicked = doc.getString("kicked").orEmpty(),
            kickedName = doc.getString("kickedName").orEmpty(),
            level = doc.getLong("level")?.toInt() ?: 0,
            kickedAt = kickedAt,
            status = doc.getString("status").orEmpty(),
            at = doc.timeOf("at")
        )
    }

    companion object {
        const val PASS_MS = 60L * MINUTE_MS
        private const val PUNISH_MINUTES = 24L * 60L
        private const val EVIDENCE_LINES = 10L
        private const val COMPLAINT_LIMIT = 100L

        fun kickFrom(doc: DocumentSnapshot): AuthorityKick? {
            if (!doc.exists()) return null
            return AuthorityKick(
                by = doc.getString("by").orEmpty(),
                byName = doc.getString("byName").orEmpty(),
                level = doc.getLong("level")?.toInt() ?: 0,
                minutes = doc.getLong("minutes") ?: 0L,
                at = doc.timeOf("at"),
                kind = doc.getString("kind").orEmpty()
            )
        }
    }
}
