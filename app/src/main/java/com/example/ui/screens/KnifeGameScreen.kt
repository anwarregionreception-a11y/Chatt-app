@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Crazy Knife (Knife Hit, "Boss: Tire"). The game is a small page kept in the app
 * (assets/games/knife_hit.html) and runs in a WebView; a tap throws the knife.
 */
@Composable
fun KnifeGameScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val webView = remember {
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
            loadUrl("file:///android_asset/games/knife_hit.html")
        }
    }
    DisposableEffect(webView) { onDispose { webView.destroy() } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Crazy Knife") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxSize().padding(padding)
        )
    }
}
