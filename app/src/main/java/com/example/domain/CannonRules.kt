package com.example.domain

/**
 * One thing a barrel can hold. [type] is "coin", "item", "star" or "gift"; [id] names the item,
 * star or shop gift; [amount] is the number of coins or items.
 */
data class CannonPrize(val type: String, val id: String, val amount: Long)

/** What the Owner set up: the price of one ball in coins and what the barrels can hold. */
data class CannonConfig(
    val prices: Map<String, Long>,
    val barrel: List<CannonPrize>,
    val armored: List<CannonPrize>,
    val goldArmored: List<CannonPrize>
) {
    fun price(ball: String): Long = prices[ball] ?: 0L

    fun list(name: String): List<CannonPrize> = when (name) {
        CannonRules.ARMORED -> armored
        CannonRules.GOLD_ARMORED -> goldArmored
        else -> barrel
    }

    /** The game opens once every price is set and every list holds at least one reward. */
    val isReady: Boolean
        get() = CannonRules.SHOP.all { price(it) >= 1L } &&
            CannonRules.LISTS.all { list(it).size in 1..CannonRules.SLOTS }
}

/**
 * The numbers of the Cannon game. firestore.rules use the same formula and values
 * (cannonMix, cannonKind, cannonStar): change both together.
 */
object CannonRules {
    const val GOLD = "gold"
    const val FIRE = "fire"
    const val EXPLOSIVE = "explosive"
    const val GREEN = "green"
    const val KNIFE = "knife"

    const val NORMAL = "barrel"
    const val ARMORED = "armored"
    const val GOLD_ARMORED = "goldArmored"

    val BALLS = listOf(GOLD, FIRE, EXPLOSIVE)
    val SHOP = BALLS + GREEN
    val LISTS = listOf(NORMAL, ARMORED, GOLD_ARMORED)
    val ITEMS = SHOP + KNIFE

    /** Rewards in one list. */
    const val SLOTS = 10
    val PACKS = listOf(1L, 5L, 10L)
    const val MAX_BUY = 1000L
    const val CRACKS_TO_BREAK = 3L

    /** The Silver Star is a barrel of its own; it is not part of the Owner's lists. */
    const val SILVER = "silver"

    /** The authority each star gives (the same values as AuthorityEngine's stars). */
    val STARS = mapOf("outline" to 1L, "orange" to 5L, "lightgold" to 25L, SILVER to 75L, "darkgold" to 375L)

    /** Authority Stars count double with a Fire ball and triple with an Explosive ball. */
    fun starTimes(ball: String): Long = when (ball) { FIRE -> 2L; EXPLOSIVE -> 3L; else -> 1L }

    /** The most barrels one ball can win, the Silver Star not counted. */
    fun shotClaims(ball: String): Long = if (ball == EXPLOSIVE) 9L else 4L

    /** The nine numbered barrels a new player starts with, and the armored one among them. */
    val START_BARRELS: List<Long> = (1L..9L).toList()
    val START_LAYOUT: List<Long> = listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L, -1L, 8L, 9L)
    const val START_SPECIAL = 7L

    /** A number from 0 to 996 that follows from the player's start time and the barrel number. */
    fun mix(born: Long, serial: Long, salt: Long): Long {
        val k = born % 999983L + serial * 7919L
        return (((k * salt) % 999983L) * ((k + salt) % 65521L)) % 997L
    }

    /** Whether a newly arriving barrel is armored (only while no other one is on the board). */
    fun rollsSpecial(born: Long, serial: Long): Boolean = mix(born, serial, 10007L) % 100L < 20L

    fun specialKind(born: Long, serial: Long): String =
        if (mix(born, serial, 20011L) % 100L < 65L) ARMORED else GOLD_ARMORED

    /** The armored barrel after the barrel [taken] was replaced by the new barrel [fresh]. */
    fun specialAfter(born: Long, special: Long, taken: Long, fresh: Long): Long {
        val kept = if (taken == special) 0L else special
        return if (kept == 0L && rollsSpecial(born, fresh)) fresh else kept
    }

    /** What the barrel holds. An armored one gets its reward from its own list. */
    fun prize(config: CannonConfig, born: Long, special: Long, serial: Long): CannonPrize? {
        val list = config.list(if (serial == special) specialKind(born, serial) else NORMAL)
        if (list.isEmpty()) return null
        return list[(mix(born, serial, 30011L) % list.size).toInt()]
    }

    /** An armored barrel that one such ball opens without any crack. */
    fun breaksAtOnce(ball: String, kind: String): Boolean =
        ball == EXPLOSIVE || (ball == FIRE && kind == ARMORED)

    /** The balls that crack an armored barrel; the third such hit opens it. */
    fun cracks(ball: String, kind: String): Boolean =
        (ball == GOLD && kind == ARMORED) || (ball == FIRE && kind == GOLD_ARMORED)

    fun ballName(ball: String): String = when (ball) {
        GOLD -> "Gold Cannon Ball"
        FIRE -> "Fire Cannon Ball"
        EXPLOSIVE -> "Explosive Cannon Ball"
        GREEN -> "Green Light"
        KNIFE -> "Knife Token"
        else -> ball
    }

    fun starName(id: String): String = when (id) {
        "outline" -> "Outline Authority Star"
        "orange" -> "Orange Authority Star"
        "lightgold" -> "Light Gold Authority Star"
        SILVER -> "Silver Authority Star"
        "darkgold" -> "Dark Gold Authority Star"
        else -> id
    }
}
