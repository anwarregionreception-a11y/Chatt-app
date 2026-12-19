package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.PrivacySettings
import com.example.data.remote.PrivateSettings
import com.example.domain.Countries
import com.example.domain.LinkFilter
import com.example.domain.UserNames

/** Settings for every user: Accounts, Security and Privacy. */
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenProfile: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val gcontext = androidx.compose.ui.platform.LocalContext.current
    val settings by viewModel.mySettings.collectAsStateWithLifecycle()
    val privacy by viewModel.myPrivacy.collectAsStateWithLifecycle()
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()

    var dialog by remember { mutableStateOf<String?>(null) }
    val current = settings
    fun saveSettings(s: PrivateSettings) {
        viewModel.runAction("Saved") { me -> viewModel.account.saveSettings(me, s) }
    }

    ListPage(title = "Settings", onBack = onBack) {
        if (current == null) {
            item { LoadingBar() }
            return@ListPage
        }
        fun savePrivacy(p: PrivacySettings) {
            val me = myUid ?: return
            viewModel.runAction("Saved") { viewModel.social.savePrivacy(me, p) }
        }

        item {
            SettingsGroup("Accounts", Galaxy.Blue) {
                SettingRow("👤", "Change User Name", current.name) { dialog = "name" }
                SettingRow("🌍", "Change Country",
                    if (current.country.isBlank()) "Not set" else "${Countries.flag(current.country)} ${Countries.nameOf(current.country)}") { dialog = "country" }
                SettingRow("🆔", "Change User ID", "In My Profile (1 coin)") { onOpenProfile() }
            }
        }
        item {
            SettingsGroup("Security", Galaxy.Gold) {
                SettingRow("📞", "Phone number", current.mobile.ifBlank { "Not set" }) { dialog = "phone" }
                SettingRow("✉️", "Email", current.contactEmail.ifBlank { "Not set" }) { dialog = "email" }
                SettingRow("🔑", "Password", "Change password") { dialog = "password" }
                SettingRow("🔗", "Google", if (viewModel.googleLinked()) "Linked" else "Link your Google account") {
                    if (!viewModel.googleLinked()) viewModel.linkGoogle(gcontext)
                }
                SettingRow("📱", "Login devices", "Phones used with this account") { dialog = "devices" }
                if (com.example.ads.AdsManager.privacyOptionsRequired(gcontext)) {
                    (gcontext as? android.app.Activity)?.let { act ->
                        SettingRow("🛡️", "Ad privacy", "Change your ad choices") { com.example.ads.AdsManager.showPrivacyOptions(act) }
                    }
                }            }
        }
        item {
            SettingsGroup("About", Galaxy.Purple) {
                SettingRow("\uD83D\uDCDC", "Privacy Policy", "") { dialog = "privacy" }
            }
        }
        item {
            val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
            var notifSound by remember { mutableStateOf(com.example.notify.Notifier.soundOn(appContext)) }
            var msgSound by remember { mutableStateOf(com.example.notify.Notifier.messageSoundOn(appContext)) }
            SettingsGroup("Notifications", Galaxy.Gold) {
                SwitchSettingRow("\uD83D\uDD14", "Notification sound", notifSound) {
                    notifSound = it; com.example.notify.Notifier.setSoundOn(appContext, it)
                }
                SwitchSettingRow("\uD83D\uDCAC", "Message sound", msgSound) {
                    msgSound = it; com.example.notify.Notifier.setMessageSoundOn(appContext, it)
                }
            }
        }
        item {
            SettingsGroup("Privacy", Galaxy.Purple) {
                SettingRow("💬", "Receive private messages", label(msgOptions, privacy.msgFrom)) { dialog = "msg" }
                SwitchSettingRow("👁️", "Message seen status", privacy.seen) { savePrivacy(privacy.copy(seen = it)) }
                SwitchSettingRow("\uD83D\uDD52", "Show my last seen", privacy.lastSeenOn) { savePrivacy(privacy.copy(lastSeenOn = it)) }
                SwitchSettingRow("🤝", "Receive friend requests", current.allowRequests) { saveSettings(current.copy(allowRequests = it)) }
                SettingRow("👥", "Who can view my friends", label(friendsOptions, privacy.friendsView)) { dialog = "friends" }
                SettingRow("🎁", "Receive gifts from", label(giftOptions, privacy.giftsFrom)) { dialog = "gifts" }
                SettingRow("📨", "Who can invite me to a group", label(inviteOptions, privacy.invitesFrom)) { dialog = "invite" }
            }
        }
    }

    if (dialog == "privacy") {
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Privacy Policy") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PRIVACY_POLICY.forEach { (title, body) ->
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        Text(body, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close") } }
        )
    }
    when (dialog) {
        "msg" -> ChoiceDialog("Receive private messages", msgOptions, privacy.msgFrom,
            "Friends: only friends. Public and Everyone: anybody in a group can message you privately.", { dialog = null }) {
            dialog = null; myUid?.let { me -> viewModel.runAction("Saved") { viewModel.social.savePrivacy(me, privacy.copy(msgFrom = it)) } }
        }
        "friends" -> ChoiceDialog("Who can view my friends", friendsOptions, privacy.friendsView, null, { dialog = null }) {
            dialog = null; myUid?.let { me -> viewModel.runAction("Saved") { viewModel.social.savePrivacy(me, privacy.copy(friendsView = it)) } }
        }
        "gifts" -> ChoiceDialog("Receive gifts from", giftOptions, privacy.giftsFrom, null, { dialog = null }) {
            dialog = null; myUid?.let { me -> viewModel.runAction("Saved") { viewModel.social.savePrivacy(me, privacy.copy(giftsFrom = it)) } }
        }
        "invite" -> ChoiceDialog("Who can invite me to a group", inviteOptions, privacy.invitesFrom, null, { dialog = null }) {
            dialog = null; myUid?.let { me -> viewModel.runAction("Saved") { viewModel.social.savePrivacy(me, privacy.copy(invitesFrom = it)) } }
        }
        "country" -> CountryPickerDialog(
            noneLabel = "Nobody",
            onPick = { c ->
                dialog = null
                current?.let { s -> viewModel.runAction("Country saved") { me -> viewModel.account.saveSettings(me, s.copy(country = c?.code.orEmpty())) } }
            },
            onDismiss = { dialog = null }
        )
        "name" -> current?.let { s ->
            var newName by remember { mutableStateOf("") }
            val problem = UserNames.problem(newName)
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Change User Name") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { t -> newName = t.filter { UserNames.isAllowed(it) }.take(UserNames.MAX_LENGTH) },
                            label = { Text("Name") }, singleLine = true,
                            isError = newName.isNotEmpty() && problem != null,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(UserNames.HELP, style = MaterialTheme.typography.bodySmall)
                        Text("Free, change it as often as you like.", style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    Button(enabled = problem == null && newName != s.name, onClick = {
                        val n = newName; dialog = null
                        viewModel.runAction("Name changed") { me -> viewModel.account.changeName(me, n) }
                    }) { Text("Change") }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
            )
        }
        "phone" -> current?.let { s ->
            var v by remember { mutableStateOf(s.mobile) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Phone number") },
                text = {
                    OutlinedTextField(
                        value = v, onValueChange = { t -> v = t.filter { it.isDigit() || it == '+' }.take(20) },
                        label = { Text("Mobile number") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                    )
                },
                confirmButton = { Button(onClick = { val n = v; dialog = null; saveSettings(s.copy(mobile = n)) }) { Text("Save") } },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
            )
        }
        "email" -> current?.let { s ->
            var v by remember { mutableStateOf(s.contactEmail) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Email") },
                text = {
                    OutlinedTextField(
                        value = v, onValueChange = { v = it.take(100) },
                        label = { Text("Email") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                },
                confirmButton = { Button(onClick = { val n = v; dialog = null; saveSettings(s.copy(contactEmail = n)) }) { Text("Save") } },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
            )
        }
        "password" -> {
            var old by remember { mutableStateOf("") }
            var new by remember { mutableStateOf("") }
            var confirm by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Change password") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PwField("Current password", old) { old = it }
                        PwField("New password (8+, 1 capital, 1 number)", new) { new = it }
                        PwField("New password again", confirm) { confirm = it }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val a = old; val b = new; val c = confirm; dialog = null
                        viewModel.runAction("Password changed") { viewModel.changePassword(a, b, c) }
                    }) { Text("Update") }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
            )
        }
        "devices" -> {
            val me = myUid.orEmpty()
            val list = rememberLive(me) { viewModel.social.observeDevices(me) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Login devices") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val devices = list.data
                        when {
                            list.error != null -> Text(list.error)
                            devices == null -> LoadingBar()
                            devices.isEmpty() -> Text("No devices recorded yet.")
                            else -> devices.forEach { d ->
                                Column {
                                    Text(d.model.ifBlank { "Unknown phone" }, fontWeight = FontWeight.Bold)
                                    Text("${d.os} • last used ${formatDateTime(d.lastAt)}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        Text(
                            "If you see a phone that is not yours, change your password.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                },
                confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close") } }
            )
        }
    }
}

private val msgOptions = listOf("friends" to "Friends", "public" to "Public", "everyone" to "Everyone")
private val friendsOptions = listOf("friends" to "Friends", "public" to "Public", "me" to "Only me")
private val giftOptions = listOf("friends" to "Friends", "none" to "No one", "everyone" to "Everyone")
private val inviteOptions = listOf("friends" to "Friends", "everyone" to "Everyone", "none" to "No one")

private fun label(options: List<Pair<String, String>>, key: String) = options.firstOrNull { it.first == key }?.second ?: key

@Composable
private fun SettingsGroup(title: String, accent: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().glassBackground(accent, 0.25f, 22.dp).padding(vertical = 6.dp)
    ) {
        Text(title, color = accent, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        content()
    }
}

@Composable
private fun SettingRow(icon: String, title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(icon, fontSize = 22.sp)
        Column(Modifier.weight(1f)) {
            Text(title, color = Galaxy.Text, fontWeight = FontWeight.Medium, fontSize = 15.sp)
            Text(value, color = Galaxy.Muted, fontSize = 12.sp, maxLines = 1)
        }
        Text("›", color = Galaxy.Muted, fontSize = 22.sp)
    }
}

@Composable
private fun SwitchSettingRow(icon: String, title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(icon, fontSize = 22.sp)
        Text(title, color = Galaxy.Text, fontWeight = FontWeight.Medium, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ChoiceDialog(
    title: String, options: List<Pair<String, String>>, current: String, note: String?,
    onDismiss: () -> Unit, onPick: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (key, text) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(key) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = key == current, onClick = { onPick(key) })
                        Text(text)
                    }
                }
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PwField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(), singleLine = true
    )
}
