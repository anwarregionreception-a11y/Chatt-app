package com.example.data.remote

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** What a title can allow. Enforced in firestore.rules unless noted. */
enum class TitleRight(val label: String, val detail: String) {
    DELETE_MESSAGES("Delete messages", "Delete messages in every group chat"),
    CHAT_BAN("Chat control", "Like a Moderator: read every group chat, remove a member for 2 hours, ban chat"),
    SUPERVISOR_ALL("Supervisor everywhere", "Supervisor with every permission in each group they are a member of"),
    COP_REPORTS("Send reports", "Send reports to the Owner like a Cop"),
    VERIFIED_BADGE("Verified badge", "Shows the blue Verified badge (display only)"),
    SEE_ONLINE("See online lists", "See the online list of a group even when its owner hides it (display only)");

    companion object {
        fun from(v: String): TitleRight? = entries.firstOrNull { it.name == v }
    }
}

data class AppTitle(
    val id: String,
    val name: String,
    val emoji: String,
    val colorHex: String,
    val benefits: String,
    val rights: List<String>
)

data class TitleHolder(val uid: String, val name: String, val titleIds: List<String>, val rights: List<String>)

/** The titles and holders everyone sees, and the rights of the signed-in user. */
object TitleDirectory {
    val titles = MutableStateFlow<Map<String, AppTitle>>(emptyMap())
    val holders = MutableStateFlow<Map<String, TitleHolder>>(emptyMap())
    val myRights = MutableStateFlow<Set<String>>(emptySet())
}

/** Animated Info rings by person (1 to 25). */
object RingDirectory {
    val rings = MutableStateFlow<Map<String, Int>>(emptyMap())
}

/** Owner-made titles with benefits and rights, who holds them, and the animated rings. */
class CloudTitleService {
    private val db = FirebaseFirestore.getInstance()

    private suspend fun <T> timed(block: suspend () -> T): Result<T> =
        cloudCall { withTimeout(CLOUD_TIMEOUT_MS) { block() } }

    @Suppress("UNCHECKED_CAST")
    fun observeTitles(): Flow<Live<List<AppTitle>>> =
        db.collection("titles").live { snap ->
            snap.documents.map {
                AppTitle(
                    it.id, it.getString("name").orEmpty(), it.getString("emoji").orEmpty(),
                    it.getString("color") ?: "FFC83D", it.getString("benefits").orEmpty(),
                    (it.get("rights") as? List<String>).orEmpty()
                )
            }.sortedBy { it.name.lowercase() }
        }

    @Suppress("UNCHECKED_CAST")
    fun observeHolders(): Flow<Live<List<TitleHolder>>> =
        db.collection("titleHolders").live { snap ->
            snap.documents.map {
                TitleHolder(
                    it.id, it.getString("name").orEmpty(),
                    (it.get("titles") as? List<String>).orEmpty(), (it.get("rights") as? List<String>).orEmpty()
                )
            }
        }

    fun observeRings(): Flow<Live<Map<String, Int>>> =
        db.collection("rings").live { snap ->
            snap.documents.mapNotNull { d -> d.getLong("ring")?.toInt()?.takeIf { it in 1..25 }?.let { d.id to it } }.toMap()
        }

    /** Owner only. Saves a title and refreshes the rights of those who hold it. */
    suspend fun saveTitle(t: AppTitle): Result<String> = timed {
        require(t.name.isNotBlank()) { "Write a title name" }
        val ref = if (t.id.isBlank()) db.collection("titles").document() else db.collection("titles").document(t.id)
        ref.set(
            mapOf(
                "name" to t.name.trim().take(30), "emoji" to t.emoji.trim().take(4),
                "color" to t.colorHex.trim().removePrefix("#").take(6),
                "benefits" to t.benefits.trim().take(800), "rights" to t.rights
            )
        ).await()
        val all = TitleDirectory.titles.value + (ref.id to t.copy(id = ref.id))
        db.collection("titleHolders").whereArrayContains("titles", ref.id).get().await().documents.forEach { h ->
            @Suppress("UNCHECKED_CAST")
            val ids = (h.get("titles") as? List<String>).orEmpty()
            h.reference.update("rights", ids.flatMap { all[it]?.rights.orEmpty() }.distinct()).await()
        }
        ref.id
    }

    suspend fun deleteTitle(id: String): Result<Unit> = timed {
        db.collection("titles").document(id).delete().await()
        val all = TitleDirectory.titles.value - id
        db.collection("titleHolders").whereArrayContains("titles", id).get().await().documents.forEach { h ->
            @Suppress("UNCHECKED_CAST")
            val ids = (h.get("titles") as? List<String>).orEmpty().filter { it != id }
            if (ids.isEmpty()) h.reference.delete().await()
            else h.reference.update(mapOf("titles" to ids, "rights" to ids.flatMap { all[it]?.rights.orEmpty() }.distinct())).await()
        }
        Unit
    }

    /** Owner only: the titles a person holds (empty removes them). */
    suspend fun setHolderTitles(uid: String, name: String, ids: List<String>): Result<Unit> = timed {
        val ref = db.collection("titleHolders").document(uid)
        if (ids.isEmpty()) ref.delete().await()
        else {
            val all = TitleDirectory.titles.value
            ref.set(
                mapOf(
                    "name" to name.take(50), "titles" to ids,
                    "rights" to ids.flatMap { all[it]?.rights.orEmpty() }.distinct(),
                    "at" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }
        Unit
    }

    /** Owner only: ring 1 to 25, or 0 to remove. */
    suspend fun setRing(uid: String, ring: Int): Result<Unit> = timed {
        val ref = db.collection("rings").document(uid)
        if (ring in 1..25) ref.set(mapOf("ring" to ring)).await() else ref.delete().await()
        Unit
    }
}
