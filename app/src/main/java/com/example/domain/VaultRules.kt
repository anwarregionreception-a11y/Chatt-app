package com.example.domain

/**
 * The vault game. The numbers here are the same as in firestore.rules, which checks every vault:
 * a vault opens with coins (always), or with a Skeleton or Diamond key (with the chance the Owner
 * set), and the prize is picked from the time of the opening, so the phone cannot choose it.
 */
object VaultRules {
    /** The Owner sets up this many vault slots: v01 ... v10. */
    const val SLOTS = 10

    /** A vault holds up to this many prizes. */
    const val MAX_PRIZES = 5

    /** Claw Machine and Basketball use the same vault records (claw01 ... , hoop01 ...) with up to this many entries. */
    const val ARCADE_SLOTS = 5
    const val ARCADE_PRIZES = 10
    fun arcadeId(game: String, number: Int): String = game + number.toString().padStart(2, '0')

    const val COINS = "coins"
    const val SKELETON = "skeleton"
    const val DIAMOND = "diamond"
    /** A Vault Token (bought in Today's Deal) opens one chosen vault, always successfully. */
    const val TOKEN = "token"

    const val AUTHORITY = "authority"
    const val KNIFE = "knife"
    const val GIFT = "gift"
    const val NONE = "none"
    const val SPIN = "spin"
    const val GOLD = "gold"
    const val FIRE = "fire"
    const val EXPLOSIVE = "explosive"
    const val GREEN = "green"
    val BALLS = listOf("gold", "fire", "explosive", "green")

    fun slotId(number: Int): String = "v" + number.toString().padStart(2, '0')

    /** True when the opening worked. Coins always open a vault. */
    fun opened(method: String, atMillis: Long, skeletonChance: Long, diamondChance: Long): Boolean = when (method) {
        COINS, "ad", TOKEN -> true
        SKELETON -> atMillis % 100L < skeletonChance
        DIAMOND -> atMillis % 100L < diamondChance
        else -> false
    }

    /** The 60 places the prize is taken from: each prize gets places in proportion to its percentage. */
    fun placesFor(prizes: List<com.example.data.remote.VaultPrize>): List<com.example.data.remote.VaultPrize> {
        val counts = prizes.map { it.chance * 60 / 100 }.toMutableList()
        val rest = prizes.indices.sortedByDescending { (prizes[it].chance * 60) % 100 }
        var left = 60 - counts.sum()
        for (i in rest) { if (left == 0) break; counts[i]++; left-- }
        // A prize that has a chance always has at least one place (taken from the biggest one)
        for (i in prizes.indices) {
            if (prizes[i].chance > 0 && counts[i] == 0) {
                counts[counts.indices.maxByOrNull { counts[it] }!!]--
                counts[i]++
            }
        }
        return prizes.flatMapIndexed { i, prize -> List(counts[i]) { prize.copy(chance = 0) } }
    }

    /** Which of the vault's prizes is won (the same arithmetic as in firestore.rules). */
    fun prizeIndex(atMillis: Long, prizeCount: Int): Int = ((atMillis % 60L) % prizeCount.toLong()).toInt()
}
