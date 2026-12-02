package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.FriendRelationEntity
import com.example.data.local.UserEntity
import com.example.data.remote.CloudGroupService

/**
 * Cannon is an ordinary public group (fixed id), so people appear with the group's teleport, chat
 * on its stage and stand right of the right flag. The game itself sits above the stage.
 */
@Composable
fun CannonArenaScreen(
    currentUser: UserEntity,
    friendRelations: List<FriendRelationEntity>,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenInfo: () -> Unit
) {
    val viewModel = LocalAppViewModel.current
    val uid = viewModel.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    var ready by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(uid, attempt) {
        if (uid.isEmpty()) return@LaunchedEffect
        viewModel.groups.ensureArena(uid)
            .onSuccess { ready = true; problem = null }
            .onFailure { problem = it.message ?: "Could not open the Cannon arena" }
    }
    when {
        ready -> OnlineGroupScreen(
            groupId = CloudGroupService.ARENA_ID,
            friendRelations = friendRelations,
            onBack = onBack,
            onOpenChat = onOpenChat,
            onOpenInfo = onOpenInfo,
            onSwitchGroup = { onBack() },
            panel = { CannonPanel(currentUser, onBack, Modifier.fillMaxSize()) }
        )
        else -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            val message = problem
            if (message == null) CircularProgressIndicator()
            else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(message, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { attempt++ }) { Text("Try again") }
                TextButton(onClick = onBack) { Text("Back") }
            }
        }
    }
}
