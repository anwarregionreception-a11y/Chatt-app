package com.example.domain

/**
 * Money rules of the Crazy Knife game. All amounts are in hundredths of a coin (50 = 0.50 coin).
 * The same numbers are in firestore.rules.
 */
object KnifeRules {
    const val TOKEN_PRICE = 50L

    /**
     * What "Collect" pays after passing level 1, 2, ... 20. Passing a further level raises the
     * amount; it is not added on top of the earlier ones.
     */
    val REWARDS: List<Long> = listOf(
        30L, 50L, 100L, 150L, 200L,
        300L, 400L, 500L, 600L, 700L,
        900L, 1100L, 1300L, 1500L, 1700L,
        1900L, 2100L, 2300L, 2500L, 2700L
    )

    val LEVELS: Int = REWARDS.size

    /** The amount that can be collected when [passed] levels of a game are done. */
    fun reward(passed: Int): Long = if (passed < 1) 0L else REWARDS[minOf(passed, LEVELS) - 1]
}

/** "12" or "12.50" for an amount in hundredths of a coin. */
fun formatCoins(hundredths: Long): String =
    if (hundredths % 100L == 0L) "${hundredths / 100L}"
    else "${hundredths / 100L}.${(hundredths % 100L).toString().padStart(2, '0')}"
