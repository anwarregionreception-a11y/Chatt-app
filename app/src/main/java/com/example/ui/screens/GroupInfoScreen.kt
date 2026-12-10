@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppConstants
import com.example.data.local.FriendRelationEntity
import com.example.data.remote.BgPurchase
import com.example.data.remote.DAY_MS
import com.example.data.remote.Live
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable

private val WeatherChoices = listOf("simple" to "Simple", "snow" to "Snow", "rain" to "Rain")
private val WeatherBlocks = listOf(
    BlockTab("Simple", "\uD83C\uDF24\uFE0F", Color(0xFFFFB300)),
    BlockTab("Snow", "\u2744\uFE0F", Color(0xFF8FD8FF)),
    BlockTab("Rain", "\uD83C\uDF27\uFE0F", Color(0xFF3A7BFF))
)

/** Group details and settings. Everyone can favourite; the group owner can customise. */
@Composable
fun GroupInfoScreen(
    groupId: String,
    onBack: () -> Unit,
    onOpenShop: (String) -> Unit,
    onOpenSettings: (String) -> Unit,
    friendRelations: List<FriendRelationEntity>,
    onOpenChat: (String) -> Unit
) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val me = myUid.orEmpty()

    val groupState = rememberLive(groupId) { viewModel.groups.observeGroup(groupId) }
    val group = groupState.data?.value
    val manages = group != null && (group.ownerUid == me || me == AppConstants.OWNER_UID)

    val isFavourite = rememberLive(groupId, me) { viewModel.store.observeIsFavorite(groupId, me) }.data == true
    val online = rememberLoad(groupId) { viewModel.store.onlineIn(groupId) }.data
    val purchases = rememberLive(groupId, manages) {
        if (manages) viewModel.store.observePurchases(groupId)
        else flowOf(Live<List<BgPurchase>>(emptyList()))
    }.data.orEmpty()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }
    val supervisors = rememberLive(groupId) { viewModel.moderation.observeSupervisors(groupId) }.data.orEmpty()
    val rights by com.example.data.remote.TitleDirectory.myRights.collectAsStateWithLifecycle()
    val amSupervisor = supervisors.any { it.uid == me } || rememberIsVip(me) || "SUPERVISOR_ALL" in rights
    var showMine by remember { mutableStateOf(false) }
    var showOnline by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    // A donor whose profile is open
    var selected by remember { mutableStateOf<Pair<String, String>?>(null) }

    if (showOnline) OnlineListDialog(groupId) { showOnline = false }

    ListPage(title = "Group Info", onBack = onBack) {
        if (groupState.error != null) item { Text(groupState.error, color = MaterialTheme.colorScheme.error) }
        if (groupState.data == null && groupState.error == null) {
            item { LoadingBar() }
        }
        if (groupState.data != null && group == null) item { Text("This group no longer exists") }
        if (group == null) return@ListPage

        val backgroundActive = group.bgId.isNotBlank() && group.bgUntil > now
        val activePurchase = purchases.firstOrNull { it.id == group.bgPid && backgroundActive }

        item {
            SectionCard {
                Text(group.name, style = MaterialTheme.typography.headlineSmall)
                Text(
                    (if (group.isPublic) "Public Group" else "Private Group") + " • Owner: ${group.ownerName}",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (group.description.isNotBlank()) Text(group.description)
                HorizontalDivider()
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    GroupNumber("Members", group.memberCount.toString())
                    GroupNumber("Favourites", group.favoriteCount.toString())
                    val canSeeOnline = me == AppConstants.OWNER_UID || manages || "SEE_ONLINE" in rights || group.onlineView == "public" ||
                        (group.onlineView == "supervisor" && amSupervisor)
                    Box(Modifier.clickable { if (canSeeOnline) showOnline = true else viewModel.showMessage("The group owner keeps the online list hidden") }) {
                        GroupNumber("Online", if (canSeeOnline) (online?.toString() ?: "...") + "  \u203A" else "Hidden")
                    }
                }
                HorizontalDivider()
                Text(
                    "Background: " + when {
                        activePurchase != null -> activePurchase.bgName
                        backgroundActive -> "Bought background"
                        else -> "Free (blank)"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Weather: " + (WeatherChoices.firstOrNull { it.first == group.weather }?.second ?: "Simple"),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (manages) {
                    Text(
                        "Spent on backgrounds: ${purchases.sumOf { it.price }} coins",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        item { InviteFriendsBlock(group.id, group.name) }

        // Everything that can be done with this group, as blocks
        item {
            val entries = listOfNotNull(
                GroupEntry(
                    ShopBlock(
                        "Favourite", if (isFavourite) "\u2764\uFE0F" else "\uD83E\uDD0D", null,
                        Color(0xFFFF4F9A), if (isFavourite) "Tap to remove" else "Tap to add",
                        "group_favourite", selected = isFavourite
                    )
                ) {
                    viewModel.runAction { uid ->
                        viewModel.store.setFavorite(group.id, group.name, uid, add = !isFavourite)
                    }
                },
                if (manages || amSupervisor) {
                    GroupEntry(
                        ShopBlock(
                            "Group Settings", "\u2699\uFE0F", null, Color(0xFF8FA3B8),
                            "Supervisors and lists", "group_settings"
                        )
                    ) { onOpenSettings(group.id) }
                } else null,
                if (manages) {
                    GroupEntry(
                        ShopBlock(
                            "Edit Info", "\u270F\uFE0F", null, Color(0xFF3AA8FF),
                            "Name and description", "group_edit"
                        )
                    ) { showEdit = true }
                } else null,
                if (manages) {
                    GroupEntry(
                        ShopBlock(
                            "Buy Background", "\uD83D\uDDBC\uFE0F", null, Color(0xFFA24BFF),
                            "Shop", "group_shop"
                        )
                    ) { onOpenShop(group.id) }
                } else null,
                if (manages) {
                    GroupEntry(
                        ShopBlock(
                            "My Backgrounds", "\uD83D\uDDC2\uFE0F", null, Color(0xFF22C9A8),
                            if (showMine) "Tap to close" else "Use a bought one",
                            "group_backgrounds", selected = showMine
                        )
                    ) { showMine = !showMine }
                } else null
            )
            ShopBlocks(entries.map { it.block }) { index -> entries[index].open() }
        }

        item {
            GroupFundSection(group, me) { uid, name ->
                viewModel.rememberPerson(uid, name)
                selected = uid to name
            }
        }

        if (manages) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Who sees the online list", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("public" to "Public", "supervisor" to "Supervisors", "off" to "Off").forEach { (key, label) ->
                            FilterChip(
                                selected = group.onlineView == key,
                                onClick = { viewModel.runAction("Online list: $label") { viewModel.store.setOnlineView(group.id, key) } },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Weather (free)", style = MaterialTheme.typography.titleSmall)
                    BlockTabs(
                        WeatherBlocks,
                        WeatherChoices.indexOfFirst { it.first == group.weather }.coerceAtLeast(0)
                    ) { index ->
                        val key = WeatherChoices[index].first
                        viewModel.runAction("Weather changed") {
                            viewModel.store.setWeather(group.id, key)
                        }
                    }
                }
            }
            if (showMine) {
                item {
                    SectionCard {
                        Text("Free default: Blank", style = MaterialTheme.typography.titleSmall)
                        Text("This one is always yours.", style = MaterialTheme.typography.bodySmall)
                        if (backgroundActive) {
                            OutlinedButton(onClick = {
                                viewModel.runAction("Free blank background applied") {
                                    viewModel.store.restoreDefaultBackground(group.id)
                                }
                            }) { Text("Use") }
                        } else {
                            Text("Active now", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (purchases.isEmpty()) item { Text("No background bought yet") }
                items(purchases, key = { it.id }) { purchase ->
                    val running = purchase.until > now
                    val isActive = backgroundActive && group.bgPid == purchase.id
                    SectionCard {
                        Text(purchase.bgName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Activation: ${formatDate(purchase.boughtAt)}   Expiry: ${formatDate(purchase.until)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when {
                                    isActive -> "Active • ${daysLeft(purchase, now)} days left"
                                    running -> "Owned • ${daysLeft(purchase, now)} days left"
                                    else -> "Expired"
                                },
                                modifier = Modifier.weight(1f),
                                color = if (running) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error
                            )
                            if (running && !isActive) {
                                Button(onClick = {
                                    viewModel.runAction("Background applied") {
                                        viewModel.store.activateBackground(group.id, purchase.id)
                                    }
                                }) { Text("Activate") }
                            }
                        }
                    }
                }
            }
        }
    }

    selected?.let { (uid, name) ->
        UserProfileFor(
            uid = uid,
            name = name,
            friendRelations = friendRelations,
            onDismiss = { selected = null },
            onChat = {
                selected = null
                onOpenChat(uid)
            }
        )
    }

    if (showEdit && group != null) {
        var name by remember { mutableStateOf(group.name) }
        var description by remember { mutableStateOf(group.description) }
        AlertDialog(
            onDismissRequest = { showEdit = false },
            title = { Text("Edit Group Info") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        label = { Text("Group name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it.take(200) },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val newName = name
                        val newDescription = description
                        viewModel.runAction("Group info saved") {
                            viewModel.store.editGroup(group.id, newName, newDescription)
                        }
                        showEdit = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEdit = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun GroupNumber(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

fun daysLeft(purchase: BgPurchase, now: Long): Long =
    ((purchase.until - now + DAY_MS - 1L) / DAY_MS).coerceAtLeast(0L)

/** A block of the group page and what tapping it does. */
private class GroupEntry(val block: ShopBlock, val open: () -> Unit)

/** The names of the members online in a group. */
@Composable
private fun OnlineListDialog(groupId: String, onDismiss: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val ids = rememberLoad(groupId) { viewModel.store.onlineUserIds(groupId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Online (${ids.data?.size ?: "..."})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (ids.data?.isEmpty() == true) Text("Nobody is online right now.")
                ids.data.orEmpty().take(40).forEach { uid ->
                    val card = rememberLive(uid) { viewModel.account.observeCard(uid) }.data
                    Text("\u25CF " + (card?.name ?: "..."), color = Color(0xFF3DDC84))
                }
            }
        }
    )
}
