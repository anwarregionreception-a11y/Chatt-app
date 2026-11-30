@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SavedAccount
import androidx.compose.ui.graphics.Color

fun accountSubtitle(account: SavedAccount): String = when {
    account.userId.isNotBlank() -> "ID: ${account.userId}"
    else -> account.email
}

/** Switch between any number of accounts saved on this phone. */
@Composable
fun AccountsScreen(onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val saved by viewModel.savedAccounts.collectAsStateWithLifecycle()

    ListPage(title = "ID Switch", onBack = onBack) {
        item {
            Text(
                "Tap the ID you want to switch to. Passwords are stored encrypted on this phone.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        items(saved, key = { it.uid }) { account ->
            PersonRow(
                name = account.name,
                subtitle = accountSubtitle(account),
                onClick = { if (account.uid != myUid) viewModel.switchAccount(account.uid) }
            ) {
                if (account.uid == myUid) {
                    Text("Current", color = MaterialTheme.colorScheme.primary)
                } else {
                    IconButton(onClick = { viewModel.forgetAccount(account.uid) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Remove")
                    }
                }
            }
        }
        item {
            GlowButton("\u2795  Add another ID", Color(0xFF3AA8FF), true, "add_account") {
                viewModel.addAnotherAccount()
            }
        }
        if (saved.none { it.uid == myUid }) {
            item {
                Text(
                    "The current ID is not saved yet. To save it, log out once and log in again.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
