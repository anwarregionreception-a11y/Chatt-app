package com.example.data.remote

import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** The avatar choice of a user. [base] is the free lifetime avatar (1..6, or 0 if not chosen yet). */
data class AvatarState(
    val base: Int = 0,
    val costumeKey: String = "",
    val purchaseId: String = "",
    val costumeUntil: Long = 0L
) {
    /** What is drawn on the stage: the active costume, otherwise the free avatar. */
    fun key(now: Long, fallbackBase: Int): String =
        if (costumeKey.isNotBlank() && costumeUntil > now) costumeKey
        else "b${if (base in 1..6) base else fallbackBase}"
}

/**
 * A costume in the shop. Keys: "b1".."b6" are the built-in avatars, "c_<id>" are costumes added by the Owner.
 */
class Costume(
    val key: String,
    val name: String,
    val price: Long,
    val days: Long,
    val enabled: Boolean,
    val thumb: ByteArray?
)

data class CostumePurchase(
    val id: String,
    val key: String,
    val name: String,
    val price: Long,
    val days: Long,
    val boughtAt: Long
) {
    val until: Long get() = boughtAt + days * DAY_MS
}

class Gift(
    val id: String,
    val name: String,
    val price: Long,
    val enabled: Boolean,
    val image: ByteArray?
)

/** A gift that one user owns. The same id follows the gift when it is handed to a friend. */
data class OwnedGift(val id: String, val giftId: String, val name: String, val from: String, val at: Long)

/** The profile text shown in Info. */
data class ProfileText(val bio: String = "", val gender: String = "")

/**
 * Avatars, costumes, gifts and the profile text.
 *
 * Firestore layout (see firestore.rules):
 *   avatars/{uid}                    -> n (free avatar, chosen once), c / cp / cu (active costume)
 *   users/{uid}/costumes/{id}        -> bought costumes (15 days by default)
 *   costumes/{id}, costumeImages/{id}-> costumes added by the Owner
 *   gifts/{id}                       -> gift catalogue (small picture inside)
 *   users/{uid}/gifts/{instanceId}   -> gifts a user owns; handing one over moves the document
 *   profiles/{uid}                   -> bio and gender
 */
class CloudWardrobeService {
    private val db = FirebaseFirestore.getInstance()
    private val costumes = db.collection("costumes")
    private val costumeImages = db.collection("costumeImages")
    private val gifts = db.collection("gifts")
    private val keyCache = ConcurrentHashMap<String, String>()

    private fun avatarDoc(uid: String) = db.collection("avatars").document(uid)
    private fun myCostumes(uid: String) = db.collection("users").document(uid).collection("costumes")
    private fun myGifts(uid: String) = db.collection("users").document(uid).collection("gifts")

    // ------------------------------------------------------------ Avatar

    fun observeAvatar(uid: String): Flow<Live<AvatarState>> =
        avatarDoc(uid).live { doc ->
            AvatarState(
                base = doc.getLong("n")?.toInt() ?: 0,
                costumeKey = doc.getString("c").orEmpty(),
                purchaseId = doc.getString("cp").orEmpty(),
                costumeUntil = doc.timeOf("cu")
            )
        }

    /** The free avatar can be chosen only once in a lifetime. */
    suspend fun chooseFreeAvatar(uid: String, number: Int): Result<Unit> = cloudCall {
        require(number in 1..6) { "Avatar ghalat hai" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            val existing = avatarDoc(uid).get(Source.SERVER).await()
            check(!existing.exists() || existing.getLong("n") == null) { "Free avatar aap pehle chun chuke hain" }
            avatarDoc(uid).set(mapOf("n" to number.toLong())).await()
            keyCache.remove(uid)
            Unit
        }
    }

    fun cachedKey(uid: String): String = keyCache[uid] ?: "b${defaultAvatar(uid)}"

    /** The key of the avatar to draw for a user, read once and remembered. */
    suspend fun loadKey(uid: String): String {
        keyCache[uid]?.let { return it }
        val state = withTimeoutOrNull(CLOUD_TIMEOUT_MS) {
            try {
                val doc = avatarDoc(uid).get().await()
                AvatarState(
                    base = doc.getLong("n")?.toInt() ?: 0,
                    costumeKey = doc.getString("c").orEmpty(),
                    costumeUntil = doc.timeOf("cu")
                )
            } catch (e: Exception) {
                null
            }
        }
        val key = (state ?: AvatarState()).key(System.currentTimeMillis(), defaultAvatar(uid))
        keyCache[uid] = key
        return key
    }

    fun defaultAvatar(uid: String): Int = abs(uid.hashCode() % 6) + 1

    // ------------------------------------------------------------ Costume shop

    fun observeCostumes(): Flow<Live<List<Costume>>> =
        costumes.live { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                val name = doc.getString("name") ?: return@mapNotNull null
                Costume(
                    key = "c_${doc.id}",
                    name = name,
                    price = doc.getLong("price") ?: 1L,
                    days = doc.getLong("days") ?: 15L,
                    enabled = doc.getBoolean("enabled") ?: true,
                    thumb = doc.getBlob("thumb")?.toBytes()
                )
            }.sortedBy { it.name.lowercase() }
        }

    fun observeMyCostumes(uid: String): Flow<Live<List<CostumePurchase>>> =
        myCostumes(uid).orderBy("boughtAt", Query.Direction.DESCENDING).limit(50L).live { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                val key = doc.getString("cid") ?: return@mapNotNull null
                CostumePurchase(
                    id = doc.id,
                    key = key,
                    name = doc.getString("name").orEmpty(),
                    price = doc.getLong("price") ?: 0L,
                    days = doc.getLong("days") ?: 0L,
                    boughtAt = doc.timeOf("boughtAt")
                )
            }
        }

    suspend fun loadCostumeImage(id: String): Result<ByteArray> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            costumeImages.document(id).get().await().getBlob("data")?.toBytes()
                ?: error("Costume ki picture nahi mili")
        }
    }

    /** Buys a costume for [item].days days and wears it. The coins are taken in the same write. */
    suspend fun buyCostume(uid: String, item: Costume): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val wallet = db.collection("wallets").document(uid)
            val coins = wallet.get(Source.SERVER).await().getLong("coins") ?: 0L
            check(coins >= item.price) { "Aap ke paas itne coins nahi hain. Chahiye: ${item.price}" }
            val purchase = myCostumes(uid).document()
            db.runBatch { batch ->
                batch.set(
                    purchase,
                    mapOf(
                        "cid" to item.key,
                        "name" to item.name.take(40),
                        "price" to item.price,
                        "days" to item.days,
                        "boughtAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("shopSales").document(purchase.id),
                    mapOf(
                        "kind" to "costume",
                        "uid" to uid,
                        "itemId" to item.key,
                        "name" to item.name.take(40),
                        "price" to item.price,
                        "at" to FieldValue.serverTimestamp()
                    )
                )
                if (item.price > 0L) batch.update(wallet, "coins", FieldValue.increment(-item.price))
            }.await()
            wearNow(uid, purchase.id)
        }
    }

    suspend fun wearCostume(uid: String, purchaseId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) { wearNow(uid, purchaseId) }
    }

    private suspend fun wearNow(uid: String, purchaseId: String) {
        val doc = myCostumes(uid).document(purchaseId).get(Source.SERVER).await()
        val key = doc.getString("cid") ?: error("Purchase nahi mili")
        val boughtAt = doc.getTimestamp("boughtAt") ?: error("Purchase ka waqt nahi mila")
        val days = doc.getLong("days") ?: 0L
        val until = Timestamp(boughtAt.seconds + days * 86_400L, boughtAt.nanoseconds)
        check(until.seconds * 1000L > System.currentTimeMillis()) { "Yeh costume expire ho chuka hai" }
        avatarDoc(uid).update(mapOf("c" to key, "cp" to purchaseId, "cu" to until)).await()
        keyCache.remove(uid)
    }

    suspend fun backToFreeAvatar(uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            avatarDoc(uid).update(mapOf("c" to "", "cp" to "", "cu" to FieldValue.delete())).await()
            keyCache.remove(uid)
            Unit
        }
    }

    // ------------------------------------------------------------ Owner: costume catalogue

    suspend fun saveCostume(
        id: String?,
        name: String,
        price: Long,
        days: Long,
        enabled: Boolean,
        image: ByteArray?,
        thumb: ByteArray?
    ): Result<String> = cloudCall {
        val cleanName = name.trim().take(40)
        require(cleanName.isNotBlank()) { "Costume ka naam likhein" }
        require(price >= 0L) { "Price ghalat hai" }
        require(days in 1L..3650L) { "Din 1 se 3650 ke beech hon" }
        require(id != null || (image != null && thumb != null)) { "Picture chunein" }
        withTimeout(CLOUD_TIMEOUT_MS * 4) {
            val ref = if (id == null) costumes.document() else costumes.document(id)
            val data = mutableMapOf<String, Any>(
                "name" to cleanName,
                "price" to price,
                "days" to days,
                "enabled" to enabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (thumb != null) data["thumb"] = Blob.fromBytes(thumb)
            db.runBatch { batch ->
                batch.set(ref, data, SetOptions.merge())
                if (image != null) {
                    batch.set(costumeImages.document(ref.id), mapOf("data" to Blob.fromBytes(image)))
                }
            }.await()
            ref.id
        }
    }

    suspend fun setCostumeEnabled(id: String, enabled: Boolean): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            costumes.document(id).update("enabled", enabled).await()
            Unit
        }
    }

    suspend fun deleteCostume(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val sold = db.collection("shopSales").whereEqualTo("itemId", "c_$id").limit(1).get().await()
            check(sold.isEmpty) { "Yeh costume khareeda ja chuka hai. Isay delete nahi, sirf disable karein." }
            db.runBatch { batch ->
                batch.delete(costumes.document(id))
                batch.delete(costumeImages.document(id))
            }.await()
            Unit
        }
    }

    // ------------------------------------------------------------ Gifts

    fun observeGiftCatalogue(): Flow<Live<List<Gift>>> =
        gifts.live { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                val name = doc.getString("name") ?: return@mapNotNull null
                Gift(
                    id = doc.id,
                    name = name,
                    price = doc.getLong("price") ?: 1L,
                    enabled = doc.getBoolean("enabled") ?: true,
                    image = doc.getBlob("image")?.toBytes()
                )
            }.sortedBy { it.name.lowercase() }
        }

    fun observeOwnedGifts(uid: String): Flow<Live<List<OwnedGift>>> =
        myGifts(uid).orderBy("at", Query.Direction.DESCENDING).limit(100L).live { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                val giftId = doc.getString("giftId") ?: return@mapNotNull null
                OwnedGift(
                    id = doc.id,
                    giftId = giftId,
                    name = doc.getString("name").orEmpty(),
                    from = doc.getString("from").orEmpty(),
                    at = doc.timeOf("at")
                )
            }
        }

    /** A gift is kept for life, until the owner deletes it or hands it to a friend. */
    suspend fun buyGift(uid: String, gift: Gift): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val wallet = db.collection("wallets").document(uid)
            val coins = wallet.get(Source.SERVER).await().getLong("coins") ?: 0L
            check(coins >= gift.price) { "Aap ke paas itne coins nahi hain. Chahiye: ${gift.price}" }
            val instance = myGifts(uid).document()
            db.runBatch { batch ->
                batch.set(
                    instance,
                    mapOf(
                        "giftId" to gift.id,
                        "name" to gift.name.take(40),
                        "price" to gift.price,
                        "from" to "",
                        "at" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("shopSales").document(instance.id),
                    mapOf(
                        "kind" to "gift",
                        "uid" to uid,
                        "itemId" to gift.id,
                        "name" to gift.name.take(40),
                        "price" to gift.price,
                        "at" to FieldValue.serverTimestamp()
                    )
                )
                if (gift.price > 0L) batch.update(wallet, "coins", FieldValue.increment(-gift.price))
            }.await()
            Unit
        }
    }

    /** Hands a gift to a friend: it leaves this user and appears at the friend in the same write. */
    suspend fun sendGift(fromUid: String, toUid: String, gift: OwnedGift, price: Long): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            db.runBatch { batch ->
                batch.delete(myGifts(fromUid).document(gift.id))
                batch.set(
                    myGifts(toUid).document(gift.id),
                    mapOf(
                        "giftId" to gift.giftId,
                        "name" to gift.name.take(40),
                        "price" to price,
                        "from" to fromUid,
                        "at" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Unit
        }
    }

    suspend fun deleteOwnedGift(uid: String, giftInstanceId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            myGifts(uid).document(giftInstanceId).delete().await()
            Unit
        }
    }

    // ------------------------------------------------------------ Owner: gift catalogue

    suspend fun saveGift(
        id: String?,
        name: String,
        price: Long,
        enabled: Boolean,
        image: ByteArray?
    ): Result<String> = cloudCall {
        val cleanName = name.trim().take(40)
        require(cleanName.isNotBlank()) { "Gift ka naam likhein" }
        require(price >= 0L) { "Price ghalat hai" }
        require(id != null || image != null) { "Picture chunein" }
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val ref = if (id == null) gifts.document() else gifts.document(id)
            val data = mutableMapOf<String, Any>(
                "name" to cleanName,
                "price" to price,
                "enabled" to enabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (image != null) data["image"] = Blob.fromBytes(image)
            ref.set(data, SetOptions.merge()).await()
            ref.id
        }
    }

    suspend fun setGiftEnabled(id: String, enabled: Boolean): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            gifts.document(id).update("enabled", enabled).await()
            Unit
        }
    }

    suspend fun deleteGift(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val sold = db.collection("shopSales").whereEqualTo("itemId", id).limit(1).get().await()
            check(sold.isEmpty) { "Yeh gift khareeda ja chuka hai. Isay delete nahi, sirf disable karein." }
            gifts.document(id).delete().await()
            Unit
        }
    }

    // ------------------------------------------------------------ Bio and gender

    fun observeProfileText(uid: String): Flow<Live<ProfileText>> =
        db.collection("profiles").document(uid).live { doc ->
            ProfileText(bio = doc.getString("bio").orEmpty(), gender = doc.getString("gender").orEmpty())
        }

    suspend fun saveProfileText(uid: String, bio: String, gender: String): Result<Unit> = cloudCall {
        require(gender in GENDERS) { "Gender chunein" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("profiles").document(uid)
                .set(mapOf("bio" to bio.trim().take(150), "gender" to gender)).await()
            Unit
        }
    }

    companion object {
        val GENDERS = listOf("", "male", "female", "other")
    }
}
