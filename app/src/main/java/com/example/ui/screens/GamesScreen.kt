package com.example.ui.screens

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** All games of the app, one block each. New games are added here as further blocks. */
@Composable
fun GamesScreen(
    onBack: () -> Unit,
    onOpenSpin: () -> Unit,
    onOpenKnife: () -> Unit,
    onOpenLottery: () -> Unit,
    onOpenCannon: () -> Unit
) {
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
                    ),
                    ShopBlock(
                        "Lottery", "", null, Color(0xFFFFC94A),
                        note = "Win up to 500", tag = "game_lottery", art = { LotteryIcon() }
                    ),
                    ShopBlock(
                        "Cannon", "\uD83D\uDCA3", null, Color(0xFFB07CFF),
                        note = "Win gifts", tag = "game_cannon"
                    )
                )
            ) { index ->
                when (index) {
                    0 -> onOpenSpin()
                    1 -> onOpenKnife()
                    2 -> onOpenLottery()
                    else -> onOpenCannon()
                }
            }
        }
        item {
            Text(
                "Crazy Knife: one token per game. Pass levels and collect coins before your knife hits another.\n" +
                    "Lottery: choose Left or Right line by line and take your coins before a wrong choice.\n" +
                    "Cannon: buy cannon balls, aim at the barrels and win what they hold.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
