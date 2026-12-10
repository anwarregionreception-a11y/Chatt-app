@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.remote.Deal
import com.example.data.remote.DealKinds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun activityOf(context: android.content.Context): android.app.Activity? {
    var c = context
    while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
    return c as? android.app.Activity
}

/** An old rate with a red cross over it. */
@Composable
private fun CrossedPrice(price: Long) {
    Text(
        "$price", color = Galaxy.Muted, fontSize = 15.sp, textDecoration = TextDecoration.LineThrough,
        modifier = Modifier.drawWithContent {
            drawContent()
            drawLine(Color(0xFFFF2D2D), Offset(0f, 0f), Offset(size.width, size.height), 4f)
            drawLine(Color(0xFFFF2D2D), Offset(size.width, 0f), Offset(0f, size.height), 4f)
        }.padding(horizontal = 4.dp)
    )
}

@Composable
private fun DealPicture(image: ByteArray?, modifier: Modifier) {
    val bitmap = remember(image) { image?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
        if (bitmap != null) Image(bitmap.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        else Text("🎁", fontSize = 28.sp)
    }
}

/** Today's Deal for every user: items with the normal rate crossed out and the sale rate. */
@Composable
fun TodaysDealDialog(onDismiss: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val activity = remember(context) { activityOf(context) }
    val configLive = rememberLive("adsConfig_deal") { viewModel.ads.observeConfig() }
    val config = configLive.data ?: com.example.data.remote.AdsConfig()
    val live = rememberLive("deals") { viewModel.deals.observe() }
    val now = System.currentTimeMillis()
    val list = live.data.orEmpty().filter { it.enabled && (it.until == 0L || it.until > now) }
    var busy by remember { mutableStateOf(false) }
    var unlocked by remember { mutableStateOf<Deal?>(null) }
    var noAd by remember { mutableStateOf(false) }

    LaunchedEffect(configLive.data, activity) {
        val a = activity
        if (a != null && configLive.data != null) com.example.ads.AdsManager.start(a, config)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Galaxy.Navy, contentColor = Galaxy.Text) {
            Column {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GalaxyIconButton(onDismiss, 38.dp) { GalaxyPic("gz_t_back", 22.dp, emojiSp = 16) }
                    Spacer(Modifier.width(12.dp))
                    Text("🔥 Today's Deal", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Tap a deal to watch a short video.", color = Galaxy.Muted, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                when {
                    live.error != null -> Text(live.error, modifier = Modifier.padding(16.dp))
                    live.data == null -> LoadingBar()
                    list.isEmpty() -> Text("No deals today. Come back later.", modifier = Modifier.padding(16.dp), color = Galaxy.Muted)
                    else -> LazyColumn(
                        contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(list, key = { it.id }) { deal ->
                            Row(
                                Modifier.fillMaxWidth().glassBackground(Galaxy.Gold, 0.22f, 22.dp)
                                    .clickable(enabled = !busy) {
                                        val a = activity ?: return@clickable
                                        busy = true
                                        com.example.ads.AdsManager.rewarded(a, config) { watched ->
                                            busy = false
                                            if (watched) unlocked = deal else noAd = true
                                        }
                                    }.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DealPicture(deal.image, Modifier.size(84.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(deal.title, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 2)
                                    Text(
                                        DealKinds.firstOrNull { it.first == deal.kind }?.second ?: "",
                                        color = Galaxy.Muted, fontSize = 12.sp
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        CrossedPrice(deal.price)
                                        Text("${deal.salePrice} Coins", color = Galaxy.Gold, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                    }
                                    if (deal.price > deal.salePrice && deal.price > 0) {
                                        Text("${(deal.price - deal.salePrice) * 100 / deal.price}% OFF", color = Galaxy.Online, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    unlocked?.let { d ->
        AlertDialog(
            onDismissRequest = { unlocked = null },
            title = { Text("Today's Deal") },
            text = { Text("${d.title}\nSale rate: ${d.salePrice} coins (was ${d.price})") },
            confirmButton = { TextButton(onClick = { unlocked = null }) { Text("OK") } }
        )
    }
    if (noAd) {
        AlertDialog(
            onDismissRequest = { noAd = false },
            title = { Text("No video available") },
            text = { Text("No video ad is available right now. Try again later.") },
            confirmButton = { TextButton(onClick = { noAd = false }) { Text("OK") } }
        )
    }
}

/** Owner panel: add deals with the exact rate and the sale rate, a picture, an end time. */
@Composable
fun DealsAdmin() {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val live = rememberLive("admin_deals") { viewModel.deals.observe() }
    var title by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("item") }
    var price by remember { mutableStateOf("") }
    var sale by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("24") }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var saving by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { picked = it }

    val p = price.toLongOrNull() ?: 0L
    val s = sale.toLongOrNull() ?: 0L

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard {
            Text("New deal", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = title, onValueChange = { title = it.take(40) }, singleLine = true,
                label = { Text("Name (example: FCB 5)") }, modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DealKinds.forEach { (key, label) ->
                    FilterChip(selected = kind == key, onClick = { kind = key }, label = { Text(label) })
                }
            }
            DigitsField("Exact rate (coins)", price, 9, Modifier.fillMaxWidth()) { price = it }
            DigitsField("Sale rate (coins)", sale, 9, Modifier.fillMaxWidth()) { sale = it }
            DigitsField("Ends after (hours, 0 = no end)", hours, 4, Modifier.fillMaxWidth()) { hours = it }
            OutlinedButton(onClick = { picker.launch("image/*") }) {
                Text(if (picked == null) "Choose a picture" else "Picture chosen")
            }
            Button(
                enabled = !saving && title.isNotBlank() && p > 0 && s in 0 until p,
                onClick = {
                    saving = true
                    val uri = picked
                    scope.launch {
                        val bytes = if (uri == null) null else runCatching {
                            withContext(Dispatchers.Default) { VaultImageProcessor.process(context, uri) }
                        }.getOrElse { viewModel.showMessage(it.message ?: "Could not process the picture"); saving = false; return@launch }
                        viewModel.runAction("Deal added") {
                            viewModel.deals.save(null, title, kind, p, s, bytes, hours.toLongOrNull() ?: 0L).also {
                                saving = false
                                if (it.isSuccess) { title = ""; price = ""; sale = ""; picked = null }
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Add deal") }
            if (p > 0 && s >= p) Text("The sale rate must be lower than the exact rate.", color = MaterialTheme.colorScheme.error)
        }
        val list = live.data.orEmpty()
        if (live.data != null && list.isEmpty()) Text("No deals yet.")
        list.forEach { d ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DealPicture(d.image, Modifier.size(64.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.title, style = MaterialTheme.typography.titleSmall)
                        Text("${d.price} → ${d.salePrice} coins", style = MaterialTheme.typography.bodySmall)
                        Text(
                            if (d.until == 0L) "No end" else "Ends ${formatDateTime(d.until)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(checked = d.enabled, onCheckedChange = { on ->
                        viewModel.runAction(if (on) "Deal on" else "Deal off") { viewModel.deals.setEnabled(d.id, on) }
                    })
                }
                TextButton(onClick = { viewModel.runAction("Deal deleted") { viewModel.deals.delete(d.id) } }) { Text("Delete") }
            }
        }
    }
}
