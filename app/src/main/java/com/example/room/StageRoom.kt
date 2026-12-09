package com.example.room

import android.content.Context
import android.content.Intent
import com.example.data.remote.AuthorityKick
import com.example.data.remote.CloudAccountService
import com.example.data.remote.CloudPowerService
import com.example.data.remote.CloudStageService
import com.example.notify.Notifier
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * The one group room the user is in. It lives outside the screens, so the user stays on the
 * stage while looking at other screens or while the app is minimised. The user leaves with the
 * exit button, by entering another group, by logging out, by closing the app, or when removed
 * from the group.
 */
object StageRoom {
    data class Room(val groupId: String, val groupName: String, val uid: String)

    /** A line in the chat about someone appearing or leaving. [time] is server time. */
    data class Note(val id: String, val text: String, val time: Long)

    /** Shown as a popup to a user who has just been removed by an authority kick. */
    data class KickNotice(val uid: String, val groupId: String, val groupName: String, val kick: AuthorityKick)

    private val notice = MutableStateFlow<KickNotice?>(null)
    val kickNotice: StateFlow<KickNotice?> = notice

    fun dismissKickNotice() {
        notice.value = null
    }

    private val state = MutableStateFlow<Room?>(null)
    val current: StateFlow<Room?> = state

    private val since = MutableStateFlow(0L)

    /**
     * When the user entered the current room (server time), or 0 while not yet known. The chat
     * shows only what was said after this, so leaving a group gives a fresh chat next time.
     */
    val chatSince: StateFlow<Long> = since

    private val noteList = MutableStateFlow<List<Note>>(emptyList())
    val notes: StateFlow<List<Note>> = noteList

    /** When the current room was entered (phone time). */
    var enteredAt = 0L
        private set

    private val stage = CloudStageService()
    private val account by lazy { CloudAccountService() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: CloudStageService.Session? = null
    private var activityJob: Job? = null
    private var peopleJob: Job? = null
    private var sinceJob: Job? = null
    private var clockOffset = 0L
    private var noteNumber = 0L
    private val watchers = mutableListOf<ListenerRegistration>()

    fun enter(context: Context, uid: String, name: String, groupId: String, groupName: String, isPublic: Boolean) {
        val now = state.value
        if (now != null && now.groupId == groupId && now.uid == uid) return
        leave(context)
        val room = Room(groupId, groupName, uid)
        enteredAt = System.currentTimeMillis()
        clockOffset = 0L
        since.value = 0L
        noteList.value = emptyList()
        state.value = room

        // The server time of arriving starts the chat; the phone's time if the server is silent.
        fun start(time: Long) {
            if (state.value != room || since.value != 0L) return
            since.value = time
            addNote(appearedText(uid, name), time + 1)
        }
        session = stage.Session(groupId, uid, name) { serverTime ->
            clockOffset = serverTime - System.currentTimeMillis()
            // A small margin, as the chat and the stage keep their own clocks
            start(serverTime - 1000L)
        }
        sinceJob = scope.launch {
            delay(SERVER_WAIT_MS)
            start(enteredAt - 5000L)
        }
        watchPeople(room)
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
        peopleJob?.cancel()
        peopleJob = null
        sinceJob?.cancel()
        sinceJob = null
        since.value = 0L
        noteList.value = emptyList()
        account.clearActivity(room.uid)
        session?.close()
        session = null
        runCatching {
            context.applicationContext.stopService(Intent(context.applicationContext, RoomService::class.java))
        }
    }

    /** A line in the chat that every member of the Cannon arena derives for themselves. */
    fun announce(text: String) = addNote(text, System.currentTimeMillis() + clockOffset)

    private fun addNote(text: String, time: Long) {
        noteList.value = (noteList.value + Note("note_${++noteNumber}", text, time)).takeLast(MAX_NOTES)
    }

    /** Writes a note when another member appears in the room or leaves it. */
    private fun watchPeople(room: Room) {
        val members = FirebaseFirestore.getInstance()
            .collection("groups").document(room.groupId).collection("members")
        // Names of the members seen in the room
        val names = mutableMapOf<String, String>()
        var before: Set<String>? = null
        peopleJob = scope.launch {
            stage.observe(room.groupId).catch { }.collect { people ->
                val others = people.filter { it.uid != room.uid }
                val old = before
                before = others.map { it.uid }.toSet()
                others.filter { old == null || it.uid !in old }.forEach { person ->
                    members.document(person.uid).get().addOnSuccessListener { doc ->
                        val name = doc.getString("name")
                        if (name != null && state.value == room) {
                            names[person.uid] = name
                            // Those already here when I came get no note
                            if (old != null) addNote(appearedText(person.uid, name), person.since)
                        }
                    }
                }
                old?.filter { uid -> others.none { it.uid == uid } }?.forEach { uid ->
                    names.remove(uid)?.let { name ->
                        addNote("$name left the group", System.currentTimeMillis() + clockOffset)
                    }
                }
            }
        }
    }

    /** Leaves when the user is removed from the group or kicked, also while minimised. */
    private fun watchRemoval(context: Context, room: Room) {
        val group = FirebaseFirestore.getInstance().collection("groups").document(room.groupId)
        watchers += group.collection("members").document(room.uid).addSnapshotListener { doc, _ ->
            if (doc != null && !doc.metadata.isFromCache && !doc.exists() && state.value == room) {
                val entered = if (since.value > 0L) since.value else enteredAt
                leave(context)
                tellIfKicked(context, room, entered)
            }
        }
        watchers += group.collection("kicks").document(room.uid).addSnapshotListener { doc, _ ->
            val until = doc?.getTimestamp("until", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (until != null && until.toDate().time > System.currentTimeMillis() && state.value == room) {
                leave(context)
            }
        }
    }

    /** If the removal was an authority kick made during this visit, says so. */
    private fun tellIfKicked(context: Context, room: Room, entered: Long) {
        FirebaseFirestore.getInstance()
            .collection("groups").document(room.groupId).collection("akicks").document(room.uid)
            .get(Source.SERVER)
            .addOnSuccessListener { doc ->
                val kick = CloudPowerService.kickFrom(doc) ?: return@addOnSuccessListener
                // A little room for the difference between the clocks
                if (kick.at < entered - CLOCK_MARGIN_MS) return@addOnSuccessListener
                notice.value = KickNotice(room.uid, room.groupId, room.groupName, kick)
                Notifier.show(
                    context,
                    room.groupId.hashCode(),
                    "You were removed from ${room.groupName}",
                    "Kicked by ${kick.byName}. Open the app to send a complaint."
                )
            }
    }

    private const val CLOCK_MARGIN_MS = 60_000L
    private const val SERVER_WAIT_MS = 4000L
    private const val MAX_NOTES = 100

    private fun appearedText(uid: String, name: String): String =
        if (com.example.data.remote.VipDirectory.isVip(uid)) "VIP $name appeared in your Group"
        else "$name appeared in the group"
}
