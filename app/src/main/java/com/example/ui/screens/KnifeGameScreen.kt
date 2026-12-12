@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.UserEntity
import com.example.data.remote.KnifeState
import com.example.domain.KnifeRules
import com.example.domain.formatCoins
import kotlinx.coroutines.launch

/**
 * Crazy Knife. The first page shows the tokens and the coin rules; "Play" uses one token and
 * opens the game (assets/games/knife_hit.html) with the Collect button under it.
 */
@Composable
fun KnifeGameScreen(currentUser: UserEntity, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val uid = myUid.orEmpty()
    val live = rememberLive(uid) { viewModel.knife.observe(uid) }
    val state = live.data ?: KnifeState()
    val scope = rememberCoroutineScope()

    var playing by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) } // a new number loads a fresh game page
    var passed by remember { mutableIntStateOf(0) } // levels of this game saved on the server
    var saving by remember { mutableStateOf<Int?>(null) } // level that is not saved yet
    var saveError by remember { mutableStateOf<String?>(null) }
    var lost by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var collected by remember { mutableStateOf<Long?>(null) }
    var game by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(uid) { viewModel.knife.ensure(uid).onFailure { message = it.message } }

    fun openGame(passedSoFar: Int) {
        passed = passedSoFar
        saving = null
        saveError = null
        lost = false
        message = null
        round++
        playing = true
    }

    fun newGame() {
        busy = true
        message = null
        scope.launch {
            viewModel.knife.start(uid)
                .onSuccess { openGame(0) }
                .onFailure {
                    message = it.message
                    playing = false
                }
            busy = false
        }
    }

    fun collect() {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            viewModel.knife.collect(uid)
                .onSuccess {
                    playing = false
                    collected = it
                }
                .onFailure { message = it.message }
            busy = false
        }
    }

    fun save(level: Int) {
        saving = level
        saveError = null
        scope.launch {
            viewModel.knife.passLevel(uid, level)
                .onSuccess {
                    saving = null
                    passed = level
                    game?.evaluateJavascript("levelSaved()", null)
                    // Nothing is left to play after the last level
                    if (level == KnifeRules.LEVELS) collect()
                }
                .onFailure { saveError = it.message }
        }
    }

    BackHandler(enabled = playing) { playing = false }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Crazy Knife") },
                navigationIcon = {
                    IconButton(onClick = { if (playing) playing = false else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (playing) {
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                key(round) {
                    KnifePage(
                        firstLevel = passed + 1,
                        onCreated = { game = it },
                        onPassed = { level -> save(level) },
                        onLost = {
                            lost = true
                            viewModel.knife.lose(uid)
                        },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    when {
                        lost -> {
                            Text("Knife hit! This game and its coins are lost.", textAlign = TextAlign.Center)
                            if (state.tokens > 0) {
                                GlowButton(
                                    "Play again (use 1 token)", Color(0xFFFF5252), !busy,
                                    "knife_again"
                                ) { newGame() }
                            }
                            TextButton(onClick = { playing = false }) { Text("Back to my tokens") }
                        }
                        saveError != null -> GlowButton("Try saving again", Color(0xFF3AA8FF), true, "knife_retry") {
                            saving?.let { save(it) }
                        }
                        else -> GlowButton(
                            when {
                                busy -> "Collecting..."
                                saving != null -> "Saving level..."
                                passed < 1 -> "Pass level 1 to collect coins"
                                else -> "Collect ${formatCoins(KnifeRules.reward(passed))} coin"
                            },
                            Color(0xFFFFB300),
                            passed >= 1 && saving == null && !busy,
                            "knife_collect"
                        ) { collect() }
                    }
                }
            }
        } else {
            val adPlay = rememberAdPlay("knife", "Free token") {
                busy = true
                message = null
                scope.launch {
                    viewModel.knife.tokenWithAds(uid)
                        .onSuccess { message = "1 token earned" }
                        .onFailure { message = it.message }
                    busy = false
                }
            }
            KnifeLobby(
                adLabel = adPlay?.label,
                onAdToken = { adPlay?.run?.invoke() },
                state = state,
                coins = coinText(currentUser.walletCoins),
                busy = busy || live.data == null,
                message = message ?: live.error,
                onBuy = {
                    busy = true
                    message = null
                    scope.launch {
                        viewModel.knife.buyToken(uid)
                            .onSuccess { message = "1 token bought" }
                            .onFailure { message = it.message }
                        busy = false
                    }
                },
                onPlay = { newGame() },
                onContinue = { openGame(state.passed) },
                onCollect = { collect() },
                modifier = Modifier.padding(padding)
            )
        }
    }

    collected?.let { amount ->
        AlertDialog(
            onDismissRequest = { collected = null },
            title = { Text("Coins collected 💰") },
            text = { Text("${formatCoins(amount)} coin was added to your wallet.") },
            confirmButton = { Button(onClick = { collected = null }) { Text("OK") } }
        )
    }
}

/** What the game page tells the app. These calls arrive on a background thread. */
private class KnifeBridge(
    private val firstLevel: Int,
    private val passed: (Int) -> Unit,
    private val lost: () -> Unit
) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun startLevel(): Int = firstLevel

    @JavascriptInterface
    fun levelPassed(level: Int) {
        main.post { passed(level) }
    }

    @JavascriptInterface
    fun gameOver() {
        main.post { lost() }
    }
}

@Composable
private fun KnifePage(
    firstLevel: Int,
    onCreated: (WebView) -> Unit,
    onPassed: (Int) -> Unit,
    onLost: () -> Unit,
    modifier: Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val passed by rememberUpdatedState(onPassed)
    val lost by rememberUpdatedState(onLost)
    val webView = remember {
        // The level is fixed when the page is made
        val bridge = KnifeBridge(firstLevel, { passed(it) }, { lost() })
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // Without a full size here the page is given no height and stays blank
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(0xFF0D0826.toInt())
            webViewClient = WebViewClient()
            addJavascriptInterface(bridge, "KnifeApp")
            loadUrl("file:///android_asset/games/knife_hit.html")
        }.also(onCreated)
    }
    DisposableEffect(webView) { onDispose { webView.destroy() } }
    AndroidView(factory = { webView }, modifier = modifier)
}
