@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.StaffMember
import com.example.data.remote.StaffRole
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color

/** The picture and colour of a staff role's block. */
private fun staffLook(role: StaffRole): Pair<String, Color> = when (role) {
    StaffRole.MODERATOR -> "\uD83D\uDEE1\uFE0F" to Color(0xFF3AA8FF)
    StaffRole.COP -> "\uD83D\uDC6E" to Color(0xFFFF5252)
    StaffRole.MENTOR -> "\uD83C\uDF93" to Color(0xFF22C9A8)
}

/** Staff duties, contact and applications. Only the Owner appoints staff. */
@Composable
fun SupportScreen(onBack: () -> Unit, onOpenChat: (String) -> Unit) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val myRole by viewModel.myRole.collectAsStateWithLifecycle()
    val settings by viewModel.mySettings.collectAsStateWithLifecycle()
    val userId by viewModel.myUserId.collectAsStateWithLifecycle()
    val staff = rememberLive(myUid) { viewModel.community.observeStaff() }
    var selected by remember { mutableStateOf<StaffRole?>(null) }
    var applying by remember { mutableStateOf<StaffRole?>(null) }
    var verifying by remember { mutableStateOf(false) }

    val role = selected
    ListPage(
        title = role?.let { "${it.title}s" } ?: "Support",
        onBack = { if (selected == null) onBack() else selected = null }
    ) {
        myRole?.let { item { Text("You are this app's ${it.title}.", color = MaterialTheme.colorScheme.primary) } }
        if (role == null) {
            if (myUid != com.example.data.local.AppConstants.OWNER_UID) item { SuggestionCard() }
            if (myUid != com.example.data.local.AppConstants.OWNER_UID) item {
                val verified = rememberVerified(myUid.orEmpty())
                SectionCard(accent = Color(0xFF1DA1F2)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VerifiedBadge(24.dp)
                        Text("Verification", style = MaterialTheme.typography.titleLarge)
                    }
                    if (verified) {
                        Text("You are verified.", color = MaterialTheme.colorScheme.primary)
                    } else {
                        Text(
                            "Apply for the Verified badge. The Owner decides, and may ask you for a live video call on WhatsApp.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = { verifying = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Apply for Verification")
                        }
                    }
                }
            }
            item { VipSupportCard() }
            item { OwnerTitlesInfo() }
            item {
                ShopBlocks(
                    StaffRole.entries.map { entry ->
                        val look = staffLook(entry)
                        ShopBlock(
                            entry.title, look.first, null, look.second,
                            note = "Contact or apply", tag = "support_${entry.name.lowercase()}"
                        )
                    }
                ) { index -> selected = StaffRole.entries[index] }
            }
        } else {
            item {
                val look = staffLook(role)
                SectionCard(accent = look.second) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BlockBadge(look.first, look.second)
                        Text(role.title, style = MaterialTheme.typography.titleLarge)
                    }
                    Text(role.duties, style = MaterialTheme.typography.bodyMedium)
                    if (myRole == null) {
                        GlowButton(
                            "Apply to become a ${role.title}", look.second, true, "support_apply"
                        ) { applying = role }
                    }
                }
            }
            val available: List<StaffMember> =
                staff.data.orEmpty().filter { it.role == role && it.uid != myUid }
            if (staff.data == null) liveStatus(staff, "")
            else if (available.isEmpty()) item { Text("No ${role.title} is available yet") }
            items(available, key = { it.uid }) { person ->
                PersonRow(person.name, role.title, onClick = {
                    viewModel.contactStaff(person) { onOpenChat(person.uid) }
                }) {
                    Button(onClick = { viewModel.contactStaff(person) { onOpenChat(person.uid) } }) {
                        Text("Contact")
                    }
                }
            }
        }
    }

    if (verifying) {
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { verifying = false },
            title = { Text("Verification") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Verification", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(500) },
                        label = { Text("Write your message (WhatsApp number, why you need it)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val text = note
                    verifying = false
                    viewModel.runAction("Verification request sent to the Owner") { me ->
                        viewModel.media.requestVerification(me, settings?.name.orEmpty(), userId.orEmpty(), text)
                    }
                }, enabled = note.isNotBlank()) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = { verifying = false }) { Text("Cancel") } }
        )
    }

    applying?.let { wanted ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { applying = null },
            title = { Text("Apply: ${wanted.title}") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(500) },
                    label = { Text("Write about yourself") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                )
            },
            confirmButton = {
                Button(onClick = {
                    val text = note
                    viewModel.runAction("Application sent to the Owner") { me ->
                        viewModel.community.apply(
                            me, settings?.name.orEmpty(), userId.orEmpty(), wanted, text
                        )
                    }
                    applying = null
                }) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = { applying = null }) { Text("Cancel") } }
        )
    }
}
