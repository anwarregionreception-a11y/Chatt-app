package com.example.data.remote

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * One player in the Cannon arena. [ball] is the loaded ball, or empty for a player who waits
 * outside the flags. [x] is the place between the flags (108..696) and [aim] the angle (-30..60).
 * [fire] counts the shots and [said] counts the results; [text] is the latest result.
 */
data class CannonPerson(
    val uid: String,
    val name: String,
    val look: String,
    val x: Double,
    val aim: Double,
    val ball: String,
    val since: Long,
    val fire: Long,
    val said: Long,
    val text: String
)

/**
 * Who is in the Cannon arena right now and what they do, kept in the Realtime Database (free,
 * and gone about a minute after the connection is lost). Every player keeps their own barrels;
 * the arena shows the cannons and the results of the shots.
 *
 * Layout (see database.rules.json): cannon/{uid} = { n, l, x, g, b, s, f, h: { i, t } }
 */
class CloudCannonRoomService {
    private val database by lazy { FirebaseDatabase.getInstance(CloudStageService.DATABASE_URL) }

    private fun room() = database.getReference("cannon")

    /** How far this phone's clock is from the server's, in milliseconds (changes now and then). */
    fun clockOffsets(): Flow<Long> = callbackFlow {
        val ref = database.getReference(".info/serverTimeOffset")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.getValue(Long::class.java) ?: 0L)
            }
            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    fun observe(): Flow<List<CannonPerson>> = callbackFlow {
        val reference = room()
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val people = snapshot.children.mapNotNull { child ->
                    val uid = child.key ?: return@mapNotNull null
                    val name = child.child("n").value as? String ?: return@mapNotNull null
                    fun number(key: String) = (child.child(key).value as? Number)?.toDouble() ?: 0.0
                    CannonPerson(
                        uid = uid,
                        name = name,
                        look = child.child("l").value as? String ?: "",
                        x = number("x"),
                        aim = number("g"),
                        ball = child.child("b").value as? String ?: "",
                        since = number("s").toLong(),
                        fire = number("f").toLong(),
                        said = (child.child("h").child("i").value as? Number)?.toLong() ?: 0L,
                        text = child.child("h").child("t").value as? String ?: ""
                    )
                }
                trySend(people.sortedByDescending { it.since }.take(MAX_PEOPLE))
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        reference.addValueEventListener(listener)
        awaitClose { reference.removeEventListener(listener) }
    }

    /** The player's place in the arena. Call [close] to leave. */
    inner class Session(uid: String, private val name: String, private var look: String) {
        private val mine = room().child(uid)
        private val connected = database.getReference(".info/connected")
        private var x = 405.0
        private var aim = 10.0
        private var ball = ""
        private var fired = 0L
        private var said = 0L
        private var text = ""
        private var closed = false

        // Listening to the own record keeps the connection open while the app is minimised.
        private val keepOpen = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) = Unit
            override fun onCancelled(error: DatabaseError) = Unit
        }

        private fun record(): Map<String, Any> {
            val data = mutableMapOf<String, Any>(
                "n" to name.take(50),
                "l" to look.take(80),
                "x" to x,
                "g" to aim,
                "b" to ball,
                "s" to ServerValue.TIMESTAMP,
                "f" to fired
            )
            if (said > 0) data["h"] = mapOf("i" to said, "t" to text)
            return data
        }

        private val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (closed || snapshot.value != true) return
                // Each time the connection comes back: arrange the removal first, then stand up.
                mine.onDisconnect().removeValue().addOnCompleteListener {
                    if (!closed) mine.setValue(record())
                }
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }

        init {
            mine.addValueEventListener(keepOpen)
            connected.addValueEventListener(listener)
        }

        fun place(newX: Double, newAim: Double, newBall: String) {
            if (closed) return
            x = newX.coerceIn(108.0, 696.0)
            aim = newAim.coerceIn(-30.0, 60.0)
            ball = newBall.take(12)
            mine.updateChildren(mapOf<String, Any>("x" to x, "g" to aim, "b" to ball))
        }

        fun fire() {
            if (closed) return
            fired += 1
            mine.updateChildren(mapOf<String, Any>("f" to fired))
        }

        fun say(result: String) {
            if (closed) return
            said += 1
            text = result.take(200)
            mine.updateChildren(mapOf<String, Any>("h" to mapOf("i" to said, "t" to text)))
        }

        fun close() {
            if (closed) return
            closed = true
            connected.removeEventListener(listener)
            mine.removeEventListener(keepOpen)
            mine.removeValue()
        }
    }

    private companion object {
        const val MAX_PEOPLE = 40
    }
}
