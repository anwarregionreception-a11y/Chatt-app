package com.example.domain

import kotlin.random.Random

/**
 * The rules of Ludo, with no screen and no network in it.
 *
 * Seats 0 to 3 are Red, Green, Yellow and Blue, clockwise. Each seat has 4 tokens; the 16 positions
 * live in one list (seat * 4 + token). A position is -1 in the yard, 0 to 50 on the shared track
 * (0 is the seat's own start square), 51 to 55 in the home column and 56 at home.
 *
 * Quick Master: a seat that has not killed yet cannot enter its home column. Its token goes on round the
 * board instead. The one ring square that normal play never uses (the square just before the start) is
 * written as position [LOOP] (60); every other ring square keeps its normal number.
 */
object Ludo {
    const val YARD = -1
    const val HOME = 56
    const val QUICK = "quick"
    const val CLASSIC = "classic"
    const val TEAM = "team"
    const val ARROW = "arrow"
    const val MASTER = "master"
    /** Ring square just before the seat's start square (only used by a locked token in Quick Master). */
    const val LOOP = 60

    fun modeName(m: String) = when (m) { QUICK -> "Quick"; MASTER -> "Quick Master"; TEAM -> "Team Up 2v2"; ARROW -> "Arrow"; else -> "Classic" }
    fun modeRule(m: String) = when (m) {
        QUICK -> "Quick: the first player to get 1 token home wins."
        MASTER -> "Quick Master: your tokens cannot enter the Home lane until you have killed at least 1 opponent token " +
            "(landing on it, not on a star or start square). Until then a token that finishes the round keeps going round " +
            "again. After your first kill the lock opens, and the first token you bring home wins. A kill, a 6 or reaching " +
            "home gives another roll. Three 6s in a row cancel the turn."
        TEAM -> "Team Up: 4 players, partners sit opposite (Red+Yellow vs Green+Blue). Both partners must bring all 4 tokens home. " +
            "You cannot send your partner home. When a partner has finished, your rolls move the other partner's tokens."
        ARROW -> "Arrow: like Classic (all 4 tokens home), but landing exactly on an arrow square throws your token 8 squares ahead."
        else -> "Classic: all 4 of your tokens must reach home."
    }

    /** Arrow squares (absolute track cells) and how far they throw a token. */
    val arrowCells = intArrayOf(3, 16, 29, 42)
    const val ARROW_JUMP = 8
    fun partner(seat: Int) = (seat + 2) % 4
    val startCell = intArrayOf(0, 13, 26, 39)
    val seatName = listOf("Red", "Green", "Yellow", "Blue")

    fun freshTokens(): List<Int> = List(16) { YARD }

    fun cellOf(seat: Int, p: Int): Int = (startCell[seat] + p) % 52

    /** Start squares and the star squares are safe: no one is sent home there. */
    fun isSafe(cell: Int): Boolean = cell % 13 == 0 || cell % 13 == 8

    /** The ring square (0 to 51 around the board) where a token of [seat] at [p] stands, or -1 off the ring. */
    fun ringCell(seat: Int, p: Int): Int = when {
        p in 0..50 -> cellOf(seat, p)
        p == LOOP -> cellOf(seat, 51)
        else -> -1
    }

    /** Quick Master: the lock is on while the seat has not killed anybody yet. */
    fun locked(mode: String, killedBefore: Boolean) = mode == MASTER && !killedBefore

    /** Where a token goes with [dice] (never called for a token at home). */
    private fun next(p: Int, dice: Int, lock: Boolean): Int = when {
        p == YARD -> 0
        p == LOOP -> (51 + dice) % 52
        p in 0..50 && p + dice > 50 && lock -> if (p + dice == 51) LOOP else p + dice - 52
        else -> p + dice
    }

    /** Which tokens (0 to 3) of [seat] may move with [dice]. [killedBefore]: false keeps Quick Master's lock on. */
    fun legal(tokens: List<Int>, seat: Int, dice: Int, mode: String = CLASSIC, killedBefore: Boolean = true): List<Int> {
        val lock = locked(mode, killedBefore)
        return (0 until 4).filter { k ->
            val p = tokens[seat * 4 + k]
            when {
                p == HOME -> false
                p == YARD -> dice == 6
                p == LOOP -> true
                lock && p in 0..50 -> true
                else -> p + dice <= HOME
            }
        }
    }

    /** In Team Up a partner who has finished lets his partner use his rolls. */
    fun acting(tokens: List<Int>, turn: Int, mode: String): Int =
        if (mode == TEAM && (0 until 4).all { tokens[turn * 4 + it] == HOME }) partner(turn) else turn

    class Moved(val tokens: List<Int>, val killed: Boolean, val home: Boolean)

    fun move(tokens: List<Int>, seat: Int, k: Int, dice: Int, mode: String = CLASSIC, killedBefore: Boolean = true): Moved {
        val t = tokens.toMutableList()
        val i = seat * 4 + k
        var np = next(t[i], dice, locked(mode, killedBefore))
        if (mode == ARROW && np in 1..50 - ARROW_JUMP && cellOf(seat, np) in arrowCells) np += ARROW_JUMP
        t[i] = np
        var killed = false
        val cell = ringCell(seat, np)
        if (cell >= 0 && !isSafe(cell)) {
            for (s in 0 until 4) {
                if (s == seat || (mode == TEAM && s == partner(seat))) continue
                for (j in 0 until 4) {
                    if (ringCell(s, t[s * 4 + j]) == cell) { t[s * 4 + j] = YARD; killed = true }
                }
            }
        }
        return Moved(t, killed, np == HOME)
    }

    fun won(tokens: List<Int>, seat: Int, mode: String): Boolean {
        if (mode == TEAM) return (0 until 4).all { tokens[seat * 4 + it] == HOME && tokens[partner(seat) * 4 + it] == HOME }
        val home = (0 until 4).count { tokens[seat * 4 + it] == HOME }
        return if (mode == QUICK || mode == MASTER) home >= 1 else home == 4
    }

    /** The next seat clockwise that still plays. */
    fun nextSeat(from: Int, active: List<Boolean>): Int {
        for (step in 1..4) { val s = (from + step) % 4; if (active[s]) return s }
        return from
    }

    /** A sensible robot move: win, kill, leave the yard, advance the lead token, keep safe. */
    fun pick(tokens: List<Int>, seat: Int, dice: Int, options: List<Int>, mode: String = CLASSIC, killedBefore: Boolean = true): Int {
        fun score(k: Int): Int {
            val m = move(tokens, seat, k, dice, mode, killedBefore)
            val p = tokens[seat * 4 + k]
            val np = m.tokens[seat * 4 + k]
            var s = if (np == LOOP) 40 else np
            if (m.home) s += 200
            if (m.killed) s += 150
            if (p == YARD) s += 80
            if (ringCell(seat, np) >= 0 && isSafe(ringCell(seat, np))) s += 30
            if (np == LOOP) s -= 10
            if (np in 51..55) s += 20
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
