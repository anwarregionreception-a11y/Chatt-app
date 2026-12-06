package com.example.domain

import kotlin.math.abs

/** Ids of avatars. The six built into the app are "builtin_1" to "builtin_6". */
object AvatarLooks {
    const val COUNT = 6
    private const val PREFIX = "builtin_"

    /** The free costume numbers for a gender: 1-3 are male, 4-6 are female. */
    fun forGender(gender: String): List<Int> = when (gender) {
        "male" -> listOf(1, 2, 3)
        "female" -> listOf(4, 5, 6)
        else -> emptyList()
    }

    fun builtin(number: Int): String = "$PREFIX$number"

    /** The number of a built-in avatar, or null for one uploaded by the Owner. */
    fun numberOf(id: String): Int? =
        if (id.startsWith(PREFIX)) id.removePrefix(PREFIX).toIntOrNull()?.takeIf { it in 1..COUNT } else null

    /** Shown for users who have not chosen their free avatar yet. */
    fun defaultNumber(uid: String): Int = abs(uid.hashCode() % COUNT) + 1
}
