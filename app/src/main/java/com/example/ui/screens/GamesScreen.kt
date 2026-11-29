package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** All games of the app. New games are added here as further cards. */
@Composable
fun GamesScreen(onBack: () -> Unit, onOpenSpin: () -> Unit) {
    ListPage(title = "Games", onBack = onBack) {
        item {
            SectionCard {
                Text("Spin Game", style = MaterialTheme.typography.titleLarge)
                Text("One spin every 24 hours", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onOpenSpin, modifier = Modifier.fillMaxWidth()) { Text("Play") }
            }
        }
    }
}
