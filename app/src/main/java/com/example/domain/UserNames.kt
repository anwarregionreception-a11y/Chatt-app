package com.example.domain

/**
 * The Username (shown in group chat, 1 coin to change): English letters (capital and small), digits,
 * and only these symbols: ` { } [ ] = - _ .   (no spaces, no other symbols, 2 to 20 characters).
 * firestore.rules checks the same thing. The Info name is separate and free (see PrivateSettings.realName).
 */
object UserNames {
    const val MIN_LENGTH = 2
    const val MAX_LENGTH = 20
    const val SYMBOLS = "`{}[]=-_."
    const val HELP = "Sirf English huroof (capital aur small), digits aur ` { } [ ] = - _ . (2 se 20 huroof, space nahi). Misal: =-Fighter-="

    fun isAllowed(c: Char): Boolean =
        c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || SYMBOLS.indexOf(c) >= 0

    /** Why a name cannot be used, or null when it is fine. */
    fun problem(name: String): String? = when {
        name.length < MIN_LENGTH -> "Username kam az kam $MIN_LENGTH huroof ka ho"
        name.length > MAX_LENGTH -> "Username zyada se zyada $MAX_LENGTH huroof ka ho"
        name.any { !isAllowed(it) } -> HELP
        else -> null
    }
}
