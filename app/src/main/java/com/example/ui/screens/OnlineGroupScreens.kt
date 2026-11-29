@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import com.example.data.remote.StagePerson
import com.example.room.StageRoom
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.data.remote.Supervisor
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppConstants
import com.example.data.local.FriendRelationEntity
import com.example.data.remote.CloudGroup
import com.example.data.remote.GroupChatMessage
import com.example.data.remote.Live
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.flow.flowOf
import com.example.data.remote.StaffRole
import com.example.ui.theme.ChatSentBubble
import kotlinx.coroutines.delay

/** All public and private groups: the Owner's first, then the biggest. */
@Composable
fun OnlineGroupsTab(onOpenGroup: (String) -> Unit, modifier: Modifier = Modifier) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val live = rememberLive(myUid) { viewModel.groups.observeGroups() }
    val groups = live.data.orEmpty().sortedWith(
        compareByDescending<CloudGroup> { it.ownerUid == AppConstants.OWNER_UID }
            .thenByDescending { it.memberCount }
            .thenBy { it.name.lowercase() }
    )
    val isOwner = myUid == AppConstants.OWNER_UID
    var showCreate by remember { mutableStateOf(false) }
    val room by StageRoom.current.collectAsStateWithLifecycle()

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            liveStatus(live, "Abhi koi group nahi. Neeche se naya group banayen.")
            items(groups, key = { it.id }) { group ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenGroup(group.id) }
                        .testTag("group_card_${group.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            if (group.isPublic) Icons.Filled.Public else Icons.Filled.Lock,
                            contentDescription = if (group.isPublic) "Public" else "Private",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(group.name, style = MaterialTheme.typography.titleMedium)
                            if (group.description.isNotBlank()) {
                                Text(group.description, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            }
                            Text(
                                (if (group.isPublic) "Public" else "Private") +
                                    " • ${group.memberCount} members" +
                                    if (group.ownerUid == AppConstants.OWNER_UID) " • Owner ka group" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (room?.groupId == group.id) {
                                Text(
                                    "\u25CF Aap yahan online hain",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
        ExtendedFloatingActionButton(
            onClick = { showCreate = true },
            icon = { Icon(Icons.Filled.AddCircle, contentDescription = null) },
            text = { Text(if (isOwner) "Naya Group" else "Naya Group (200 Coins)") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("buy_group_fab")
        )
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var isPublic by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Naya Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        label = { Text("Group ka naam") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it.take(200) },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    SwitchRow(if (isPublic) "Public group" else "Private group", isPublic) { isPublic = it }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val a = name
                        val b = description
                        val c = isPublic
                        viewModel.runAction("Group ban gaya") { me ->
                            viewModel.groups.createGroup(me, a, b, c, if (isOwner) 0L else GROUP_PRICE)
                        }
                        showCreate = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Banayen") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }
}

private const val GROUP_PRICE = AppConstants.GROUP_PURCHASE_COINS

@Composable
fun OnlineGroupScreen(
    groupId: String,
    friendRelations: List<FriendRelationEntity>,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenInfo: () -> Unit,
    onSwitchGroup: (String) -> Unit
) {
    val viewModel = LocalAppViewModel.current
    val myUid = viewModel.currentUserId.collectAsStateWithLifecycle().value ?: return
    val myRole by viewModel.myRole.collectAsStateWithLifecycle()

    val groupState = rememberLive(groupId) { viewModel.groups.observeGroup(groupId) }
    val group = groupState.data?.value
    val membership = rememberLive(groupId, myUid) { viewModel.groups.observeMembership(groupId, myUid) }.data
    val member = membership?.value
    val isAppOwner = myUid == AppConstants.OWNER_UID
    val isModerator = myRole == StaffRole.MODERATOR
    val manages = group?.ownerUid == myUid || isAppOwner

    var showMembers by remember { mutableStateOf(false) }
    var showSwitcher by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Pair<String, String>?>(null) }
    val context = LocalContext.current
    val room by StageRoom.current.collectAsStateWithLifecycle()
    // The stage can be read by members and staff only
    val seesStage = member != null || isAppOwner || isModerator
    val roomView = key(seesStage) {
        if (seesStage) rememberRoomView(groupId) else RoomView(null, null)
    }
    val scene = rememberStageScene(groupId, roomView.people)
    val supervisors = rememberLive(groupId) { viewModel.moderation.observeSupervisors(groupId) }.data.orEmpty()

    // Remember the visit, for the "Last visited" list
    LaunchedEffect(group?.id) {
        if (group != null) viewModel.store.recordVisit(myUid, group.id, group.name)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column(modifier = Modifier.clickable { onOpenInfo() }) {
                        Text(group?.name ?: "Group", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        if (group != null) {
                            Text(
                                "${group.memberCount} members" + (roomView.people?.let { " • ${it.size} online" } ?: ""),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showSwitcher = true }) {
                        Icon(Icons.Filled.RocketLaunch, contentDescription = "Group Switcher")
                    }
                    if (room?.groupId == groupId) {
                        IconButton(onClick = {
                            StageRoom.leave(context)
                            onBack()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Room se bahar")
                        }
                    }
                    if (member != null || isAppOwner || isModerator) {
                        IconButton(onClick = { showMembers = true }) {
                            Icon(Icons.Filled.Group, contentDescription = "Members")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                groupState.error != null -> Text(groupState.error, modifier = Modifier.padding(16.dp))
                groupState.data == null || membership == null ->
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                group == null -> Text("Yeh group ab mojood nahi", modifier = Modifier.padding(16.dp))
                member == null && !isAppOwner && !isModerator -> JoinPanel(group, myUid)
                else -> GroupMessages(
                    group = group,
                    memberName = member?.name,
                    isStaff = isAppOwner || isModerator,
                    canDelete = manages || isModerator,
                    supervisors = supervisors,
                    roomView = roomView,
                    scene = scene,
                    onOpenProfile = { uid, name ->
                        viewModel.rememberPerson(uid, name)
                        selected = uid to name
                    }
                )
            }
        }
    }

    if (showSwitcher) {
        GroupSwitcherDialog(
            currentGroupId = groupId,
            onPick = { id ->
                showSwitcher = false
                if (id != groupId) onSwitchGroup(id)
            },
            onDismiss = { showSwitcher = false }
        )
    }

    if (showMembers && group != null) {
        MembersDialog(
            group = group,
            myUid = myUid,
            manages = manages,
            amMember = member != null,
            onSelect = { uid, name ->
                viewModel.rememberPerson(uid, name)
                selected = uid to name
                showMembers = false
            },
            onLeft = {
                showMembers = false
                onBack()
            },
            onDismiss = { showMembers = false }
        )
    }

    selected?.let { (uid, name) ->
        UserProfileFor(
            uid = uid,
            name = name,
            friendRelations = friendRelations,
            onDismiss = { selected = null },
            group = GroupContext(groupId, group, supervisors),
            onChat = {
                selected = null
                onOpenChat(uid)
            }
        )
    }
}

@Composable
private fun JoinPanel(group: CloudGroup, myUid: String) {
    val viewModel = LocalAppViewModel.current
    val request = rememberLive(group.id, myUid) { viewModel.groups.observeOwnRequest(group.id, myUid) }.data
    val blackUntil = rememberLive(group.id, myUid) {
        viewModel.moderation.observeOwnBlacklist(group.id, myUid)
    }.data ?: 0L
    val waitUntil = rememberLive(group.id, myUid) {
        viewModel.moderation.observeOwnRemoval(group.id, myUid)
    }.data ?: 0L
    val whitelisted = rememberLive(group.id, myUid) {
        viewModel.moderation.observeOwnWhitelist(group.id, myUid)
    }.data == true
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            now = System.currentTimeMillis()
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(group.name, style = MaterialTheme.typography.headlineSmall)
        if (group.description.isNotBlank()) Text(group.description)
        Text("Group banane wala: ${group.ownerName}", style = MaterialTheme.typography.bodySmall)
        when {
            blackUntil > now -> Text(
                "Aap is group ki blacklist mein hain. ${formatDateTime(blackUntil)} tak andar nahi aa sakte.",
                color = MaterialTheme.colorScheme.error
            )
            !whitelisted && waitUntil > now -> Text(
                "Aap ko group se kick kiya gaya hai. ${formatDateTime(waitUntil)} ke baad dobara aa sakte hain.",
                color = MaterialTheme.colorScheme.error
            )
            group.isPublic || whitelisted -> Button(onClick = {
                viewModel.runAction("Aap group mein shamil ho gaye") { me -> viewModel.groups.join(group.id, me) }
            }) { Text("Join Group") }
            request?.value != null -> Text("Request bhej di gayi. Group banane wale ke approve ka intezar karein.")
            else -> Button(onClick = {
                viewModel.runAction("Request bhej di gayi") { me ->
                    viewModel.groups.requestToJoin(group.id, me)
                }
            }) { Text("Join Request bhejein (Private)") }
        }
    }
}

@Composable
private fun GroupMessages(
    group: CloudGroup,
    memberName: String?,
    isStaff: Boolean,
    canDelete: Boolean,
    supervisors: List<Supervisor>,
    roomView: RoomView,
    scene: StageScene,
    onOpenProfile: (String, String) -> Unit
) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val ban by viewModel.myBan.collectAsStateWithLifecycle()
    val kickedUntil = rememberLive(group.id, myUid) {
        viewModel.groups.observeKick(group.id, myUid.orEmpty())
    }.let { live ->
        // Staff may always read, so only ordinary members are held back.
        if (isStaff) 0L else live.data ?: 0L
    }

    // Re-check once the penalty has run out
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            now = System.currentTimeMillis()
        }
    }

    if (kickedUntil > now) {
        Text(
            "Moderator ne aap ko is group ki chat se ${formatDateTime(kickedUntil)} tak kick kiya hai.",
            modifier = Modifier.padding(24.dp),
            color = MaterialTheme.colorScheme.error
        )
        return
    }

    // A member sees only what is said while they are in the group; staff visitors see all
    val inGroup by StageRoom.current.collectAsStateWithLifecycle()
    val chatSince by StageRoom.chatSince.collectAsStateWithLifecycle()
    val roomNotes by StageRoom.notes.collectAsStateWithLifecycle()
    val amInRoom = inGroup?.groupId == group.id
    val from: Long? = when {
        memberName == null -> 0L
        amInRoom && chatSince > 0L -> chatSince
        else -> null
    }
    val messages = rememberLive(group.id, kickedUntil, from) {
        if (from == null) flowOf(Live<List<GroupChatMessage>>())
        else viewModel.groups.observeMessages(group.id, from)
    }
    val notes = if (memberName != null && amInRoom) roomNotes else emptyList()
    var input by remember { mutableStateOf("") }
    val banned = ban?.let { it.until > now } == true

    val context = LocalContext.current
    val me = myUid.orEmpty()
    val room by StageRoom.current.collectAsStateWithLifecycle()
    // Members stand on the stage until they leave the room, also with other screens open
    if (memberName != null && me.isNotEmpty()) {
        LaunchedEffect(group.id, me, memberName) {
            StageRoom.enter(context, me, memberName, group.id, group.name, group.isPublic)
        }
    }
    var actionFor by remember { mutableStateOf<Pair<StagePerson, List<StagePerson>>?>(null) }
    // Move mode: the chosen spot is only mine until Done
    var moving by remember(group.id) { mutableStateOf(false) }
    var draft by remember(group.id) { mutableStateOf<Float?>(null) }
    val listState = rememberLazyListState()
    // Messages and notes together, newest first
    val timeline: List<ChatLine> = remember(messages.data, notes) {
        (messages.data.orEmpty().map { ChatLine(it.id, it.sentAt, it, "") } +
            notes.map { ChatLine(it.id, it.time, null, it.text) })
            .sortedByDescending { it.time }
    }
    val newest = timeline.firstOrNull()
    // The keyboard needs the room, so the stage hides while typing
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                reverseLayout = true
            ) {
                if (memberName != null && !amInRoom) {
                    item { Text("Chat dekhne ke liye group mein wapas aayen.") }
                } else if (messages.error != null || timeline.isEmpty()) {
                    liveStatus(messages, "Abhi koi message nahi")
                }
                items(timeline, key = { it.id }) { line ->
                    val message = line.message
                    if (message == null) {
                        Text(
                            line.note,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF7FE7FF),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        return@items
                    }
                    val mine = message.senderId == myUid
                    val forMe = !mine && message.toId.isNotBlank() && message.toId == myUid
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = when {
                                forMe -> MaterialTheme.colorScheme.primaryContainer
                                mine -> ChatSentBubble
                                else -> MaterialTheme.colorScheme.surface
                            },
                            border = if (forMe) BorderStroke(2.dp, Color(0xFFFFD76A)) else null,
                            tonalElevation = 1.dp,
                            modifier = Modifier.widthIn(max = 300.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                if (!mine) {
                                    Text(
                                        message.senderName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable {
                                            onOpenProfile(message.senderId, message.senderName)
                                        }
                                    )
                                }
                                if (forMe) {
                                    Text(
                                        "\u2728 Aap ke liye",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFFFD76A)
                                    )
                                    Text(
                                        message.text,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                } else {
                                    Text(message.text, color = MaterialTheme.colorScheme.onSurface)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        formatTime(message.sentAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (canDelete && !mine) {
                                        IconButton(
                                            onClick = {
                                                viewModel.runAction("Message delete ho gaya") {
                                                    viewModel.groups.deleteMessage(group.id, message.id)
                                                }
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = "Delete",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            FollowNewest(listState, newest?.id, newest?.message?.senderId == me)
        }
        if (memberName != null && room?.groupId != group.id) {
            // After leaving from the notification while this screen stayed open
            TextButton(
                onClick = {
                    StageRoom.enter(context, me, memberName, group.id, group.name, group.isPublic)
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) { Text("Group mein wapas aayen") }
        }
        if (!typing) {
            GroupStage(
                group = group,
                myUid = me,
                myName = memberName,
                room = roomView,
                scene = scene,
                supervisors = supervisors,
                moving = moving,
                draft = draft,
                onDraft = { draft = it },
                onAvatarClick = { person, nearby -> actionFor = person to nearby },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
            if (moving) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = {
                        moving = false
                        draft = null
                    }) { Text("Cancel") }
                    Button(
                        onClick = {
                            draft?.let { StageRoom.moveTo(it) }
                            moving = false
                            draft = null
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("\u2714 Done") }
                }
            }
        }
        when {
            memberName == null -> Text(
                "Message bhejne ke liye pehle group join karein.",
                modifier = Modifier.padding(16.dp).navigationBarsPadding()
            )
            banned -> Text(
                "Aap sab groups ki chat se ${formatDateTime(ban?.until ?: 0L)} tak ban hain.",
                modifier = Modifier.padding(16.dp).navigationBarsPadding(),
                color = MaterialTheme.colorScheme.error
            )
            else -> Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Message...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f).testTag("group_msg_input")
                )
                FilledIconButton(
                    onClick = {
                        if (input.isNotBlank()) {
                            val text = input
                            viewModel.runAction { me ->
                                viewModel.sendGroupMessage(me, memberName, group.id, text)
                            }
                            input = ""
                        }
                    },
                    modifier = Modifier.size(48.dp).testTag("group_send_button")
                ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send") }
            }
        }
    }

    actionFor?.let { (person, nearby) ->
        AvatarActions(
            group = group,
            supervisors = supervisors,
            myUid = me,
            myName = memberName,
            targetUid = person.uid,
            targetName = person.name,
            nearby = nearby,
            onSwitch = { other -> actionFor = other to (nearby - other + person) },
            onProfile = {
                actionFor = null
                onOpenProfile(person.uid, person.name)
            },
            onMove = {
                actionFor = null
                draft = null
                moving = true
            },
            onDismiss = { actionFor = null }
        )
    }

    // Join button for staff who are only visiting
    if (memberName == null && group.isPublic) {
        Box(modifier = Modifier.fillMaxSize()) {
            TextButton(
                onClick = {
                    viewModel.runAction("Aap group mein shamil ho gaye") { me ->
                        viewModel.groups.join(group.id, me)
                    }
                },
                modifier = Modifier.align(Alignment.TopEnd)
            ) { Text("Join") }
        }
    }
}

/** One line of a group chat: a message, or a note about someone coming or going. */
private data class ChatLine(
    val id: String,
    val time: Long,
    val message: GroupChatMessage?,
    val note: String
)

@Composable
private fun MembersDialog(
    group: CloudGroup,
    myUid: String,
    manages: Boolean,
    amMember: Boolean,
    onSelect: (String, String) -> Unit,
    onLeft: () -> Unit,
    onDismiss: () -> Unit
) {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val members = rememberLive(group.id) { viewModel.groups.observeMembers(group.id) }
    val requests = if (manages && !group.isPublic) {
        rememberLive(group.id) { viewModel.groups.observeRequests(group.id) }.data.orEmpty()
    } else {
        emptyList()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Members (${group.memberCount})") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (requests.isNotEmpty()) {
                    item { Text("Join requests", style = MaterialTheme.typography.titleSmall) }
                    items(requests, key = { "request_${it.uid}" }) { person ->
                        PersonRow(person.name, "", onClick = { onSelect(person.uid, person.name) }) {
                            TextButton(onClick = {
                                viewModel.runAction("Request reject") {
                                    viewModel.groups.reject(group.id, person.uid)
                                }
                            }) { Text("No") }
                            Button(onClick = {
                                viewModel.runAction("${person.name} shamil ho gaya") {
                                    viewModel.groups.approve(group.id, person.uid)
                                }
                            }) { Text("Yes") }
                        }
                    }
                    item { HorizontalDivider() }
                }
                liveStatus(members, "Koi member nahi")
                items(members.data.orEmpty(), key = { it.uid }) { person ->
                    PersonRow(
                        name = person.name,
                        subtitle = when {
                            person.uid == group.ownerUid -> "Group banane wala"
                            person.uid == myUid -> "Aap"
                            else -> ""
                        },
                        onClick = { onSelect(person.uid, person.name) }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = {
            if (amMember && group.ownerUid != myUid) {
                TextButton(onClick = {
                    // Leave the stage first, so others see the departure
                    if (StageRoom.current.value?.groupId == group.id) StageRoom.leave(context)
                    viewModel.runAction("Aap ne group chhor diya") { me ->
                        viewModel.groups.removeMember(group.id, me)
                    }
                    onLeft()
                }) { Text("Group chhorein") }
            }
        }
    )
}
