package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** The row under the group chat: actions on a person, my inbox, the menu, and the chat box toggle. */
@Composable
fun GroupDock(
    chatHidden: Boolean,
    unread: Int,
    onActions: () -> Unit,
    onInbox: () -> Unit,
    onMenu: () -> Unit,
    onToggleChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        DockButton(Icons.Filled.WavingHand, "Actions", onActions)
        DockButton(Icons.Filled.Mail, "Inbox", onInbox)
        DockButton(Icons.Filled.Apps, "Menu", onMenu)
        Spacer(Modifier.weight(1f))
        FilledTonalButton(onClick = onToggleChat, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            Icon(if (chatHidden) Icons.Filled.Chat else Icons.Filled.KeyboardArrowDown, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (chatHidden) (if (unread > 0) "Chat ($unread)" else "Chat") else "Minimize")
        }
    }
}

@Composable
private fun DockButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, contentDescription = label) }
}

/** Messages sent to me, read without leaving the group room. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxSheet(onDismiss: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val me = viewModel.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val messages by viewModel.userDirectMessages.collectAsStateWithLifecycle()
    val users by viewModel.allUsers.collectAsStateWithLifecycle()
    val names = remember(users) { users.associate { it.id to it.name } }
    val received = remember(messages, me) {
        messages.filter { it.senderId != me }.sortedByDescending { it.timestamp }.take(40)
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text("Inbox", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
        if (received.isEmpty()) Text("No messages yet.", modifier = Modifier.padding(16.dp))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(received, key = { it.id }) { m ->
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(names[m.senderId] ?: "Someone", fontWeight = FontWeight.Bold)
                        Text(m.text, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        Text(formatDateTime(m.timestamp), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
