package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.remote.KnifeState
import com.example.domain.KnifeRules
import com.example.domain.formatCoins

/** Crazy Knife before a game: tokens, coins, the buttons and what each level pays. */
@Composable
fun KnifeLobby(
    state: KnifeState,
    coins: String,
    busy: Boolean,
    message: String?,
    onBuy: () -> Unit,
    adLabel: String? = null,
    onAdToken: () -> Unit = {},
    onPlay: () -> Unit,
    onContinue: () -> Unit,
    onCollect: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBlock("🎟️", "${state.tokens}", "Your tokens", Color(0xFFFF5252), Modifier.weight(1f))
                StatBlock("💰", coins, "Your coins", Color(0xFFFFB300), Modifier.weight(1f))
            }
        }
        message?.let { item { Text(it, color = MaterialTheme.colorScheme.secondary) } }
        if (state.active) {
            item {
                GlowCard(Color(0xFF3AA8FF)) {
                    Text("You have a game running", fontWeight = FontWeight.Bold, color = Color.White)
                    Text("Levels passed: ${state.passed}", color = Color.White.copy(alpha = 0.7f))
                    if (state.passed < KnifeRules.LEVELS) {
                        GlowButton("Continue at level ${state.passed + 1}", Color(0xFF3AA8FF), !busy, "knife_continue", onContinue)
                    }
                    if (state.passed >= 1) {
                        GlowButton(
                            "Collect ${formatCoins(KnifeRules.reward(state.passed))} coin",
                            Color(0xFFFFB300), !busy, "knife_collect", onCollect
                        )
                    }
                }
            }
        } else {
            item {
                GlowButton(
                    if (state.tokens > 0) "Play (use 1 token)" else "You need a token to play",
                    Color(0xFFFF5252), !busy && state.tokens > 0, "knife_play", onPlay
                )
            }
        }
        item {
            GlowButton(
                "Buy 1 token  •  ${formatCoins(KnifeRules.TOKEN_PRICE)} coin",
                Color(0xFFA24BFF), !busy, "knife_buy", onBuy
            )
        }
        if (adLabel != null) item { GlowButton(adLabel, Color(0xFF00B8D4), !busy, "knife_ad", onAdToken) }
        item {
            GlowCard(Color(0xFF22C9A8)) {
                Text("Rules", fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    "• Tap to throw. Do not hit another knife.\n" +
                        "• One token is one game, starting at level 1.\n" +
                        "• Press Collect any time to take your coins. The game then ends.\n" +
                        "• If a knife hits before you collect, the coins are lost.\n" +
                        "• The daily spin can give a free token.",
                    color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        item {
            GlowCard(Color(0xFFFFB300)) {
                Text("Coins you can collect", fontWeight = FontWeight.Bold, color = Color.White)
                KnifeRules.REWARDS.forEachIndexed { index, reward ->
                    val level = index + 1
                    val boss = level % 5 == 0
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (boss) "⚔️ Level $level (Boss)" else "Level $level",
                            color = if (boss) Color(0xFF4FC3F7) else Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${formatCoins(reward)} coin",
                            color = Color(0xFFFFD76A),
                            textAlign = TextAlign.End
                        )
                    }
                }
            }
        }
    }
}
