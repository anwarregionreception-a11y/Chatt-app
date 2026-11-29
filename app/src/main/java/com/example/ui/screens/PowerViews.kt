package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppConstants
import com.example.data.remote.CloudGroup
import com.example.data.remote.Complaint
import com.example.data.remote.Supervisor
import com.example.domain.AuthorityEngine
import com.example.room.StageRoom

/** The kick and mute buttons that a high enough authority level gives inside a group. */
@Composable
fun AuthorityPowers(
    group: CloudGroup,
    supervisors: List<Supervisor>,
    myUid: String,
    targetUid: String,
    targetName: String,
    onDone: () -> Unit
) {
    if (targetUid == myUid || targetUid == AppConstants.OWNER_UID) return
    val viewModel = LocalAppViewModel.current
    val card = rememberLive(myUid) { viewModel.account.observeCard(myUid) }.data
    val level = AuthorityEngine.getLevel(card?.authority ?: 0L)
    val kickMinutes = AuthorityEngine.kickDurationMinutes(level)
    if (kickMinutes == 0) return

    // Both must be in this group, and a visitor with a pass has no powers here
    val me = rememberLive(group.id, myUid) { viewModel.groups.observeMembership(group.id, myUid) }.data
    val target = rememberLive(group.id, targetUid) {
        viewModel.groups.observeMembership(group.id, targetUid)
    }.data
    val blackUntil = rememberLive(group.id, myUid) {
        viewModel.moderation.observeOwnBlacklist(group.id, myUid)
    }.data ?: return
    if (me?.value == null || target?.value == null || blackUntil > System.currentTimeMillis()) return

    val muting = targetUid == group.ownerUid
    val muteHours = AuthorityEngine.ownerChatBanHours(level)
    if (muting && muteHours == 0) return
    if (!muting && supervisors.any { it.uid == targetUid }) return

    var confirm by remember { mutableStateOf(false) }
    val length = AuthorityEngine.formatDurationMinutes(kickMinutes)
    Button(
        onClick = { confirm = true },
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            if (muting) "🔇 Mute owner ($muteHours hours)"
            else "⚡ Authority kick ($length)"
        )
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(if (muting) "Mute $targetName?" else "Kick $targetName?") },
            text = {
                Text(
                    if (muting) {
                        "The owner cannot chat in this group for $muteHours hours. You can do this once " +
                            "every ${AuthorityEngine.ownerChatBanCooldownHours(level)} hours."
                    } else {
                        "Use this only for abusive behaviour. $targetName is removed for $length and can " +
                            "complain to the group owner. Your next kick is available after " +
                            "${AuthorityEngine.formatDurationMinutes(AuthorityEngine.kickCooldownMinutes(level))}."
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirm = false
                    viewModel.runAction { uid ->
                        val result = if (muting) viewModel.powers.muteOwner(group.id, targetUid, uid)
                        else viewModel.powers.kick(group.id, targetUid, uid)
                        result.onSuccess { viewModel.showMessage(it) }
                    }
                    onDone()
                }) { Text("Yes") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
        )
    }
}

/** Pops up for a user who has just been removed by an authority kick. */
@Composable
fun KickNoticePopup() {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val notice by StageRoom.kickNotice.collectAsStateWithLifecycle()
    val shown = notice ?: return
    if (shown.uid != myUid) return
    val kick = shown.kick
    AlertDialog(
        onDismissRequest = { StageRoom.dismissKickNotice() },
        title = { Text("You were removed from ${shown.groupName}") },
        text = {
            Text(
                if (kick.isPunishment) {
                    "The group owner judged your kick unfair. You can come back after " +
                        "${formatDateTime(kick.until)}."
                } else {
                    "${kick.byName} (Authority Level ${kick.level}) kicked you. You can come back after " +
                        "${formatDateTime(kick.until)}. If this was unfair, send a complaint to the group " +
                        "owner with the last 10 chat messages."
                }
            )
        },
        confirmButton = {
            if (!kick.isPunishment) {
                Button(onClick = {
                    StageRoom.dismissKickNotice()
                    viewModel.runAction("Complaint sent to the group owner") { uid ->
                        viewModel.powers.fileComplaint(shown.groupId, uid)
                    }
                }) { Text("File complaint") }
            }
        },
        dismissButton = { TextButton(onClick = { StageRoom.dismissKickNotice() }) { Text("Close") } }
    )
}

private fun statusText(complaint: Complaint): String = when (complaint.status) {
    "open" -> "New"
    "ignored" -> "Ignored"
    "protected" -> "Unfair, but protected by the kicker's level"
    "punished" -> "Unfair: kicker punished for 24 hours"
    else -> complaint.status
}

/** The "(System)" inbox of a group owner: complaints about authority kicks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComplaintsInbox(complaints: List<Complaint>, onOpenGroup: (String) -> Unit, onDismiss: () -> Unit) {
    var openId by remember { mutableStateOf<String?>(null) }
    var profile by remember { mutableStateOf<Pair<String, String>?>(null) }
    val open = complaints.firstOrNull { it.id == openId }
    fun back() {
        if (openId != null) openId = null else onDismiss()
    }

    Dialog(onDismissRequest = { back() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { back() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text("(System)") }
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (open == null) {
                    if (complaints.isEmpty()) item { Text("No complaints") }
                    items(complaints, key = { it.id }) { complaint ->
                        Card(modifier = Modifier.fillMaxWidth().clickable { openId = complaint.id }) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    "${complaint.kickedName} complained about ${complaint.kickerName}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    "${complaint.groupName} • ${formatDateTime(complaint.at)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    statusText(complaint),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                } else {
                    item {
                        ComplaintDetail(
                            complaint = open,
                            onProfile = { uid, name -> profile = uid to name },
                            onOpenGroup = {
                                onDismiss()
                                onOpenGroup(it)
                            }
                        )
                    }
                }
            }
        }
        profile?.let { (uid, name) ->
            ProfileDialog(
                uid = uid,
                fallbackName = name,
                onDismiss = { profile = null },
                isFriend = false,
                onOpenGroup = {
                    profile = null
                    onDismiss()
                    onOpenGroup(it)
                }
            )
        }
    }
}

@Composable
private fun ComplaintDetail(
    complaint: Complaint,
    onProfile: (String, String) -> Unit,
    onOpenGroup: (String) -> Unit
) {
    val viewModel = LocalAppViewModel.current
    val lines = rememberLoad("evidence", complaint.id) { viewModel.powers.evidence(complaint) }
    SectionCard {
        Text("Group: ${complaint.groupName}", style = MaterialTheme.typography.titleSmall)
        Text("Kicked at ${formatDateTime(complaint.kickedAt.toDate().time)}")
        TextButton(onClick = { onProfile(complaint.kicker, complaint.kickerName) }) {
            Text("Kicked by: ${complaint.kickerName} (Level ${complaint.level})")
        }
        TextButton(onClick = { onProfile(complaint.kicked, complaint.kickedName) }) {
            Text("Kicked user: ${complaint.kickedName}")
        }
        HorizontalDivider()
        Text("Last 10 chat messages before the kick", style = MaterialTheme.typography.labelLarge)
        val messages = lines.data
        when {
            messages == null && lines.error == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            messages == null -> Text(lines.error.orEmpty(), color = MaterialTheme.colorScheme.error)
            messages.isEmpty() -> Text("No messages")
            else -> messages.forEach { message ->
                Text(
                    "${message.senderName}: ${message.text}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        HorizontalDivider()
        Text(statusText(complaint), color = MaterialTheme.colorScheme.primary)
        OutlinedButton(onClick = { onOpenGroup(complaint.groupId) }, modifier = Modifier.fillMaxWidth()) {
            Text("Open group")
        }
        if (complaint.status == "open") {
            val allowed = AuthorityEngine.unfairKickImmunityCount(complaint.level)
            if (allowed > 0) {
                Text(
                    "This level cannot be punished for its first $allowed unfair kicks in your group.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(
                onClick = {
                    viewModel.runAction { uid ->
                        viewModel.powers.judgeUnfair(complaint, uid)
                            .onSuccess { viewModel.showMessage(it) }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Unfair kick: punish (24 hours)") }
            OutlinedButton(
                onClick = {
                    viewModel.runAction("Complaint ignored") { viewModel.powers.ignore(complaint.id) }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Ignore") }
        }
    }
}
