package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** All games of the app. New games are added here as further cards. */
@Composable
fun GamesScreen(onBack: () -> Unit, onOpenSpin: () -> Unit, onOpenKnife: () -> Unit) {
    ListPage(title = "Games", onBack = onBack) {
        item {
            SectionCard {
                Text("Spin Game", style = MaterialTheme.typography.titleLarge)
                Text("Har 24 ghante mein ek spin", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onOpenSpin, modifier = Modifier.fillMaxWidth()) { Text("Khelein") }
            }
        }
        item {
            SectionCard {
                Text("Crazy Knife", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Ghoomte hue Tire boss par chaqu maarein. Kisi doosre chaqu se na takrayen aur seb kaat kar score badhayen.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(onClick = onOpenKnife, modifier = Modifier.fillMaxWidth()) { Text("Khelein") }
            }
        }
    }
}
