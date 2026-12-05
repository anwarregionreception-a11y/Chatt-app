package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.WeekInfo
import kotlinx.coroutines.launch

/** Owner panel > Leaderboard: weekly prizes and the start of a new week. */
@Composable
fun LeaderboardAdmin() {
    val viewModel = LocalAppViewModel.current
    val week = rememberLive("leaderboardAdmin") { viewModel.leaderboard.observeWeek() }
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(false) }
    var prizes by remember { mutableStateOf(listOf("0", "0", "0")) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Boolean?>(null) }
    var report by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableIntStateOf(0) }
    val info = week.data ?: WeekInfo()
    LaunchedEffect(week.data) {
        if (week.data != null && !loaded) { loaded = true; prizes = week.data!!.prizes.map { it.toString() } }
    }
    val standings = rememberLoad(info.startedAt, preview, loaded) { viewModel.leaderboard.cannon(info, true, 10) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Leaderboard", style = MaterialTheme.typography.titleLarge)
        Text(
            "Players are ranked by Cannon barrels won this week. When you close the week, the three best get the prize " +
                "coins below and a new week starts from zero. Every payment is written to the Audit Log.",
            style = MaterialTheme.typography.bodySmall
        )
        week.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        SectionCard {
            Text("Prizes (coins)", fontWeight = FontWeight.Bold)
            listOf("1st place", "2nd place", "3rd place").forEachIndexed { i, label ->
                OutlinedTextField(
                    value = prizes[i],
                    onValueChange = { t -> prizes = prizes.toMutableList().also { it[i] = t.filter(Char::isDigit).take(7) } },
                    label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
            Button(onClick = {
                scope.launch {
                    viewModel.leaderboard.savePrizes(prizes.map { it.toLongOrNull() ?: 0L })
                        .onSuccess { viewModel.showMessage("Prizes saved") }
                        .onFailure { viewModel.showMessage(it.message ?: "Could not save") }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Save prizes") }
        }
        SectionCard {
            Text("This week so far", fontWeight = FontWeight.Bold)
            if (standings.data == null && standings.error == null) LoadingBar()
            standings.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (standings.data?.isEmpty() == true) Text("Nobody has won a barrel this week.")
            standings.data.orEmpty().forEachIndexed { i, r -> Text("${i + 1}. ${r.name}: ${r.score} barrels") }
            TextButton(onClick = { preview++ }) { Text("Refresh") }
        }
        Button(onClick = { confirm = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            if (busy) LoadingSpinner(Modifier.size(20.dp), MaterialTheme.colorScheme.onPrimary) else Text("Pay prizes and start a new week")
        }
        OutlinedButton(onClick = { confirm = false }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Start a new week without prizes")
        }
    }
    confirm?.let { pay ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (pay) "Pay prizes?" else "Start a new week?") },
            text = { Text(if (pay) "The three best of this week get their prize coins now and a new week starts. This cannot be undone." else "The scores of this week are dropped and a new week starts. Nobody is paid.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null; busy = true
                    scope.launch {
                        val me = viewModel.currentUserId.value.orEmpty()
                        val name = viewModel.currentUser.value?.name.orEmpty()
                        viewModel.leaderboard.closeWeek(
                            info.copy(prizes = prizes.map { it.toLongOrNull() ?: 0L }), pay, viewModel.admin, me, name
                        ).onSuccess { report = it }.onFailure { viewModel.showMessage(it.message ?: "Failed") }
                        busy = false; preview++
                    }
                }) { Text("Yes") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } }
        )
    }
    report?.let { AlertDialog(onDismissRequest = { report = null }, confirmButton = { TextButton(onClick = { report = null }) { Text("OK") } }, title = { Text("Done") }, text = { Text(it) }) }
}
