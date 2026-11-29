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
                        note = "1 free spin daily", tag = "game_spin"
                    ),
                    ShopBlock(
                        "Crazy Knife", "\uD83D\uDD2A", null, Color(0xFFFF5252),
                        note = "Win coins", tag = "game_knife"
                    )
                )
            ) { index -> if (index == 0) onOpenSpin() else onOpenKnife() }
        }
        item {
            Text(
                "Crazy Knife: one token per game. Pass levels and collect coins before your knife hits another.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
