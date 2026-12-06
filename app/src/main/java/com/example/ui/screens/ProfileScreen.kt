@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import com.example.domain.UserNames
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.UserEntity
import com.example.data.remote.PrivateSettings
import com.example.domain.AuthorityEngine
import com.example.domain.Countries
import com.example.domain.LinkFilter
import com.example.ui.components.UserAvatar

/** The user's own profile: User ID, country, contact details and privacy. */
@Composable
fun ProfileScreen(currentUser: UserEntity, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val settings by viewModel.mySettings.collectAsStateWithLifecycle()
    val userId by viewModel.myUserId.collectAsStateWithLifecycle()
    var showPasswordDialog by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.runAction("Photo saved") { me ->
                viewModel.repository.setProfilePhoto(me, uri.toString())
                Result.success(Unit)
            }
        }
    }

    ListPage(title = "My Profile", onBack = onBack) {
        val current = settings
        val currentId = userId
        if (current == null || currentId == null) {
            item { LoadingBar() }
            item { Text("Loading profile. Check your internet.") }
        } else {
            item {
                SectionCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        UserAvatar(current.name, currentUser.profileImageUri, size = 60.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${current.name} ${Countries.flag(current.country)}",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                "Level ${AuthorityEngine.getLevel(currentUser.authorityCoins)} • " +
                                    "Authority ${currentUser.authorityCoins}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    TextButton(onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }) { Text("Change photo (this phone only)") }
                }
            }
            item { UserIdSection(currentId) }
            item {
                SettingsSection(current) { changed ->
                    viewModel.runAction("Profile saved") { me ->
                        viewModel.account.saveSettings(me, changed)
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = { showPasswordDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Change password") }
            }
        }
    }

    if (showPasswordDialog) {
        var old by remember { mutableStateOf("") }
        var new by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text("Change password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PasswordField("Current password", old) { old = it }
                    PasswordField("New password (8+, 1 capital, 1 number)", new) { new = it }
                    PasswordField("New password again", confirm) { confirm = it }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val a = old
                    val b = new
                    val c = confirm
                    viewModel.runAction("Password changed") { viewModel.changePassword(a, b, c) }
                    showPasswordDialog = false
                }) { Text("Update") }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PasswordField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        singleLine = true
    )
}

@Composable
private fun UserIdSection(userId: String) {
    val viewModel = LocalAppViewModel.current
    SectionCard {
        if (userId.isBlank()) {
            var chosen by remember { mutableStateOf("") }
            var free by remember { mutableStateOf(false) }
            var allowLogin by remember { mutableStateOf(false) }
            val loginEmail = viewModel.realLoginEmail()
            Text("Create your User ID", style = MaterialTheme.typography.titleMedium)
            Text(
                "Once created, the User ID cannot be changed.",
                style = MaterialTheme.typography.bodySmall
            )
            UserIdField(value = chosen, onValueChange = { chosen = it }) { free = it }
            if (loginEmail.isNotBlank()) {
                SwitchRow("Login with User ID", allowLogin) { allowLogin = it }
                IdLoginNote()
            }
            Button(
                onClick = {
                    val id = chosen
                    val email = if (allowLogin && loginEmail.isNotBlank()) loginEmail else null
                    viewModel.runAction("User ID created") { me ->
                        viewModel.account.claimUserId(me, id, email)
                    }
                },
                enabled = free,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Keep this User ID") }
        } else {
            Text("Username (User ID): $userId", style = MaterialTheme.typography.titleMedium)
            var changingId by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { changingId = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Username badlein (1 coin)")
            }
            if (changingId) {
                var newId by remember { mutableStateOf("") }
                val idProblem = com.example.domain.UserIds.changeProblem(newId)
                AlertDialog(
                    onDismissRequest = { changingId = false },
                    title = { Text("Naya Username") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newId,
                                onValueChange = { text ->
                                    newId = text.filter { it.code < 128 && (it.isLetterOrDigit() || it in "`{}[]=-_.") }.take(20)
                                },
                                label = { Text("Username") },
                                isError = newId.isNotEmpty() && idProblem != null,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "English capital/small letters, digits aur ` { } [ ] = - _ . (3 se 20). Example: =-Fighter-=",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text("Username badalne ki qeemat: 1 coin.", style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                val chosen = newId
                                changingId = false
                                viewModel.runAction("Username badal gaya") { me -> viewModel.account.changeUserId(me, chosen) }
                            },
                            enabled = idProblem == null && newId != userId
                        ) { Text("1 coin se badlein") }
                    },
                    dismissButton = { TextButton(onClick = { changingId = false }) { Text("Cancel") } }
                )
            }
            val loginEmail = viewModel.realLoginEmail()
            if (loginEmail.isBlank()) {
                Text(
                    "You log in with User ID and password. A forgotten password cannot be reset.",
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                val record = rememberLive(userId.lowercase()) { viewModel.account.observeUserIdRecord(userId.lowercase()) }.data
                SwitchRow("Login with User ID", record?.loginEmail != null) { on ->
                    viewModel.runAction(if (on) "User ID login on" else "User ID login off") { me ->
                        viewModel.account.setLoginEmail(me, userId.lowercase(), if (on) loginEmail else null)
                    }
                }
                IdLoginNote()
            }
        }
    }
}

@Composable
private fun IdLoginNote() {
    Text(
        "If on, you can log in with User ID and password from any phone. But someone who knows " +
            "your User ID could find your login email by technical means.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SettingsSection(settings: PrivateSettings, onSave: (PrivateSettings) -> Unit) {
    var draft by remember(settings) { mutableStateOf(settings) }
    var pickCountry by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val viewModel = LocalAppViewModel.current

    SectionCard {
        Text("My information", style = MaterialTheme.typography.titleMedium)
        Text("Name: ${settings.name}", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { renaming = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Info name badlein (free)")
        }
        OutlinedTextField(
            value = draft.bio,
            onValueChange = { draft = draft.copy(bio = it.take(150)) },
            label = { Text("Bio (about you)") },
            isError = LinkFilter.containsLink(draft.bio),
            supportingText = {
                Text(
                    if (LinkFilter.containsLink(draft.bio)) "Links are not allowed in the bio"
                    else "${draft.bio.length}/150"
                )
            },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Gender", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("male" to "Male", "female" to "Female", "" to "Prefer not to say").forEach { (key, label) ->
                FilterChip(
                    selected = draft.gender == key,
                    onClick = { draft = draft.copy(gender = key) },
                    label = { Text(label) }
                )
            }
        }
        OutlinedButton(onClick = { pickCountry = true }, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (draft.country.isBlank()) "Choose country"
                else "${Countries.flag(draft.country)} ${Countries.nameOf(draft.country)}"
            )
        }
        OutlinedTextField(
            value = draft.mobile,
            onValueChange = { text ->
                draft = draft.copy(mobile = text.filter { it.isDigit() || it == '+' }.take(20))
            },
            label = { Text("Mobile number") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        SwitchRow("Show mobile on profile", draft.showMobile) { draft = draft.copy(showMobile = it) }
        OutlinedTextField(
            value = draft.contactEmail,
            onValueChange = { draft = draft.copy(contactEmail = it.take(100)) },
            label = { Text("Profile email") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        SwitchRow("Show email on profile", draft.showEmail) { draft = draft.copy(showEmail = it) }
        SwitchRow("Show coins on profile", draft.showCoins) { draft = draft.copy(showCoins = it) }
        SwitchRow("Allow friend requests", draft.allowRequests) {
            draft = draft.copy(allowRequests = it)
        }
        Button(
            onClick = { onSave(draft.copy(name = settings.name)) },
            enabled = draft.name.isNotBlank() && draft != settings && !LinkFilter.containsLink(draft.bio),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save") }
    }

    if (pickCountry) {
        CountryPickerDialog(
            noneLabel = "Nobody",
            onPick = {
                draft = draft.copy(country = it?.code.orEmpty())
                pickCountry = false
            },
            onDismiss = { pickCountry = false }
        )
    }

    if (renaming) {
        var newName by remember { mutableStateOf("") }
        val problem = UserNames.problem(newName)
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Naya info name") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { text ->
                            newName = text.filter { UserNames.isAllowed(it) }.take(UserNames.MAX_LENGTH)
                        },
                        label = { Text("Naam") },
                        isError = newName.isNotEmpty() && problem != null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(UserNames.HELP, style = MaterialTheme.typography.bodySmall)
                    Text("Info name free hai, jitni baar marzi badlein.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val chosen = newName
                        renaming = false
                        viewModel.runAction("Naam badal gaya") { me -> viewModel.account.changeName(me, chosen) }
                    },
                    enabled = problem == null && newName != settings.name
                ) { Text("Badlein") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
