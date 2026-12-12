package com.example.data.remote

import com.example.domain.LiveGifts
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeout

/** A gift in the shop. The small picture is kept in the same record. */
class Gift(
    val id: String,
    val name: String,
    val price: Long,
    val enabled: Boolean,
    val image: ByteArray?,
    /** "animated", "wedding", "couple" or "love"; blank gifts show under All only. */
    val section: String = ""
)

/** The gift sections of the Shop: key and label. */
val GiftSections = listOf(
    "animated" to "Animated Gifts",
    "wedding" to "Wedding Gifts",
    "couple" to "Couple Gifts",
    "love" to "Love Gifts"
)

/** One gift that a user holds. The same record follows the gift when it is given away. */
data class OwnedGift(val id: String, val itemId: String, val name: String, val fromName: String, val at: Long, val hidden: Boolean = false)

data class GiftSale(val itemId: String, val price: Long)

/**
 * Gifts (see firestore.rules):
 *   gifts/{itemId}       -> the shop, filled by the Owner
 *   ownedGifts/{id}      -> a bought gift; "holder" is the one person who has it now
 *   giftSales/{id}       -> one record per purchase, for the Owner
 */
class CloudGiftService {
    private val db = FirebaseFirestore.getInstance()
    private val shop = db.collection("gifts")
    private val owned = db.collection("ownedGifts")
    private val sales = db.collection("giftSales")

    /** The built-in sections and the ones the Owner added with "+" (giftSections/main). */
    fun observeSections(): Flow<Live<List<Pair<String, String>>>> =
        db.collection("giftSections").document("main").live { d ->
            val custom = (d.get("items") as? List<*>).orEmpty().mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                val key = map["key"] as? String ?: return@mapNotNull null
                val label = map["label"] as? String ?: return@mapNotNull null
                key to label
            }
            GiftSections + custom
        }

    /** Owner only: a new section of the Gift Shop with the name the Owner gives. */
    suspend fun addSection(label: String): Result<Unit> = cloudCall {
        val clean = label.trim().take(30)
        require(clean.isNotBlank()) { "Enter the section name" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            val ref = db.collection("giftSections").document("main")
            val items = (ref.get().await().get("items") as? List<*>).orEmpty()
                .filterIsInstance<Map<*, *>>().map { mapOf("key" to it["key"], "label" to it["label"]) }
            check(items.size < 30) { "At most 30 added sections" }
            check(items.none { (it["label"] as? String).equals(clean, true) } &&
                GiftSections.none { it.second.equals(clean, true) }) { "This section already exists" }
            val key = "c" + System.currentTimeMillis().toString(36)
            ref.set(mapOf("items" to items + mapOf("key" to key, "label" to clean))).await()
            Unit
        }
    }

    /** Owner only: removes an added section. Its gifts stay in the shop, under All. */
    suspend fun removeSection(key: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val ref = db.collection("giftSections").document("main")
            val items = (ref.get().await().get("items") as? List<*>).orEmpty()
                .filterIsInstance<Map<*, *>>().filter { it["key"] != key }
                .map { mapOf("key" to it["key"], "label" to it["label"]) }
            ref.set(mapOf("items" to items)).await()
            Unit
        }
    }

    fun observeShop(): Flow<Live<List<Gift>>> =
        shop.live { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                val name = doc.getString("name") ?: return@mapNotNull null
                Gift(
                    id = doc.id,
                    name = name,
                    price = doc.getLong("price") ?: 1L,
                    enabled = doc.getBoolean("enabled") ?: true,
                    image = doc.getBlob("image")?.toBytes(),
                    section = doc.getString("section").orEmpty()
                )
            }.sortedBy { it.name.lowercase() }
        }

    fun observeOwned(uid: String): Flow<Live<List<OwnedGift>>> =
        owned.whereEqualTo("holder", uid).limit(OWNED_LIMIT).live { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                val itemId = doc.getString("itemId") ?: return@mapNotNull null
                OwnedGift(
                    id = doc.id,
                    itemId = itemId,
                    name = doc.getString("name").orEmpty(),
                    fromName = doc.getString("fromName").orEmpty(),
                    at = doc.timeOf("at"),
                    hidden = doc.getBoolean("hidden") == true
                )
            }.sortedByDescending { it.at }
        }

    /** A gift stays for life. The coins are taken in the same write. */
    suspend fun buy(uid: String, item: Gift): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val wallet = db.collection("wallets").document(uid)
            val coins = wallet.get(Source.SERVER).await().getLong("coins") ?: 0L
            check(coins >= item.price) { "Not enough coins. You need: ${item.price}" }
            val gift = owned.document()
            db.runBatch { batch ->
                batch.set(
                    gift,
                    mapOf(
                        "holder" to uid,
                        "itemId" to item.id,
                        "name" to item.name,
                        "price" to item.price,
                        "at" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    sales.document(gift.id),
                    mapOf(
                        "userId" to uid,
                        "itemId" to item.id,
                        "price" to item.price,
                        "at" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    wallet,
                    mapOf("coins" to FieldValue.increment(-item.price), "lastPurchase" to "gift/${gift.id}")
                )
            }.await()
            Unit
        }
    }

    /** A gift earned with video ads. */
    suspend fun buyWithAds(uid: String, item: Gift): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val gift = owned.document("ad_" + owned.document().id)
            val ads = CloudAdGoalService()
            db.runTransaction { tx ->
                val ticket = AdTicket.read(tx, ads, uid, "gift." + item.id)
                tx.set(
                    gift,
                    mapOf(
                        "holder" to uid, "itemId" to item.id, "name" to item.name,
                        "price" to item.price, "at" to FieldValue.serverTimestamp()
                    )
                )
                ticket.spendNow()
            }.await()
            Unit
        }
    }

    /** Gives a gift to a friend. Only the holder changes, so exactly one person ever has it. */
    suspend fun give(fromUid: String, toUid: String, giftId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val myName = db.collection("users").document(fromUid).get().await().getString("name")
                ?: error("Your profile was not found online")
            owned.document(giftId).update(
                mapOf(
                    "holder" to toUid,
                    "from" to fromUid,
                    "fromName" to myName,
                    "pairId" to listOf(fromUid, toUid).sorted().joinToString("_"),
                    "at" to FieldValue.serverTimestamp()
                )
            ).await()
            Unit
        }
    }

    /** Level 16 only (the rules check it): hides a gift from the holder's Info, or shows it again. */
    suspend fun setHidden(giftId: String, hidden: Boolean): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            owned.document(giftId).update("hidden", hidden).await()
            Unit
        }
    }

    suspend fun delete(giftId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            owned.document(giftId).delete().await()
            Unit
        }
    }

    // ------------------------------------------------------------ Owner

    suspend fun saveItem(
        id: String?,
        name: String,
        price: Long,
        enabled: Boolean,
        image: ByteArray?,
        section: String? = null
    ): Result<Unit> = cloudCall {
        val cleanName = name.trim().take(40)
        require(cleanName.isNotBlank()) { "Enter the gift name" }
        require(price >= 1L) { "The price must be at least 1 coin" }
        require(id != null || image != null) { "Choose a picture" }
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val ref = if (id == null) shop.document() else shop.document(id)
            val data = mutableMapOf<String, Any>("name" to cleanName, "price" to price, "enabled" to enabled)
            if (image != null) data["image"] = Blob.fromBytes(image)
            if (section != null) data["section"] = section
            ref.set(data, SetOptions.merge()).await()
            Unit
        }
    }

    /**
     * Puts the app's own animated gifts that are missing into the shop, all at [price]. Their
     * pictures are inside the app, so the records have none.
     */
    suspend fun addLiveGifts(price: Long): Result<Unit> = cloudCall {
        require(price >= 1L) { "The price must be at least 1 coin" }
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val saved = shop.get(Source.SERVER).await().documents.map { it.id }.toSet()
            val batch = db.batch()
            LiveGifts.all.filter { it.id !in saved }.forEach {
                batch.set(shop.document(it.id), mapOf("name" to it.name, "price" to price, "enabled" to true, "section" to "animated"))
            }
            batch.commit().await()
            Unit
        }
    }

    /** A gift that was ever bought cannot be deleted; it can only be disabled. */
    suspend fun deleteItem(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val sold = sales.whereEqualTo("itemId", id).limit(1).get().await()
            check(sold.isEmpty) { "This gift has been bought. It cannot be deleted, only disabled." }
            val cannon = db.collection("cannonConfig").document("main").get(Source.SERVER).await()
            val inBarrels = listOf("barrel", "armored", "goldArmored").any { list ->
                (cannon.get(list) as? List<*>).orEmpty().any { (it as? Map<*, *>)?.get("id") == id }
            }
            check(!inBarrels) { "This gift is in the Cannon barrels. Remove it there first." }
            val won = owned.whereEqualTo("itemId", id).limit(1).get().await()
            check(won.isEmpty) { "Someone has this gift. It cannot be deleted, only disabled." }
            shop.document(id).delete().await()
            Unit
        }
    }

    suspend fun loadSales(): Result<List<GiftSale>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            sales.orderBy("at", Query.Direction.DESCENDING).limit(SALES_LIMIT).get().await().documents.map {
                GiftSale(it.getString("itemId").orEmpty(), it.getLong("price") ?: 0L)
            }
        }
    }

    private companion object {
        const val OWNED_LIMIT = 200L
        const val SALES_LIMIT = 500L
    }
}
