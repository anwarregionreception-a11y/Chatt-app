@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.remote.CloudGroupService
import com.example.data.remote.CloudTestAccountService
import com.example.data.remote.TestLogin
import kotlinx.coroutines.launch

/** Owner panel: keep 2 or 3 test IDs, put them into a group and let them write there. */
@Composable
fun TestAccountsAdmin() {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val service = remember { CloudTestAccountService(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var accounts by remember { mutableStateOf(service.list()) }
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val groups = rememberLive("test_accounts_groups") { viewModel.groups.observeGroups() }.data.orEmpty()
    var groupId by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("Hello, this is a test message") }
    var busy by remember { mutableStateOf(false) }
    val status = remember { mutableStateMapOf<String, String>() }
    val group = groups.firstOrNull { it.id == groupId }
    val owner = viewModel.currentUserId.collectAsState().value.orEmpty()

    // Saved here and online; whichever copy has accounts is kept, nothing is removed except by "Remove"
    fun keep(list: List<TestLogin>) {
        accounts = list
        service.save(list)
        if (owner.isNotEmpty()) scope.launch { service.cloudSave(owner, list) }
    }
    LaunchedEffect(owner) {
        if (owner.isEmpty()) return@LaunchedEffect
        service.cloudList(owner).onSuccess { online ->
            val merged = (service.list() + online).distinctBy { it.login }
            if (merged != service.list()) service.save(merged)
            accounts = merged
            if (merged.size != online.size) service.cloudSave(owner, merged)
        }
    }

    fun runAll(label: String, step: suspend (TestLogin) -> Result<String>) {
        if (busy) return
        busy = true
        scope.launch {
            accounts.forEach { status[it.login] = "$label..." }
            for (a in accounts) {
                status[a.login] = step(a).fold({ it }, { "Failed: ${it.message}" })
            }
            busy = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard {
            Text("Test accounts", style = MaterialTheme.typography.titleMedium)
            Text(
                "Save 2 or 3 accounts (User ID or email, and password). They are kept only on this phone. " +
                    "You stay logged in as yourself; the app signs the test accounts in quietly in the background. " +
                    "You can put them into a group and make them write there, to test group features.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        SectionCard {
            OutlinedTextField(login, { login = it.trim() }, label = { Text("User ID or email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                password, { password = it }, label = { Text("Password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    keep(accounts.filter { it.login != login } + TestLogin(login, password))
                    login = ""; password = ""
                },
                enabled = login.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save this account") }
        }
        accounts.forEach { a ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(a.login, style = MaterialTheme.typography.titleSmall)
                        status[a.login]?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                    TextButton(onClick = { keep(accounts.filter { it.login != a.login }) }) { Text("Remove") }
                }
            }
        }
        if (accounts.isNotEmpty()) {
            SectionCard {
                Text("Group", style = MaterialTheme.typography.titleSmall)
                Box {
                    OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(group?.name ?: "Choose a group")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        groups.forEach { g -> DropdownMenuItem(text = { Text(g.name) }, onClick = { groupId = g.id; menu = false }) }
                    }
                }
                Button(
                    onClick = {
                        val g = group ?: return@Button
                        runAll("Joining") { a ->
                            service.act(a) { db, uid, _ ->
                                val groupsApi = CloudGroupService(db)
                                if (g.isPublic) {
                                    groupsApi.join(g.id, uid).getOrThrow()
                                } else {
                                    groupsApi.requestToJoin(g.id, uid).getOrThrow()
                                }
                                uid
                            }.mapCatching { uid ->
                                if (!g.isPublic) viewModel.groups.approve(g.id, uid).getOrThrow()
                                "In the group"
                            }
                        }
                    },
                    enabled = group != null && !busy, modifier = Modifier.fillMaxWidth()
                ) { Text("Put all of them into this group") }
                Button(
                    onClick = {
                        val g = group ?: return@Button
                        runAll("Standing up") { a -> service.standIn(a, g.id) }
                    },
                    enabled = group != null && !busy, modifier = Modifier.fillMaxWidth()
                ) { Text("Stand them on the stage (like logged in)") }
                Text(
                    "They stand in the group like real users, so you can kick them, give stars and so on. " +
                        "They stay while this app is open; if the app is closed they leave after about a minute.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { service.moveAll() }, modifier = Modifier.weight(1f)) { Text("Move them around") }
                    OutlinedButton(
                        onClick = { accounts.forEach { service.stop(it); status[it.login] = "Left the stage" } },
                        modifier = Modifier.weight(1f)
                    ) { Text("Take them off") }
                }
                OutlinedTextField(text, { text = it.take(200) }, label = { Text("Message") }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        val g = group ?: return@Button
                        runAll("Writing") { a ->
                            service.act(a) { db, uid, name ->
                                CloudGroupService(db).sendMessage(g.id, uid, name, text).getOrThrow()
                                "Message sent"
                            }
                        }
                    },
                    enabled = group != null && text.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth()
                ) { Text("Each one writes this message") }
                OutlinedButton(
                    onClick = {
                        runAll("Checking") { a -> service.act(a) { _, _, name -> "Signed in as $name" } }
                    },
                    enabled = !busy, modifier = Modifier.fillMaxWidth()
                ) { Text("Check that the logins work") }
            }
        }
    }
}
