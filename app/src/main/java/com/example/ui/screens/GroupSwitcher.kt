@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.CloudGroup

private val SwitcherGold = Color(0xFFFFD76A)

private enum class SwitcherTab(val title: String, val subtitle: String, val icon: ImageVector) {
    OWN("OWN GROUP", "Aap ke banaye hue groups", Icons.Filled.WorkspacePremium),
    POPULAR("POPULAR GROUP", "Sab se zyada members", Icons.Filled.LocalFireDepartment),
    VISITED("LAST VISITED", "Haal hi mein khole hue", Icons.Filled.History),
    FAVOURITE("FAVOURITE GROUP", "Aap ke pasandeeda", Icons.Filled.Favorite)
}

/**
 * Opened by the rocket button. Four lists: own, popular (most members, then most favourites),
 * last visited and favourite groups, with a search field.
 */
@Composable
fun GroupSwitcherDialog(currentGroupId: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val me = myUid.orEmpty()

    val groupsLive = rememberLive(me) { viewModel.groups.observeGroups() }
    val favouriteLive = rememberLive(me) { viewModel.store.observeFavoriteIds(me) }
    val visitsLive = rememberLive(me) { viewModel.store.observeVisits(me) }

    val groups = groupsLive.data.orEmpty()
    val favouriteIds = favouriteLive.data.orEmpty()
    val byId = groups.associateBy { it.id }

    val own = groups.filter { it.ownerUid == me }.sortedBy { it.name.lowercase() }
    val popular = groups.sortedWith(
        compareByDescending<CloudGroup> { it.memberCount }.thenByDescending { it.favoriteCount }
    ).take(POPULAR_LIMIT)
    val visited = visitsLive.data.orEmpty().mapNotNull { byId[it.groupId] }
    val favourites = groups.filter { it.id in favouriteIds }.sortedBy { it.name.lowercase() }

    var tab by remember { mutableStateOf(SwitcherTab.POPULAR) }
    var query by remember { mutableStateOf("") }

    fun listFor(selected: SwitcherTab) = when (selected) {
        SwitcherTab.OWN -> own
        SwitcherTab.POPULAR -> popular
        SwitcherTab.VISITED -> visited
        SwitcherTab.FAVOURITE -> favourites
    }

    val shown = (if (query.isBlank()) listFor(tab) else groups.filter { it.name.contains(query, ignoreCase = true) })

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                        Text("Select Group", style = MaterialTheme.typography.titleLarge)
                    }
                }
                items(SwitcherTab.entries.toList(), key = { it.name }) { entry ->
                    val count = listFor(entry).size
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            tab = entry
                            query = ""
                        },
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(if (tab == entry && query.isBlank()) 2.dp else 1.dp, SwitcherGold)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(entry.icon, contentDescription = null, tint = SwitcherGold)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    entry.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(count.toString(), style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(40) },
                        placeholder = { Text("Search Groups...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Text(
                        if (query.isBlank()) tab.title else "Search result",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (groupsLive.error != null) item { Text(groupsLive.error, color = MaterialTheme.colorScheme.error) }
                if (groupsLive.data == null && groupsLive.error == null) {
                    item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                }
                if (groupsLive.data != null && shown.isEmpty()) item { Text("Is list mein abhi koi group nahi") }
                items(shown, key = { it.id }) { group ->
                    val isFavourite = group.id in favouriteIds
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onPick(group.id) },
                        border = if (group.id == currentGroupId) BorderStroke(1.dp, SwitcherGold) else null
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(group.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Text(
                                    "${group.memberCount} members • ${group.favoriteCount} favourites",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                viewModel.runAction { uid ->
                                    viewModel.store.setFavorite(group.id, group.name, uid, add = !isFavourite)
                                }
                            }) {
                                Icon(
                                    if (isFavourite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                    contentDescription = if (isFavourite) "Remove favourite" else "Add favourite",
                                    tint = SwitcherGold
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

private const val POPULAR_LIMIT = 50
