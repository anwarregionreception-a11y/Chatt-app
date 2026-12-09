package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rabbta.chatapp.v1.R
import com.example.data.local.AppRatingEntity
import com.example.data.local.UserEntity
import kotlinx.coroutines.delay

@Composable
fun RatingTab(
    ratings: List<AppRatingEntity>,
    onSubmitRating: (Int, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedStars by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }
    val avgRating = if (ratings.isEmpty()) 0.0 else ratings.map { it.stars }.average()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { DonorsSection() }

        item {
            Box(modifier = Modifier.fillMaxWidth().glow(Color(0xFFFFB300), 0.35f)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Community Rating", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${ratings.size} review(s)", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(30.dp))
                        Text(String.format("%.1f", avgRating), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Box(modifier = Modifier.fillMaxWidth().glow(Color(0xFFFF4F9A))) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Rate Millionaire", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (star in 1..5) {
                            IconButton(
                                onClick = { selectedStars = star },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (star <= selectedStars) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                    contentDescription = "$star stars",
                                    tint = if (star <= selectedStars) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text("Write your feedback") },
                        modifier = Modifier.fillMaxWidth().testTag("rating_comment_input")
                    )
                    Button(
                        onClick = {
                            onSubmitRating(selectedStars, comment)
                            comment = ""
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("submit_rating_button")
                    ) {
                        Text("Submit Rating")
                    }
                }
            }
        }

        items(ratings, key = { it.id }) { item ->
            Box(modifier = Modifier.fillMaxWidth().glow(accentFor(item.userName))) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(item.userName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row {
                            repeat(item.stars) {
                                Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Text(item.comment, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
fun AdsTab(
    currentUser: UserEntity,
    modifier: Modifier = Modifier
) {
    val viewModel = LocalAppViewModel.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) {
        var c = context
        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        c as? android.app.Activity
    }
    val configLive = rememberLive("adsConfig") { viewModel.ads.observeConfig() }
    val config = configLive.data ?: com.example.data.remote.AdsConfig()
    val stats = rememberLive(currentUser.id) { viewModel.ads.observeStats(currentUser.id) }.data
        ?: com.example.data.remote.AdStats()
    val tasks = rememberLive("adTasks") { viewModel.ads.observeTasks() }
    val done = rememberLive(currentUser.id) { viewModel.ads.observeDone(currentUser.id) }.data.orEmpty()
    var busy by remember { mutableStateOf(false) }

    // Ads are started here only, and one full screen ad opens when this section opens
    var shownInterstitial by remember { mutableStateOf(false) }
    LaunchedEffect(configLive.data, activity) {
        val a = activity
        if (a != null && configLive.data != null) {
            com.example.ads.AdsManager.start(a, config)
            viewModel.ads.ensureStats(currentUser.id)
            if (!shownInterstitial) {
                shownInterstitial = true
                com.example.ads.AdsManager.interstitial(a, config) {}
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_ad_reward),
                    contentDescription = "Watch Ads to Earn Coins",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC080808))))
                )
                Column(modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                    Text("3 Video Ads = 1 Coin", style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
                    Text("Every task = 1 Coin", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.88f))
                }
            }
        }

        item {
            Box(modifier = Modifier.fillMaxWidth().glow(Color(0xFFA24BFF), 0.28f)) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Your Wallet Balance", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${coinText(currentUser.walletCoins)} Coins", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary, maxLines = 2)
                        }
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.MonetizationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("${stats.videos} Videos", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    val into = (stats.videos % com.example.data.remote.CloudAdsService.VIDEOS_PER_COIN).toInt()
                    LinearProgressIndicator(
                        progress = { into / com.example.data.remote.CloudAdsService.VIDEOS_PER_COIN.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        "$into of ${com.example.data.remote.CloudAdsService.VIDEOS_PER_COIN} videos watched for the next coin",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(
                        onClick = {
                            val a = activity ?: return@Button
                            busy = true
                            com.example.ads.AdsManager.rewarded(a, config) { watched ->
                                if (!watched) {
                                    busy = false
                                    viewModel.showMessage("No video ad is available right now. Try again later. ${com.example.ads.AdsManager.lastError}")
                                } else {
                                    viewModel.runAction(null) { me ->
                                        viewModel.ads.videoWatched(me).also { r ->
                                            busy = false
                                            r.onSuccess { coin ->
                                                viewModel.showMessage(if (coin) "+1 Coin earned!" else "Video counted")
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !busy && config.enabled,
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("watch_ad_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (busy) "Please wait..." else "Watch Video Ad")
                    }
                }
            }
        }

        item { com.example.ads.AdsManager.Banner(config) }

        item { Text("Tasks (1 coin each)", style = MaterialTheme.typography.titleLarge) }
        val offered = tasks.data.orEmpty().filter { it.enabled }
        if (tasks.data != null && offered.isEmpty()) item { Text("No tasks right now", style = MaterialTheme.typography.bodyMedium) }
        items(offered, key = { it.id }) { task ->
            AdTaskCard(task, task.id in done, busy) { taskId ->
                busy = true
                viewModel.runAction("+1 Coin for the task!") { me ->
                    viewModel.ads.completeTask(me, taskId).also { busy = false }
                }
            }
        }
    }
}

/** One task: open the link, wait 15 seconds, then complete it. */
@Composable
private fun AdTaskCard(task: com.example.data.remote.AdTask, finished: Boolean, busy: Boolean, onComplete: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var openedAt by remember(task.id) { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(openedAt) {
        while (openedAt > 0L && System.currentTimeMillis() - openedAt < 15_000L) {
            now = System.currentTimeMillis()
            delay(500L)
        }
        now = System.currentTimeMillis()
    }
    val left = if (openedAt == 0L) 15 else ((15_000L - (now - openedAt)) / 1000L + 1).toInt().coerceAtLeast(0)
    SectionCard {
        Text(task.title, style = MaterialTheme.typography.titleMedium)
        if (task.description.isNotBlank()) Text(task.description, style = MaterialTheme.typography.bodySmall)
        when {
            finished -> Text("\u2705 Done", color = MaterialTheme.colorScheme.primary)
            openedAt == 0L -> Button(onClick = {
                openedAt = System.currentTimeMillis()
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(task.url))
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Open the task") }
            else -> Button(
                onClick = { onComplete(task.id) },
                enabled = left == 0 && !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (left == 0) "Complete (+1 coin)" else "Complete in ${left}s") }
        }
    }
}
