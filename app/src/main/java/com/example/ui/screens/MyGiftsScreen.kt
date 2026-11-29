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
import com.example.data.local.UserEntity
import com.example.data.remote.OwnedGift

/**
 * The gifts a user owns. A gift stays for life; it can be handed to a friend (it then leaves
 * this user) or deleted.
 */
@Composable
fun MyGiftsScreen(friends: List<UserEntity>, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val me = myUid.orEmpty()
    val owned = rememberLive(me) { viewModel.wardrobe.observeOwnedGifts(me) }
    val catalogue = rememberLive("gift_catalogue") { viewModel.wardrobe.observeGiftCatalogue() }.data.orEmpty()
    val pictures = catalogue.associate { it.id to it.image }
    val prices = catalogue.associate { it.id to it.price }
    var sending by remember { mutableStateOf<OwnedGift?>(null) }
    var deleting by remember { mutableStateOf<OwnedGift?>(null) }

    ListPage(title = "My Gifts", onBack = onBack) {
        if (owned.error != null) item { Text(owned.error, color = MaterialTheme.colorScheme.error) }
        if (owned.data == null && owned.error == null) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }
        if (owned.data != null && owned.data.isEmpty()) item { Text("Aap ke paas abhi koi gift nahi. Shop mein Gifts se khareedein.") }
        items(owned.data.orEmpty(), key = { it.id }) { gift ->
            SectionCard {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FitImage(pictures[gift.giftId], Modifier.size(56.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(gift.name, style = MaterialTheme.typography.titleSmall)
                        if (gift.from.isNotBlank()) {
                            val sender = friends.firstOrNull { it.id == gift.from }?.name ?: "ek friend"
                            Text("$sender ki taraf se", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { sending = gift }, modifier = Modifier.weight(1f)) { Text("Friend ko dein") }
                    OutlinedButton(onClick = { deleting = gift }, modifier = Modifier.weight(1f)) { Text("Delete") }
                }
            }
        }
    }

    sending?.let { gift ->
        AlertDialog(
            onDismissRequest = { sending = null },
            title = { Text("${gift.name} kis ko dein?") },
            text = {
                if (friends.isEmpty()) {
                    Text("Abhi aap ka koi friend nahi.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        friends.take(30).forEach { friend ->
                            TextButton(onClick = {
                                sending = null
                                viewModel.runAction("Gift ${friend.name} ko de diya") {
                                    viewModel.wardrobe.sendGift(me, friend.id, gift, prices[gift.giftId] ?: 0L)
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text(friend.name) }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { sending = null }) { Text("Cancel") } }
        )
    }

    deleting?.let { gift ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Gift delete karein?") },
            text = { Text("${gift.name} hamesha ke liye hat jayega.") },
            confirmButton = {
                Button(onClick = {
                    deleting = null
                    viewModel.runAction("Gift delete ho gaya") { viewModel.wardrobe.deleteOwnedGift(me, gift.id) }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}
