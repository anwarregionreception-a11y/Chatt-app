@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import com.example.data.remote.StagePerson
import com.example.room.StageRoom
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEmotions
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.AuthorityEngine
import com.example.data.local.AppConstants
import com.example.data.local.FriendRelationEntity
import com.example.data.remote.CloudGroup
import com.example.data.remote.GroupChatMessage
import com.example.data.remote.Live
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import com.example.data.remote.StaffRole
import com.example.ui.theme.ChatSentBubble
import kotlinx.coroutines.delay

/** All public and private groups: the Owner's first, then the biggest. */
@Composable
fun OnlineGroupsTab(onOpenGroup: (String) -> Unit, modifier: Modifier = Modifier, onOpenInfo: (String) -> Unit = {}) {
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
            liveStatus(live, "No groups yet. Create one below.")
            items(groups, key = { it.id }) { group ->
                val accent = accentFor(group.id)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glow(accent, 0.28f)
                        .clickable { onOpenGroup(group.id) }
                        .testTag("group_card_${group.id}")
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable { onOpenInfo(group.id) }) {
                        BlockBadge(if (group.isPublic) "\uD83E\uDE90" else "\uD83D\uDD12", accent, 56.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(group.name, style = MaterialTheme.typography.titleMedium)
                        if (group.description.isNotBlank()) {
                            Text(group.description, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                        }
                        Text(
                            (if (group.isPublic) "Public" else "Private") +
                                " • ${group.memberCount} members" +
                                if (group.ownerUid == AppConstants.OWNER_UID) " • Owner's group" else "",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (room?.groupId == group.id) {
                            Text(
                                "\u25CF You are online here",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
        ExtendedFloatingActionButton(
            onClick = { showCreate = true },
            icon = { Icon(Icons.Filled.AddCircle, contentDescription = null) },
            text = { Text(if (isOwner) "New Group" else "New Group (5 Coins)") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("buy_group_fab")
        )
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var isPublic by remember { mutableStateOf(true) }
        var crownId by remember { mutableStateOf(com.example.domain.Crowns.shop.random().id) }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("New Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { t -> name = t.filter { !it.isWhitespace() }.let { f -> if (f.codePointCount(0, f.length) > 15) f.substring(0, f.offsetByCodePoints(0, 15)) else f } },
                        label = { Text("Group name") },
                        supportingText = {
                            Text(
                                if (name.isNotEmpty() && !com.example.data.remote.GroupNames.isPlain(name)) "With emoji: 10 coins"
                                else "Max 15 characters, no spaces. - _ = allowed. 5 coins (10 with an emoji)"
                            )
                        },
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
                    Text("Your free crown for life (a random one is selected; tap to change)", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.domain.Crowns.shop.forEach { crown ->
                            val picked = crownId == crown.id
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .border(if (picked) 3.dp else 1.dp, if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                    .clickable { crownId = crown.id }
                            ) { com.example.ui.components.CrownPicture(crown, Modifier.fillMaxSize().padding(4.dp)) }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val a = name
                        val b = description
                        val c = isPublic
                        val crown = crownId
                        viewModel.runAction("Group created") { me ->
                            viewModel.groups.createGroup(me, a, b, c, if (isOwner) 0L else GROUP_PRICE, crown)
                        }
                        showCreate = false
                    },
                    enabled = name.isNotBlank() && crownId.isNotBlank()
                ) { Text("Create") }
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
    onSwitchGroup: (String) -> Unit,
    /** The Cannon arena: the game panel shown above the stage. */
    panel: (@Composable () -> Unit)? = null
) {
    val viewModel = LocalAppViewModel.current
    val myUid = viewModel.currentUserId.collectAsStateWithLifecycle().value ?: return
    val myRole by viewModel.myRole.collectAsStateWithLifecycle()
    val openRoute = LocalOpenRoute.current

    val groupState = rememberLive(groupId) { viewModel.groups.observeGroup(groupId) }
    val group = groupState.data?.value
    val membership = rememberLive(groupId, myUid) { viewModel.groups.observeMembership(groupId, myUid) }.data
    val member = membership?.value
    val isAppOwner = myUid == AppConstants.OWNER_UID
    val myRoles by viewModel.myRoles.collectAsStateWithLifecycle()
    val myRights by com.example.data.remote.TitleDirectory.myRights.collectAsStateWithLifecycle()
    val isModerator = StaffRole.MODERATOR in myRoles || "CHAT_BAN" in myRights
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

    // After a name change the member record takes the new name
    val myName = viewModel.mySettings.collectAsStateWithLifecycle().value?.name
    LaunchedEffect(member?.name, myName) {
        if (member != null && !myName.isNullOrBlank() && member.name != myName) {
            viewModel.groups.syncMemberName(groupId, myUid, myName)
        }
    }

    // Remember the visit, for the "Last visited" list
    LaunchedEffect(group?.id) {
        if (group != null) viewModel.store.recordVisit(myUid, group.id, group.name)
    }

    GalaxyBackdrop {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp)
                    .glassBackground(Galaxy.Purple, 0.2f, 36.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GalaxyIconButton(onBack, 34.dp) { GalaxyPic("gz_t_back", 22.dp, emojiSp = 16) }
                Box(
                    Modifier.size(50.dp).border(2.dp, Galaxy.gold, androidx.compose.foundation.shape.CircleShape).padding(3.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape).background(Color(0x66813FFF)).clickable { onOpenInfo() },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.Group, "Group info", tint = Galaxy.Blue) }
                Column(Modifier.weight(1f).clickable { onOpenInfo() }) {
                    Text(group?.name ?: "Group", color = Galaxy.Text, fontWeight = FontWeight.Bold, fontSize = 19.sp, maxLines = 1)
                    if (group != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Galaxy.Online))
                            Text(
                                roomView.people?.let { "${it.size} online" } ?: "${group.memberCount} members",
                                color = Galaxy.Muted, fontSize = 12.sp, maxLines = 1
                            )
                        }
                    }
                }
                GalaxyIconButton({ showSwitcher = true }, 34.dp) { GalaxyPic("gz_t_rocket", 24.dp, emojiSp = 16) }
                if (room?.groupId == groupId) {
                    GalaxyIconButton({
                        StageRoom.leave(context)
                        onBack()
                    }, 34.dp) { GalaxyPic("gz_t_exit", 22.dp, emojiSp = 16) }
                }
                if (member != null || isAppOwner || isModerator) {
                    GalaxyIconButton({ showMembers = true }, 34.dp) { GalaxyPic("gz_t_addfriend", 24.dp, emojiSp = 16) }
                }
                GalaxyBell(36.dp, viewModel.bellCount.collectAsStateWithLifecycle().value) { openRoute(com.example.ui.Routes.ANNOUNCEMENTS) }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                groupState.error != null -> Text(groupState.error, modifier = Modifier.padding(16.dp))
                groupState.data == null || membership == null ->
                    RocketLoader(size = 150.dp, modifier = Modifier.align(Alignment.Center))
                group == null -> Text("This group no longer exists", modifier = Modifier.padding(16.dp))
                member == null && !isAppOwner && !isModerator -> JoinPanel(group, myUid)
                else -> GroupMessages(
                    group = group,
                    memberName = member?.name,
                    isStaff = isAppOwner || isModerator,
                    canDelete = isAppOwner || isModerator || StaffRole.COP in myRoles || "DELETE_MESSAGES" in myRights,
                    supervisors = supervisors,
                    roomView = roomView,
                    scene = scene,
                    panel = panel,
                    onShowMembers = { showMembers = true },
                    onOpenMenu = onBack,
                    onOpenProfile = { uid, name ->
                        viewModel.rememberPerson(uid, name)
                        selected = uid to name
                    }
                )
            }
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
    val kick = rememberLive(group.id, myUid) { viewModel.powers.observeKick(group.id, myUid) }.data?.value
    val passUntil = rememberLive(group.id, myUid) {
        viewModel.powers.observePass(group.id, myUid)
    }.data ?: 0L
    val card = rememberLive(myUid) { viewModel.account.observeCard(myUid) }.data
    val level = AuthorityEngine.getLevel(card?.authority ?: 0L)
    var buyPass by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            now = System.currentTimeMillis()
        }
    }
    // A whitelisted user may return after an authority kick, but not after a punishment
    val kickedOut = kick != null && kick.until > now && (kick.isPunishment || !whitelisted)
    val join = {
        viewModel.runAction("You joined the group") { me -> viewModel.groups.join(group.id, me) }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(group.name, style = MaterialTheme.typography.headlineSmall)
        if (group.description.isNotBlank()) Text(group.description)
        Text("Created by: ${group.ownerName}", style = MaterialTheme.typography.bodySmall)
        when {
            blackUntil > now && passUntil <= now -> {
                Text(
                    "You are blacklisted from this group until ${formatDateTime(blackUntil)}.",
                    color = MaterialTheme.colorScheme.error
                )
                if (level >= AuthorityEngine.PASS_LEVEL) {
                    Button(onClick = { buyPass = true }) {
                        Text("Enter for 1 hour (${AuthorityEngine.PASS_PRICE} coins)")
                    }
                }
            }
            kickedOut -> Text(
                (if (kick?.isPunishment == true) "The group owner kicked you for an unfair kick. "
                else "${kick?.byName} (Level ${kick?.level}) kicked you. ") +
                    "You can come back after ${formatDateTime(kick?.until ?: 0L)}.",
                color = MaterialTheme.colorScheme.error
            )
            !whitelisted && waitUntil > now -> Text(
                "You were kicked from this group. You can come back after ${formatDateTime(waitUntil)}.",
                color = MaterialTheme.colorScheme.error
            )
            blackUntil > now -> Button(onClick = { join() }) { Text("Enter with visitor pass") }
            group.isPublic || whitelisted -> Button(onClick = { join() }) { Text("Join Group") }
            AuthorityEngine.canEnterPrivateGroup(level) -> Button(onClick = { join() }) {
                Text("Enter private group (Authority Level $level)")
            }
            request?.value != null -> Text("Request sent. Wait for the group owner to approve it.")
            else -> Button(onClick = {
                viewModel.runAction("Request sent") { me ->
                    viewModel.groups.requestToJoin(group.id, me)
                }
            }) { Text("Send join request (Private)") }
        }
        // Possible for a day after the kick, also when the kick itself was short
        if (kick != null && !kick.isPunishment && now - kick.at < 24L * 60L * 60L * 1000L) {
            OutlinedButton(onClick = {
                viewModel.runAction("Complaint sent to the group owner") { me ->
                    viewModel.powers.fileComplaint(group.id, me)
                }
            }) { Text("File complaint about the kick") }
        }
    }

    if (buyPass) {
        AlertDialog(
            onDismissRequest = { buyPass = false },
            title = { Text("Visitor pass?") },
            text = {
                Text(
                    "${AuthorityEngine.PASS_PRICE} coins to be in this group for 1 hour. " +
                        "Kick and mute powers do not work for you there."
                )
            },
            confirmButton = {
                Button(onClick = {
                    buyPass = false
                    viewModel.runAction("Visitor pass bought. You joined for 1 hour.") { me ->
                        val bought = viewModel.powers.buyPass(group.id, me)
                        if (bought.isSuccess) viewModel.groups.join(group.id, me) else bought
                    }
                }) { Text("Buy and enter") }
            },
            dismissButton = { TextButton(onClick = { buyPass = false }) { Text("Cancel") } }
        )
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
    panel: (@Composable () -> Unit)?,
    onShowMembers: () -> Unit,
    onOpenProfile: (String, String) -> Unit,
    onOpenMenu: () -> Unit = {}
) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    // In the Cannon arena: who has a loaded ball (they stand between the flags)
    val holders: Set<String>? = if (panel == null) null else {
        val arena = remember { viewModel.cannonRoom.observe().catch { emit(emptyList()) } }
            .collectAsStateWithLifecycle(initialValue = emptyList())
        arena.value.filter { it.ball.isNotEmpty() }.map { it.uid }.toSet()
    }
    if (holders != null) {
        val arena by viewModel.cannonRoom.observe().catch { emit(emptyList()) }
            .collectAsStateWithLifecycle(initialValue = emptyList())
        val seen = remember { mutableMapOf<String, Pair<Long, Long>>() }
        var primed by remember { mutableStateOf(false) }
        LaunchedEffect(arena) {
            arena.forEach { person ->
                val before = seen[person.uid]
                seen[person.uid] = person.fire to person.said
                if (primed && before != null) {
                    if (person.fire != before.first && person.fire > 0L) {
                        StageRoom.announce(person.name + " shoots from Cannon")
                    }
                    if (person.said != before.second && person.text.contains(" shot with ")) {
                        StageRoom.announce(person.text)
                    }
                }
            }
            primed = true
        }
    }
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
            "A Moderator kicked you from this group's chat until ${formatDateTime(kickedUntil)}.",
            modifier = Modifier.padding(24.dp),
            color = MaterialTheme.colorScheme.error
        )
        return
    }

    // A blacklisted member is only here on a visitor pass, and leaves when it ends
    val myBlack = rememberLive(group.id, myUid) {
        viewModel.moderation.observeOwnBlacklist(group.id, myUid.orEmpty())
    }.data ?: 0L
    val myPass = rememberLive(group.id, myUid) {
        viewModel.powers.observePass(group.id, myUid.orEmpty())
    }.data
    val mutedUntil = rememberLive(group.id, myUid) {
        viewModel.powers.observeMute(group.id, myUid.orEmpty())
    }.data ?: 0L
    val visiting = memberName != null && myBlack > now
    if (visiting && myPass != null && myPass <= now) {
        val leaveContext = LocalContext.current
        LaunchedEffect(group.id) {
            StageRoom.leave(leaveContext)
            viewModel.runAction("Your visitor pass has ended") { me ->
                viewModel.groups.removeMember(group.id, me)
            }
        }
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
    var showEmoji by remember { mutableStateOf(false) }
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
    // The person chosen by the arrows or a swipe over the stage; the chat starts with their name
    var picked by remember(group.id) { mutableStateOf<String?>(null) }
    var autoName by remember(group.id) { mutableStateOf("") }
    // Tapping a name in the chat puts "Name, " in the message box
    fun mention(name: String) {
        val fresh = "$name, "
        input = if (input.isBlank() || input == autoName) fresh else fresh + input
        autoName = fresh
    }
    val knownNames = remember(roomView.people, messages.data) {
        roomView.people.orEmpty().map { it.name }.toSet() +
            messages.data.orEmpty().map { it.senderName }.toSet() +
            setOfNotNull(memberName)
    }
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
    var chatHidden by remember(group.id) { mutableStateOf(false) }
    var hiddenAt by remember(group.id) { mutableIntStateOf(0) }
    var showInbox by remember { mutableStateOf(false) }
    // A message tagged to me makes the notification sound
    val openedAt = remember(group.id) { System.currentTimeMillis() - 5_000L }
    LaunchedEffect(newest?.id) {
        val m = newest?.message ?: return@LaunchedEffect
        if (m.senderId != me && m.toId.isNotBlank() && m.toId == me && m.sentAt >= openedAt) {
            com.example.notify.Notifier.beep(context)
        }
    }
    // The keyboard needs the room, so the stage hides while typing
    val typing = showEmoji || WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        Box(modifier = if (chatHidden) Modifier.height(0.dp) else Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                reverseLayout = true
            ) {
                if (memberName != null && !amInRoom) {
                    item { Text("Come back into the group to see the chat.") }
                } else if (messages.error != null || timeline.isEmpty()) {
                    liveStatus(messages, "No messages yet")
                }
                items(timeline, key = { it.id }) { line ->
                    val message = line.message
                    if (message == null && line.note.startsWith("VIP ") && line.note.endsWith("appeared in your Group")) {
                        VipAppeared(line.note)
                        return@items
                    }
                    if (message == null) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                "\uD83D\uDC65  " + line.note,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFBFE9FF),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.glassBackground(Galaxy.Blue, 0.18f, 24.dp).padding(horizontal = 16.dp, vertical = 7.dp)
                            )
                        }
                        return@items
                    }
                    val mine = message.senderId == myUid
                    val forMe = !mine && message.toId.isNotBlank() && message.toId == myUid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                        verticalAlignment = Alignment.Top
                    ) {
                        if (!mine) {
                            ChatAvatar(message.senderId, message.senderName)
                            Spacer(Modifier.width(6.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = when {
                                forMe -> MaterialTheme.colorScheme.primaryContainer
                                mine -> ChatSentBubble
                                else -> Color(0xE6101936)
                            },
                            border = if (forMe) BorderStroke(2.dp, Galaxy.Gold) else BorderStroke(1.dp, Galaxy.Purple.copy(alpha = if (mine) 0.9f else 0.45f)),
                            tonalElevation = 1.dp,
                            modifier = Modifier.widthIn(max = 260.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                val shownName by produceState(message.senderName, message.senderId) {
                                    viewModel.account.userIdOf(message.senderId).takeIf { it.isNotBlank() }?.let { value = it }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        shownName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (mine) Color(0xFFFFD76A) else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable { if (!mine) mention(message.senderName) }
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        formatTime(message.sentAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (forMe) {
                                    Text(
                                        "\u2728 For you",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFFFD76A)
                                    )
                                    Text(
                                        message.text,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                } else {
                                    Text(mentionText(message.text, knownNames), color = MaterialTheme.colorScheme.onSurface)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (canDelete && !mine) {
                                        IconButton(
                                            onClick = {
                                                viewModel.runAction("Message deleted") {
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
                        if (mine) {
                            Spacer(Modifier.width(6.dp))
                            ChatAvatar(message.senderId, message.senderName)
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
            ) { Text("Return to group") }
        }
        val others = (
            if (panel != null) listOf(StagePerson(ARENA_BOARD, group.name, StagePerson.ARRIVED, 0L)) else emptyList()
        ) + roomView.people.orEmpty().filter { it.uid != me }
            .sortedBy { scene.drawn[it.uid] ?: 0f }
        fun pick(step: Int) {
            if (others.isEmpty()) return
            val at = others.indexOfFirst { it.uid == picked }
            val next = others[
                if (at < 0) (if (step > 0) 0 else others.lastIndex) else (at + step + others.size) % others.size
            ]
            picked = next.uid
            // Only a name put there by this choice is replaced; the user's own words stay
            if (input.isBlank() || input == autoName) {
                autoName = next.name + ", "
                input = autoName
            }
        }
        if (panel != null) {
            // Swipes on the barrel game come from the page
            val pickNow by rememberUpdatedState<(Int) -> Unit>({ pick(it) })
            LaunchedEffect(Unit) { ArenaSwipes.flow.collect { pickNow(it) } }
        }
        if (!typing && memberName != null) {
            val chosen = others.firstOrNull { it.uid == picked }
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GalaxyIconButton({ pick(-1) }, 38.dp) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Previous person", tint = Galaxy.Text) }
                    Row(
                        Modifier.padding(horizontal = 6.dp).glassBackground(Galaxy.Purple, 0.2f, 24.dp)
                            .padding(start = if (chosen != null && chosen.uid != ARENA_BOARD) 6.dp else 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (chosen != null && chosen.uid != ARENA_BOARD) {
                            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                                Box(Modifier.requiredSize(44.dp).graphicsLayer { scaleX = 0.77f; scaleY = 0.77f }) { ChatAvatar(chosen.uid, chosen.name) }
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            chosen?.name ?: "Swipe to choose someone",
                            color = Galaxy.Text, fontSize = 15.sp, maxLines = 1
                        )
                    }
                    GalaxyIconButton({ pick(1) }, 38.dp) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Next person", tint = Galaxy.Text) }
                }
                Box(Modifier.align(Alignment.CenterEnd)) {
                    GalaxyIconButton(onShowMembers, 44.dp) { Icon(Icons.Filled.Group, "Members", tint = Galaxy.Text) }
                }
            }
        }
        if (!typing) {
            GroupStage(
                holders = holders,
                board = panel,
                focus = picked,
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
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(24.dp))
                    .border(2.dp, androidx.compose.ui.graphics.Brush.linearGradient(listOf(Galaxy.Purple, Galaxy.Blue, Galaxy.Purple)), RoundedCornerShape(24.dp)),
                onSwipe = { pick(it) }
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
        if (visiting) {
            Text(
                "Visitor pass until ${formatDateTime(myPass ?: 0L)}",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
        when {
            memberName != null && mutedUntil > now -> Text(
                "You are muted in this group's chat until ${formatDateTime(mutedUntil)}.",
                modifier = Modifier.padding(16.dp).navigationBarsPadding(),
                color = MaterialTheme.colorScheme.error
            )
            memberName == null -> Text(
                "Join the group to send messages.",
                modifier = Modifier.padding(16.dp).navigationBarsPadding()
            )
            banned -> Text(
                "You are banned from all group chats until ${formatDateTime(ban?.until ?: 0L)}.",
                modifier = Modifier.padding(16.dp).navigationBarsPadding(),
                color = MaterialTheme.colorScheme.error
            )
            else -> Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                if (showEmoji) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(44.dp),
                        modifier = Modifier.fillMaxWidth().height(190.dp).padding(horizontal = 8.dp)
                    ) {
                        gridItems(EMOJIS) { emoji ->
                            Text(
                                emoji,
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.clickable { input += emoji }.padding(6.dp)
                            )
                        }
                    }
                }
                GroupDock(
                    chatHidden = chatHidden,
                    unread = (timeline.size - hiddenAt).coerceAtLeast(0),
                    onActions = {
                        val chosen = others.firstOrNull { it.uid == picked }
                        if (chosen == null) viewModel.showMessage("Choose a person on the stage first")
                        else actionFor = chosen to others.filter { it.uid != chosen.uid }
                    },
                    onInbox = { showInbox = true },
                    onMenu = onOpenMenu,
                    onToggleChat = {
                        chatHidden = !chatHidden
                        if (chatHidden) hiddenAt = timeline.size
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GalaxyIconButton({ showEmoji = !showEmoji }, 46.dp) { Icon(Icons.Filled.EmojiEmotions, "Emoji", tint = Galaxy.Text) }
                    if (input.isNotEmpty()) {
                        IconButton(onClick = {
                            input = ""
                            autoName = ""
                        }) { Icon(Icons.Filled.Close, contentDescription = "Clear") }
                    }
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("Message...") },
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color(0x99101936), unfocusedContainerColor = Color(0x99101936),
                            focusedBorderColor = Galaxy.Purple, unfocusedBorderColor = Galaxy.Purple.copy(alpha = 0.6f),
                            cursorColor = Galaxy.Gold, focusedTextColor = Galaxy.Text, unfocusedTextColor = Galaxy.Text
                        ),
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
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Galaxy.Purple, contentColor = Color.White),
                        modifier = Modifier.size(50.dp).border(1.dp, Color(0xFFC9A6FF), androidx.compose.foundation.shape.CircleShape).testTag("group_send_button")
                    ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send") }
                }
            }
        }
    }

    if (showInbox) InboxSheet { showInbox = false }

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
                    viewModel.runAction("You joined the group") { me ->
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

/** Makes the name at the start of "Name, text" bold, when it is a person in this group. */
private fun mentionText(text: String, names: Set<String>) = buildAnnotatedString {
    val comma = text.indexOf(", ")
    if (comma > 0 && text.substring(0, comma) in names) {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text.substring(0, comma)) }
        append(text.substring(comma))
    } else {
        append(text)
    }
}

private val EMOJIS = listOf(
    "😀", "😁", "😂", "🤣", "😊", "😍", "😘", "😎", "🤩", "😉",
    "😜", "🤗", "🤔", "😴", "😢", "😭", "😡", "😱", "🥳", "😇",
    "👍", "👎", "👏", "🙌", "🙏", "💪", "👋", "🤝", "✌️", "👌",
    "❤️", "💔", "🔥", "⭐", "🎉", "🎁", "👑", "💎", "🌹", "🚀"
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
                                viewModel.runAction("${person.name} joined") {
                                    viewModel.groups.approve(group.id, person.uid)
                                }
                            }) { Text("Yes") }
                        }
                    }
                    item { HorizontalDivider() }
                }
                liveStatus(members, "No members")
                items(members.data.orEmpty(), key = { it.uid }) { person ->
                    PersonRow(
                        name = person.name,
                        subtitle = when {
                            person.uid == group.ownerUid -> "Group owner"
                            person.uid == myUid -> "You"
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
                    viewModel.runAction("You left the group") { me ->
                        viewModel.groups.removeMember(group.id, me)
                    }
                    onLeft()
                }) { Text("Leave group") }
            }
        }
    )
}
