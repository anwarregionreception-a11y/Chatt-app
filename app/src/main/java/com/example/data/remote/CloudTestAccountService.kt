package com.example.data.remote

import android.content.Context
import com.example.domain.UserIds
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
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

    /** Each test account has its own connection, so several can be signed in at the same time. */
    private fun second(account: TestLogin): FirebaseApp {
        val name = "tester_" + kotlin.math.abs(account.login.lowercase().hashCode())
        return try {
            FirebaseApp.getInstance(name)
        } catch (e: IllegalStateException) {
            FirebaseApp.initializeApp(context, FirebaseApp.getInstance().options, name)
                ?: error("Could not start the test connection")
        }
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
                val app = second(account)
                val auth = FirebaseAuth.getInstance(app)
                val user = auth.signInWithEmailAndPassword(emailOf(account.login), account.password).await().user
                    ?: error("Could not sign in")
                val db = FirebaseFirestore.getInstance(app)
                val name = db.collection("users").document(user.uid).get().await().getString("name") ?: account.login
                try {
                    block(db, user.uid, name)
                } finally {
                    if (!TestStage.active.containsKey(account.login)) auth.signOut()
                }
            }
        }

    /**
     * Puts the test account on the group's stage, as if it had logged in there: it becomes a member
     * (if it is not one yet) and stands in the room until [stop], a kick, or the app is closed.
     */
    suspend fun standIn(account: TestLogin, groupId: String): Result<String> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS * 3) {
            val app = second(account)
            val auth = FirebaseAuth.getInstance(app)
            val user = auth.signInWithEmailAndPassword(emailOf(account.login), account.password).await().user
                ?: error("Could not sign in")
            val db = FirebaseFirestore.getInstance(app)
            val name = db.collection("users").document(user.uid).get().await().getString("name") ?: account.login
            val member = db.collection("groups").document(groupId).collection("members").document(user.uid)
            if (!member.get().await().exists()) CloudGroupService(db).join(groupId, user.uid).getOrThrow()
            TestStage.start(account.login, groupId, user.uid, name, app)
            "On the stage as $name"
        }
    }

    fun stop(account: TestLogin) = TestStage.stop(account.login)
    fun moveAll() = TestStage.moveAll()
}

/** The test accounts that are standing on a stage right now (kept while the app is open). */
object TestStage {
    class Active(val session: CloudStageService.Session, val auth: FirebaseAuth, val watch: kotlinx.coroutines.Job)

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
    val active = java.util.concurrent.ConcurrentHashMap<String, Active>()

    fun start(login: String, groupId: String, uid: String, name: String, app: FirebaseApp) {
        stop(login)
        val database = com.google.firebase.database.FirebaseDatabase.getInstance(app, CloudStageService.DATABASE_URL)
        val session = CloudStageService(database).Session(groupId, uid, name) { }
        val watch = scope.launch {
            CloudGroupService(FirebaseFirestore.getInstance(app)).observeKick(groupId, uid).collect { live ->
                if ((live.data ?: 0L) > System.currentTimeMillis()) stop(login)
            }
        }
        active[login] = Active(session, FirebaseAuth.getInstance(app), watch)
        scope.launch {
            kotlinx.coroutines.delay(1500)
            session.moveTo(0.1f + kotlin.random.Random.nextFloat() * 0.8f)
        }
    }

    fun stop(login: String) {
        active.remove(login)?.let {
            it.watch.cancel()
            it.session.close()
            it.auth.signOut()
        }
    }

    fun moveAll() {
        active.values.forEach { it.session.moveTo(0.1f + kotlin.random.Random.nextFloat() * 0.8f) }
    }
}
