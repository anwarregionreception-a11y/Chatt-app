package com.example.data.remote

import android.content.Context
import com.example.domain.UserIds
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** A test account of the Owner: the ID (or email) and the password, kept only on this phone. */
data class TestLogin(val login: String, val password: String)

/**
 * Owner tool: acts as a test account on a second, separate Firebase connection, so the Owner stays
 * logged in as himself. It can put the test accounts into a group and let them write there.
 * The passwords are saved only on the Owner's phone.
 */
class CloudTestAccountService(private val context: Context) {
    private val prefs = context.getSharedPreferences("owner_test_accounts", Context.MODE_PRIVATE)

    fun list(): List<TestLogin> = (prefs.getString("list", "") ?: "").split("\n")
        .filter { it.contains("\t") }
        .map { line -> line.split("\t", limit = 2).let { TestLogin(it[0], it[1]) } }

    fun save(accounts: List<TestLogin>) {
        prefs.edit().putString("list", accounts.joinToString("\n") { it.login + "\t" + it.password }).commit()
    }

    private fun cloud(ownerUid: String) =
        FirebaseFirestore.getInstance().collection("ownerTestAccounts").document(ownerUid)

    /** The copy kept online (only the Owner can read it), so the list also survives a reinstall. */
    suspend fun cloudList(ownerUid: String): Result<List<TestLogin>> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            (cloud(ownerUid).get().await().get("list") as? List<*>).orEmpty().mapNotNull { entry ->
                val m = entry as? Map<*, *> ?: return@mapNotNull null
                val l = m["login"] as? String ?: return@mapNotNull null
                TestLogin(l, m["password"] as? String ?: "")
            }
        }
    }

    suspend fun cloudSave(ownerUid: String, accounts: List<TestLogin>): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            cloud(ownerUid).set(mapOf("list" to accounts.map { mapOf("login" to it.login, "password" to it.password) })).await()
            Unit
        }
    }

    private fun second(): FirebaseApp = try {
        FirebaseApp.getInstance("tester")
    } catch (e: IllegalStateException) {
        FirebaseApp.initializeApp(context, FirebaseApp.getInstance().options, "tester")
            ?: error("Could not start the test connection")
    }

    private suspend fun emailOf(login: String): String {
        val typed = login.trim()
        if (typed.contains("@")) return typed
        val id = UserIds.normalise(typed)
        val record = FirebaseFirestore.getInstance().collection("userids").document(id).get().await()
        if (!record.exists()) error("User ID not found: $id")
        return record.getString("loginEmail") ?: UserIds.syntheticEmail(id)
    }

    /** Signs the test account in on the second connection and runs [block] there. */
    suspend fun <T> act(account: TestLogin, block: suspend (db: FirebaseFirestore, uid: String, name: String) -> T): Result<T> =
        cloudCall {
            withTimeout(CLOUD_TIMEOUT_MS * 3) {
                val app = second()
                val auth = FirebaseAuth.getInstance(app)
                val user = auth.signInWithEmailAndPassword(emailOf(account.login), account.password).await().user
                    ?: error("Could not sign in")
                val db = FirebaseFirestore.getInstance(app)
                val name = db.collection("users").document(user.uid).get().await().getString("name") ?: account.login
                try {
                    block(db, user.uid, name)
                } finally {
                    auth.signOut()
                }
            }
        }
}
