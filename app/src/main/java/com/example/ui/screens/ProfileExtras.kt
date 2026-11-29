@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.remote.ProfileText

private val GenderChoices = listOf("" to "Chhupa", "male" to "Male", "female" to "Female", "other" to "Other")

/** Bio, gender and small gift pictures shown in a person's Info. Their own Info has an edit button. */
@Composable
fun ProfileExtras(uid: String, isSelf: Boolean) {
    val viewModel = LocalAppViewModel.current
    val text = rememberLive(uid) { viewModel.wardrobe.observeProfileText(uid) }.data ?: ProfileText()
    val gifts = rememberLive(uid) { viewModel.wardrobe.observeOwnedGifts(uid) }.data.orEmpty()
    val pictures = rememberLive("gift_catalogue") { viewModel.wardrobe.observeGiftCatalogue() }
        .data.orEmpty().associate { it.id to it.image }
    var editing by remember { mutableStateOf(false) }

    val genderLabel = GenderChoices.firstOrNull { it.first == text.gender }?.second ?: "Chhupa"
    Text("Gender: $genderLabel")
    Text("Bio: " + text.bio.ifBlank { "-" })
    if (gifts.isNotEmpty()) {
        Text("Gifts (${gifts.size})", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            gifts.take(30).forEach { gift -> FitImage(pictures[gift.giftId], Modifier.size(28.dp)) }
        }
    }
    if (isSelf) {
        OutlinedButton(onClick = { editing = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Bio / Gender badlein")
        }
    }

    if (editing) {
        var bio by remember { mutableStateOf(text.bio) }
        var gender by remember { mutableStateOf(text.gender) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Bio aur Gender") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it.take(150) },
                        label = { Text("Bio (150 huroof tak)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GenderChoices.forEach { (key, label) ->
                            FilterChip(selected = gender == key, onClick = { gender = key }, label = { Text(label) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val newBio = bio
                    val newGender = gender
                    editing = false
                    viewModel.runAction("Info save ho gayi") {
                        viewModel.wardrobe.saveProfileText(uid, newBio, newGender)
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } }
        )
    }
}
