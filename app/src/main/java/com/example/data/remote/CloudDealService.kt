package com.example.data.remote

import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeout

/** One Today's Deal item: the normal [price] is crossed out and the [salePrice] shown. */
class Deal(
    val id: String,
    val title: String,
    /** game item, authority, costume, gift or other */
    val kind: String,
    val price: Long,
    val salePrice: Long,
    val image: ByteArray?,
    val enabled: Boolean,
    /** Time (ms) when the deal ends, 0 for no end. */
    val until: Long,
    val at: Long
)

val DealKinds = listOf("item" to "Game item", "authority" to "Authority", "costume" to "Costume", "gift" to "Gift", "other" to "Other")

/** deals/{id}: written by the Owner only, read by everybody (see firestore.rules). */
class CloudDealService {
    private val db = FirebaseFirestore.getInstance()
    private val col = db.collection("deals")

    fun observe(): Flow<Live<List<Deal>>> = col.live { snap ->
        snap.documents.map { d ->
            Deal(
                d.id, d.getString("title").orEmpty(), d.getString("kind") ?: "other",
                d.getLong("price") ?: 0L, d.getLong("salePrice") ?: 0L,
                d.getBlob("image")?.toBytes(), d.getBoolean("enabled") ?: true,
                d.getLong("until") ?: 0L, d.getLong("at") ?: 0L
            )
        }.sortedByDescending { it.at }
    }

    suspend fun save(
        id: String?, title: String, kind: String, price: Long, salePrice: Long,
        image: ByteArray?, hours: Long
    ): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val now = System.currentTimeMillis()
            val data = mutableMapOf<String, Any>(
                "title" to title.take(40), "kind" to kind, "price" to price, "salePrice" to salePrice,
                "enabled" to true, "until" to if (hours > 0) now + hours * 3_600_000L else 0L
            )
            if (image != null) data["image"] = Blob.fromBytes(image)
            if (id == null) data["at"] = now
            val ref = if (id == null) col.document() else col.document(id)
            ref.set(data, SetOptions.merge()).await()
            Unit
        }
    }

    suspend fun setEnabled(id: String, enabled: Boolean): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { col.document(id).update("enabled", enabled).await(); Unit }
    }

    suspend fun delete(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { col.document(id).delete().await(); Unit }
    }
}
