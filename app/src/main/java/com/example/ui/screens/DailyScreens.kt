package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.CloudDailyService
import com.example.data.remote.DailyConfig
import com.example.data.remote.DailyWon
import kotlinx.coroutines.launch

private val fixedRewards = listOf(
    "coins" to "🪙 Coins",
    "gold" to "🟡 Gold ball",
    "fire" to "🔥 Fire ball",
    "explosive" to "💥 Explosive ball",
    "green" to "🚦 Green Light"
)

/** Daily check-in for users: one random reward a day. */
@Composable
fun DailyCheckInScreen(onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val me = viewModel.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val config = rememberLive("dailyConfig") { viewModel.daily.observeConfig() }
    val last = rememberLive(me) { viewModel.daily.observeLastDay(me) }
    val catalog = rememberLive("dailyCatalog") { viewModel.gameShop.observeCatalog() }
    val scope = rememberCoroutineScope()
    val adsConfig = rememberLive("adsConfig") { viewModel.ads.observeConfig() }.data
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) {
        var c = context
        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        c as? android.app.Activity
    }
    LaunchedEffect(adsConfig, activity) {
        val a = activity
        if (a != null && adsConfig != null) com.example.ads.AdsManager.start(a, adsConfig)
    }
    var busy by remember { mutableStateOf(false) }
    var won by remember { mutableStateOf<List<DailyWon>?>(null) }
    val today = CloudDailyService.dayKey()
    val done = last.data == today
    val names = fixedRewards.toMap() + (catalog.data?.items.orEmpty().filter { it.custom }.associate { "s_" + it.id to "💎 " + it.title })
    val max = config.data?.max.orEmpty()

    ListPage(title = "Daily Check-in", onBack = onBack) {
        item {
            SectionCard {
                Text("Today's reward", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text("Collect once a day. You get a random amount of each item below, from 1 up to the maximum shown.", style = MaterialTheme.typography.bodySmall)
                if (config.data == null && config.error == null) LoadingBar()
                config.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (config.data != null && max.isEmpty()) Text("There is no reward today.")
                max.entries.sortedBy { it.key }.forEach { (key, top) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(names[key] ?: key, modifier = Modifier.weight(1f))
                        Text("up to $top", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            Button(
                onClick = {
                    busy = true
                    fun collectNow() {
                        scope.launch {
                            viewModel.daily.collect(me)
                                .onSuccess { won = it }
                                .onFailure { viewModel.showMessage(it.message ?: "Could not collect") }
                            busy = false
                        }
                    }
                    val a = activity
                    if (a == null || adsConfig == null || !adsConfig.enabled) collectNow()
                    else com.example.ads.AdsManager.rewarded(a, adsConfig, checkin = true) { watched ->
                        if (watched) collectNow() else {
                            busy = false
                            viewModel.showMessage("Video ad is not available right now. Try again in a moment. ${com.example.ads.AdsManager.lastError}")
                        }
                    }
                },
                enabled = !busy && !done && max.isNotEmpty() && me.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (busy) LoadingSpinner(Modifier.size(20.dp), MaterialTheme.colorScheme.onPrimary)
                else Text(if (done) "Collected today. Come back tomorrow." else "\u25B6 Watch video & collect")
            }
        }
    }
    won?.let { list ->
        AlertDialog(
            onDismissRequest = { won = null },
            confirmButton = { TextButton(onClick = { won = null }) { Text("OK") } },
            title = { Text("You collected") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    list.forEach { Text("${names[it.key] ?: it.key}: ${it.amount}", fontWeight = FontWeight.Bold) }
                }
            }
        )
    }
}

/** Owner panel > Daily Check-in: the most of each item one check-in can give (0 = not given, 10 at most). */
@Composable
fun DailyAdmin() {
    val viewModel = LocalAppViewModel.current
    val live = rememberLive("dailyAdmin") { viewModel.daily.observeConfig() }
    val catalog = rememberLive("dailyAdminCatalog") { viewModel.gameShop.observeCatalog() }
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(false) }
    var values by remember { mutableStateOf(mapOf<String, Long>()) }
    LaunchedEffect(live.data) {
        if (live.data != null && !loaded) { loaded = true; values = live.data?.max.orEmpty() }
    }
    val rows = fixedRewards + catalog.data?.items.orEmpty().filter { it.custom }.map { "s_" + it.id to "💎 " + it.title }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Daily Check-in", style = MaterialTheme.typography.titleLarge)
        Text(
            "Set the most of each item one check-in can give. Every user gets a random amount from 1 up to it. " +
                "0 means the item is not given. At most 10. A user gets one Game Shop item a day, picked at random from those switched on.",
            style = MaterialTheme.typography.bodySmall
        )
        live.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (!loaded) LoadingBar()
        rows.forEach { (key, label) ->
            val v = values[key] ?: 0L
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { values = values + (key to (v - 1).coerceAtLeast(0)) }) { Text("−") }
                    Text("  $v  ", fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { values = values + (key to (v + 1).coerceAtMost(10)) }) { Text("+") }
                }
            }
        }
        Button(
            onClick = {
                scope.launch {
                    viewModel.daily.saveConfig(values)
                        .onSuccess { viewModel.showMessage("Daily check-in saved") }
                        .onFailure { viewModel.showMessage(it.message ?: "Could not save") }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save") }
    }
}

/** Shows a video ad (when ads are on) and then runs [then]; says so when no ad could be shown. */
@Composable
fun rememberAdGate(strict: Boolean = false): (onWatched: () -> Unit, onFailed: () -> Unit) -> Unit {
    val viewModel = LocalAppViewModel.current
    val config = rememberLive("adsConfig") { viewModel.ads.observeConfig() }.data
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) {
        var c = context
        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        c as? android.app.Activity
    }
    LaunchedEffect(config, activity) {
        val a = activity
        if (a != null && config != null) com.example.ads.AdsManager.start(a, config)
    }
    return { watched, failed ->
        val a = activity
        if (a == null || config == null) failed()
        else if (!config.enabled) { if (strict) failed() else watched() }
        else com.example.ads.AdsManager.rewarded(a, config, checkin = true) { ok -> if (ok) watched() else failed() }
    }
}
