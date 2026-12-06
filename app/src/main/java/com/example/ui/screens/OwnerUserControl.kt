package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.GameShop
import com.example.data.remote.PresenceUser
import kotlinx.coroutines.launch

private const val HOUR = 1L

/** Owner: coins, authority, game items and a chat ban for one user. Every action is logged. */
@Composable
fun UserControlDialog(person: PresenceUser, onClose: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val scope = rememberCoroutineScope()
    val me by viewModel.currentUser.collectAsState()
    val catalog = rememberLive("controlCatalog") { viewModel.gameShop.observeCatalog() }.data
    val items = (catalog?.items ?: GameShop.ITEMS) + com.example.data.remote.GameShopItem("spin", "Spin token", "Wheel spin without waiting")
    var coins by remember { mutableStateOf("") }
    var authority by remember { mutableStateOf("") }
    var item by remember { mutableStateOf("gold") }
    var amount by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    fun act(name: String, detail: String, block: suspend () -> Result<Any>) {
        if (busy) return
        busy = true
        scope.launch {
            block().fold(
                onSuccess = {
                    viewModel.showMessage((it as? String)?.takeIf { s -> s.isNotBlank() } ?: "Done")
                    viewModel.admin.record(
                        me?.id.orEmpty(), me?.name.orEmpty(), name, person.uid, person.name, detail
                    )
                },
                onFailure = { viewModel.showMessage(it.message ?: "Could not do it") }
            )
            busy = false
        }
    }
    fun signed(text: String): Long? {
        val t = text.trim()
        if (t.isEmpty() || t == "-") return null
        return t.toLongOrNull()
    }

    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
        title = { Text("Manage ${person.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Use a minus to take away, for example -500.", style = MaterialTheme.typography.bodySmall)
                Text("Coins and authority", fontWeight = FontWeight.Bold)
                OutlinedTextField(coins, { coins = it.filter { c -> c.isDigit() || c == '-' }.take(12) },
                    label = { Text("Coins") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(authority, { authority = it.filter { c -> c.isDigit() || c == '-' }.take(12) },
                    label = { Text("Authority") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    val c = signed(coins) ?: 0L
                    val a = signed(authority) ?: 0L
                    act("Wallet", "coins $c, authority $a") {
                        viewModel.admin.changeWallet(person.uid, c, a)
                    }
                }) { Text("Apply") }

                Text("Game item", fontWeight = FontWeight.Bold)
                Box {
                    OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(items.firstOrNull { it.id == item }?.title ?: item)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        items.forEach { entry ->
                            DropdownMenuItem(text = { Text(entry.title) }, onClick = { item = entry.id; menu = false })
                        }
                    }
                }
                OutlinedTextField(amount, { amount = it.filter { c -> c.isDigit() || c == '-' }.take(6) },
                    label = { Text("Amount") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    val n = signed(amount) ?: 0L
                    act("Item", "$item $n") { viewModel.admin.changeItem(person.uid, item, n) }
                }) { Text("Apply item") }

                Text("Chat ban", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("24 hours" to 24L * HOUR, "7 days" to 168L * HOUR, "Forever" to 876_000L).forEach { (label, hours) ->
                        FilledTonalButton(enabled = !busy, onClick = {
                            act("Ban", label) {
                                viewModel.admin.ban(person.uid, me?.id.orEmpty(), hours)
                            }
                        }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text(label) }
                    }
                }
                TextButton(enabled = !busy, onClick = {
                    act("Unban", "") { viewModel.admin.unban(person.uid) }
                }) { Text("Lift the ban") }
            }
        }
    )
}

/** Owner panel > Audit Log: the latest actions of the Owner and the staff. */
@Composable
fun AuditLogAdmin() {
    val viewModel = LocalAppViewModel.current
    val live = rememberLive("auditLog") { viewModel.admin.observeLog(100) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Audit Log", style = MaterialTheme.typography.titleLarge)
        Text("Who did what, newest first (last 100).", style = MaterialTheme.typography.bodySmall)
        live.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        val list = live.data.orEmpty()
        if (list.isEmpty() && live.error == null) Text("Nothing yet")
        list.forEach { entry ->
            SectionCard {
                Text("${entry.action}: ${entry.targetName}", style = MaterialTheme.typography.titleSmall)
                if (entry.detail.isNotBlank()) Text(entry.detail)
                Text("By ${entry.byName} \u2022 ${formatDateTime(entry.at)}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
