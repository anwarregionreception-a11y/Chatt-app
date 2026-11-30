package com.example.domain

import java.security.MessageDigest

/**
 * Money and chance rules of the Lottery. All amounts are in hundredths of a coin (60 = 0.60 coin).
 * The same numbers and the same chance formula are in firestore.rules.
 */
object LotteryRules {
    const val TICKET_PRICE = 60L
    const val LEFT = "L"
    const val RIGHT = "R"

    /**
     * What "Take" pays after 1, 2, ... 10 right choices. A further line raises the amount; it is
     * not added on top of the earlier ones.
     */
    val PRIZES: List<Long> = listOf(
        100L, 200L, 400L, 800L, 1500L,
        3000L, 6000L, 12500L, 25000L, 50000L
    )

    val LINES: Int = PRIZES.size

    /** The amount that can be taken after [lines] right choices. */
    fun prize(lines: Int): Long = if (lines < 1) 0L else PRIZES[minOf(lines, LINES) - 1]

    /**
     * The winning side of the choice number [line] (1 to 10) of a ticket. It depends on the
     * server's clock at the moment the choice was saved, which no phone knows beforehand.
     */
    fun winningSide(uid: String, ticket: Long, line: Int, savedAtMillis: Long): String {
        val key = "$uid:$ticket:$line:$savedAtMillis"
        val first = MessageDigest.getInstance("MD5").digest(key.toByteArray(Charsets.UTF_8))[0].toInt()
        // Left when the first hexadecimal digit of the hash is even
        return if (first and 0x10 == 0) LEFT else RIGHT
    }
}
