package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.UserEntity
import com.example.data.remote.KnifeState
import com.example.domain.SpinReward
import kotlin.math.ceil
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One spin per account every 24 hours. The wheel turns and stops on the reward. */
@Composable
fun SpinScreen(currentUser: UserEntity, onBack: () -> Unit, onOpenPremium: () -> Unit = {}) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val uid = myUid.orEmpty()
    val live = rememberLive(uid) { viewModel.community.observeSpin(uid) }
    val status = live.data?.value
    val knife = rememberLive(uid) { viewModel.knife.observe(uid) }.data ?: KnifeState()
    val tokens = rememberLive(uid) { viewModel.community.observeSpinTokens(uid) }.data ?: 0L
    val scope = rememberCoroutineScope()
    val adGate = rememberAdGate(strict = true)

    var spinning by remember { mutableStateOf(false) }
    val rotation = remember { Animatable(0f) }
    var result by remember { mutableStateOf<String?>(null) }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            now = System.currentTimeMillis()
        }
    }
    val waitMs = status?.let { it.lastSpin + SpinReward.COOLDOWN_MS - now } ?: 0L
    val unfinished = status != null && !status.claimed
    val useToken = waitMs > 0 && !unfinished && tokens > 0
    val canSpin = live.data != null && (waitMs <= 0 || unfinished || tokens > 0) && !spinning

    fun doSpin(viaToken: Boolean, viaAd: Boolean) {
        spinning = true
        result = null
        scope.launch {
            viewModel.community.spin(uid, viaToken, viaAd)
                .onSuccess { slot ->
                    val reward = SpinReward.WHEEL[slot]
                    val wobble = Random.nextInt(-20, 21)
                    val target = ceil(rotation.value / 360f) * 360f + 5 * 360f - slot * 60f + wobble
                    rotation.animateTo(target, tween(durationMillis = 4500, easing = FastOutSlowInEasing))
                    result = if (reward == SpinReward.TRY_LATER) reward.label
                    else "Congratulations! You got ${reward.label}"
                    if (reward == SpinReward.TRY_LATER) com.example.ui.Sfx.lose() else { com.example.ui.Sfx.win(); com.example.ui.Sfx.clap() }
                }
                .onFailure { result = it.message }
            spinning = false
        }
    }

    ListPage(title = "Spin Game", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBlock("\uD83D\uDCB0", coinText(currentUser.walletCoins), "Coins", Color(0xFFFFB300), Modifier.weight(1f))
                StatBlock("\u2B50", "${currentUser.authorityCoins}", "Authority", Color(0xFF3AA8FF), Modifier.weight(1f))
                StatBlock("\uD83C\uDF9F\uFE0F", "${knife.tokens}", "Knife tokens", Color(0xFFFF5252), Modifier.weight(1f))
            }
        }
        item {
            GlowCard(Color(0xFFA24BFF)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Lucky Wheel", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    SpinWheel(rotation = { rotation.value }, spinning = spinning)
                    result?.let {
                        Text(it, color = Color(0xFFFFD76A), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    }
                    live.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    val seconds = waitMs / 1000
                    val label = when {
                        spinning -> "Spinning..."
                        useToken -> "SPIN with a token"
                        waitMs > 0 && !unfinished ->
                            "Next spin in %02d:%02d:%02d".format(seconds / 3600, seconds % 3600 / 60, seconds % 60)
                        else -> "SPIN"
                    }
                    GlowButton(label, Color(0xFFFF4F9A), canSpin, "spin_button") { doSpin(useToken, false) }
                    if (waitMs > 0 && !unfinished && !useToken) {
                        GlowButton("\u25B6 Watch a video for a free spin", Color(0xFF00B8D4), !spinning, "spin_ad_button") {
                            spinning = true
                            adGate({ doSpin(false, true) }) {
                                spinning = false
                                viewModel.showMessage("No video ad could be shown (ads must be enabled), or a video spin was already used this hour. ${com.example.ads.AdsManager.lastError}")
                            }
                        }
                    }
                    Text("Spin tokens: $tokens (a token gives a spin without waiting)", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                    Text("One free spin every 24 hours", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            GlowCard(Color(0xFFFFD76A)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("\uD83D\uDC51 Premium Wheel of Fortune", color = Color(0xFFFFD76A), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "A luxury wheel with rare gifts. Pay the price, spin, and win what the pointer shows.",
                        color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall
                    )
                    GlowButton("Open Premium Wheel", Color(0xFFB8860B), true, "premium_wheel_button") { onOpenPremium() }
                }
            }
        }
    }
}
