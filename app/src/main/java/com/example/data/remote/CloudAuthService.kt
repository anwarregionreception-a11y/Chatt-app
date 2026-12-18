package com.example.data.remote

import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.withTimeout

data class CloudUser(
    val uid: String,
    val name: String,
    val email: String,
    val profile: PublicProfile? = null,
    val registeredAt: Long = 0L
)

/** What other signed-in users can see. [coins] is shared only when [showCoins] is on. */
data class PublicProfile(
    val name: String,
    val showCoins: Boolean,
    val coins: Long,
    val authorityCoins: Long
)

/**
 * Online accounts and user search.
 *
 * Firestore layout (see firestore.rules):
 *   users/{uid}    -> public profile and name search keywords
 *   emails/{email} -> uid               (exact lookup only, cannot be listed)
 */
class CloudAuthService {
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    fun currentUser(): CloudUser? = auth.currentUser?.toCloudUser()

    suspend fun signUp(name: String, email: String, password: String): Result<CloudUser> = cloudCall {
        val user = auth.createUserWithEmailAndPassword(email, password).await().user
            ?: error("Could not create the account")
        // The account exists from here on, so a failed name update must not fail the sign up.
        runCatching {
            val change = UserProfileChangeRequest.Builder().setDisplayName(name).build()
            user.updateProfile(change).await()
        }
        CloudUser(
            user.uid, name, user.email.orEmpty(),
            registeredAt = user.metadata?.creationTimestamp ?: System.currentTimeMillis()
        )
    }

    suspend fun signIn(email: String, password: String): Result<CloudUser> = cloudCall {
        val user = auth.signInWithEmailAndPassword(email, password).await().user
            ?: error("Could not log in")
        user.toCloudUser()
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> = cloudCall {
        auth.sendPasswordResetEmail(email).await()
        Unit
    }

    suspend fun changePassword(currentPassword: String, newPassword: String): Result<Unit> = cloudCall {
        val user = auth.currentUser ?: error("Please log in again")
        val credential = EmailAuthProvider.getCredential(user.email.orEmpty(), currentPassword)
        user.reauthenticate(credential).await()
        user.updatePassword(newPassword).await()
        Unit
    }

    fun signOut() = auth.signOut()

    /** True when the signed-in account came from "Continue with Google". */
    fun currentIsGoogle(): Boolean =
        auth.currentUser?.providerData?.any { it.providerId == "google.com" } == true

    /** Opens the Google account chooser and returns the ID token. */
    suspend fun googleIdToken(context: android.content.Context): Result<String> = cloudCall {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (resId == 0) error("Google sign-in is not set up yet: add the app's SHA-1 in Firebase, turn on the Google provider and put the new google-services.json in the app.")
        val option = com.google.android.libraries.identity.googleid.GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(context.getString(resId))
            .build()
        val request = androidx.credentials.GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = androidx.credentials.CredentialManager.create(context).getCredential(context, request).credential
        if (credential is androidx.credentials.CustomCredential &&
            credential.type == com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.createFrom(credential.data).idToken
        } else error("Google sign-in did not return an account")
    }

    suspend fun signInWithGoogle(idToken: String): Result<CloudUser> = cloudCall {
        val credential = com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null)
        val user = auth.signInWithCredential(credential).await().user ?: error("Could not log in with Google")
        user.toCloudUser()
    }

    /** Adds Google to the account that is signed in now (same account, same Username and coins). */
    suspend fun linkGoogle(idToken: String): Result<Unit> = cloudCall {
        val user = auth.currentUser ?: error("Please log in again")
        user.linkWithCredential(com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null)).await()
        Unit
    }

    /** Sets the name shown for the account (after the person edits it). */
    suspend fun setDisplayName(name: String) {
        runCatching {
            auth.currentUser?.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build())?.await()
        }
    }

    suspend fun fetchProfile(uid: String): Result<PublicProfile?> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            db.collection("users").document(uid).get().await().toProfile()
        }
    }

    /** Search by full email address, or by the beginning of any part of a name. */
    suspend fun searchUsers(query: String): Result<List<CloudUser>> = cloudCall {
        val clean = normalise(query)
        withTimeout(CLOUD_TIMEOUT_MS) {
            if (clean.contains("@")) {
                if (clean.contains("/")) return@withTimeout emptyList()
                val uid = db.collection("emails").document(clean).get().await().getString("uid")
                    ?: return@withTimeout emptyList()
                val profile = db.collection("users").document(uid).get().await().toProfile()
                    ?: return@withTimeout emptyList()
                listOf(CloudUser(uid, profile.name, clean, profile))
            } else {
                db.collection("users")
                    .whereArrayContains("keywords", clean.take(MAX_KEYWORD_LENGTH))
                    .limit(SEARCH_LIMIT)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { doc ->
                        doc.toProfile()?.let { CloudUser(doc.id, it.name, "", it) }
                    }
            }
        }
    }

    private fun DocumentSnapshot.toProfile(): PublicProfile? {
        val name = getString("name") ?: return null
        return PublicProfile(
            name = name,
            showCoins = getBoolean("showCoins") ?: false,
            coins = getLong("coins") ?: 0L,
            authorityCoins = getLong("authorityCoins") ?: 0L
        )
    }

    private fun FirebaseUser.toCloudUser(): CloudUser {
        val mail = email.orEmpty()
        val shownName = displayName?.takeIf { it.isNotBlank() } ?: mail.substringBefore("@")
        return CloudUser(uid, shownName, mail, registeredAt = metadata?.creationTimestamp ?: 0L)
    }

    private companion object {
        const val SEARCH_LIMIT = 20L
    }
}

private const val MAX_KEYWORD_LENGTH = 20
private const val MAX_KEYWORDS = 100

private fun normalise(text: String): String =
    text.trim().lowercase().split(Regex("\\s+")).joinToString(" ")

/** "Syeda Sanober" can be found by "sy", "syeda s", "sano" and so on. */
internal fun searchKeywords(name: String): List<String> {
    val clean = normalise(name)
    return (listOf(clean) + clean.split(" "))
        .flatMap { part ->
            (2..minOf(part.length, MAX_KEYWORD_LENGTH)).map { part.take(it) }
        }
        .distinct()
        .take(MAX_KEYWORDS)
}
