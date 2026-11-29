package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** In Support: a user writes a suggestion that goes to the Owner. */
@Composable
fun SuggestionCard() {
    val viewModel = LocalAppViewModel.current
    var writing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }

    SectionCard {
        Text("Suggestions", style = MaterialTheme.typography.titleLarge)
        Text("Apna mashwara seedha Owner ko bhejein.", style = MaterialTheme.typography.bodyMedium)
        Button(onClick = { writing = true }, modifier = Modifier.fillMaxWidth()) { Text("Suggestion bhejein") }
    }

    if (writing) {
        AlertDialog(
            onDismissRequest = { writing = false },
            title = { Text("Suggestion") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(1000) },
                    label = { Text("Apna mashwara likhein") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val message = text
                        writing = false
                        viewModel.runAction("Suggestion Owner ko bhej di gayi") { me ->
                            viewModel.community.sendSuggestion(me, message).onSuccess { text = "" }
                        }
                    },
                    enabled = text.isNotBlank()
                ) { Text("Bhejein") }
            },
            dismissButton = { TextButton(onClick = { writing = false }) { Text("Cancel") } }
        )
    }
}

/** The Owner's Suggestions Box. */
@Composable
fun SuggestionsScreen(onBack: () -> Unit, onOpenProfile: (String, String) -> Unit) {
    val viewModel = LocalAppViewModel.current
    val suggestions = rememberLive("suggestions") { viewModel.community.observeSuggestions() }

    ListPage(title = "Suggestions Box", onBack = onBack) {
        liveStatus(suggestions, "Abhi koi suggestion nahi")
        items(suggestions.data.orEmpty(), key = { it.id }) { suggestion ->
            SectionCard {
                TextButton(
                    onClick = { onOpenProfile(suggestion.uid, suggestion.name) },
                    contentPadding = PaddingValues(0.dp)
                ) { Text(suggestion.name, style = MaterialTheme.typography.titleSmall) }
                Text(suggestion.text)
                Text(formatDateTime(suggestion.at), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    viewModel.runAction("Suggestion delete ho gayi") {
                        viewModel.community.deleteSuggestion(suggestion.id)
                    }
                }) { Text("Delete") }
            }
        }
    }
}
