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
        COINS -> true
        SKELETON -> atMillis % 100L < skeletonChance
        DIAMOND -> atMillis % 100L < diamondChance
        else -> false
    }

    /** Which of the vault's prizes is won (the same arithmetic as in firestore.rules). */
    fun prizeIndex(atMillis: Long, prizeCount: Int): Int = ((atMillis % 60L) % prizeCount.toLong()).toInt()
}
