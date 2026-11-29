package com.example.ui.screens

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** All games of the app, one block each. New games are added here as further blocks. */
@Composable
fun GamesScreen(onBack: () -> Unit, onOpenSpin: () -> Unit, onOpenKnife: () -> Unit) {
    ListPage(title = "Games", onBack = onBack) {
        item {
            ShopBlocks(
                listOf(
                    ShopBlock(
                        "Spin Game", "\uD83C\uDFA1", null, Color(0xFF3AA8FF),
                        note = "1 spin in 24 hours", tag = "game_spin"
                    ),
                    ShopBlock(
                        "Crazy Knife", "\uD83D\uDD2A", null, Color(0xFFFF5252),
                        note = "20 levels", tag = "game_knife"
                    )
                )
            ) { index -> if (index == 0) onOpenSpin() else onOpenKnife() }
        }
        item {
            Text(
                "Crazy Knife: tap to throw. Throw all knives without hitting another one to pass the level. " +
                    "Slice apples to raise your score. Every 5th level is a boss.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
