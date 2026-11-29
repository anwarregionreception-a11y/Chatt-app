package com.example.room

import android.content.Context
import android.content.Intent
import com.example.data.remote.CloudAccountService
import com.example.data.remote.CloudStageService
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The one group room the user is in. It lives outside the screens, so the user stays on the
 * stage while looking at other screens or while the app is minimised. The user leaves with the
 * exit button, by entering another group, by logging out, by closing the app, or when removed
 * from the group.
 */
object StageRoom {
    data class Room(val groupId: String, val groupName: String, val uid: String)

    private val state = MutableStateFlow<Room?>(null)
    val current: StateFlow<Room?> = state

    /** When the current room was entered (phone time). */
    var enteredAt = 0L
        private set

    private val stage = CloudStageService()
    private val account by lazy { CloudAccountService() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: CloudStageService.Session? = null
    private var activityJob: Job? = null
    private val watchers = mutableListOf<ListenerRegistration>()

    fun enter(context: Context, uid: String, name: String, groupId: String, groupName: String, isPublic: Boolean) {
        val now = state.value
        if (now != null && now.groupId == groupId && now.uid == uid) return
        leave(context)
        val room = Room(groupId, groupName, uid)
        session = stage.Session(groupId, uid, name)
        enteredAt = System.currentTimeMillis()
        state.value = room
        // Others see "online in this group" in the profile, for public groups.
        if (isPublic) {
            activityJob = scope.launch {
                while (true) {
                    launch { account.setActivity(uid, groupId, groupName) }
                    delay(5L * 60L * 1000L)
                }
            }
        }
        watchRemoval(context.applicationContext, room)
        runCatching {
            context.applicationContext.startService(Intent(context.applicationContext, RoomService::class.java))
        }
    }

    fun moveTo(x: Float) {
        session?.moveTo(x)
    }

    fun leave(context: Context) {
        val room = state.value ?: return
        state.value = null
        watchers.forEach { it.remove() }
        watchers.clear()
        activityJob?.cancel()
        activityJob = null
        account.clearActivity(room.uid)
        session?.close()
        session = null
        runCatching {
            context.applicationContext.stopService(Intent(context.applicationContext, RoomService::class.java))
        }
    }

    /** Leaves when the user is removed from the group or kicked, also while minimised. */
    private fun watchRemoval(context: Context, room: Room) {
        val group = FirebaseFirestore.getInstance().collection("groups").document(room.groupId)
        watchers += group.collection("members").document(room.uid).addSnapshotListener { doc, _ ->
            if (doc != null && !doc.metadata.isFromCache && !doc.exists() && state.value == room) {
                leave(context)
            }
        }
        watchers += group.collection("kicks").document(room.uid).addSnapshotListener { doc, _ ->
            val until = doc?.getTimestamp("until", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (until != null && until.toDate().time > System.currentTimeMillis() && state.value == room) {
                leave(context)
            }
        }
    }
}
