package com.example.domain

/** The public name a person picks to be found and to log in with. */
object UserIds {
    private const val SYNTHETIC_DOMAIN = "id.rabbta-16040.firebaseapp.com"
    private val pattern = Regex("^[a-z][a-z0-9_.]{2,19}$")

    /** Username (changeable for 1 coin): English letters of both cases, digits and ` { } [ ] = - _ . */
    private val wide = Regex("^[A-Za-z0-9`{}\\[\\]=_.-]{3,20}$")

    /** Problem with a new Username, or null. */
    fun changeProblem(id: String): String? = when {
        id.length < 3 -> "At least 3 characters"
        id.length > 20 -> "At most 20 characters"
        !wide.matches(id) -> "Use only English letters, digits and ` { } [ ] = - _ ."
        id.startsWith("__") && id.endsWith("__") -> "Cannot start and end with __"
        else -> null
    }

    /** Whether a typed login id is shaped like a Username (case-insensitive). */
    fun loginProblem(id: String): String? = changeProblem(id)

    fun normalise(text: String): String = text.trim().lowercase()

    /** Returns a message when the ID cannot be used, otherwise null. */
    fun problem(id: String): String? = when {
        id.length < 3 -> "At least 3 characters"
        id.length > 20 -> "At most 20 characters"
        !pattern.matches(id) -> "Start with a-z. Use only a-z, 0-9, _ and ."
        else -> null
    }

    /** The start of a suggested ID: the first letters of the email, or of the name without one. */
    fun suggestionBase(email: String, name: String): String {
        fun letters(text: String) = text.lowercase().filter { it in 'a'..'z' }.take(10)
        return letters(email.substringBefore('@')).ifEmpty { letters(name) }
    }

    /**
     * Accounts created without an email sign in to Firebase with this address.
     * The domain belongs to the Firebase project, so nobody else can receive mail for it.
     */
    fun syntheticEmail(id: String): String = "$id@$SYNTHETIC_DOMAIN"

    fun isSynthetic(email: String): Boolean = email.endsWith("@$SYNTHETIC_DOMAIN")
}
