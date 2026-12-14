package com.example.data.remote

import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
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
    val at: Long,
    /** What the buyer gets: item key (fire, green, skeleton, a custom item id ...) to quantity. */
    val grants: Map<String, Long> = emptyMap()
)

val DealKinds = listOf("item" to "Game item", "authority" to "Authority", "costume" to "Costume", "gift" to "Gift", "other" to "Other")

/** deals/{id}: written by the Owner only, read by everybody (see firestore.rules). */
class CloudDealService {
    private val db = FirebaseFirestore.getInstance()
    private val col = db.collection("deals")

    fun observe(): Flow<Live<List<Deal>>> = col.live { snap ->
        snap.documents.filter { !it.id.startsWith("L_") }.map { d ->
            Deal(
                d.id, d.getString("title").orEmpty(), d.getString("kind") ?: "other",
                d.getLong("price") ?: 0L, d.getLong("salePrice") ?: 0L,
                d.getBlob("image")?.toBytes(), d.getBoolean("enabled") ?: true,
                d.getLong("until") ?: 0L, d.getLong("at") ?: 0L, grantsOf(d)
            )
        }.sortedByDescending { it.at }
    }

    suspend fun save(
        id: String?, title: String, kind: String, price: Long, salePrice: Long,
        image: ByteArray?, hours: Long, grants: Map<String, Long> = emptyMap()
    ): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val now = System.currentTimeMillis()
            val data = mutableMapOf<String, Any>(
                "title" to title.take(40), "kind" to kind, "price" to price, "salePrice" to salePrice,
                "enabled" to true, "grants" to grants, "until" to if (hours > 0) now + hours * 3_600_000L else 0L
            )
            if (image != null) data["image"] = Blob.fromBytes(image)
            if (id == null) data["at"] = now
            val ref = if (id == null) col.document() else col.document(id)
            ref.set(data, SetOptions.merge()).await()
            Unit
        }
    }

    /** Deals this user already bought (each deal can be bought once per person). */
    fun observeBought(uid: String): Flow<Live<Set<String>>> =
        db.collection("dealBuys").whereEqualTo("uid", uid).live { snap ->
            snap.documents.mapNotNull { it.getString("deal") }.toSet()
        }

    private fun grantsOf(d: com.google.firebase.firestore.DocumentSnapshot): Map<String, Long> =
        (d.get("grants") as? Map<*, *>).orEmpty().mapNotNull { (k, v) ->
            val n = (v as? Number)?.toLong() ?: return@mapNotNull null
            (k as? String)?.let { it to n }
        }.toMap()

    /**
     * Buys a deal at its sale rate: the wallet pays and every item of the deal is added, in one
     * transaction (firestore.rules checks the price and the items against the deal).
     */
    suspend fun buy(uid: String, dealId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val keysRef = db.collection("gameItems").document(uid)
            val first = col.document(dealId).get().await()
            val needsKeys = grantsOf(first).keys.any { it == "skeleton" || it == "diamond" }
            if (needsKeys && !keysRef.get().await().exists()) {
                keysRef.set(mapOf("skeleton" to 0L, "diamond" to 0L)).await()
            }
            if (grantsOf(first).keys.any { it.startsWith("costume:") } &&
                !db.collection("avatars").document(uid).get().await().exists()
            ) error("Choose your free avatar once, then buy this deal")
            val wallet = db.collection("wallets").document(uid)
            val buyRef = db.collection("dealBuys").document("${uid}_$dealId")
            val cannonRef = db.collection("cannon").document(uid)
            val stockRef = db.collection("gameStock").document(uid)
            db.runTransaction { tx ->
                val deal = tx.get(col.document(dealId))
                check(deal.exists() && deal.getBoolean("enabled") != false) { "This deal is not available" }
                val until = deal.getLong("until") ?: 0L
                check(until == 0L || until > System.currentTimeMillis()) { "This deal has ended" }
                val price = deal.getLong("salePrice") ?: 0L
                val grants = grantsOf(deal)
                check(grants.isNotEmpty()) { "This deal has no items" }
                check(!tx.get(buyRef).exists()) { "You already bought this deal" }
                val coins0 = tx.get(wallet).getLong("coins") ?: 0L
                check(coins0 >= price) { "Not enough coins. You need: $price" }

                val balls = grants.filterKeys { it in GameShop.CANNON_ITEMS }
                val keyItems = grants.filterKeys { it == "skeleton" || it == "diamond" }
                val stockItems = grants.filterKeys { k -> ':' !in k && k != "authority" && GameShop.ITEMS.none { it.id == k } }
                val authority = grants["authority"] ?: 0L
                val giftIds = grants.keys.filter { it.startsWith("gift:") }.map { it.removePrefix("gift:") }
                val costumeIds = grants.keys.filter { it.startsWith("costume:") }.map { it.removePrefix("costume:") }
                val vaultTokens = grants.filterKeys { it.startsWith("vault:") }
                check(vaultTokens.size <= 1) { "This deal has too many vault tokens" }
                val giftDocs = giftIds.map { it to tx.get(db.collection("gifts").document(it)) }
                val costumeDocs = costumeIds.map { it to tx.get(db.collection("avatarShop").document(it)) }
                giftDocs.forEach { (_, d) -> check(d.exists()) { "A gift of this deal is no longer sold" } }
                costumeDocs.forEach { (_, d) -> check(d.exists()) { "A costume of this deal is no longer sold" } }
                val tokenRef = db.collection("vaultTokens").document(uid)
                val tokens = if (vaultTokens.isNotEmpty()) tx.get(tokenRef) else null
                val walletSnap = tx.get(wallet)
                val currentAuthority = walletSnap.getLong("authority") ?: 0L
                val coins = walletSnap.getLong("coins") ?: 0L
                check(stockItems.size <= 1) { "This deal has too many custom items" }
                val cannon = if (balls.isNotEmpty()) tx.get(cannonRef) else null
                if (cannon != null) check(cannon.exists()) { "Open the Cannon game once, then buy this deal" }
                val keys = if (keyItems.isNotEmpty()) tx.get(keysRef) else null
                val stock = if (stockItems.isNotEmpty()) tx.get(stockRef) else null

                tx.update(
                    wallet,
                    mapOf("coins" to coins - price, "authority" to currentAuthority + authority, "lastPurchase" to "deal/$dealId")
                )
                giftDocs.forEach { (id, d) ->
                    tx.set(
                        db.collection("ownedGifts").document("${uid}_${dealId}_$id"),
                        mapOf(
                            "holder" to uid, "itemId" to id, "name" to (d.getString("name") ?: ""),
                            "price" to (d.getLong("price") ?: 0L), "at" to FieldValue.serverTimestamp()
                        )
                    )
                }
                costumeDocs.forEach { (id, d) ->
                    tx.set(
                        db.collection("avatars").document(uid).collection("purchases").document("deal_${dealId}_$id"),
                        mapOf(
                            "itemId" to id, "name" to (d.getString("name") ?: "").take(40), "price" to 0L,
                            "days" to (d.getLong("days") ?: 0L), "boughtAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (tokens != null) {
                    val vid = vaultTokens.keys.first().removePrefix("vault:")
                    tx.set(tokenRef, mapOf(vid to (tokens.getLong(vid) ?: 0L) + vaultTokens.values.first(), "_k" to vid), SetOptions.merge())
                }
                tx.set(buyRef, mapOf("uid" to uid, "deal" to dealId, "at" to FieldValue.serverTimestamp()))
                if (cannon != null) {
                    val update = mutableMapOf<String, Any>(
                        "bought" to "deal", "qty" to 1L, "rev" to (cannon.getLong("rev") ?: 0L) + 1L
                    )
                    balls.forEach { (k, q) -> update[k] = (cannon.getLong(k) ?: 0L) + q }
                    tx.update(cannonRef, update)
                }
                if (keys != null) {
                    tx.update(
                        keysRef, mapOf(
                            "skeleton" to (keys.getLong("skeleton") ?: 0L) + (keyItems["skeleton"] ?: 0L),
                            "diamond" to (keys.getLong("diamond") ?: 0L) + (keyItems["diamond"] ?: 0L)
                        )
                    )
                }
                if (stock != null) {
                    val (k, q) = stockItems.entries.first()
                    tx.set(stockRef, mapOf(k to (stock.getLong(k) ?: 0L) + q, "_k" to k), SetOptions.merge())
                }
                Unit
            }.await()
        }
    }

    suspend fun setEnabled(id: String, enabled: Boolean): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { col.document(id).update("enabled", enabled).await(); Unit }
    }

    suspend fun delete(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { col.document(id).delete().await(); Unit }
    }
}
