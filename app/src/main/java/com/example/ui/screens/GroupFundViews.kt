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
            "Fund ke coins sirf is group ke background ke liye group owner istemal kar sakta hai.",
            style = MaterialTheme.typography.bodySmall
        )
        Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("Add Fund") }
        if (isGroupOwner) {
            SwitchRow(
                if (group.fundPublic) "Details sab ko nazar aati hain" else "Details chhupi hui hain",
                group.fundPublic
            ) { public ->
                viewModel.runAction(if (public) "Details ab public hain" else "Details chhupa di gayin") {
                    viewModel.store.setFundPublic(group.id, public)
                }
            }
        }
        if (seesDetails) {
            OutlinedButton(onClick = { showDetails = !showDetails }, modifier = Modifier.fillMaxWidth()) {
                Text(if (showDetails) "Details band karein" else "Kis ne coins add kiye")
            }
            if (showDetails) {
                val donations = rememberLive(group.id, group.fundPublic) {
                    viewModel.store.observeDonations(group.id)
                }
                val list = donations.data
                when {
                    donations.error != null -> Text(donations.error, color = MaterialTheme.colorScheme.error)
                    list == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    list.isEmpty() -> Text("Abhi kisi ne coins add nahi kiye")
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
                "Coins add karne walon ki details group owner ne chhupa rakhi hain.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    if (adding) {
        var amount by remember { mutableStateOf("") }
        val coins = amount.toLongOrNull() ?: 0L
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("${group.name} mein coins add karein") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DigitsField("Coins", amount, 9, Modifier.fillMaxWidth()) { amount = it }
                    Text(
                        "Yeh coins aap ke wallet se nikal kar group fund mein jayenge aur wapas nahi milenge.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adding = false
                        viewModel.runAction("$coins coins group fund mein add ho gaye") { me ->
                            viewModel.store.donate(group.id, me, coins)
                        }
                    },
                    enabled = coins > 0L
                ) { Text("Add karein") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } }
        )
    }
}
