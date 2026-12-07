package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.AppConfig
import com.example.data.remote.GameSwitch
import com.example.data.remote.buildNumberOf

/** Owner panel > App Control: maintenance, forced update, banner, game switches and texts. */
@Composable
fun AppControlAdmin() {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val live = rememberLive("appConfigAdmin") { viewModel.appConfig.observe() }
    val saved = live.data ?: AppConfig()
    val myBuild = remember {
        buildNumberOf(runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull())
    }
    var loaded by remember { mutableStateOf(false) }
    var maintenance by remember { mutableStateOf(false) }
    var maintenanceText by remember { mutableStateOf("") }
    var minBuild by remember { mutableStateOf("0") }
    var updateText by remember { mutableStateOf("") }
    var updateUrl by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf("") }
    var closed by remember { mutableStateOf(setOf<String>()) }
    var notice by remember { mutableStateOf("") }
    var welcome by remember { mutableStateOf("") }
    var newcomer by remember { mutableStateOf("30") }
    var avatarPct by remember { mutableStateOf(100f) }
    var heightPct by remember { mutableStateOf(100f) }
    var widthPct by remember { mutableStateOf(100f) }
    var costumePct by remember { mutableStateOf(100f) }
    var crownWPct by remember { mutableStateOf(100f) }
    var crownHPct by remember { mutableStateOf(100f) }
    LaunchedEffect(live.data) {
        if (live.data != null && !loaded) {
            loaded = true
            maintenance = saved.maintenance; maintenanceText = saved.maintenanceText
            minBuild = saved.minBuild.toString(); updateText = saved.updateText; updateUrl = saved.updateUrl
            banner = saved.banner; closed = saved.closedGames; notice = saved.gameNotice
            welcome = saved.cannonWelcome; newcomer = saved.newcomerSeconds.toString()
            avatarPct = saved.avatarPercent.toFloat(); heightPct = saved.stageHeightPercent.toFloat(); widthPct = saved.stageWidthPercent.toFloat()
            costumePct = saved.costumePercent.toFloat(); crownWPct = saved.crownWidthPercent.toFloat(); crownHPct = saved.crownHeightPercent.toFloat()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("App Control", style = MaterialTheme.typography.titleLarge)
        Text(
            "Changes reach every phone within seconds, no new APK needed. Press Save at the bottom. " +
                "The Owner is never blocked by maintenance or an update.",
            style = MaterialTheme.typography.bodySmall
        )
        live.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        SectionCard {
            Text("Maintenance", fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Close the app for everybody", modifier = Modifier.weight(1f))
                Switch(maintenance, { maintenance = it })
            }
            OutlinedTextField(
                maintenanceText, { maintenanceText = it.take(300) }, label = { Text("Message people see") },
                modifier = Modifier.fillMaxWidth(), minLines = 2
            )
        }
        SectionCard {
            Text("Force update", fontWeight = FontWeight.Bold)
            Text(
                "This APK is build $myBuild. People on a lower build must update. 0 means nobody is forced.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                minBuild, { minBuild = it.filter { c -> c.isDigit() }.take(8) }, label = { Text("Lowest allowed build") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                updateText, { updateText = it.take(300) }, label = { Text("Message (optional)") },
                modifier = Modifier.fillMaxWidth(), minLines = 2
            )
            OutlinedTextField(
                updateUrl, { updateUrl = it.take(300) }, label = { Text("Download link (optional)") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
        }
        SectionCard {
            Text("Banner", fontWeight = FontWeight.Bold)
            Text("A line shown at the top of the app for everybody. Leave empty for none.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                banner, { banner = it.take(200) }, label = { Text("Banner text") },
                modifier = Modifier.fillMaxWidth(), minLines = 2
            )
        }
        SectionCard {
            Text("Games", fontWeight = FontWeight.Bold)
            Text("Switch a game off to close it for everybody.", style = MaterialTheme.typography.bodySmall)
            GameSwitch.GAMES.forEach { (key, title) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, modifier = Modifier.weight(1f))
                    Text(if (key in closed) "Closed" else "Open", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(8.dp))
                    Switch(key !in closed, { open -> closed = if (open) closed - key else closed + key })
                }
            }
            OutlinedTextField(
                notice, { notice = it.take(200) }, label = { Text("Message when a game is closed") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
        }
        SectionCard {
            Text("Cannon", fontWeight = FontWeight.Bold)
            OutlinedTextField(
                newcomer, { newcomer = it.filter { c -> c.isDigit() }.take(3) },
                label = { Text("Red light for a new player (seconds)") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                welcome, { welcome = it.take(500) }, label = { Text("Welcome message (empty = default)") },
                modifier = Modifier.fillMaxWidth(), minLines = 3
            )
        }
        SectionCard {
            Text("Avatar and stage size", fontWeight = FontWeight.Bold)
            Text(
                "Changes how big the avatars and the stage look in every group. The costume is the same picture, " +
                    "so it grows and shrinks with the avatar. 100 is the normal size.",
                style = MaterialTheme.typography.bodySmall
            )
            Text("Avatar size: ${avatarPct.toInt()}%")
            Slider(avatarPct, { avatarPct = it }, valueRange = 50f..250f)
            Text("Stage height: ${heightPct.toInt()}%")
            Slider(heightPct, { heightPct = it }, valueRange = 50f..200f)
            Text("Stage width: ${widthPct.toInt()}%")
            Slider(widthPct, { widthPct = it }, valueRange = 50f..100f)
            Text("Costume size: ${costumePct.toInt()}%")
            Slider(costumePct, { costumePct = it }, valueRange = 50f..200f)
            Text("Crown width: ${crownWPct.toInt()}%")
            Slider(crownWPct, { crownWPct = it }, valueRange = 30f..300f)
            Text("Crown height: ${crownHPct.toInt()}%")
            Slider(crownHPct, { crownHPct = it }, valueRange = 30f..300f)
            OutlinedButton(onClick = { avatarPct = 100f; heightPct = 100f; widthPct = 100f; costumePct = 100f; crownWPct = 100f; crownHPct = 100f }, modifier = Modifier.fillMaxWidth()) {
                Text("Back to normal size")
            }
        }
        OutlinedButton(
            onClick = { viewModel.runAction("Registered users counted") { viewModel.account.recountUsers() } },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Recount registered users (login screen)") }
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                viewModel.runAction("App Control saved") {
                    viewModel.appConfig.save(
                        AppConfig(
                            maintenance, maintenanceText, minBuild.toLongOrNull() ?: 0L, updateText, updateUrl,
                            banner, closed, notice, welcome, newcomer.toLongOrNull() ?: 30L,
                            avatarPct.toLong(), heightPct.toLong(), widthPct.toLong(),
                            costumePct.toLong(), crownWPct.toLong(), crownHPct.toLong()
                        )
                    )
                }
            }
        ) { Text("Save") }
    }
}
