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

private val WeatherChoices = listOf("simple" to "Simple", "snow" to "Snow", "rain" to "Rain")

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
    val amSupervisor = supervisors.any { it.uid == me }
    var showMine by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    // A donor whose profile is open
    var selected by remember { mutableStateOf<Pair<String, String>?>(null) }

    ListPage(title = "Group Info", onBack = onBack) {
        if (groupState.error != null) item { Text(groupState.error, color = MaterialTheme.colorScheme.error) }
        if (groupState.data == null && groupState.error == null) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }
        if (groupState.data != null && group == null) item { Text("Yeh group ab mojood nahi") }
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
                    StatBlock("Members", group.memberCount.toString())
                    StatBlock("Favourites", group.favoriteCount.toString())
                    StatBlock("Online", online?.toString() ?: "...")
                }
                HorizontalDivider()
                Text(
                    "Background: " + when {
                        activePurchase != null -> activePurchase.bgName
                        backgroundActive -> "Khareeda hua background"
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
                        "Backgrounds par kharch: ${purchases.sumOf { it.price }} coins",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        item {
            Button(
                onClick = {
                    viewModel.runAction { uid ->
                        viewModel.store.setFavorite(group.id, group.name, uid, add = !isFavourite)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (isFavourite) "Remove from Favourites" else "Add to Favourites") }
        }

        item {
            GroupFundSection(group, me) { uid, name ->
                viewModel.rememberPerson(uid, name)
                selected = uid to name
            }
        }

        if (manages || amSupervisor) {
            item {
                Button(onClick = { onOpenSettings(group.id) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Group Settings (Supervisor, Blacklist, Whitelist)")
                }
            }
        }

        if (manages) {
            item {
                SectionCard {
                    Text("Weather (free)", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WeatherChoices.forEach { (key, label) ->
                            FilterChip(
                                selected = group.weather == key,
                                onClick = {
                                    viewModel.runAction("Weather badal gaya") {
                                        viewModel.store.setWeather(group.id, key)
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
            item {
                OutlinedButton(onClick = { showEdit = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Edit Group Info")
                }
            }
            item {
                Button(onClick = { onOpenShop(group.id) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Buy Background")
                }
            }
            item {
                OutlinedButton(onClick = { showMine = !showMine }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (showMine) "My Backgrounds band karein" else "My Backgrounds")
                }
            }
            if (showMine) {
                item {
                    SectionCard {
                        Text("Free default: Blank", style = MaterialTheme.typography.titleSmall)
                        Text("Yeh hamesha aap ke paas rehta hai.", style = MaterialTheme.typography.bodySmall)
                        if (backgroundActive) {
                            OutlinedButton(onClick = {
                                viewModel.runAction("Free blank background lag gaya") {
                                    viewModel.store.restoreDefaultBackground(group.id)
                                }
                            }) { Text("Use karein") }
                        } else {
                            Text("Abhi yahi active hai", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (purchases.isEmpty()) item { Text("Abhi koi background nahi khareeda") }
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
                                    isActive -> "Active • ${daysLeft(purchase, now)} din baqi"
                                    running -> "Owned • ${daysLeft(purchase, now)} din baqi"
                                    else -> "Expired"
                                },
                                modifier = Modifier.weight(1f),
                                color = if (running) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error
                            )
                            if (running && !isActive) {
                                Button(onClick = {
                                    viewModel.runAction("Background lag gaya") {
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
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val newName = name
                        val newDescription = description
                        viewModel.runAction("Group info save ho gayi") {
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
private fun StatBlock(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

fun daysLeft(purchase: BgPurchase, now: Long): Long =
    ((purchase.until - now + DAY_MS - 1L) / DAY_MS).coerceAtLeast(0L)
