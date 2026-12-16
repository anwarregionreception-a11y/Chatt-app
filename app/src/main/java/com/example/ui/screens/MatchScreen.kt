@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.FriendRelationEntity
import com.example.data.remote.MatchPlace
import com.example.data.local.AppConstants
import com.example.domain.Countries
import com.example.ui.PlaceFinder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val REFRESH_MS = 30 * 60 * 1000L

/**
 * Keeps the city of a person who turned on Find a Match up to date: when the app is open, about
 * every 30 minutes. Only the city is stored. Nothing runs in the background and nothing runs
 * if the person turned it off or took the location permission away.
 */
@Composable
fun MatchPlaceKeeper(uid: String, name: String) {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val mine = rememberLive(uid) { viewModel.match.observeMine(uid) }.data
    val on = mine != null && mine.city.isNotBlank()
    val latest by rememberUpdatedState(mine)
    val latestName by rememberUpdatedState(name)
    LaunchedEffect(uid, on) {
        if (!on) return@LaunchedEffect
        while (true) {
            val current = latest
            val age = System.currentTimeMillis() - (current?.at ?: 0L)
            if (current != null && age > REFRESH_MS - 5 * 60_000L && PlaceFinder.allowed(context)) {
                PlaceFinder.find(context)?.let { found ->
                    viewModel.match.save(uid, latestName, found.city, found.country, found.cc)
                }
            }
            delay(REFRESH_MS)
        }
    }
}

/** Find a Match: people who chose to share their city, searched by city. */
@Composable
fun MatchScreen(
    friendRelations: List<FriendRelationEntity>,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit
) {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val me by viewModel.currentUser.collectAsStateWithLifecycle()
    val uid = myUid.orEmpty()
    val mine = rememberLive(uid) { viewModel.match.observeMine(uid) }.data
    val on = mine != null && mine.city.isNotBlank()
    var adult by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searched by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Pair<String, String>?>(null) }
    val amOwner = uid == AppConstants.OWNER_UID

    suspend fun updateNow() {
        working = true
        val found = PlaceFinder.find(context)
        if (found == null) {
            viewModel.showMessage("Your city could not be found. Turn on Location on your phone and try again.")
        } else {
            viewModel.match.save(uid, me?.name.orEmpty(), found.city, found.country, found.cc)
                .onSuccess { viewModel.showMessage("Your city: ${found.city}") }
                .onFailure { viewModel.showMessage(it.message ?: "Could not save") }
        }
        working = false
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scope.launch { updateNow() }
        else viewModel.showMessage("Without the location permission Find a Match stays off.")
    }

    val results = rememberLoad(searched) {
        val city = searched
        if (city.isNullOrBlank()) Result.success(emptyList<MatchPlace>()) else viewModel.match.search(city)
    }
    val everyone = if (amOwner) rememberLoad(uid, mine?.at) { viewModel.match.all(300) } else null

    ListPage(title = "Find a Match", onBack = onBack) {
        item {
            SectionCard {
                Text("📍 How your city is used", style = MaterialTheme.typography.titleMedium)
                Text(
                    "• Only your city and country are saved. Your exact position is never saved or sent.\n" +
                        "• People who search by city see your name and city.\n" +
                        "• The Owner can see your city and country.\n" +
                        "• The city is checked when the app is open, about every 30 minutes. Nothing runs in the background.\n" +
                        "• For people 18 or older. You can turn it off at any time and your city is deleted.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        if (!on) {
            item {
                SectionCard {
                    Text("Turn on Find a Match", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = adult, onCheckedChange = { adult = it })
                        Text("I am 18 or older, and I agree to share my city as written above.", modifier = Modifier.weight(1f))
                    }
                    Button(
                        enabled = adult && !working && uid.isNotBlank(),
                        onClick = {
                            if (PlaceFinder.allowed(context)) scope.launch { updateNow() }
                            else permission.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (working) "Please wait..." else "Turn on") }
                }
            }
        } else {
            item {
                SectionCard {
                    Text("Your city: ${mine!!.city}${if (mine.cc.isNotBlank()) " " + Countries.flag(mine.cc) else ""}", style = MaterialTheme.typography.titleMedium)
                    Text("Updated: ${formatDateTime(mine.at)}", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        OutlinedButton(
                            enabled = !working,
                            onClick = {
                                if (PlaceFinder.allowed(context)) scope.launch { updateNow() }
                                else permission.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Update now") }
                        OutlinedButton(
                            onClick = {
                                viewModel.runAction("Find a Match is off. Your city was deleted.") { viewModel.match.delete(uid) }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Turn off") }
                    }
                }
            }
            item {
                SectionCard {
                    Text("Search by city", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = query, onValueChange = { query = it.take(60) },
                        label = { Text("City name") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        Button(onClick = { searched = query.trim().ifBlank { null } }, modifier = Modifier.weight(1f)) { Text("Search") }
                        OutlinedButton(
                            onClick = { query = mine!!.city; searched = mine.city },
                            modifier = Modifier.weight(1f)
                        ) { Text("My city") }
                    }
                }
            }
            if (searched != null) {
                liveStatus(results, "No one found in ${searched}")
                items(results.data.orEmpty().filter { it.uid != uid }, key = { "m_${it.uid}" }) { p ->
                    PersonRow(
                        uid = p.uid,
                        name = "${p.name} ${Countries.flag(p.cc)}".trim(),
                        subtitle = p.city,
                        onClick = { viewModel.rememberPerson(p.uid, p.name); selected = p.uid to p.name }
                    )
                }
            }
        }
        if (amOwner) {
            item {
                SectionCard {
                    Text("Owner: everyone who turned it on (${everyone?.data?.size ?: "..."})", style = MaterialTheme.typography.titleMedium)
                    Text("City and country only. Not shown to other people.", style = MaterialTheme.typography.bodySmall)
                }
            }
            items(everyone?.data.orEmpty(), key = { "o_${it.uid}" }) { p ->
                PersonRow(
                    uid = p.uid,
                    name = "${p.name} ${Countries.flag(p.cc)}".trim(),
                    subtitle = "${p.city}, ${p.country} • ${formatDateTime(p.at)}",
                    onClick = { viewModel.rememberPerson(p.uid, p.name); selected = p.uid to p.name }
                )
            }
        }
    }

    selected?.let { (id, name) ->
        UserProfileFor(id, name, friendRelations, onDismiss = { selected = null }) {
            selected = null
            onOpenChat(id)
        }
    }
}
