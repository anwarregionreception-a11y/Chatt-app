package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.AppConstants
import com.example.data.remote.CloudGroup
import com.example.data.remote.StagePerson
import com.example.data.remote.Supervisor

/** What a user may do in a group. [manages] is the group owner or the app Owner. */
data class GroupPowers(val manages: Boolean, val kick: Boolean, val black: Boolean, val white: Boolean)

fun groupPowers(group: CloudGroup, supervisors: List<Supervisor>, uid: String): GroupPowers {
    if (group.ownerUid == uid || uid == AppConstants.OWNER_UID) {
        return GroupPowers(manages = true, kick = true, black = true, white = true)
    }
    val own = supervisors.firstOrNull { it.uid == uid }
    return GroupPowers(false, own?.kick == true, own?.black == true, own?.white == true)
}

/**
 * Kick, blacklist, whitelist and supervisor buttons for one user, as far as the viewer may use
 * them. Nobody acts on the owner, and a supervisor cannot act against another supervisor.
 */
@Composable
fun GroupModeration(
    group: CloudGroup,
    supervisors: List<Supervisor>,
    myUid: String,
    targetUid: String,
    targetName: String,
    onDone: () -> Unit,
    /** Called after a change of supervisor, to tell the group. */
    onAnnounce: (String) -> Unit = {}
) {
    val viewModel = LocalAppViewModel.current
    val powers = groupPowers(group, supervisors, myUid)
    if (targetUid == myUid || targetUid == group.ownerUid || targetUid == AppConstants.OWNER_UID) return
    val targetIsSupervisor = supervisors.any { it.uid == targetUid }
    var confirm by remember { mutableStateOf<String?>(null) }

    if (powers.manages) {
        OutlinedButton(
            onClick = {
                viewModel.runAction(
                    if (targetIsSupervisor) "$targetName ab supervisor nahi" else "$targetName ab supervisor hai"
                ) {
                    val result = if (targetIsSupervisor) {
                        viewModel.moderation.demote(group.id, targetUid)
                    } else {
                        viewModel.moderation.saveSupervisor(
                            group.id,
                            Supervisor(targetUid, targetName, kick = true, black = false, white = false)
                        )
                    }
                    result.onSuccess {
                        onAnnounce(
                            if (targetIsSupervisor) "$targetName ko Supervisor se hata diya gaya"
                            else "⭐ $targetName ko Supervisor banaya gaya"
                        )
                    }
                }
                onDone()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (targetIsSupervisor) "Supervisor se hatayen (Demote)" else "⭐ Supervisor banayen") }
    }

    // A supervisor has no power over another supervisor
    if (!powers.manages && targetIsSupervisor) return

    if (powers.kick) {
        OutlinedButton(onClick = { confirm = "kick" }, modifier = Modifier.fillMaxWidth()) {
            Text("Group se Kick karein")
        }
    }
    if (powers.black) {
        OutlinedButton(onClick = { confirm = "black" }, modifier = Modifier.fillMaxWidth()) {
            Text("Blacklist (15 din)")
        }
    }
    if (powers.white) {
        OutlinedButton(onClick = { confirm = "white" }, modifier = Modifier.fillMaxWidth()) {
            Text("Whitelist mein add karein")
        }
    }

    confirm?.let { action ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(targetName) },
            text = {
                Text(
                    when (action) {
                        "kick" -> "Is user ko group se kick karein?"
                        "black" -> "15 din tak yeh is group mein nahi aa sakega. Pakka?"
                        else -> "Whitelist hamesha ke liye hai: kick hone par bhi dobara aa sakega."
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirm = null
                    viewModel.runAction { me ->
                        val result = when (action) {
                            "kick" -> viewModel.moderation.kick(
                                group.id, targetUid, targetName, me, powers.manages
                            )
                            "black" -> viewModel.moderation.blacklist(
                                group.id, targetUid, targetName, me, powers.manages
                            )
                            else -> viewModel.moderation.whitelist(
                                group.id, targetUid, targetName, me, powers.black
                            )
                        }
                        result.onSuccess { viewModel.showMessage(it) }
                    }
                    onDone()
                }) { Text("Haan") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } }
        )
    }
}

/** Button label and the message it sends; %s is replaced by the name. */
private val Greetings = listOf(
    "👋 Hi" to "👋 Hi %s!",
    "Hello" to "Hello %s!",
    "🎉 Welcome to group" to "🎉 Welcome to the group, %s!",
    "✨ You look amazing" to "✨ %s, you look amazing!",
    "☀️ Good morning" to "☀️ Good morning %s",
    "🌙 Good night" to "🌙 Good night %s",
    "How are you?" to "How are you, %s?",
    "🤝 Nice to meet" to "🤝 Nice to meet you, %s",
    "🙏 Thank you" to "🙏 Thank you %s",
    "💫 Miss you" to "💫 Miss you %s"
)

/**
 * What can be done after tapping an avatar on the stage: greet the person, manage them, open
 * their profile, and move one's own avatar. [myName] is null for visitors.
 */
@Composable
fun AvatarActions(
    group: CloudGroup,
    supervisors: List<Supervisor>,
    myUid: String,
    myName: String?,
    targetUid: String,
    targetName: String,
    nearby: List<StagePerson>,
    onSwitch: (StagePerson) -> Unit,
    onProfile: () -> Unit,
    onMove: () -> Unit,
    onDismiss: () -> Unit
) {
    val viewModel = LocalAppViewModel.current

    fun send(text: String) {
        val name = myName ?: return
        viewModel.runAction { me ->
            viewModel.sendGroupMessage(me, name, group.id, text, toId = targetUid)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (targetUid == myUid) "Mera avatar" else targetName) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (targetUid != myUid && myName != null) {
                    Greetings.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { (label, message) ->
                                FilledTonalButton(
                                    onClick = {
                                        send(message.format(targetName))
                                        onDismiss()
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        label,
                                        maxLines = 2,
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
                GroupModeration(
                    group = group,
                    supervisors = supervisors,
                    myUid = myUid,
                    targetUid = targetUid,
                    targetName = targetName,
                    onDone = onDismiss,
                    onAnnounce = { send(it) }
                )
                if (myName != null) {
                    AuthorityPowers(group, supervisors, myUid, targetUid, targetName, onDismiss)
                }
                OutlinedButton(onClick = onProfile, modifier = Modifier.fillMaxWidth()) {
                    Text("Profile dekhein")
                }
                if (nearby.isNotEmpty()) {
                    Text("Isi jagah aur:", style = MaterialTheme.typography.labelLarge)
                    nearby.forEach { other ->
                        TextButton(onClick = { onSwitch(other) }, modifier = Modifier.fillMaxWidth()) {
                            Text(other.name)
                        }
                    }
                }
                if (myName != null) {
                    Button(onClick = onMove, modifier = Modifier.fillMaxWidth()) {
                        Text("\u2194 Move (apna avatar)")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
