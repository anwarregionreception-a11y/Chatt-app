package com.example.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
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
    onOpenVaults: () -> Unit,
    onOpenCannon: () -> Unit,
    onOpenGameShop: () -> Unit,
    onOpenDaily: () -> Unit,
    onOpenTtt: () -> Unit,
    onOpenClaw: () -> Unit,
    onOpenHoop: () -> Unit,
    onOpenLudo: () -> Unit = {},
    closed: Set<String> = emptySet()
) {
    ListPage(title = "Games", onBack = onBack) {
        item {
            ShopBlocks(
                listOf(
                    ShopBlock(
                        "Spin Game", "\uD83C\uDFA1", null, Color(0xFF3AA8FF),
                        note = if ("spin" in closed) "Closed for now" else "1 free spin daily", tag = "game_spin"
                    ),
                    ShopBlock(
                        "Crazy Knife", "\uD83D\uDD2A", null, Color(0xFFFF5252),
                        note = if ("knife" in closed) "Closed for now" else "Win coins", tag = "game_knife"
                    ),
                    ShopBlock(
                        "Lottery", "", null, Color(0xFFFFC94A),
                        note = if ("lottery" in closed) "Closed for now" else "Win up to 500", tag = "game_lottery", art = { LotteryIcon() }
                    ),
                    ShopBlock(
                        "Aqua Vault", "", null, Color(0xFF00BCD4),
                        note = if ("vaults" in closed) "Closed for now" else "Open vaults, win gifts", tag = "game_vaults",
                        art = { VaultPicture(null, androidx.compose.ui.Modifier.fillMaxSize()) }
                    ),
                    ShopBlock(
                        "Cannon", "\uD83D\uDCA3", null, Color(0xFFB07CFF),
                        note = if ("cannon" in closed) "Closed for now" else "Win gifts", tag = "game_cannon"
                    ),
                    ShopBlock(
                        "Game Shop", "\uD83D\uDED2", null, Color(0xFFFFB300),
                        note = if ("shop" in closed) "Closed for now" else "Balls, Green Light, keys", tag = "game_shop"
                    ),
                    ShopBlock(
                        "Daily Check-in", "\uD83D\uDCC5", null, Color(0xFF66BB6A),
                        note = if ("daily" in closed) "Closed for now" else "Free reward every day", tag = "game_daily"
                    ),
                    ShopBlock(
                        "Tic-Tac-Toe", "\u274C", null, Color(0xFF42A5F5),
                        note = if ("ttt" in closed) "Closed for now" else "Play for fun or coins", tag = "game_ttt"
                    ),
                    ShopBlock(
                        "Claw Machine", "\uD83E\uDDF8", null, Color(0xFFEC407A),
                        note = if ("claw" in closed) "Closed for now" else "Grab a gift", tag = "game_claw"
                    ),
                    ShopBlock(
                        "Basketball", "\uD83C\uDFC0", null, Color(0xFFFF7043),
                        note = if ("hoop" in closed) "Closed for now" else "Shoot and win", tag = "game_hoop"
                    ),
                    ShopBlock(
                        "Ludo", "\uD83C\uDFB2", null, Color(0xFF7C4DFF),
                        note = if ("ludo" in closed) "Closed for now" else "Friends, robots or coins", tag = "game_ludo"
                    )
                )
            ) { index ->
                when (index) {
                    0 -> onOpenSpin()
                    1 -> onOpenKnife()
                    2 -> onOpenLottery()
                    3 -> onOpenVaults()
                    4 -> onOpenCannon()
                    5 -> onOpenGameShop()
                    6 -> onOpenDaily()
                    7 -> onOpenTtt()
                    8 -> onOpenClaw()
                    9 -> onOpenHoop()
                    else -> onOpenLudo()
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
