package com.example.data.remote

import com.example.domain.VaultRules
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeout

/** One prize of a vault: [kind] is authority, knife, skeleton, diamond or gift ([itemId] names the gift). */
/** [chance] is the percentage the Owner set (0 = not set: the prizes are equally likely). */
data class VaultPrize(val kind: String, val amount: Long, val itemId: String = "", val chance: Int = 0)

/** A vault that the Owner set up. [priceCents] is the price in hundredths of a coin. */
class VaultInfo(
    val id: String,
    val name: String,
    val priceCents: Long,
    val skeletonChance: Long,
    val diamondChance: Long,
    val enabled: Boolean,
    val prizes: List<VaultPrize>,
    val image: ByteArray?,
    /** The 60 places a prize is taken from (the same arithmetic as firestore.rules): chances become places. */
    val slots: List<VaultPrize> = prizes
)

data class VaultKeys(val skeleton: Long = 0L, val diamond: Long = 0L)

/** The vault a user opened last. [claimed] is false until the prize has been taken. */
data class VaultPlay(
    val vaultId: String,
    val method: String,
    val atMillis: Long,
    val claimed: Boolean,
    val kind: String,
    val amount: Long,
    val itemId: String
)

/**
 * Vaults: vaults/{v01..v10} (Owner), gameItems/{uid} (keys), vaultPlays/{uid} (last opening).
 * Opening pays and records the server time; claiming then takes exactly the prize that this time
 * gives. firestore.rules checks both steps.
 */
class CloudVaultService {
    private val db = FirebaseFirestore.getInstance()

    private fun play(uid: String) = db.collection("vaultPlays").document(uid)
    private fun keys(uid: String) = db.collection("gameItems").document(uid)

    fun observeVaults(): Flow<Live<List<VaultInfo>>> =
        db.collection("vaults").live { snapshot ->
            snapshot.documents.mapNotNull { it.toVault() }.sortedBy { it.id }
        }

    fun observeKeys(uid: String): Flow<Live<VaultKeys>> =
        keys(uid).live { VaultKeys(it.getLong("skeleton") ?: 0L, it.getLong("diamond") ?: 0L) }

    /** Vault Tokens a user holds: vault id to count. */
    fun observeTokens(uid: String): Flow<Live<Map<String, Long>>> =
        db.collection("vaultTokens").document(uid).live { doc ->
            (doc.data ?: emptyMap()).mapNotNull { (k, v) -> (v as? Number)?.toLong()?.let { k to it } }.toMap()
        }

    fun observePlay(uid: String): Flow<Live<VaultPlay?>> =
        play(uid).live { doc -> if (doc.exists()) doc.toPlay() else null }

    // ------------------------------------------------------------ Playing

    /** Opens a vault with [method] (coins, skeleton or diamond). The prize is taken by [claim]. */
    suspend fun open(uid: String, vault: VaultInfo, method: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            if (method != VaultRules.COINS && method != "ad" && method != VaultRules.TOKEN) ensureKeys(uid)
            val wallet = db.collection("wallets").document(uid)
            db.runTransaction { transaction ->
                val last = transaction.get(play(uid))
                check(!last.exists() || last.getBoolean("claimed") == true) { "Collect the prize of the last vault first" }
                when (method) {
                    VaultRules.COINS -> {
                        val doc = transaction.get(wallet)
                        val total = (doc.getLong("coins") ?: 0L) * 100L + (doc.getLong("cents") ?: 0L) - vault.priceCents
                        check(total >= 0L) { "You do not have enough coins" }
                        transaction.update(wallet, mapOf("coins" to total / 100L, "cents" to total % 100L))
                    }
                    VaultRules.SKELETON, VaultRules.DIAMOND -> {
                        val doc = transaction.get(keys(uid))
                        val have = doc.getLong(method) ?: 0L
                        check(have >= 1L) { "You do not have this key" }
                        transaction.update(keys(uid), method, have - 1L)
                    }
                    VaultRules.TOKEN -> {
                        val doc = transaction.get(db.collection("vaultTokens").document(uid))
                        val have = doc.getLong(vault.id) ?: 0L
                        check(have >= 1L) { "You do not have a token for this vault" }
                        transaction.update(db.collection("vaultTokens").document(uid), vault.id, have - 1L)
                    }
                    "ad" -> {
                        check(vault.id.startsWith("wheel") || vault.id.startsWith("hoop")) { "A video ad can only be used on the Premium wheel or Basketball" }
                        transaction.set(
                            if (vault.id.startsWith("hoop")) db.collection("hoopAds").document(uid)
                            else db.collection("spinAds").document(uid + "_w"),
                            mapOf("at" to FieldValue.serverTimestamp())
                        )
                    }
                    else -> error("Invalid method")
                }
                transaction.set(
                    play(uid),
                    mapOf(
                        "vaultId" to vault.id,
                        "method" to method,
                        "at" to FieldValue.serverTimestamp(),
                        "claimed" to false,
                        "kind" to "",
                        "amount" to 0L,
                        "itemId" to "",
                        "doc" to ""
                    )
                )
                true
            }.await()
            Unit
        }
    }

    /** Takes the prize of the last opening, once. Returns what was won. */
    suspend fun claim(uid: String): Result<VaultPlay> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val last = play(uid).get(Source.SERVER).await()
            check(last.exists() && last.getBoolean("claimed") == false) { "No prize is waiting" }
            val vaultId = last.getString("vaultId").orEmpty()
            val vault = db.collection("vaults").document(vaultId).get(Source.SERVER).await().toVault()
                ?: error("This vault no longer exists")
            val method = last.getString("method").orEmpty()
            val stamp = last.getTimestamp("at") ?: error("The time was not found")
            val atMillis = stamp.seconds * 1000L + stamp.nanoseconds / 1_000_000L

            val won = VaultRules.opened(method, atMillis, vault.skeletonChance, vault.diamondChance) &&
                vault.slots.isNotEmpty()
            val prize = if (won) vault.slots[VaultRules.prizeIndex(atMillis, vault.slots.size)] else null
            val kind = prize?.kind ?: VaultRules.NONE
            val amount = prize?.amount ?: 0L
            val itemId = prize?.itemId.orEmpty()

            // The record that the prize is added to must exist before the claim
            if (kind == VaultRules.SKELETON || kind == VaultRules.DIAMOND) ensureKeys(uid)
            if (kind == VaultRules.KNIFE) ensureKnife(uid)
            if (kind in VaultRules.BALLS) ensureCannon(uid)
            if (kind == VaultRules.SPIN) ensureSpinTokens(uid)

            val giftDoc = if (kind == VaultRules.GIFT) db.collection("ownedGifts").document().id else ""
            db.runTransaction { transaction ->
                val again = transaction.get(play(uid))
                check(again.getBoolean("claimed") == false) { "The prize was already collected" }
                // Everything is read before anything is written
                val wallet = db.collection("wallets").document(uid)
                val walletDoc = if (kind == VaultRules.AUTHORITY) transaction.get(wallet) else null
                val knifeDoc = if (kind == VaultRules.KNIFE) transaction.get(db.collection("knife").document(uid)) else null
                val keyDoc = if (kind == VaultRules.SKELETON || kind == VaultRules.DIAMOND) transaction.get(keys(uid)) else null
                val cannonDoc = if (kind in VaultRules.BALLS) transaction.get(db.collection("cannon").document(uid)) else null
                val spinDoc = if (kind == VaultRules.SPIN) transaction.get(db.collection("spinTokens").document(uid)) else null
                val giftInfo = if (kind == VaultRules.GIFT) transaction.get(db.collection("gifts").document(itemId)) else null

                transaction.update(
                    play(uid),
                    mapOf("claimed" to true, "kind" to kind, "amount" to amount, "itemId" to itemId, "doc" to giftDoc)
                )
                when (kind) {
                    VaultRules.AUTHORITY -> transaction.update(
                        wallet, "authority", (walletDoc?.getLong("authority") ?: 0L) + amount
                    )
                    VaultRules.KNIFE -> transaction.update(
                        db.collection("knife").document(uid), "tokens", (knifeDoc?.getLong("tokens") ?: 0L) + amount
                    )
                    VaultRules.GOLD, VaultRules.FIRE, VaultRules.EXPLOSIVE, VaultRules.GREEN -> transaction.update(
                        db.collection("cannon").document(uid),
                        mapOf(kind to (cannonDoc?.getLong(kind) ?: 0L) + amount, "bought" to "vault")
                    )
                    VaultRules.SPIN -> transaction.update(
                        db.collection("spinTokens").document(uid), "count", (spinDoc?.getLong("count") ?: 0L) + amount
                    )
                    VaultRules.SKELETON, VaultRules.DIAMOND -> transaction.update(
                        keys(uid), kind, (keyDoc?.getLong(kind) ?: 0L) + amount
                    )
                    VaultRules.GIFT -> transaction.set(
                        db.collection("ownedGifts").document(giftDoc),
                        mapOf(
                            "holder" to uid,
                            "itemId" to itemId,
                            "name" to (giftInfo?.getString("name") ?: ""),
                            "price" to (giftInfo?.getLong("price") ?: 0L),
                            "at" to FieldValue.serverTimestamp()
                        )
                    )
                }
                true
            }.await()
            VaultPlay(vaultId, method, atMillis, true, kind, amount, itemId)
        }
    }

    private suspend fun ensureKeys(uid: String) {
        if (!keys(uid).get(Source.SERVER).await().exists()) {
            keys(uid).set(mapOf("skeleton" to 0L, "diamond" to 0L)).await()
        }
    }

    private suspend fun ensureCannon(uid: String) {
        val ref = db.collection("cannon").document(uid)
        if (!ref.get(Source.SERVER).await().exists()) {
            val zero = listOf(
                "gold", "fire", "explosive", "green", "buys", "shots", "claimed", "qty", "left", "silverLeft",
                "spShot", "taken", "paidCoins", "paidAuth", "paidKnife", "rev"
            ).associateWith { 0L }
            ref.set(
                zero + mapOf("ball" to "", "bought" to "", "gift" to "", "giftItem" to "", "at" to FieldValue.serverTimestamp())
            ).await()
        }
    }

    private suspend fun ensureSpinTokens(uid: String) {
        val ref = db.collection("spinTokens").document(uid)
        if (!ref.get(Source.SERVER).await().exists()) ref.set(mapOf("count" to 0L)).await()
    }

    private suspend fun ensureKnife(uid: String) {
        val ref = db.collection("knife").document(uid)
        if (!ref.get(Source.SERVER).await().exists()) {
            ref.set(
                mapOf("tokens" to 0L, "level" to 0L, "active" to false, "at" to FieldValue.serverTimestamp())
            ).await()
        }
    }

    // ------------------------------------------------------------ Owner

    suspend fun saveVault(
        id: String,
        name: String,
        priceCents: Long,
        skeletonChance: Long,
        diamondChance: Long,
        enabled: Boolean,
        prizes: List<VaultPrize>,
        image: ByteArray?,
        maxPrizes: Int = VaultRules.MAX_PRIZES,
        weighted: Boolean = false
    ): Result<Unit> = cloudCall {
        require(name.isNotBlank()) { "Enter the vault name" }
        require(priceCents >= 0L) { "Invalid price" }
        require(skeletonChance in 0L..100L && diamondChance in 0L..100L) { "Chance must be between 0 and 100" }
        require(prizes.size <= maxPrizes) { "At most $maxPrizes prizes" }
        require(!enabled || prizes.isNotEmpty()) { "Choose at least one prize to turn it on" }
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val useChances = weighted && prizes.any { it.chance > 0 }
            if (useChances) require(prizes.sumOf { it.chance } == 100) { "The prize chances must add up to 100 percent" }
            val places = if (useChances) VaultRules.placesFor(prizes) else prizes
            val data = mutableMapOf<String, Any>(
                "name" to name.trim().take(30),
                "price" to priceCents,
                "skeletonChance" to skeletonChance,
                "diamondChance" to diamondChance,
                "enabled" to enabled,
                "rewards" to places.map { mapOf("kind" to it.kind, "amount" to it.amount, "itemId" to it.itemId) },
                "prizeChances" to if (useChances) {
                    prizes.map { mapOf("kind" to it.kind, "amount" to it.amount, "itemId" to it.itemId, "chance" to it.chance) }
                } else emptyList<Map<String, Any>>()
            )
            if (image != null) data["image"] = Blob.fromBytes(image)
            db.collection("vaults").document(id).set(data, SetOptions.merge()).await()
            Unit
        }
    }

    suspend fun deleteVault(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("vaults").document(id).delete().await()
            Unit
        }
    }

    /** The Owner gives keys to a user. */
    suspend fun giveKeys(uid: String, skeleton: Long, diamond: Long): Result<Unit> = cloudCall {
        require(skeleton >= 0L && diamond >= 0L) { "Invalid count" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            keys(uid).set(
                mapOf("skeleton" to FieldValue.increment(skeleton), "diamond" to FieldValue.increment(diamond)),
                SetOptions.merge()
            ).await()
            Unit
        }
    }

    // ------------------------------------------------------------ Mapping

    private fun DocumentSnapshot.toVault(): VaultInfo? {
        val name = getString("name") ?: return null
        val raw = get("rewards") as? List<*> ?: emptyList<Any>()
        val prizes = raw.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val kind = map["kind"] as? String ?: return@mapNotNull null
            VaultPrize(kind, (map["amount"] as? Number)?.toLong() ?: 1L, map["itemId"] as? String ?: "")
        }
        val shown = (get("prizeChances") as? List<*>).orEmpty().mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val kind = map["kind"] as? String ?: return@mapNotNull null
            VaultPrize(
                kind, (map["amount"] as? Number)?.toLong() ?: 1L, map["itemId"] as? String ?: "",
                (map["chance"] as? Number)?.toInt() ?: 0
            )
        }
        return VaultInfo(
            id = id,
            name = name,
            priceCents = getLong("price") ?: 0L,
            skeletonChance = getLong("skeletonChance") ?: 0L,
            diamondChance = getLong("diamondChance") ?: 0L,
            enabled = getBoolean("enabled") ?: false,
            prizes = shown.ifEmpty { prizes },
            image = getBlob("image")?.toBytes(),
            slots = prizes
        )
    }

    private fun DocumentSnapshot.toPlay(): VaultPlay = VaultPlay(
        vaultId = getString("vaultId").orEmpty(),
        method = getString("method").orEmpty(),
        atMillis = timeOf("at"),
        claimed = getBoolean("claimed") == true,
        kind = getString("kind").orEmpty(),
        amount = getLong("amount") ?: 0L,
        itemId = getString("itemId").orEmpty()
    )
}
