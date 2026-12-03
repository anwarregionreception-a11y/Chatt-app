package com.example.data.remote

import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** One thing the Game Shop sells. [owned] counts what the user has. */
data class GameShopItem(val id: String, val title: String, val note: String)

/** The Owner's price and picture of one Game Shop item (price 0 = not for sale yet). */
class GameShopEntry(val id: String, val price: Long, val image: ByteArray?)

/**
 * The Game Shop: Cannon balls and Green Light (their price is the Cannon price, cannonConfig/main)
 * and the two Vault keys (gameShop/main, price per key). Pictures are gameShopPics/{item}.
 * Balls and Green Light are bought through [CloudCannonService]; keys here.
 */
class CloudGameShopService {
    private val db = FirebaseFirestore.getInstance()
    private val cannonConfig = db.collection("cannonConfig").document("main")
    private val keyPrices = db.collection("gameShop").document("main")
    private fun picture(id: String) = db.collection("gameShopPics").document(id)
    private fun keys(uid: String) = db.collection("gameItems").document(uid)
    private fun wallet(uid: String) = db.collection("wallets").document(uid)

    private fun prices(doc: com.google.firebase.firestore.DocumentSnapshot): Map<String, Long> =
        (doc.get("price") as? Map<*, *>).orEmpty()
            .mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Number)?.toLong()?.let { key to it } } }
            .toMap()

    /** Prices and pictures of every item, by id. */
    fun observe(): Flow<Live<Map<String, GameShopEntry>>> = combine(
        cannonConfig.live { prices(it) },
        keyPrices.live { prices(it) },
        db.collection("gameShopPics").live { snapshot ->
            snapshot.documents.associate { it.id to it.getBlob("image")?.toBytes() }
        }
    ) { balls, keyPrice, pics ->
        val error = balls.error ?: keyPrice.error ?: pics.error
        val prices = balls.data.orEmpty() + keyPrice.data.orEmpty()
        val images = pics.data.orEmpty()
        Live(
            (GameShop.ITEMS.map { item ->
                item.id to GameShopEntry(item.id, prices[item.id] ?: 0L, images[item.id])
            }).toMap(),
            error
        )
    }

    fun observeKeys(uid: String): Flow<Live<VaultKeys>> =
        keys(uid).live { VaultKeys(it.getLong("skeleton") ?: 0L, it.getLong("diamond") ?: 0L) }

    /** Buys [quantity] keys of [key] (skeleton or diamond) at the Owner's price. */
    suspend fun buyKey(uid: String, key: String, quantity: Long): Result<Unit> = cloudCall {
        require(key == "skeleton" || key == "diamond") { "This cannot be bought" }
        require(quantity in 1L..GameShop.MAX_QUANTITY) { "Quantity: 1 to ${GameShop.MAX_QUANTITY}" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            if (!keys(uid).get().await().exists()) {
                keys(uid).set(mapOf("skeleton" to 0L, "diamond" to 0L)).await()
            }
            db.runTransaction { transaction ->
                val price = prices(transaction.get(keyPrices))[key] ?: 0L
                check(price >= 1L) { "The Owner has not set this price yet" }
                val cost = price * quantity
                val coins = transaction.get(wallet(uid)).getLong("coins") ?: 0L
                check(coins >= cost) { "Not enough coins. You need: $cost" }
                val count = (transaction.get(keys(uid)).getLong(key) ?: 0L) + quantity
                transaction.update(
                    wallet(uid), mapOf("coins" to coins - cost, "lastPurchase" to "keys/$key/$count")
                )
                transaction.update(keys(uid), mapOf(key to count))
                Unit
            }.await()
        }
    }

    // ---------------------------------------------------------------- Owner

    /** Sets the price of an item; a ball's price lives in the Cannon setup. */
    suspend fun setPrice(id: String, price: Long): Result<Unit> = cloudCall {
        require(price in 0L..999_999_999L) { "Price ghalat hai" }
        require(GameShop.ITEMS.any { it.id == id }) { "Item ghalat hai" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            if (id in GameShop.CANNON_ITEMS) {
                require(cannonConfig.get().await().exists()) {
                    "Pehle Owner panel > Cannon mein Cannon set karein"
                }
                cannonConfig.update("price.$id", price).await()
            } else {
                keyPrices.set(mapOf("price" to mapOf(id to price)), SetOptions.merge()).await()
            }
            Unit
        }
    }

    suspend fun setPicture(id: String, image: ByteArray): Result<Unit> = cloudCall {
        require(GameShop.ITEMS.any { it.id == id }) { "Item ghalat hai" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            picture(id).set(mapOf("image" to Blob.fromBytes(image), "at" to FieldValue.serverTimestamp())).await()
            Unit
        }
    }

    suspend fun removePicture(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { picture(id).delete().await(); Unit }
    }
}

object GameShop {
    const val MAX_QUANTITY = 1000L
    val CANNON_ITEMS = listOf("gold", "fire", "explosive", "green")
    val ITEMS = listOf(
        GameShopItem("gold", "Gold Cannon Ball", "Cannon"),
        GameShopItem("fire", "Fire Cannon Ball", "Cannon"),
        GameShopItem("explosive", "Explosive Cannon Ball", "Cannon"),
        GameShopItem("green", "Green Light", "Cannon: your shot goes first"),
        GameShopItem("skeleton", "Skeleton Key", "Opens an Aqua Vault"),
        GameShopItem("diamond", "Diamond Key", "Opens an Aqua Vault")
    )
}
