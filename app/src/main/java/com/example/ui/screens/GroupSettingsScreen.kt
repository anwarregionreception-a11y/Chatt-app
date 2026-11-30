@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.BlackEntry
import com.example.data.remote.CloudGroup
import com.example.data.remote.DAY_MS
import com.example.data.remote.Live
import com.example.data.remote.Supervisor
import com.example.data.remote.WhiteEntry
import com.example.domain.UserIds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.saveable.rememberSaveable

/** Supervisors and their permissions, the blacklist and the whitelist of a group. */
@Composable
fun GroupSettingsScreen(groupId: String, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val me = myUid.orEmpty()

    val group = rememberLive(groupId) { viewModel.groups.observeGroup(groupId) }.data?.value
    val supervisorState = rememberLive(groupId) { viewModel.moderation.observeSupervisors(groupId) }
    val supervisors = supervisorState.data.orEmpty()
    val powers = group?.let { groupPowers(it, supervisors, me) }
    val mayLook = powers != null && (powers.manages || supervisors.any { it.uid == me })

    val black = rememberLive(groupId, mayLook) {
        if (mayLook) viewModel.moderation.observeBlacklist(groupId)
        else flowOf(Live<List<BlackEntry>>(emptyList()))
    }
    val white = rememberLive(groupId, mayLook) {
        if (mayLook) viewModel.moderation.observeWhitelist(groupId)
        else flowOf(Live<List<WhiteEntry>>(emptyList()))
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }

    // Finished blacklistings are removed by themselves
    val expired = black.data.orEmpty().filter { it.until <= now }.map { it.uid }
    LaunchedEffect(expired, powers?.black) {
        if (powers?.black == true) {
            expired.forEach { viewModel.moderation.removeFromBlacklist(groupId, it) }
        }
    }

    var part by rememberSaveable { mutableIntStateOf(0) } // 0 supervisors, 1 blacklist, 2 whitelist
    var pickSupervisor by remember { mutableStateOf(false) }
    var addTo by remember { mutableStateOf<String?>(null) }

    ListPage(title = "Group Settings", onBack = onBack) {
        if (group == null || powers == null) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            return@ListPage
        }
        if (!mayLook) {
            item { Text("These settings are only for the group owner and supervisors.") }
            return@ListPage
        }

        item { BlockTabs(settingsParts, part) { part = it } }

        if (part == 0) {
        item {
            Text("Supervisors", style = MaterialTheme.typography.titleMedium)
            Text(
                "A supervisor cannot kick or blacklist another supervisor.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        supervisorState.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
        if (supervisorState.data != null && supervisors.isEmpty()) item { Text("No supervisors yet") }
        items(supervisors, key = { "supervisor_${it.uid}" }) { supervisor ->
            SupervisorCard(group, supervisor, editable = powers.manages)
        }
        if (powers.manages) {
            item {
                Button(onClick = { pickSupervisor = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Add supervisor")
                }
            }
        }

        }

        if (part == 1) {
        item {
            Text("Blacklist", style = MaterialTheme.typography.titleMedium)
            Text(
                "These users cannot enter the group for 15 days. They drop off when the time ends.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        black.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
        val blocked = black.data.orEmpty().filter { it.until > now }
        if (black.data != null && blocked.isEmpty()) item { Text("The blacklist is empty") }
        items(blocked, key = { "black_${it.uid}" }) { entry ->
            PersonRow(
                name = entry.name,
                subtitle = "${(entry.until - now + DAY_MS - 1L) / DAY_MS} days left",
                onClick = {}
            ) {
                if (powers.black) {
                    TextButton(onClick = {
                        viewModel.runAction("${entry.name} removed from the blacklist") {
                            viewModel.moderation.removeFromBlacklist(group.id, entry.uid)
                        }
                    }) { Text("Remove") }
                }
            }
        }
        if (powers.black) {
            item {
                OutlinedButton(onClick = { addTo = "black" }, modifier = Modifier.fillMaxWidth()) {
                    Text("Blacklist by User ID")
                }
            }
        }

        }

        if (part == 2) {
        item {
            Text("Whitelist", style = MaterialTheme.typography.titleMedium)
            Text(
                "Permanent: they can come back even after a kick. After 3 kicks by supervisors " +
                    "they are blacklisted for 15 days.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        white.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
        val trusted = white.data.orEmpty()
        if (white.data != null && trusted.isEmpty()) item { Text("The whitelist is empty") }
        items(trusted, key = { "white_${it.uid}" }) { entry ->
            PersonRow(name = entry.name, subtitle = "Supervisor kicks: ${entry.kicks}/3", onClick = {}) {
                if (powers.white) {
                    TextButton(onClick = {
                        viewModel.runAction("${entry.name} removed from the whitelist") {
                            viewModel.moderation.removeFromWhitelist(group.id, entry.uid)
                        }
                    }) { Text("Remove") }
                }
            }
        }
        if (powers.white) {
            item {
                OutlinedButton(onClick = { addTo = "white" }, modifier = Modifier.fillMaxWidth()) {
                    Text("Whitelist by User ID")
                }
            }
        }
        }
    }

    if (pickSupervisor && group != null) {
        val members = rememberLive(group.id) { viewModel.groups.observeMembers(group.id) }
        val choices = members.data.orEmpty().filter { person ->
            person.uid != group.ownerUid && supervisors.none { it.uid == person.uid }
        }
        AlertDialog(
            onDismissRequest = { pickSupervisor = false },
            title = { Text("Choose a member") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    liveStatus(members, "No members")
                    if (members.data != null && choices.isEmpty()) {
                        item { Text("No other member to make a supervisor") }
                    }
                    items(choices, key = { it.uid }) { person ->
                        PersonRow(name = person.name, subtitle = "", onClick = {
                            viewModel.runAction("${person.name} is now a supervisor") {
                                viewModel.moderation.saveSupervisor(
                                    group.id,
                                    Supervisor(person.uid, person.name, kick = true, black = false, white = false)
                                )
                            }
                            pickSupervisor = false
                        })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickSupervisor = false }) { Text("Close") } }
        )
    }

    val list = addTo
    if (list != null && group != null && powers != null) {
        var id by remember(list) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addTo = null },
            title = { Text(if (list == "black") "Blacklist (15 days)" else "Whitelist") },
            text = {
                OutlinedTextField(
                    value = id,
                    onValueChange = { id = UserIds.normalise(it).take(20) },
                    label = { Text("User ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val wanted = id
                        addTo = null
                        viewModel.runAction { actor ->
                            val found = viewModel.account.findUserId(wanted)
                            val target = found.getOrNull()?.uid
                            val result: Result<String> = when {
                                found.isFailure -> Result.failure(found.exceptionOrNull()!!)
                                target == null -> Result.failure(Exception("User ID not found"))
                                target == group.ownerUid || target == actor ->
                                    Result.failure(Exception("This cannot be done to this user"))
                                !powers.manages && supervisors.any { it.uid == target } ->
                                    Result.failure(Exception("This cannot be done to a supervisor"))
                                else -> {
                                    val name = viewModel.account.loadCard(target).getOrNull()?.name ?: wanted
                                    if (list == "black") {
                                        viewModel.moderation.blacklist(group.id, target, name, actor, powers.manages)
                                    } else {
                                        viewModel.moderation.whitelist(group.id, target, name, actor, powers.black)
                                    }
                                }
                            }
                            result.onSuccess { viewModel.showMessage(it) }
                        }
                    },
                    enabled = id.isNotBlank()
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { addTo = null }) { Text("Cancel") } }
        )
    }
}

private val settingsParts = listOf(
    BlockTab("Supervisors", "\u2B50", Color(0xFFFFB300)),
    BlockTab("Blacklist", "\u26D4", Color(0xFFFF5252)),
    BlockTab("Whitelist", "\u2705", Color(0xFF4CD964))
)

@Composable
private fun SupervisorCard(group: CloudGroup, supervisor: Supervisor, editable: Boolean) {
    val viewModel = LocalAppViewModel.current

    fun save(changed: Supervisor) {
        viewModel.runAction("Permission saved") {
            viewModel.moderation.saveSupervisor(group.id, changed)
        }
    }

    SectionCard {
        Text("⭐ ${supervisor.name}", style = MaterialTheme.typography.titleSmall)
        if (editable) {
            SwitchRow("Can kick", supervisor.kick) { save(supervisor.copy(kick = it)) }
            SwitchRow("Can manage the blacklist", supervisor.black) { save(supervisor.copy(black = it)) }
            SwitchRow("Can manage the whitelist", supervisor.white) { save(supervisor.copy(white = it)) }
            TextButton(onClick = {
                viewModel.runAction("${supervisor.name} is no longer a supervisor") {
                    viewModel.moderation.demote(group.id, supervisor.uid)
                }
            }) { Text("Remove supervisor") }
        } else {
            val allowed = listOfNotNull(
                "Kick".takeIf { supervisor.kick },
                "Blacklist".takeIf { supervisor.black },
                "Whitelist".takeIf { supervisor.white }
            )
            Text(
                "Permissions: " + allowed.joinToString().ifBlank { "none" },
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
