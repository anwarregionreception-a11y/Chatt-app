package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** "Invite friends" button of a group: pick friends, each gets a pop-up with the group name. */
@Composable
fun InviteFriendsBlock(groupId: String, groupName: String) {
    val viewModel = LocalAppViewModel.current
    val myUid = viewModel.currentUserId.collectAsStateWithLifecycle().value ?: return
    val relations by viewModel.friendRelations.collectAsStateWithLifecycle()
    val users by viewModel.allUsers.collectAsStateWithLifecycle()
    val settings by viewModel.mySettings.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }

    val friendIds = relations.filter { it.status == "ACCEPTED" }
        .map { if (it.userA == myUid) it.userB else it.userA }.toSet()
    val friends = users.filter { it.id in friendIds && it.id != myUid }.sortedBy { it.name.lowercase() }

    GlowButton("📨  Invite friends", BlockAccent, true, "invite_friends") { open = true }

    if (open) {
        var picked by remember { mutableStateOf(setOf<String>()) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Invite friends to $groupName") },
            text = {
                if (friends.isEmpty()) Text("You have no friends to invite yet.")
                else LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(friends, key = { it.id }) { f ->
                        Row(
                            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = f.id in picked,
                                onCheckedChange = { on -> picked = if (on) picked + f.id else picked - f.id }
                            )
                            Text(f.name)
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = picked.isNotEmpty(), onClick = {
                    val ids = picked.toList()
                    open = false
                    viewModel.runAction { me ->
                        val r = viewModel.social.sendInvites(me, settings?.name.orEmpty(), groupId, groupName, ids)
                        r.onSuccess { viewModel.showMessage("Invitation sent to $it friend(s)") }
                        r
                    }
                }) { Text("Send invitation") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
        )
    }
}

/** The pop-up that appears on any screen when a friend invites you; tapping it enters the group. */
@Composable
fun GroupInvitePopup(onEnter: (String) -> Unit) {
    val viewModel = LocalAppViewModel.current
    val invites by viewModel.invites.collectAsStateWithLifecycle()
    val invite = invites.firstOrNull() ?: return
    val name = invite.groupName.ifBlank { "a group" }
    AlertDialog(
        onDismissRequest = { viewModel.runAction { viewModel.social.deleteInvite(invite.id) } },
        title = { Text("Group invitation") },
        text = { Text("${invite.fromName.ifBlank { "A friend" }} invited you to join") },
        confirmButton = {
            Button(onClick = {
                viewModel.runAction { viewModel.social.deleteInvite(invite.id) }
                onEnter(invite.groupId)
            }) { Text("🚀  $name") }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.runAction { viewModel.social.deleteInvite(invite.id) } }) { Text("Later") }
        }
    )
}
