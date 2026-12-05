package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Owner panel > Word Filter: words that are starred out of every chat message. */
@Composable
fun WordFilterAdmin() {
    val viewModel = LocalAppViewModel.current
    val live = rememberLive("wordFilter") { viewModel.appConfig.observeWords() }
    var text by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(live.data) {
        if (live.data != null && !loaded) { loaded = true; text = live.data.orEmpty().joinToString("\n") }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Word Filter", style = MaterialTheme.typography.titleLarge)
        Text(
            "One word or phrase per line. Whenever somebody sends one of them in a chat, it is replaced by stars " +
                "before it is sent. Changes reach everybody within seconds. The check is made by the app, so it " +
                "stops normal use but not a changed app.",
            style = MaterialTheme.typography.bodySmall
        )
        live.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OutlinedTextField(
            text, { text = it }, label = { Text("Blocked words") },
            modifier = Modifier.fillMaxWidth(), minLines = 8
        )
        Button(modifier = Modifier.fillMaxWidth(), onClick = {
            val words = text.split('\n', ',')
            viewModel.runAction("Word list saved") { me ->
                viewModel.appConfig.saveWords(words).also {
                    viewModel.admin.record(me, viewModel.currentUser.value?.name.orEmpty(), "Word filter", "", "", "${words.size} lines")
                }
            }
        }) { Text("Save") }
    }
}

/** Owner panel > Statistics: totals of the app. */
@Composable
fun StatisticsAdmin() {
    val viewModel = LocalAppViewModel.current
    var refresh by remember { mutableIntStateOf(0) }
    val stats = rememberLoad(refresh) { viewModel.admin.stats() }
    var profile by remember { mutableStateOf<Pair<String, String>?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Statistics", style = MaterialTheme.typography.titleLarge)
        Text(
            "Counted on the server with one cheap query per number (it does not read every user).",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedButton(onClick = { refresh++ }) { Text("Refresh") }
        stats.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (stats.data == null && stats.error == null) LoadingBar()
        stats.data.orEmpty().forEach { (name, value) ->
            SectionCard {
                Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(name, style = MaterialTheme.typography.bodySmall)
            }
        }
        val rows = rememberLoad(refresh) { viewModel.admin.topWallets() }
        Text("Users by coins (top 30)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        rows.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (rows.data == null && rows.error == null) LoadingBar()
        rows.data.orEmpty().forEachIndexed { i, r ->
            SectionCard(modifier = Modifier.clickable { profile = r.uid to r.name }) {
                Text("${i + 1}. ${r.name}", fontWeight = FontWeight.Bold)
                Text("Coins: ${r.coins}", style = MaterialTheme.typography.bodyMedium)
                Text("Authority: ${r.authority}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    profile?.let { (uid, name) ->
        ProfileDialog(uid = uid, fallbackName = name, onDismiss = { profile = null }, isFriend = false)
    }
}

/** Owner panel > Bonus: coins and authority for every user at once. */
@Composable
fun BonusAdmin() {
    val viewModel = LocalAppViewModel.current
    val scope = rememberCoroutineScope()
    var coins by remember { mutableStateOf("") }
    var authority by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var done by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Bonus for everyone", style = MaterialTheme.typography.titleLarge)
        Text(
            "Gives the same coins and/or authority to every user, for a festival or an event. Your phone " +
                "does the work, so keep this screen open until it finishes. It cannot be undone, but you can " +
                "take coins back from one user in Users > Manage.",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedTextField(coins, { coins = it.filter(Char::isDigit).take(9) }, label = { Text("Coins each") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(authority, { authority = it.filter(Char::isDigit).take(9) }, label = { Text("Authority each") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(enabled = !running, modifier = Modifier.fillMaxWidth(), onClick = { confirm = true }) {
            Text(if (running) "Working... $done done" else "Give to everyone")
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Give to everyone?") },
            text = { Text("Every user gets ${coins.ifBlank { "0" }} coins and ${authority.ifBlank { "0" }} authority.") },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    confirm = false
                    val c = coins.toLongOrNull() ?: 0L
                    val a = authority.toLongOrNull() ?: 0L
                    running = true; done = 0
                    scope.launch {
                        viewModel.admin.giveEveryone(c, a) { done = it }.fold(
                            onSuccess = { total ->
                                viewModel.showMessage("Given to $total users")
                                viewModel.admin.record(
                                    viewModel.currentUserId.value.orEmpty(), viewModel.currentUser.value?.name.orEmpty(),
                                    "Bonus", "", "Everyone", "$c coins, $a authority, $total users"
                                )
                            },
                            onFailure = { viewModel.showMessage(it.message ?: "Stopped") }
                        )
                        running = false
                    }
                }) { Text("Yes, give") }
            }
        )
    }
}
