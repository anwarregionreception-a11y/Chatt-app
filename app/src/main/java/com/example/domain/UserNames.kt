package com.example.domain

/**
 * Display names: English or Russian letters, digits, and only these symbols: ` = - _ { } [ ] ^
 * (no spaces, no other symbols). firestore.rules checks the same thing.
 */
object UserNames {
    const val MIN_LENGTH = 2
    const val MAX_LENGTH = 20
    const val SYMBOLS = "`=-_{}[]^"
    const val HELP = "Sirf English ya Russian huroof, digits aur ` = - _ { } [ ] ^ (2 se 20 huroof, space nahi)"

    fun isAllowed(c: Char): Boolean =
        c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' ||
            c in '\u0410'..'\u044F' || c == '\u0401' || c == '\u0451' ||
            SYMBOLS.indexOf(c) >= 0

    /** Why a name cannot be used, or null when it is fine. */
    fun problem(name: String): String? = when {
        name.length < MIN_LENGTH -> "Naam kam az kam $MIN_LENGTH huroof ka ho"
        name.length > MAX_LENGTH -> "Naam zyada se zyada $MAX_LENGTH huroof ka ho"
        name.any { !isAllowed(it) } -> HELP
        else -> null
    }
}
