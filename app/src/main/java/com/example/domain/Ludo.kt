package com.example.domain

import kotlin.random.Random

/**
 * The rules of Ludo, with no screen and no network in it.
 *
 * Seats 0 to 3 are Red, Green, Yellow and Blue, clockwise. Each seat has 4 tokens; the 16 positions
 * live in one list (seat * 4 + token). A position is -1 in the yard, 0 to 50 on the shared track
 * (0 is the seat's own start square), 51 to 55 in the home column and 56 at home.
 */
object Ludo {
    const val YARD = -1
    const val HOME = 56
    const val QUICK = "quick"
    const val CLASSIC = "classic"
    val startCell = intArrayOf(0, 13, 26, 39)
    val seatName = listOf("Red", "Green", "Yellow", "Blue")

    fun freshTokens(): List<Int> = List(16) { YARD }

    fun cellOf(seat: Int, p: Int): Int = (startCell[seat] + p) % 52

    /** Start squares and the star squares are safe: no one is sent home there. */
    fun isSafe(cell: Int): Boolean = cell % 13 == 0 || cell % 13 == 8

    /** Which tokens (0 to 3) of [seat] may move with [dice]. */
    fun legal(tokens: List<Int>, seat: Int, dice: Int): List<Int> =
        (0 until 4).filter { k ->
            val p = tokens[seat * 4 + k]
            when {
                p == HOME -> false
                p == YARD -> dice == 6
                else -> p + dice <= HOME
            }
        }

    class Moved(val tokens: List<Int>, val killed: Boolean, val home: Boolean)

    fun move(tokens: List<Int>, seat: Int, k: Int, dice: Int): Moved {
        val t = tokens.toMutableList()
        val i = seat * 4 + k
        val np = if (t[i] == YARD) 0 else t[i] + dice
        t[i] = np
        var killed = false
        if (np <= 50) {
            val cell = cellOf(seat, np)
            if (!isSafe(cell)) {
                for (s in 0 until 4) {
                    if (s == seat) continue
                    for (j in 0 until 4) {
                        val q = t[s * 4 + j]
                        if (q in 0..50 && cellOf(s, q) == cell) { t[s * 4 + j] = YARD; killed = true }
                    }
                }
            }
        }
        return Moved(t, killed, np == HOME)
    }

    fun won(tokens: List<Int>, seat: Int, mode: String): Boolean {
        val home = (0 until 4).count { tokens[seat * 4 + it] == HOME }
        return if (mode == QUICK) home >= 1 else home == 4
    }

    /** The next seat clockwise that still plays. */
    fun nextSeat(from: Int, active: List<Boolean>): Int {
        for (step in 1..4) { val s = (from + step) % 4; if (active[s]) return s }
        return from
    }

    /** A sensible robot move: win, kill, leave the yard, advance the lead token, keep safe. */
    fun pick(tokens: List<Int>, seat: Int, dice: Int, options: List<Int>): Int {
        fun score(k: Int): Int {
            val m = move(tokens, seat, k, dice)
            val p = tokens[seat * 4 + k]
            val np = m.tokens[seat * 4 + k]
            var s = np
            if (m.home) s += 200
            if (m.killed) s += 150
            if (p == YARD) s += 80
            if (np in 0..50 && isSafe(cellOf(seat, np))) s += 30
            if (np > 50) s += 20
            return s + Random.nextInt(8)
        }
        return options.maxByOrNull { score(it) } ?: options.first()
    }

    /** Grid squares (column, row) of the 52 track cells on a 15 x 15 board. */
    val track: List<Pair<Int, Int>> = buildList {
        for (c in 1..5) add(c to 6)
        for (r in 5 downTo 0) add(6 to r)
        add(7 to 0)
        for (r in 0..5) add(8 to r)
        for (c in 9..14) add(c to 6)
        add(14 to 7)
        for (c in 14 downTo 9) add(c to 8)
        for (r in 9..14) add(8 to r)
        add(7 to 14)
        for (r in 14 downTo 9) add(6 to r)
        for (c in 5 downTo 0) add(c to 8)
        add(0 to 7)
        add(0 to 6)
    }

    /** Home column squares of each seat, for positions 51 to 55. */
    fun column(seat: Int, p: Int): Pair<Int, Int> {
        val n = p - 51
        return when (seat) {
            0 -> (1 + n) to 7
            1 -> 7 to (1 + n)
            2 -> (13 - n) to 7
            else -> 7 to (13 - n)
        }
    }
}
