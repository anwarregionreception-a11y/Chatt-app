package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.AdsConfig

/** Owner panel: publish the ad codes of AdMob and Unity, and the task ads. */
@Composable
fun AdsAdmin() {
    val viewModel = LocalAppViewModel.current
    val live = rememberLive("adsConfigAdmin") { viewModel.ads.observeConfig() }
    val tasks = rememberLive("adTasksAdmin") { viewModel.ads.observeTasks() }
    var loaded by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(true) }
    var network by remember { mutableStateOf("admob") }
    var test by remember { mutableStateOf(true) }
    var aInter by remember { mutableStateOf("") }
    var aReward by remember { mutableStateOf("") }
    var aBanner by remember { mutableStateOf("") }
    var uGame by remember { mutableStateOf("") }
    var uInter by remember { mutableStateOf("") }
    var uReward by remember { mutableStateOf("") }
    var aCheck by remember { mutableStateOf("") }
    var uCheck by remember { mutableStateOf("") }
    LaunchedEffect(live.data) {
        val c = live.data
        if (c != null && !loaded) {
            loaded = true
            enabled = c.enabled; network = c.network; test = c.testMode
            aInter = c.admobInterstitial; aReward = c.admobRewarded; aBanner = c.admobBanner
            uGame = c.unityGameId; uInter = c.unityInterstitial; uReward = c.unityRewarded
            aCheck = c.admobCheckin; uCheck = c.unityCheckin
        }
    }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Ads", style = MaterialTheme.typography.titleLarge)
        Text(
            "Ads show only in the Ads section: a full screen ad when it opens, a banner, and video ads " +
                "(3 videos = 1 coin). While Test mode is on, Google's and Unity's test ads are used.",
            style = MaterialTheme.typography.bodySmall
        )
        SwitchRow(if (enabled) "Ads are ON" else "Ads are OFF", enabled) { enabled = it }
        SwitchRow(if (test) "Test mode ON (test ads)" else "Test mode OFF (real ads)", test) { test = it }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("admob" to "AdMob", "unity" to "Unity", "both" to "Both").forEach { (key, label) ->
                FilterChip(selected = network == key, onClick = { network = key }, label = { Text(label) })
            }
        }
        Text("AdMob ad unit ids (ca-app-pub-.../...)", style = MaterialTheme.typography.labelLarge)
        AdField("Interstitial", aInter) { aInter = it }
        AdField("Rewarded video", aReward) { aReward = it }
        AdField("Banner", aBanner) { aBanner = it }
        AdField("Daily Check-in / Premium wheel video", aCheck) { aCheck = it }
        Text("Unity Ads", style = MaterialTheme.typography.labelLarge)
        AdField("Game ID", uGame) { uGame = it }
        AdField("Interstitial placement", uInter) { uInter = it }
        AdField("Rewarded placement", uReward) { uReward = it }
        AdField("Check-in / Premium wheel placement", uCheck) { uCheck = it }
        Text(
            "The AdMob App ID of the app itself is set when the APK is built. Until you send it, " +
                "Google's test App ID is used.",
            style = MaterialTheme.typography.bodySmall
        )
        Button(
            onClick = {
                viewModel.runAction("Ads saved") {
                    viewModel.ads.saveConfig(AdsConfig(enabled, network, test, aInter, aReward, aBanner, uGame, uInter, uReward, aCheck, uCheck))
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save ads") }

        ReferralAdmin()
        Text("Task ads (1 coin each)", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(title, { title = it.take(60) }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(description, { description = it.take(200) }, label = { Text("What to do") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(url, { url = it.take(300) }, label = { Text("Link (https://...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = {
                val a = title; val b = description; val c = url
                viewModel.runAction("Task added") {
                    viewModel.ads.saveTask(null, a, b, c, true).onSuccess { title = ""; description = ""; url = "" }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Add task") }
        tasks.data.orEmpty().forEach { task ->
            SectionCard {
                Text(task.title, style = MaterialTheme.typography.titleSmall)
                Text(task.url, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        viewModel.runAction(if (task.enabled) "Task hidden" else "Task shown") {
                            viewModel.ads.saveTask(task.id, task.title, task.description, task.url, !task.enabled)
                        }
                    }) { Text(if (task.enabled) "Hide" else "Show") }
                    OutlinedButton(onClick = {
                        viewModel.runAction("Task removed") { viewModel.ads.deleteTask(task.id) }
                    }) { Text("Remove") }
                }
            }
        }
    }
}

@Composable
private fun AdField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = { onChange(it.trim()) }, label = { Text(label) },
        singleLine = true, modifier = Modifier.fillMaxWidth()
    )
}

/** Owner panel: who invited many accounts. Unlimited accounts are allowed, cheating is not: ban here. */
@Composable
fun ReferralAdmin() {
    val viewModel = LocalAppViewModel.current
    var refresh by remember { mutableIntStateOf(0) }
    val counts = rememberLoad("referralCounts", refresh) { viewModel.ads.loadReferralCounts() }.data.orEmpty()
    val me by viewModel.currentUser.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Referrals (1 coin each)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Anyone can invite any number of people. If somebody makes fake accounts to collect coins, " +
                "ban them here.",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedButton(onClick = { refresh++ }) { Text("Refresh") }
        if (counts.isEmpty()) Text("No referrals yet", style = MaterialTheme.typography.bodySmall)
        counts.forEach { (uid, count) ->
            val shown by produceState(uid, uid) { value = viewModel.account.userIdOf(uid).ifBlank { uid } }
            SectionCard {
                Text("$shown: $count accounts", style = MaterialTheme.typography.titleSmall)
                OutlinedButton(onClick = {
                    viewModel.runAction("$shown is banned for 30 days") {
                        viewModel.admin.ban(uid, me?.id.orEmpty(), 720L)
                    }
                }) { Text("Ban 30 days (cheating)") }
            }
        }
    }
}
