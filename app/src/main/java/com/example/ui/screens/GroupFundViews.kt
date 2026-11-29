package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.remote.CloudGroup

private val FundGold = Color(0xFFFFD76A)

/**
 * The coin fund of a group. Anyone may add coins; only the group owner can spend them, and only
 * on backgrounds. The owner decides whether others see who added how much, and when.
 */
@Composable
fun GroupFundSection(group: CloudGroup, myUid: String, onOpenProfile: (String, String) -> Unit) {
    val viewModel = LocalAppViewModel.current
    val isGroupOwner = group.ownerUid == myUid
    val seesDetails = isGroupOwner || myUid == com.example.data.local.AppConstants.OWNER_UID || group.fundPublic
    var adding by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }

    SectionCard {
        Text("Group Fund", style = MaterialTheme.typography.titleSmall)
        Text("${group.fund} Coins", style = MaterialTheme.typography.headlineSmall, color = FundGold)
        Text(
            "Only the group owner can use the fund, for this group's backgrounds.",
            style = MaterialTheme.typography.bodySmall
        )
        Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("Add Fund") }
        if (isGroupOwner) {
            SwitchRow(
                if (group.fundPublic) "Everyone can see the details" else "Details are hidden",
                group.fundPublic
            ) { public ->
                viewModel.runAction(if (public) "Details are now public" else "Details are now hidden") {
                    viewModel.store.setFundPublic(group.id, public)
                }
            }
        }
        if (seesDetails) {
            OutlinedButton(onClick = { showDetails = !showDetails }, modifier = Modifier.fillMaxWidth()) {
                Text(if (showDetails) "Hide details" else "Who added coins")
            }
            if (showDetails) {
                val donations = rememberLive(group.id, group.fundPublic) {
                    viewModel.store.observeDonations(group.id)
                }
                val list = donations.data
                when {
                    donations.error != null -> Text(donations.error, color = MaterialTheme.colorScheme.error)
                    list == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    list.isEmpty() -> Text("Nobody has added coins yet")
                    else -> list.forEach { donation ->
                        HorizontalDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenProfile(donation.uid, donation.name) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(donation.name, color = MaterialTheme.colorScheme.primary)
                                Text(formatDateTime(donation.at), style = MaterialTheme.typography.bodySmall)
                            }
                            Text("+${donation.coins} Coins", color = FundGold)
                        }
                    }
                }
            }
        } else {
            Text(
                "The group owner has hidden the donor details.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    if (adding) {
        var amount by remember { mutableStateOf("") }
        val coins = amount.toLongOrNull() ?: 0L
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add coins to ${group.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DigitsField("Coins", amount, 9, Modifier.fillMaxWidth()) { amount = it }
                    Text(
                        "These coins move from your wallet to the group fund and are not returned.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adding = false
                        viewModel.runAction("$coins coins added to the group fund") { me ->
                            viewModel.store.donate(group.id, me, coins)
                        }
                    },
                    enabled = coins > 0L
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } }
        )
    }
}
