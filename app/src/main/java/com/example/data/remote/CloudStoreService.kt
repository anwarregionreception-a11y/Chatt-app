package com.example.data.remote

import com.example.domain.AvatarLooks
import com.example.domain.CrownStyle
import com.example.domain.Crowns
import com.example.domain.TeleportStyle
import com.example.domain.Teleports
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withTimeout

/** A background in the shop. [thumb] is a small preview picture. */
class BackgroundItem(
    val id: String,
    val name: String,
    val description: String,
    val price: Long,
    val days: Long,
    val enabled: Boolean,
    val thumb: ByteArray?
)

/** One purchase of a background by a group. Expiry is worked out from the server time of the purchase. */
data class BgPurchase(
    val id: String,
    val bgId: String,
    val bgName: String,
    val userId: String,
    val price: Long,
    val days: Long,
    val boughtAt: Long
) {
    val until: Long get() = boughtAt + days * DAY_MS
}

data class BgSale(
    val id: String,
    val groupId: String,
    val groupName: String,
    val bgId: String,
    val bgName: String,
    val price: Long,
    val at: Long
)

/** Coins that one user added to a group's fund. */
data class Donation(val id: String, val uid: String, val name: String, val coins: Long, val at: Long)

data class VisitedGroup(val groupId: String, val name: String, val at: Long)

/** [free] is the lifetime choice (0 = not chosen yet). A bought avatar replaces it until [until]. */
data class AvatarState(
    val free: Int,
    val activeId: String,
    val purchaseId: String,
    val until: Long,
    val teleportId: String = "",
    val teleportUntil: Long = 0L,
    val crown: String = ""
) {
    fun isBoughtActive(now: Long): Boolean =
        // "costume_" avatars were taken out of the app; whoever bought one gets the free one back
        activeId.isNotBlank() && !activeId.startsWith("costume_") && until > now

    /** The teleport this user appears with: a bought one until it runs out, then the free one. */
    fun teleport(now: Long): TeleportStyle =
        (if (teleportUntil > now) Teleports.of(teleportId) else null) ?: Teleports.classic

    /** The id of the avatar to show for this user. */
    fun look(uid: String, now: Long): String = when {
        isBoughtActive(now) -> activeId
        free > 0 -> AvatarLooks.builtin(free)
        else -> AvatarLooks.builtin(AvatarLooks.defaultNumber(uid))
    }
}

/** An avatar that can be bought for some days. [thumb] is null for the built-in ones. */
class AvatarItem(
    val id: String,
    val name: String,
    val price: Long,
    val days: Long,
    val enabled: Boolean,
    val thumb: ByteArray?,
    /** "male", "female" or "level16"; blank shows in both the male and female sections. */
    val section: String = ""
)

data class AvatarPurchase(
    val id: String,
    val itemId: String,
    val days: Long,
    val boughtAt: Long
) {
    val until: Long get() = boughtAt + days * DAY_MS
}

data class AvatarSale(val itemId: String, val price: Long)


const val DAY_MS = 24L * 60L * 60L * 1000L

/**
 * Favourite groups, recently visited groups, avatars and the shops.
 *
 * Firestore layout (see firestore.rules):
 *   groups/{id}/favorites/{uid}          -> one record per favourite
 *   avatars/{uid}/teleports/{id}         -> bought teleports (the chosen one is in avatars/{uid})
 *   avatars/{uid}/crowns/{crownId}       -> bought crowns (the one worn is in avatars/{uid})
 *   groups/{id}/purchases/{id}           -> bought backgrounds of a group
 *   users/{uid}/favoriteGroups/{groupId} -> the user's own favourite list
 *   users/{uid}/visits/{groupId}         -> recently visited groups
 *   avatars/{uid}                        -> n = free choice (once), active bought avatar
 *   avatars/{uid}/purchases/{id}         -> bought avatars
 *   avatarShop/{id}, avatarImages/{id}   -> avatars uploaded by the Owner
 *   avatarSales/{purchaseId}             -> sale records for the Owner's reports
 *   backgrounds/{id}                     -> catalogue entry with a small preview
 *   backgroundImages/{id}                -> the full picture, loaded only when needed
 *   bgSales/{purchaseId}                 -> sale records for the Owner's reports
 */
class CloudStoreService {
    private val db = FirebaseFirestore.getInstance()
    private val catalogue = db.collection("backgrounds")
    private val images = db.collection("backgroundImages")
    private val avatarShop = db.collection("avatarShop")
    private val avatarImages = db.collection("avatarImages")

    private fun group(id: String) = db.collection("groups").document(id)
    private fun purchases(groupId: String) = group(groupId).collection("purchases")

    // ------------------------------------------------------------ Favourites and visits

    fun observeIsFavorite(groupId: String, uid: String): Flow<Live<Boolean>> =
        group(groupId).collection("favorites").document(uid).live { it.exists() }

    fun observeFavoriteIds(uid: String): Flow<Live<Set<String>>> =
        db.collection("users").document(uid).collection("favoriteGroups")
            .live { snapshot -> snapshot.documents.map { it.id }.toSet() }

    fun observeVisits(uid: String): Flow<Live<List<VisitedGroup>>> =
        db.collection("users").document(uid).collection("visits")
            .orderBy("at", Query.Direction.DESCENDING)
            .limit(VISIT_LIMIT)
            .live { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val name = doc.getString("name") ?: return@mapNotNull null
                    VisitedGroup(doc.id, name, doc.timeOf("at"))
                }
            }

    /**
     * Adds or removes a favourite. A transaction keeps the record and the group's counter
     * together, so a user can favourite a group only once and the count never goes below zero.
     */
    suspend fun setFavorite(groupId: String, groupName: String, uid: String, add: Boolean): Result<Unit> =
        cloudCall {
            withTimeout(CLOUD_TIMEOUT_MS) {
                val favourite = group(groupId).collection("favorites").document(uid)
                val mine = db.collection("users").document(uid).collection("favoriteGroups").document(groupId)
                val target = group(groupId)
                db.runTransaction { transaction ->
                    val exists = transaction.get(favourite).exists()
                    if (add && !exists) {
                        transaction.set(favourite, mapOf("createdAt" to FieldValue.serverTimestamp()))
                        transaction.set(
                            mine,
                            mapOf("name" to groupName, "at" to FieldValue.serverTimestamp())
                        )
                        transaction.update(target, "favoriteCount", FieldValue.increment(1))
                    } else if (!add && exists) {
                        transaction.delete(favourite)
                        transaction.delete(mine)
                        transaction.update(target, "favoriteCount", FieldValue.increment(-1))
                    }
                    true
                }.await()
                Unit
            }
        }

    suspend fun recordVisit(uid: String, groupId: String, name: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("users").document(uid).collection("visits").document(groupId)
                .set(mapOf("name" to name, "at" to FieldValue.serverTimestamp())).await()
            Unit
        }
    }

    /** Members who opened the group in the last few minutes. Read once, not live, to save reads. */
    suspend fun onlineIn(groupId: String): Result<Long> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val cutoff = System.currentTimeMillis() - CloudAccountService.ACTIVITY_WINDOW_MS
            db.collection("activity").whereEqualTo("groupId", groupId).limit(300)
                .get().await().documents.count { it.timeOf("at") > cutoff }.toLong()
        }
    }

    /** The users who opened the group in the last few minutes (ids only). */
    suspend fun onlineUserIds(groupId: String): Result<List<String>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val cutoff = System.currentTimeMillis() - CloudAccountService.ACTIVITY_WINDOW_MS
            db.collection("activity").whereEqualTo("groupId", groupId).limit(300)
                .get().await().documents.filter { it.timeOf("at") > cutoff }.map { it.id }
        }
    }

    suspend fun setOnlineView(groupId: String, view: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            group(groupId).update("onlineView", view).await()
            Unit
        }
    }

    // ------------------------------------------------------------ Group settings

    suspend fun setWeather(groupId: String, weather: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            group(groupId).update("weather", weather).await()
            Unit
        }
    }

    suspend fun editGroup(groupId: String, name: String, description: String): Result<Unit> = cloudCall {
        val cleanName = name.trim().take(40)
        require(cleanName.isNotBlank()) { "Enter the group name" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            group(groupId).update(
                mapOf("name" to cleanName, "description" to description.trim().take(200))
            ).await()
            Unit
        }
    }

    /** Goes back to the free blank background. Bought backgrounds stay in "My Backgrounds". */
    suspend fun restoreDefaultBackground(groupId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            group(groupId).update(
                mapOf("bgId" to "", "bgPid" to "", "bgUntil" to FieldValue.delete())
            ).await()
            Unit
        }
    }

    suspend fun activateBackground(groupId: String, purchaseId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            activateNow(groupId, purchaseId)
        }
    }

    private suspend fun activateNow(groupId: String, purchaseId: String) {
        val doc = purchases(groupId).document(purchaseId).get(Source.SERVER).await()
        val bgId = doc.getString("bgId") ?: error("Purchase not found")
        val boughtAt = doc.getTimestamp("boughtAt") ?: error("Purchase time not found")
        val days = doc.getLong("days") ?: 0L
        val until = Timestamp(boughtAt.seconds + days * 86_400L, boughtAt.nanoseconds)
        check(until.seconds * 1000L > System.currentTimeMillis()) { "This background has expired" }
        group(groupId).update(
            mapOf("bgId" to bgId, "bgPid" to purchaseId, "bgUntil" to until)
        ).await()
    }

    // ------------------------------------------------------------ Shop

    fun observeCatalog(): Flow<Live<List<BackgroundItem>>> =
        catalogue.live { snapshot ->
            snapshot.documents.mapNotNull { it.toItem() }.sortedBy { it.name.lowercase() }
        }

    fun observePurchases(groupId: String): Flow<Live<List<BgPurchase>>> =
        purchases(groupId).orderBy("boughtAt", Query.Direction.DESCENDING).limit(PURCHASE_LIMIT)
            .live { snapshot -> snapshot.documents.mapNotNull { it.toPurchase() } }

    suspend fun loadBackgroundImage(id: String): Result<ByteArray> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            images.document(id).get().await().getBlob("data")?.toBytes()
                ?: error("Background picture not found")
        }
    }

    /**
     * Buys a background for a group: takes the coins, records the purchase and the sale in one
     * write that the rules check, then makes it the active background.
     */
    /** A group background earned with video ads, for the days the Owner set. */
    suspend fun buyBackgroundWithAds(groupId: String, uid: String, item: BackgroundItem): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val purchase = purchases(groupId).document("ad_" + db.collection("x").document().id)
            val ads = CloudAdGoalService()
            db.runTransaction { tx ->
                val ticket = AdTicket.read(tx, ads, uid, "background." + item.id)
                check(ticket.days >= 1L) { "The Owner has not set the days yet" }
                tx.set(
                    purchase,
                    mapOf(
                        "bgId" to item.id, "bgName" to item.name.take(40), "userId" to uid,
                        "price" to 0L, "days" to ticket.days, "boughtAt" to FieldValue.serverTimestamp()
                    )
                )
                ticket.spendNow()
            }.await()
            Unit
        }
    }

    suspend fun buyBackground(
        groupId: String,
        groupName: String,
        uid: String,
        item: BackgroundItem,
        /** Pay from the group fund (group owner only) instead of the own wallet. */
        fromFund: Boolean = false
    ): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val wallet = db.collection("wallets").document(uid)
            val target = db.collection("groups").document(groupId)
            if (fromFund) {
                val fund = target.get(Source.SERVER).await().getLong("fund") ?: 0L
                check(fund >= item.price) { "Not enough coins in the group fund. Needed: ${item.price}" }
            } else {
                val coins = wallet.get(Source.SERVER).await().getLong("coins") ?: 0L
                check(coins >= item.price) { "Not enough coins. You need: ${item.price}" }
            }
            val purchase = purchases(groupId).document()
            db.runBatch { batch ->
                val record = mutableMapOf<String, Any>(
                    "bgId" to item.id,
                    "bgName" to item.name.take(40),
                    "userId" to uid,
                    "price" to item.price,
                    "days" to item.days,
                    "boughtAt" to FieldValue.serverTimestamp()
                )
                if (fromFund) record["fromFund"] = true
                batch.set(purchase, record)
                batch.set(
                    db.collection("bgSales").document(purchase.id),
                    mapOf(
                        "groupId" to groupId,
                        "groupName" to groupName.take(40),
                        "userId" to uid,
                        "bgId" to item.id,
                        "bgName" to item.name.take(40),
                        "price" to item.price,
                        "at" to FieldValue.serverTimestamp()
                    )
                )
                // The purchase id in the wallet ties these coins to this purchase only
                if (fromFund) {
                    batch.update(
                        target,
                        mapOf("fund" to FieldValue.increment(-item.price), "lastFundUse" to purchase.id)
                    )
                } else {
                    batch.update(
                        wallet,
                        mapOf(
                            "coins" to FieldValue.increment(-item.price),
                            "lastPurchase" to "bg/$groupId/${purchase.id}"
                        )
                    )
                }
            }.await()
            activateNow(groupId, purchase.id)
        }
    }

    // ------------------------------------------------------------ Group fund

    fun observeDonations(groupId: String): Flow<Live<List<Donation>>> =
        db.collection("groups").document(groupId).collection("donations")
            .orderBy("at", Query.Direction.DESCENDING).limit(DONATION_LIMIT)
            .live { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val donor = doc.getString("uid") ?: return@mapNotNull null
                    Donation(
                        doc.id, donor, doc.getString("name").orEmpty(),
                        doc.getLong("coins") ?: 0L, doc.timeOf("at")
                    )
                }
            }

    /** Moves coins from the user's wallet into the group fund, with a record of who and when. */
    suspend fun donate(groupId: String, uid: String, coins: Long): Result<Unit> = cloudCall {
        require(coins > 0L) { "Enter coins" }
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val wallet = db.collection("wallets").document(uid)
            val have = wallet.get(Source.SERVER).await().getLong("coins") ?: 0L
            check(have >= coins) { "You only have $have coins" }
            val name = db.collection("users").document(uid).get().await().getString("name")
                ?: error("Your profile was not found online")
            val target = db.collection("groups").document(groupId)
            val donation = target.collection("donations").document()
            db.runBatch { batch ->
                batch.set(
                    donation,
                    mapOf(
                        "uid" to uid,
                        "name" to name,
                        "coins" to coins,
                        "at" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    target,
                    mapOf("fund" to FieldValue.increment(coins), "lastDonation" to donation.id)
                )
                batch.update(
                    wallet,
                    mapOf(
                        "coins" to FieldValue.increment(-coins),
                        "lastPurchase" to "fund/$groupId/${donation.id}"
                    )
                )
            }.await()
            Unit
        }
    }

    suspend fun setFundPublic(groupId: String, public: Boolean): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("groups").document(groupId).update("fundPublic", public).await()
            Unit
        }
    }

    // ------------------------------------------------------------ Owner: catalogue and reports

    /** Creates or changes a catalogue entry. Pass [image] and [thumb] only for a new picture. */
    suspend fun saveBackground(
        id: String?,
        name: String,
        description: String,
        price: Long,
        days: Long,
        enabled: Boolean,
        image: ByteArray?,
        thumb: ByteArray?
    ): Result<String> = cloudCall {
        val cleanName = name.trim().take(40)
        require(cleanName.isNotBlank()) { "Enter the background name" }
        require(price >= 0L) { "Wrong price" }
        require(days in 1L..3650L) { "Days must be between 1 and 3650" }
        require(id != null || (image != null && thumb != null)) { "Choose a picture" }
        withTimeout(CLOUD_TIMEOUT_MS * 4) {
            val ref = if (id == null) catalogue.document() else catalogue.document(id)
            val data = mutableMapOf<String, Any>(
                "name" to cleanName,
                "description" to description.trim().take(200),
                "price" to price,
                "days" to days,
                "enabled" to enabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (thumb != null) data["thumb"] = Blob.fromBytes(thumb)
            db.runBatch { batch ->
                batch.set(ref, data, SetOptions.merge())
                if (image != null) {
                    batch.set(images.document(ref.id), mapOf("data" to Blob.fromBytes(image)))
                }
            }.await()
            ref.id
        }
    }

    suspend fun setBackgroundEnabled(id: String, enabled: Boolean): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            catalogue.document(id).update("enabled", enabled).await()
            Unit
        }
    }

    /** A background that was ever bought cannot be deleted; it can only be disabled. */
    suspend fun deleteBackground(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val sold = db.collection("bgSales").whereEqualTo("bgId", id).limit(1).get().await()
            check(sold.isEmpty) { "This background has been bought. It cannot be deleted, only disabled." }
            db.runBatch { batch ->
                batch.delete(catalogue.document(id))
                batch.delete(images.document(id))
            }.await()
            Unit
        }
    }

    suspend fun loadSales(): Result<List<BgSale>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            db.collection("bgSales").orderBy("at", Query.Direction.DESCENDING).limit(SALES_LIMIT)
                .get().await().documents.mapNotNull { doc ->
                    val groupId = doc.getString("groupId") ?: return@mapNotNull null
                    BgSale(
                        id = doc.id,
                        groupId = groupId,
                        groupName = doc.getString("groupName").orEmpty(),
                        bgId = doc.getString("bgId").orEmpty(),
                        bgName = doc.getString("bgName").orEmpty(),
                        price = doc.getLong("price") ?: 0L,
                        at = doc.timeOf("at")
                    )
                }
        }
    }

    // ------------------------------------------------------------ Avatars

    fun observeAvatar(uid: String): Flow<Live<AvatarState>> = callbackFlow {
        val document = db.collection("avatars").document(uid)
        val registration = document.addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
            if (error != null) {
                trySend(Live<AvatarState>(error = readableCloudError(error)))
            } else if (doc != null && (doc.exists() || !doc.metadata.isFromCache)) {
                // An empty cache must not be mistaken for "not chosen yet".
                trySend(
                    Live(
                        AvatarState(
                            free = doc.getLong("n")?.toInt() ?: 0,
                            activeId = doc.getString("active").orEmpty(),
                            purchaseId = doc.getString("pid").orEmpty(),
                            until = doc.timeOf("until"),
                            teleportId = doc.getString("tp").orEmpty(),
                            teleportUntil = doc.timeOf("tpUntil"),
                            crown = doc.getString("crown").orEmpty()
                        )
                    )
                )
            }
        }
        awaitClose { registration.remove() }
    }

    /** The free avatar is chosen once for the whole life of the account. */
    suspend fun chooseFreeAvatar(uid: String, number: Int): Result<Unit> = cloudCall {
        require(number in 1..AvatarLooks.COUNT) { "Wrong avatar" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            val document = db.collection("avatars").document(uid)
            check(!document.get(Source.SERVER).await().exists()) { "The free avatar has already been chosen" }
            document.set(mapOf("n" to number.toLong())).await()
            Unit
        }
    }

    fun observeAvatarShop(): Flow<Live<List<AvatarItem>>> =
        avatarShop.live { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                val name = doc.getString("name") ?: return@mapNotNull null
                AvatarItem(
                    id = doc.id,
                    name = name,
                    price = doc.getLong("price") ?: 1L,
                    days = doc.getLong("days") ?: DEFAULT_DAYS,
                    enabled = doc.getBoolean("enabled") ?: true,
                    thumb = doc.getBlob("thumb")?.toBytes(),
                    section = doc.getString("section").orEmpty()
                )
            }.sortedBy { it.name.lowercase() }
        }

    fun observeAvatarPurchases(uid: String): Flow<Live<List<AvatarPurchase>>> =
        db.collection("avatars").document(uid).collection("purchases")
            .orderBy("boughtAt", Query.Direction.DESCENDING).limit(PURCHASE_LIMIT)
            .live { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val itemId = doc.getString("itemId") ?: return@mapNotNull null
                    AvatarPurchase(doc.id, itemId, doc.getLong("days") ?: 0L, doc.timeOf("boughtAt"))
                }
            }

    /** Buys an avatar for its number of days and puts it on. */
    suspend fun buyAvatar(uid: String, item: AvatarItem): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val wallet = db.collection("wallets").document(uid)
            val coins = wallet.get(Source.SERVER).await().getLong("coins") ?: 0L
            check(coins >= item.price) { "Not enough coins. You need: ${item.price}" }
            val purchase = db.collection("avatars").document(uid).collection("purchases").document()
            db.runBatch { batch ->
                batch.set(
                    purchase,
                    mapOf(
                        "itemId" to item.id,
                        "name" to item.name.take(40),
                        "price" to item.price,
                        "days" to item.days,
                        "boughtAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("avatarSales").document(purchase.id),
                    mapOf(
                        "userId" to uid,
                        "itemId" to item.id,
                        "price" to item.price,
                        "at" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    wallet,
                    mapOf("coins" to FieldValue.increment(-item.price), "lastPurchase" to "avatar/${purchase.id}")
                )
            }.await()
            putOn(uid, purchase.id)
        }
    }

    /** A costume earned with video ads (the Owner sets the ads and the days). */
    suspend fun buyAvatarWithAds(uid: String, item: AvatarItem): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val purchase = db.collection("avatars").document(uid).collection("purchases").document("ad_" + db.collection("x").document().id)
            val ads = CloudAdGoalService()
            db.runTransaction { tx ->
                val ticket = AdTicket.read(tx, ads, uid, "costume." + item.id)
                check(ticket.days >= 1L) { "The Owner has not set the days yet" }
                tx.set(
                    purchase,
                    mapOf(
                        "itemId" to item.id, "name" to item.name.take(40), "price" to 0L,
                        "days" to ticket.days, "boughtAt" to FieldValue.serverTimestamp()
                    )
                )
                ticket.spendNow()
            }.await()
            putOn(uid, purchase.id)
        }
    }

    suspend fun wearAvatar(uid: String, purchaseId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) { putOn(uid, purchaseId) }
    }

    private suspend fun putOn(uid: String, purchaseId: String) {
        val avatar = db.collection("avatars").document(uid)
        val doc = avatar.collection("purchases").document(purchaseId).get(Source.SERVER).await()
        val itemId = doc.getString("itemId") ?: error("Purchase not found")
        val boughtAt = doc.getTimestamp("boughtAt") ?: error("Purchase time not found")
        val until = Timestamp(boughtAt.seconds + (doc.getLong("days") ?: 0L) * 86_400L, boughtAt.nanoseconds)
        check(until.seconds * 1000L > System.currentTimeMillis()) { "This avatar has expired" }
        avatar.update(mapOf("active" to itemId, "pid" to purchaseId, "until" to until)).await()
    }

    suspend fun wearFreeAvatar(uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("avatars").document(uid).update(
                mapOf(
                    "active" to FieldValue.delete(),
                    "pid" to FieldValue.delete(),
                    "until" to FieldValue.delete()
                )
            ).await()
            Unit
        }
    }

    // ------------------------------------------------------------ Teleports

    fun observeTeleportPurchases(uid: String): Flow<Live<List<AvatarPurchase>>> =
        db.collection("avatars").document(uid).collection("teleports")
            .orderBy("boughtAt", Query.Direction.DESCENDING).limit(PURCHASE_LIMIT)
            .live { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val itemId = doc.getString("itemId") ?: return@mapNotNull null
                    AvatarPurchase(doc.id, itemId, doc.getLong("days") ?: 0L, doc.timeOf("boughtAt"))
                }
            }

    /** Buys a teleport for its number of days and puts it on. */
    suspend fun buyTeleport(uid: String, style: TeleportStyle): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val wallet = db.collection("wallets").document(uid)
            val coins = wallet.get(Source.SERVER).await().getLong("coins") ?: 0L
            check(coins >= style.price) { "Not enough coins. You need: ${style.price}" }
            val purchase = db.collection("avatars").document(uid).collection("teleports").document()
            db.runBatch { batch ->
                batch.set(
                    purchase,
                    mapOf(
                        "itemId" to style.id,
                        "price" to style.price,
                        "days" to Teleports.DAYS,
                        "boughtAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("teleportSales").document(purchase.id),
                    mapOf(
                        "userId" to uid,
                        "itemId" to style.id,
                        "price" to style.price,
                        "at" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    wallet,
                    mapOf(
                        "coins" to FieldValue.increment(-style.price),
                        "lastPurchase" to "teleport/${purchase.id}"
                    )
                )
            }.await()
            putOnTeleport(uid, purchase.id)
        }
    }

    /** A teleport earned with video ads, for the days the Owner set. */
    suspend fun buyTeleportWithAds(uid: String, style: TeleportStyle): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val purchase = db.collection("avatars").document(uid).collection("teleports").document()
            val ads = CloudAdGoalService()
            db.runTransaction { tx ->
                val ticket = AdTicket.read(tx, ads, uid, "teleport." + style.id)
                check(ticket.days >= 1L) { "The Owner has not set the days yet" }
                tx.set(
                    purchase,
                    mapOf("itemId" to style.id, "price" to 0L, "days" to ticket.days, "boughtAt" to FieldValue.serverTimestamp())
                )
                ticket.spendNow()
            }.await()
            putOnTeleport(uid, purchase.id)
        }
    }

    suspend fun wearTeleport(uid: String, purchaseId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) { putOnTeleport(uid, purchaseId) }
    }

    private suspend fun putOnTeleport(uid: String, purchaseId: String) {
        val avatar = db.collection("avatars").document(uid)
        val doc = avatar.collection("teleports").document(purchaseId).get(Source.SERVER).await()
        val itemId = doc.getString("itemId") ?: error("Purchase not found")
        val boughtAt = doc.getTimestamp("boughtAt") ?: error("Purchase time not found")
        val until = Timestamp(boughtAt.seconds + (doc.getLong("days") ?: 0L) * 86_400L, boughtAt.nanoseconds)
        check(until.seconds * 1000L > System.currentTimeMillis()) { "This teleport has expired" }
        avatar.update(mapOf("tp" to itemId, "tpPid" to purchaseId, "tpUntil" to until)).await()
    }

    suspend fun wearClassicTeleport(uid: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("avatars").document(uid).update(
                mapOf(
                    "tp" to FieldValue.delete(),
                    "tpPid" to FieldValue.delete(),
                    "tpUntil" to FieldValue.delete()
                )
            ).await()
            Unit
        }
    }

    /** Owner only: teleports sold, as (number, coins). */
    suspend fun loadTeleportSales(): Result<Pair<Int, Long>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val sales = db.collection("teleportSales")
                .orderBy("at", Query.Direction.DESCENDING).limit(500).get().await()
            sales.size() to sales.documents.sumOf { it.getLong("price") ?: 0L }
        }
    }

    // ------------------------------------------------------------ Crowns

    /** The ids of the crowns this user has bought. */
    fun observeCrowns(uid: String): Flow<Live<Set<String>>> =
        db.collection("avatars").document(uid).collection("crowns")
            .live { snapshot -> snapshot.documents.map { it.id }.toSet() }

    /** Buys a crown for life and puts it on. The record's id is the crown, so none is bought twice. */
    suspend fun buyCrown(uid: String, crown: CrownStyle): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val wallet = db.collection("wallets").document(uid)
            val coins = wallet.get(Source.SERVER).await().getLong("coins") ?: 0L
            check(coins >= Crowns.PRICE) { "Not enough coins. You need: ${Crowns.PRICE}" }
            val avatar = db.collection("avatars").document(uid)
            val owned = avatar.collection("crowns").document(crown.id)
            check(!owned.get(Source.SERVER).await().exists()) { "You already have this crown" }
            db.runBatch { batch ->
                batch.set(owned, mapOf("price" to Crowns.PRICE, "at" to FieldValue.serverTimestamp()))
                batch.set(
                    db.collection("crownSales").document("${uid}_${crown.id}"),
                    mapOf(
                        "userId" to uid,
                        "itemId" to crown.id,
                        "price" to Crowns.PRICE,
                        "at" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    wallet,
                    mapOf(
                        "coins" to FieldValue.increment(-Crowns.PRICE),
                        "lastPurchase" to "crown/${crown.id}"
                    )
                )
            }.await()
            avatar.update("crown", crown.id).await()
            Unit
        }
    }

    /** A crown (kept for life) earned with video ads. */
    suspend fun buyCrownWithAds(uid: String, crown: CrownStyle): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val avatar = db.collection("avatars").document(uid)
            val owned = avatar.collection("crowns").document(crown.id)
            val ads = CloudAdGoalService()
            db.runTransaction { tx ->
                val ticket = AdTicket.read(tx, ads, uid, "crown." + crown.id)
                check(!tx.get(owned).exists()) { "You already have this crown" }
                tx.set(owned, mapOf("price" to 0L, "at" to FieldValue.serverTimestamp()))
                ticket.spendNow()
            }.await()
            avatar.update("crown", crown.id).await()
            Unit
        }
    }

    /** Puts on a bought crown, or takes the crown off with an empty id. */
    suspend fun wearCrown(uid: String, crownId: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val value: Any = crownId.ifEmpty { FieldValue.delete() }
            db.collection("avatars").document(uid).update("crown", value).await()
            Unit
        }
    }

    /** Owner only: crowns sold, as (number, coins). */
    suspend fun loadCrownSales(): Result<Pair<Int, Long>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            val sales = db.collection("crownSales")
                .orderBy("at", Query.Direction.DESCENDING).limit(500).get().await()
            sales.size() to sales.documents.sumOf { it.getLong("price") ?: 0L }
        }
    }

    suspend fun loadAvatarImage(id: String): Result<ByteArray> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            avatarImages.document(id).get().await().getBlob("data")?.toBytes()
                ?: error("Avatar picture not found")
        }
    }

    // --- Owner only ---

    /** Creates or changes an avatar. Pass [image] and [thumb] only for a new picture. */
    suspend fun saveAvatarItem(
        id: String?,
        name: String,
        price: Long,
        days: Long,
        enabled: Boolean,
        image: ByteArray?,
        thumb: ByteArray?,
        section: String? = null
    ): Result<Unit> = cloudCall {
        val cleanName = name.trim().take(40)
        require(cleanName.isNotBlank()) { "Enter the avatar name" }
        require(price >= 1L) { "The price must be at least 1 coin" }
        require(days in 1L..3650L) { "Days must be between 1 and 3650" }
        require(id != null || (image != null && thumb != null)) { "Choose a picture" }
        withTimeout(CLOUD_TIMEOUT_MS * 4) {
            val ref = if (id == null) avatarShop.document() else avatarShop.document(id)
            val data = mutableMapOf<String, Any>(
                "name" to cleanName,
                "price" to price,
                "days" to days,
                "enabled" to enabled
            )
            if (thumb != null) data["thumb"] = Blob.fromBytes(thumb)
            if (section != null) data["section"] = section
            db.runBatch { batch ->
                batch.set(ref, data, SetOptions.merge())
                if (image != null) {
                    batch.set(avatarImages.document(ref.id), mapOf("data" to Blob.fromBytes(image)))
                }
            }.await()
            Unit
        }
    }

    /** An avatar that was ever bought cannot be deleted; it can only be disabled. */
    suspend fun deleteAvatarItem(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            val sold = db.collection("avatarSales").whereEqualTo("itemId", id).limit(1).get().await()
            check(sold.isEmpty) { "This avatar has been bought. It cannot be deleted, only disabled." }
            db.runBatch { batch ->
                batch.delete(avatarShop.document(id))
                batch.delete(avatarImages.document(id))
            }.await()
            Unit
        }
    }

    suspend fun loadAvatarSales(): Result<List<AvatarSale>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 2) {
            db.collection("avatarSales").orderBy("at", Query.Direction.DESCENDING).limit(SALES_LIMIT)
                .get().await().documents.map { doc ->
                    AvatarSale(doc.getString("itemId").orEmpty(), doc.getLong("price") ?: 0L)
                }
        }
    }

    // ------------------------------------------------------------ Mapping

    private fun DocumentSnapshot.toItem(): BackgroundItem? {
        val name = getString("name") ?: return null
        return BackgroundItem(
            id = id,
            name = name,
            description = getString("description").orEmpty(),
            price = getLong("price") ?: 0L,
            days = getLong("days") ?: DEFAULT_DAYS,
            enabled = getBoolean("enabled") ?: true,
            thumb = getBlob("thumb")?.toBytes()
        )
    }

    private fun DocumentSnapshot.toPurchase(): BgPurchase? {
        val bgId = getString("bgId") ?: return null
        return BgPurchase(
            id = id,
            bgId = bgId,
            bgName = getString("bgName").orEmpty(),
            userId = getString("userId").orEmpty(),
            price = getLong("price") ?: 0L,
            days = getLong("days") ?: 0L,
            boughtAt = timeOf("boughtAt")
        )
    }

    companion object {
        const val DEFAULT_DAYS = 15L
        private const val VISIT_LIMIT = 30L
        private const val DONATION_LIMIT = 100L
        private const val PURCHASE_LIMIT = 50L
        private const val SALES_LIMIT = 500L
    }
}
