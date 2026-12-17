@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.ui.screens

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppConstants
import com.example.data.remote.CloudAccountService
import com.example.data.remote.CloudGroup
import com.example.data.remote.Supervisor
import com.example.data.remote.StaffRole
import com.example.data.remote.UserCard
import com.example.domain.Auras
import com.example.domain.AuthorityBenefits
import com.example.domain.AuthorityEngine
import com.example.domain.AvatarLooks
import com.example.domain.Countries
import com.example.domain.Crowns
import com.example.ui.Routes
import com.example.ui.components.AuthorityBadgesRow
import com.example.ui.components.AuthorityGemRow
import com.example.ui.components.LevelPill

/** Set when the profile is opened from inside a group, to offer group actions. */
data class GroupContext(
    val groupId: String,
    val group: CloudGroup?,
    val supervisors: List<Supervisor>
)

private val InfoPage = Color(0xFF0B0B12)
private val InfoGold = Color(0xFFFFD76A)
private val InfoTeal = Color(0xFF17B8CC)
private val Faded = Color.White.copy(alpha = 0.65f)

/**
 * The full Info page of a user, loaded online: picture and counts, authority gems and stars,
 * details and gifts. Depending on who is looking it also offers Cop reports, Moderator
 * actions and Owner appointments.
 */
@Composable
fun ProfileDialog(
    uid: String,
    fallbackName: String,
    onDismiss: () -> Unit,
    isFriend: Boolean,
    onAddFriend: (() -> Unit)? = null,
    onStartChat: (() -> Unit)? = null,
    group: GroupContext? = null,
    /** A friend request from this person that waits for an answer. */
    onAccept: (() -> Unit)? = null,
    onDecline: (() -> Unit)? = null,
    /** When given, the "online in a group" line opens that group. */
    onOpenGroup: ((String) -> Unit)? = null
) {
    val viewModel = LocalAppViewModel.current
    val openRoute = LocalOpenRoute.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val myRoles by viewModel.myRoles.collectAsStateWithLifecycle()
    val myRights by com.example.data.remote.TitleDirectory.myRights.collectAsStateWithLifecycle()
    val settings by viewModel.mySettings.collectAsStateWithLifecycle()
    val toast by viewModel.toastMessage.collectAsStateWithLifecycle()

    val cardState = rememberLive(uid) { viewModel.account.observeCard(uid) }
    val activity = rememberLive(uid) { viewModel.account.observeActivity(uid) }.data
    val staff = rememberLive { viewModel.community.observeStaff() }.data.orEmpty()
    val gifts = rememberLive(uid) { viewModel.gifts.observeOwned(uid) }
    val giftShop = rememberLive("gift_shop") { viewModel.gifts.observeShop() }.data.orEmpty()
    val giftPictures = giftShop.associate { it.id to it.image }
    val card = cardState.data

    val isSelf = uid == myUid
    val amOwner = myUid == AppConstants.OWNER_UID
    // A blocked ID shows only that it is blocked (the Owner still sees everything and the tools)
    val block = if (uid.isBlank()) null else rememberLive(uid) { viewModel.blocks.observe(uid) }.data
    val hideBlocked = block != null && !isSelf && !amOwner
    val targetRoles = staff.filter { it.uid == uid }.map { it.role }
    val targetRole = targetRoles.firstOrNull()
    var showReport by remember { mutableStateOf(false) }
    var friendInfo by remember { mutableStateOf<Pair<String, String>?>(null) }
    var allGifts by remember(uid) { mutableStateOf(false) }
    // Kept here so that coming back from all gifts returns to the same place
    val scroll = rememberScrollState()
    fun back() {
        if (allGifts) allGifts = false else onDismiss()
    }
    fun goTo(route: String) {
        onDismiss()
        openRoute(route)
    }

    Dialog(onDismissRequest = { back() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = InfoPage, contentColor = Color.White) {
            Box {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { back() }, modifier = Modifier.testTag("profile_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Text(
                            when {
                                allGifts -> "Gifts of ${card?.name ?: fallbackName}"
                                isSelf -> "My Info"
                                else -> "Info"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (allGifts) {
                        AllGifts(
                            if (isSelf) gifts.data.orEmpty() else gifts.data.orEmpty().filter { !it.hidden },
                            giftPictures,
                            Modifier.weight(1f),
                            onToggleHidden = if (isSelf && (card?.authority ?: 0L) >= AuthorityEngine.minimumFor(16)) {
                                { gift -> viewModel.runAction(if (gift.hidden) "Gift shown in Info" else "Gift hidden from Info") {
                                    viewModel.gifts.setHidden(gift.id, !gift.hidden)
                                } }
                            } else null
                        )
                    } else if (hideBlocked && block != null) {
                        BlockedProfile(uid, block, Modifier.weight(1f))
                    } else {
                        Column(
                            modifier = Modifier.weight(1f).verticalScroll(scroll).padding(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ProfileHeader(
                                uid = uid,
                                name = card?.name ?: fallbackName,
                                card = card,
                                isSelf = isSelf,
                                badge = if (uid == AppConstants.OWNER_UID) "OWNER" else targetRoles.joinToString(" • ") { it.title.uppercase() }.ifBlank { null },
                                giftCount = gifts.data?.size,
                                onGifts = { if (!gifts.data.isNullOrEmpty()) allGifts = true },
                                onTopUp = { goTo(Routes.TOP_UP) }
                            )

                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // The group this person is in right now
                                if (activity != null && activity.groupId.isNotBlank() &&
                                    activity.groupName.isNotBlank() &&
                                    System.currentTimeMillis() - activity.at < CloudAccountService.ACTIVITY_WINDOW_MS
                                ) {
                                    OnlineGroup(
                                        activity.groupId,
                                        activity.groupName,
                                        onOpenGroup?.let { go -> { onDismiss(); go(activity.groupId) } }
                                            ?: { goTo(Routes.groupChat(activity.groupId)) }
                                    )
                                }

                                if (!isSelf) LastSeenLine(uid, activity)

                                if (isSelf) {
                                    GlowButton("\u270F\uFE0F  Edit", BlockAccent, true, "profile_edit") {
                                        goTo(Routes.PROFILE)
                                    }
                                } else if (onAccept != null && onDecline != null && !isFriend) {
                                    Text("${card?.name ?: fallbackName} sent you a friend request", fontSize = 14.sp, color = Color(0xFFBBBBDD))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(Modifier.weight(1f)) { GlowButton("\u2716  Decline", BlockAccent, false, "profile_decline", onDecline) }
                                        Box(Modifier.weight(1f)) { GlowButton("\u2714  Accept", BlockAccent, true, "profile_accept", onAccept) }
                                    }
                                } else if (onStartChat != null && (isFriend || onAddFriend == null)) {
                                    GlowButton("\uD83D\uDCAC  Chat", BlockAccent, true, "profile_chat", onStartChat)
                                } else if (!isFriend && onAddFriend != null) {
                                    GlowButton("\u2795  Add Friend", BlockAccent, true, "profile_add_friend", onAddFriend)
                                }

                                if (card == null) {
                                    if (cardState.error != null) Text(cardState.error)
                                    else LoadingBar()
                                } else {
                                    AuthoritySection(card.authority)
                                    RankCard(uid, card.authority, isSelf)
                                    ProfileDetails(card)
                                    if (isSelf) TttEarnRow()
                                    FriendsSection(uid, isSelf) { id, name -> friendInfo = id to name }
                                    GameItemsSection(uid)
                                    ProfileGifts(
                                        uid, card.name, myUid.orEmpty(), isFriend, gifts, giftPictures
                                    ) { allGifts = true }
                                }

                                if (isSelf) {
                                    ShopBlocks(
                                        listOf(
                                            ShopBlock("Top up", "\uD83D\uDCB3", null, Color(0xFFFFB300), note = "Buy coins"),
                                            ShopBlock("Shop", "\uD83D\uDECD\uFE0F", null, Color(0xFFFF4F9A), note = "Gifts and more"),
                                            ShopBlock("Games", "\uD83C\uDFAE", null, Color(0xFF22C9A8), note = "Play"),
                                            ShopBlock("Authority", "\uD83C\uDFC5", null, Color(0xFFFF7A29), note = "Guide")
                                        )
                                    ) { index ->
                                        goTo(
                                            when (index) {
                                                0 -> Routes.TOP_UP
                                                1 -> Routes.shop()
                                                2 -> Routes.GAMES
                                                else -> Routes.AUTHORITY_GUIDE
                                            }
                                        )
                                    }
                                }

                                if (card != null && !isSelf) {
                                    if (StaffRole.COP in myRoles || "COP_REPORTS" in myRights) {
                                        OutlinedButton(
                                            onClick = { showReport = true },
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text("Report to Owner (Cop)") }
                                    }
                                    if (group != null && uid != AppConstants.OWNER_UID &&
                                        (StaffRole.MODERATOR in myRoles || "CHAT_BAN" in myRights || amOwner)
                                    ) {
                                        ModeratorActions(uid, group.groupId)
                                    }
                                    val shownGroup = group?.group
                                    if (group != null && shownGroup != null) {
                                        GroupModeration(
                                            group = shownGroup,
                                            supervisors = group.supervisors,
                                            myUid = myUid.orEmpty(),
                                            targetUid = uid,
                                            targetName = card.name,
                                            onDone = onDismiss
                                        )
                                        AuthorityPowers(
                                            group = shownGroup,
                                            supervisors = group.supervisors,
                                            myUid = myUid.orEmpty(),
                                            targetUid = uid,
                                            targetName = card.name,
                                            onDone = onDismiss
                                        )
                                    }
                                    if (amOwner) {
                                        SectionCard(accent = InfoGold) { OwnerWalletTools(uid, card.name) }
                                        SectionCard(accent = Color(0xFFE53935)) { OwnerBlockTools(uid, card.name) }
                                        SectionCard(accent = Color(0xFF1DA1F2)) {
                                            val isVerified = rememberVerified(uid)
                                            SwitchRow(
                                                if (isVerified) "Verified badge: ON" else "Verified badge: OFF",
                                                isVerified
                                            ) { on ->
                                                viewModel.runAction(if (on) "${card.name} is verified" else "Badge removed") {
                                                    viewModel.media.setVerified(uid, on)
                                                }
                                            }
                                        }
                                        SectionCard(accent = Color(0xFF22C9A8)) {
                                            Text("Appoint staff:", style = MaterialTheme.typography.labelLarge)
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                StaffRole.entries.forEach { role ->
                                                    FilterChip(
                                                        selected = role in targetRoles,
                                                        onClick = {
                                                            if (role in targetRoles) {
                                                                viewModel.runAction("${role.title} removed") {
                                                                    viewModel.community.removeRole(uid, role)
                                                                }
                                                            } else viewModel.runAction("${card.name} is now ${role.title}") {
                                                                viewModel.community.appoint(uid, card.name, role)
                                                            }
                                                        },
                                                        label = { Text(role.title) }
                                                    )
                                                }
                                            }
                                            if (targetRole != null) {
                                                TextButton(onClick = {
                                                    viewModel.runAction("Staff role removed") {
                                                        viewModel.community.dismiss(uid)
                                                    }
                                                }) { Text("Remove role") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // The app's own message bar is hidden behind this page
                toast?.let {
                    Snackbar(modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)) { Text(it) }
                }
            }
        }
    }

    friendInfo?.let { (id, name) ->
        ProfileDialog(uid = id, fallbackName = name, onDismiss = { friendInfo = null }, isFriend = false)
    }

    if (showReport && card != null) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReport = false },
            title = { Text("Report ${card.name}") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(1000) },
                    label = { Text("What unlawful act did you see?") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val text = reason
                    viewModel.runAction("Report sent to the Owner") { me ->
                        viewModel.community.sendReport(me, settings?.name.orEmpty(), card, text)
                    }
                    showReport = false
                }) { Text("Send Report") }
            },
            dismissButton = { TextButton(onClick = { showReport = false }) { Text("Cancel") } }
        )
    }
}

/** The banner: the avatar between two counts, coins, name and a few words. */
@Composable
private fun ProfileHeader(
    uid: String,
    name: String,
    card: UserCard?,
    isSelf: Boolean,
    badge: String?,
    giftCount: Int?,
    onGifts: () -> Unit,
    onTopUp: () -> Unit
) {
    val viewModel = LocalAppViewModel.current
    val avatar = rememberLive(uid) { viewModel.store.observeAvatar(uid) }.data
    val me by viewModel.currentUser.collectAsStateWithLifecycle()
    val friends by viewModel.friendRelations.collectAsStateWithLifecycle()
    val level = card?.let { AuthorityEngine.getLevel(it.authority) }
    val accent = Auras.of(level ?: 0)?.let { Color(it.glow) } ?: Color(0xFF8E2D6B)
    val look = avatar?.look(uid, System.currentTimeMillis())
        ?: AvatarLooks.builtin(AvatarLooks.defaultNumber(uid))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(lerp(InfoPage, accent, 0.45f), InfoPage))),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Soft lights behind the picture
            Canvas(modifier = Modifier.matchParentSize()) {
                listOf(
                    Triple(0.12f, 0.25f, 0.10f), Triple(0.30f, 0.65f, 0.06f), Triple(0.72f, 0.18f, 0.08f),
                    Triple(0.90f, 0.55f, 0.13f), Triple(0.55f, 0.35f, 0.17f)
                ).forEach { (x, y, radius) ->
                    drawCircle(
                        accent.copy(alpha = 0.14f),
                        radius * size.width,
                        Offset(x * size.width, y * size.height)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSelf) {
                    val count = friends.count {
                        it.status == "ACCEPTED" && (it.userA == uid || it.userB == uid)
                    }
                    HeaderCount("$count", "Friends", Modifier.weight(1f))
                } else {
                    HeaderCount(level?.toString() ?: "-", "Level", Modifier.weight(1f))
                }
                val isVipUser = rememberIsVip(uid)
                val ownRing = com.example.data.remote.RingDirectory.rings.collectAsStateWithLifecycle().value[uid]
                Box(
                    modifier = Modifier
                        .size(156.dp)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(lerp(accent, Color.White, 0.25f), lerp(InfoPage, accent, 0.5f))))
                        .border(3.dp, if (ownRing != null) (RingStyles.of(ownRing)?.main ?: accent) else if (isVipUser) VipGold else accent, CircleShape)
                        .animatedRing(ownRing)
                        .vipShine(isVipUser && ownRing == null)
                ) {
                    // A profile picture takes the ring; the costume shows only without one
                    val ringBytes = if (uid.isNotBlank()) rememberLive(uid) { viewModel.media.observePics(uid) }.data?.profile else null
                    val ringBitmap = remember(ringBytes) { ringBytes?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) } }
                    if (ringBitmap != null) {
                        androidx.compose.foundation.Image(
                            ringBitmap.asImageBitmap(), "$name picture",
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else CrownedAvatar(
                        look, uid, avatar?.let { Crowns.of(it.crown) }, "$name avatar",
                        Modifier.fillMaxSize().padding(top = 24.dp, bottom = 6.dp)
                    )
                }
                HeaderCount(giftCount?.toString() ?: "-", "Gifts", Modifier.weight(1f).clickable(onClick = onGifts))
            }
        }

        // Coins: always my own, other people's only when they show them
        val coins = if (isSelf) me?.walletCoins?.let { coinText(it) } else card?.coins?.toString()
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF5B2A78))
                .then(if (isSelf) Modifier.clickable(onClick = onTopUp).testTag("profile_top_up") else Modifier),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (coins != null) "\uD83E\uDE99 $coins coins" else "\uD83E\uDE99 Coins hidden",
                color = InfoGold,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
            if (isSelf) {
                Text(
                    "Top up +",
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(Color(0xFF9B4FC0), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        if (uid.isNotBlank()) {
            BlockedNotice(uid)
            PicturesRow(uid)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
        ) {
            Text(
                "$name ${Countries.flag(card?.country.orEmpty())}".trim(),
                fontSize = 28.sp,
                lineHeight = 34.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (uid.isNotBlank() && (rememberVerified(uid) || hasTitleRight(uid, "VERIFIED_BADGE"))) VerifiedBadge(22.dp)
        }
        Row(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (level != null) LevelPill(level)
            if (badge != null) {
                Text(badge, style = MaterialTheme.typography.labelLarge, color = InfoGold, fontWeight = FontWeight.Bold)
            }
            if (rememberIsVip(uid)) VipTag()
        }
        TitleLabels(uid)
        if (card != null) {
            if (card.bio.isNotBlank()) {
                Text(
                    card.bio,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp)
                )
            }
            val about = listOfNotNull(
                card.country.takeIf { it.isNotBlank() }?.let { Countries.nameOf(it) },
                genderName(card.gender)
            )
            if (about.isNotEmpty()) {
                Text(
                    about.joinToString("  \u2022  "),
                    color = Faded,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}

private fun genderName(gender: String): String? = when (gender) {
    "male" -> "Male"
    "female" -> "Female"
    else -> null
}

@Composable
private fun HeaderCount(value: String, label: String, modifier: Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Faded)
    }
}

@Composable
private fun OnlineGroup(groupId: String, groupName: String, onOpen: (() -> Unit)?) {
    val viewModel = LocalAppViewModel.current
    val group = rememberLive(groupId) { viewModel.groups.observeGroup(groupId) }.data?.value
    val members = group?.memberCount
    val me = viewModel.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val myMembership = rememberLive(groupId, me) { viewModel.groups.observeMembership(groupId, me) }.data?.value
    var cannotEnter by remember { mutableStateOf(false) }
    if (cannotEnter) {
        AlertDialog(
            onDismissRequest = { cannotEnter = false },
            confirmButton = { TextButton(onClick = { cannotEnter = false }) { Text("OK") } },
            title = { Text("Private group") },
            text = { Text("You can't enter into a private group.") }
        )
    }
    val open: (() -> Unit)? = onOpen?.let { go ->
        {
            val blocked = group != null && !group.isPublic && myMembership == null && me != AppConstants.OWNER_UID
            if (blocked) cannotEnter = true else go()
        }
    }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            "\uD83D\uDFE2 Online in $groupName" +
                (if (members != null) "  \uD83D\uDC65 $members" else "") +
                (if (open != null) "  \u203A" else ""),
            color = Color(0xFFD8FF7A),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.12f))
                .then(if (open != null) Modifier.clickable(onClick = open) else Modifier)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

/** The level, every gem and star held, and how many there are of each. */
@Composable
private fun AuthoritySection(authority: Long) {
    val level = AuthorityEngine.getLevel(authority)
    var showBenefits by remember { mutableStateOf(false) }
    val have = if (level < 1) 0 else AuthorityBenefits.of(level).size
    val all = AuthorityBenefits.of(16).size

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glow(Auras.of(level)?.let { Color(it.glow) } ?: InfoGold, 0.18f)
            .clickable { showBenefits = true }
            .testTag("profile_authority")
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Authority Level $level  \u203A", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallPill("Level $level of 16")
            SmallPill("Benefits $have of $all")
        }
        if (authority > 0) {
            AuthorityGemRow(authority)
            AuthorityBadgesRow(authority)
        } else {
            Text("No gems or stars yet.", color = Faded)
        }
        Text(
            "Authority: ${"%,d".format(authority)}" +
                (AuthorityEngine.nextLevelThreshold(level)
                    ?.let { "  \u2022  ${"%,d".format(it - authority)} more for Level ${level + 1}" }
                    ?: ""),
            color = Faded,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center
        )
    }
    if (showBenefits) BenefitsDialog(level) { showBenefits = false }
}

@Composable
private fun SmallPill(text: String) {
    Text(
        text,
        color = Faded,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier
            .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    )
}

/** The place by authority among all users; nothing is shown if it cannot be counted. */
@Composable
private fun RankCard(uid: String, authority: Long, isSelf: Boolean) {
    val viewModel = LocalAppViewModel.current
    val rank = rememberLoad(uid, authority) { viewModel.account.authorityRank(authority) }.data ?: return
    Text(
        "\uD83C\uDFC6  " + (if (isSelf) "You're ranked $rank" else "Ranked $rank") +
            " by authority in the app",
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(InfoTeal.copy(alpha = 0.18f))
            .border(2.dp, InfoTeal, RoundedCornerShape(22.dp))
            .padding(16.dp)
    )
}

@Composable
private fun ProfileDetails(card: UserCard) {
    SectionCard {
        InfoLine("User ID", card.userId.ifBlank { "Not created yet" })
        InfoLine("Gender", genderName(card.gender) ?: "-")
        InfoLine(
            "Country",
            if (card.country.isBlank()) "-" else "${Countries.nameOf(card.country)} ${Countries.flag(card.country)}"
        )
        InfoLine("Mobile", card.mobile ?: "Hidden")
        InfoLine("Email", card.email ?: "Hidden")
        InfoLine("Registration", formatDate(card.createdAt))
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("$label:", style = MaterialTheme.typography.bodyMedium, color = Faded)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ModeratorActions(targetUid: String, groupId: String) {
    val viewModel = LocalAppViewModel.current
    var version by remember { mutableIntStateOf(0) }
    // A ban from all groups is only offered after an earlier kick from this group.
    val kickedBefore = rememberLoad(targetUid, groupId, version) {
        viewModel.groups.wasKicked(groupId, targetUid)
    }.data == true

    OutlinedButton(
        onClick = {
            viewModel.runAction("Kicked from this group for 2 hours") { me ->
                viewModel.groups.kick(groupId, targetUid, me).onSuccess { version++ }
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Kick 2 hours (this group)") }

    if (kickedBefore) {
        Button(
            onClick = {
                viewModel.runAction("Banned from all group chats for 2 hours") { me ->
                    viewModel.community.moderatorBan(targetUid, me, groupId)
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Repeat offence: ban from all groups for 2 hours") }
    }
}

/** Owner only: give coins or authority to this user, or take some away. */
@Composable
private fun OwnerWalletTools(uid: String, name: String) {
    val viewModel = LocalAppViewModel.current
    var coins by remember { mutableStateOf("") }
    var authority by remember { mutableStateOf("") }

    fun apply(sign: Long) {
        val coinChange = (coins.toLongOrNull() ?: 0L) * sign
        val authorityChange = (authority.toLongOrNull() ?: 0L) * sign
        if (coinChange == 0L && authorityChange == 0L) return
        viewModel.runAction("${name}'s wallet was changed. They need to reopen the app.") {
            viewModel.community.adjustWallet(uid, coinChange, authorityChange)
        }
        coins = ""
        authority = ""
    }

    Text("Add or remove Coins / Authority:", style = MaterialTheme.typography.labelLarge)
    OutlinedTextField(
        value = coins,
        onValueChange = { text -> coins = text.filter { it.isDigit() }.take(12) },
        label = { Text("Coins") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = authority,
        onValueChange = { text -> authority = text.filter { it.isDigit() }.take(12) },
        label = { Text("Authority coins") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { apply(1L) }, modifier = Modifier.weight(1f)) { Text("Add") }
        OutlinedButton(onClick = { apply(-1L) }, modifier = Modifier.weight(1f)) { Text("Remove") }
    }
}


/** Owner: block this ID for good, or with a fine that another ID can pay to unblock it. */
@Composable
private fun OwnerBlockTools(uid: String, name: String) {
    val viewModel = LocalAppViewModel.current
    val block = rememberLive(uid) { viewModel.blocks.observe(uid) }.data
    var permanent by remember { mutableStateOf(false) }
    var fine by remember { mutableStateOf("50") }
    var reason by remember { mutableStateOf("") }
    Text("Block this ID", style = MaterialTheme.typography.labelLarge)
    if (block != null) {
        Text(
            if (block.permanent) "Blocked for good" else "Blocked: ${block.fine} coins to unblock",
            color = MaterialTheme.colorScheme.error
        )
        OutlinedButton(
            onClick = { viewModel.runAction("$name is unblocked") { viewModel.blocks.unblock(uid) } },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Unblock") }
    } else {
        SwitchRow(if (permanent) "Permanent block" else "Block with a fine (coins)", permanent) { permanent = it }
        if (!permanent) {
            OutlinedTextField(
                value = fine, onValueChange = { fine = it.filter(Char::isDigit).take(7) },
                label = { Text("Coins to unblock") }, singleLine = true, modifier = Modifier.fillMaxWidth()
            )
        }
        OutlinedTextField(
            value = reason, onValueChange = { reason = it.take(200) },
            label = { Text("Reason (the person sees it)") }, modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                val p = permanent; val f = fine.toLongOrNull() ?: 0L; val r = reason
                viewModel.runAction("$name is blocked") { viewModel.blocks.block(uid, p, f, r) }
            },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Block") }
    }
}

/** What everybody except the Owner sees of a blocked ID: no name, country, gifts or details. */
@Composable
private fun BlockedProfile(blockedUid: String, block: com.example.data.remote.AccountBlock, modifier: Modifier = Modifier) {
    val viewModel = LocalAppViewModel.current
    Column(
        modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
    ) {
        Text("\uD83D\uDEAB", fontSize = 56.sp)
        Text("This user is blocked", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        if (block.reason.isNotBlank()) {
            Text("Reason: ${block.reason}", textAlign = TextAlign.Center, fontSize = 16.sp)
        }
        if (block.permanent) {
            Text("This ID is blocked for good.", textAlign = TextAlign.Center, color = Color(0xFFBBBBDD))
        } else {
            Button(onClick = { viewModel.runAction("ID unblocked") { payer -> viewModel.blocks.payFine(payer, blockedUid) } }) {
                Text("Unlock in ${block.fine} coins")
            }
        }
    }
}

/** Everybody: a blocked ID with a fine shows how many coins unblock it. */
@Composable
fun BlockedNotice(uid: String) {
    val viewModel = LocalAppViewModel.current
    val me by viewModel.currentUser.collectAsStateWithLifecycle()
    val block = rememberLive(uid) { viewModel.blocks.observe(uid) }.data ?: return
    if (me?.id == uid) return
    Text(
        if (block.permanent) "\uD83D\uDEAB This ID is blocked for good" else "\uD83D\uDEAB This ID is blocked",
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = 6.dp)
    )
    if (!block.permanent) {
        Button(
            onClick = {
                viewModel.runAction("ID unblocked") { payer -> viewModel.blocks.payFine(payer, uid) }
            },
            modifier = Modifier.padding(horizontal = 16.dp)
        ) { Text("Pay ${block.fine} coins and unblock") }
    }
}

/** Friends of this person: the count is always shown, the list follows their privacy choice. */
@Composable
private fun FriendsSection(uid: String, isSelf: Boolean, onOpen: (String, String) -> Unit) {
    val viewModel = LocalAppViewModel.current
    val relations by viewModel.friendRelations.collectAsStateWithLifecycle()
    val privacy = rememberLive(uid) { viewModel.social.observePrivacy(uid) }.data
        ?: com.example.data.remote.PrivacySettings()
    val iAmFriend = relations.any { it.status == "ACCEPTED" && (it.userA == uid || it.userB == uid) }
    val canSee = isSelf || privacy.friendsView == "public" || (privacy.friendsView == "friends" && iAmFriend)
    var open by remember(uid) { mutableStateOf(false) }

    SectionCard {
        Row(
            Modifier.fillMaxWidth().clickable {
                if (canSee) open = !open
                else viewModel.showMessage(
                    if (privacy.friendsView == "me") "This person keeps the friends list private"
                    else "Only friends can see this list"
                )
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("\uD83D\uDC65  Friends", style = MaterialTheme.typography.titleMedium)
            Text(
                privacy.friendsCount.toString() + if (canSee) (if (open) "  \u25B2" else "  \u25BC") else "  \uD83D\uDD12",
                style = MaterialTheme.typography.titleMedium
            )
        }
        if (open && canSee) {
            val list = rememberLive(uid) { viewModel.social.observeFriendList(uid) }
            val ids = list.data
            when {
                list.error != null -> Text(list.error)
                ids == null -> LoadingBar()
                ids.isEmpty() -> Text("No friends yet.", color = Faded)
                else -> ids.take(100).forEach { id -> FriendRow(id, onOpen) }
            }
        }
    }
}

@Composable
private fun FriendRow(id: String, onOpen: (String, String) -> Unit) {
    val viewModel = LocalAppViewModel.current
    val card = rememberLive(id) { viewModel.account.observeCard(id) }.data
    val name = card?.name ?: "..."
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(id, card?.name.orEmpty()) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ProfilePicture(id, 36.dp) { com.example.ui.components.UserAvatar(name, null, size = 36.dp) }
        Text(name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("\u203A", color = Faded)
    }
}

/** "Offline since 6 hours" when the person is not online and allows it. */
@Composable
private fun LastSeenLine(uid: String, activity: com.example.data.remote.Activity?) {
    val viewModel = LocalAppViewModel.current
    val privacy = rememberLive(uid) { viewModel.social.observePrivacy(uid) }.data ?: return
    if (!privacy.lastSeenOn || privacy.lastSeenMs <= 0L) return
    val now = System.currentTimeMillis()
    // The app reports itself every few minutes; a group visit also counts
    val last = maxOf(privacy.lastSeenMs, activity?.at ?: 0L)
    val ago = now - last
    if (ago < CloudAccountService.ACTIVITY_WINDOW_MS) {
        if (activity != null && activity.groupId.isNotBlank()) return
        Text("\uD83D\uDFE2 Online", color = Color(0xFF3DDC84), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val minutes = ago / 60_000L
    val text = when {
        minutes < 60 -> "$minutes minutes"
        minutes < 60 * 24 -> "${minutes / 60} hours"
        else -> "${minutes / (60 * 24)} days"
    }
    Text("\u26AB Offline since $text", color = Faded, style = MaterialTheme.typography.bodyMedium)
}

/** Coins won in Tic-Tac-Toe "watch ad, win and earn" that are waiting to be claimed. */
@Composable
private fun TttEarnRow() {
    val viewModel = LocalAppViewModel.current
    val me = viewModel.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val cents = rememberLive("info_ttt_$me") { viewModel.tttEarn.observe(me) }.data ?: 0L
    if (cents <= 0L) return
    SectionCard {
        Row(
            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text("\uD83C\uDFAE Tic-Tac-Toe earnings", style = MaterialTheme.typography.titleSmall)
                Text("${cents / 100}.${"%02d".format(cents % 100)} coins waiting", style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = { viewModel.runAction("Coins added to your wallet") { viewModel.tttEarn.claim(me) } }) { Text("Claim") }
        }
    }
}
