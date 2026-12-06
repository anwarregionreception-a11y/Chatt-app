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
 * One person on a group's stage. [x] is 0 (left) to 1 (right), or [ARRIVED] for someone who has
 * not moved yet. [since] is the server time of arrival.
 */
data class StagePerson(val uid: String, val name: String, val x: Float, val since: Long) {
    companion object {
        const val ARRIVED = -1f
    }
}

/**
 * Who is in a group room right now, and where they stand, kept in the Realtime Database.
 * The server removes a person about a minute after the connection is lost (onDisconnect),
 * so a person stays while the app is minimised and goes soon after the signal or the app is gone.
 *
 * Layout (see database.rules.json): stage/{groupId}/{uid} = { n: name, x: place, s: arrival }
 */
class CloudStageService(private val custom: FirebaseDatabase? = null) {
    private val database by lazy { custom ?: FirebaseDatabase.getInstance(DATABASE_URL) }

    private fun room(groupId: String) = database.getReference("stage").child(groupId)

    fun observe(groupId: String): Flow<List<StagePerson>> = callbackFlow {
        val reference = room(groupId)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val people = snapshot.children.mapNotNull { child ->
                    val uid = child.key ?: return@mapNotNull null
                    val name = child.child("n").value as? String ?: return@mapNotNull null
                    val x = (child.child("x").value as? Number)?.toFloat() ?: StagePerson.ARRIVED
                    val since = (child.child("s").value as? Number)?.toLong() ?: 0L
                    StagePerson(uid, name, x.coerceIn(StagePerson.ARRIVED, 1f), since)
                }
                // The latest arrivals count when a room is very full
                trySend(people.sortedByDescending { it.since }.take(MAX_PEOPLE))
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        reference.addValueEventListener(listener)
        awaitClose { reference.removeEventListener(listener) }
    }

    /** True while the phone is connected to the Realtime Database. */
    fun observeConnected(): Flow<Boolean> = callbackFlow {
        val reference = database.getReference(".info/connected")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.value == true)
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(false)
            }
        }
        reference.addValueEventListener(listener)
        awaitClose { reference.removeEventListener(listener) }
    }

    /** A person's presence in one room. Call [close] to leave the room. */
    inner class Session(
        groupId: String,
        uid: String,
        private val name: String,
        /** Called once with the server time of arriving in the room. */
        private val onArrived: (Long) -> Unit
    ) {
        private val mine = room(groupId).child(uid)
        private val connected = database.getReference(".info/connected")
        private var x = StagePerson.ARRIVED
        private var closed = false
        private var reported = false

        // Listening to the own record keeps the connection open while the app is minimised.
        private val keepOpen = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) = Unit
            override fun onCancelled(error: DatabaseError) = Unit
        }

        private val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (closed || snapshot.value != true) return
                // Each time the connection comes back: arrange the removal first, then stand up.
                mine.onDisconnect().removeValue().addOnCompleteListener {
                    if (!closed) {
                        mine.setValue(
                            mapOf("n" to name.take(50), "x" to x.toDouble(), "s" to ServerValue.TIMESTAMP)
                        ).addOnSuccessListener { reportArrival() }
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }

        private fun reportArrival() {
            if (reported || closed) return
            mine.child("s").get().addOnSuccessListener { snapshot ->
                val time = (snapshot.value as? Number)?.toLong()
                if (time != null && !reported && !closed) {
                    reported = true
                    onArrived(time)
                }
            }
        }

        init {
            mine.addValueEventListener(keepOpen)
            connected.addValueEventListener(listener)
        }

        fun moveTo(newX: Float) {
            if (closed) return
            x = newX.coerceIn(0f, 1f)
            mine.updateChildren(mapOf<String, Any>("x" to x.toDouble()))
        }

        fun close() {
            if (closed) return
            closed = true
            connected.removeEventListener(listener)
            mine.removeEventListener(keepOpen)
            mine.removeValue()
        }
    }

    companion object {
        /** The Realtime Database must be created in the United States (us-central1) for this address. */
        const val DATABASE_URL = "https://rabbta-16040-default-rtdb.firebaseio.com"
        private const val MAX_PEOPLE = 40
    }
}
