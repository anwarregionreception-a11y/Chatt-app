package com.example.data.remote

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** One person standing on the stage of a group. [x] is 0 (left) to 1 (right). */
data class StagePerson(val uid: String, val name: String, val x: Float, val avatar: String)

/**
 * Who is in a group room right now, and where they stand, kept in the Realtime Database.
 * The server removes a person about a minute after the connection is lost (onDisconnect),
 * so a person stays while the app is only minimised and goes soon after the app is closed.
 *
 * Layout: stage/{groupId}/{uid} = { n: name, x: 0..1, a: avatar key }
 */
class CloudStageService {
    private val database by lazy { FirebaseDatabase.getInstance(DATABASE_URL) }

    private fun room(groupId: String) = database.getReference("stage").child(groupId)

    fun observe(groupId: String): Flow<List<StagePerson>> = callbackFlow {
        val reference = room(groupId)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(
                    snapshot.children.mapNotNull { child ->
                        val uid = child.key ?: return@mapNotNull null
                        val name = child.child("n").getValue(String::class.java) ?: return@mapNotNull null
                        val x = (child.child("x").value as? Number)?.toFloat() ?: 0.5f
                        val avatar = child.child("a").getValue(String::class.java) ?: "b1"
                        StagePerson(uid, name, x.coerceIn(0f, 1f), avatar)
                    }.take(MAX_PEOPLE)
                )
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        reference.addValueEventListener(listener)
        awaitClose { reference.removeEventListener(listener) }
    }

    /** A person's presence in one room. Call [close] to leave the room. */
    inner class Session(
        private val groupId: String,
        private val uid: String,
        private val name: String,
        private var x: Float,
        private var avatar: String
    ) : AutoCloseable {
        private val mine = room(groupId).child(uid)
        private val connected = database.getReference(".info/connected")
        private var closed = false
        private val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (closed || snapshot.getValue(Boolean::class.java) != true) return
                // Every time the connection comes back: arrange the removal first, then stand on the stage.
                mine.onDisconnect().removeValue().addOnCompleteListener { if (!closed) publish() }
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }

        init {
            connected.addValueEventListener(listener)
        }

        private fun publish() {
            mine.setValue(mapOf("n" to name.take(50), "x" to x.toDouble(), "a" to avatar))
        }

        fun moveTo(newX: Float) {
            x = newX.coerceIn(0f, 1f)
            if (!closed) mine.child("x").setValue(x.toDouble())
        }

        fun setAvatar(newAvatar: String) {
            if (newAvatar == avatar) return
            avatar = newAvatar
            if (!closed) mine.child("a").setValue(avatar)
        }

        override fun close() {
            if (closed) return
            closed = true
            connected.removeEventListener(listener)
            mine.onDisconnect().cancel()
            mine.removeValue()
        }
    }

    fun join(groupId: String, uid: String, name: String, x: Float, avatar: String): Session =
        Session(groupId, uid, name, x, avatar)

    companion object {
        /** The Realtime Database must be created in the United States (us-central1) for this address. */
        const val DATABASE_URL = "https://rabbta-16040-default-rtdb.firebaseio.com"
        private const val MAX_PEOPLE = 40
    }
}
