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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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


/** Names of everything a deal can hold: Game Shop items, authority, costumes, gifts, vault tokens. */
@Composable
internal fun rememberGrantNames(): (String) -> String {
    val vm = LocalAppViewModel.current
    val catalog = rememberLive("deal_names_cat") { vm.gameShop.observeCatalog() }.data
    val avatars = rememberLive("deal_names_av") { vm.store.observeAvatarShop() }.data.orEmpty()
    val gifts = rememberLive("deal_names_gifts") { vm.gifts.observeShop() }.data.orEmpty()
    val vaults = rememberLive("deal_names_vaults") { vm.vaults.observeVaults() }.data.orEmpty()
    return { key ->
        when {
            key == "authority" -> "Authority"
            key.startsWith("gift:") -> gifts.firstOrNull { it.id == key.removePrefix("gift:") }?.name ?: "Gift"
            key.startsWith("costume:") -> avatars.firstOrNull { it.id == key.removePrefix("costume:") }?.name ?: "Costume"
            key.startsWith("vault:") -> "Vault Token: " + (vaults.firstOrNull { it.id == key.removePrefix("vault:") }?.name ?: key.removePrefix("vault:"))
            else -> (catalog?.items ?: com.example.data.remote.GameShop.ITEMS).firstOrNull { it.id == key }?.title ?: key
        }
    }
}

internal fun grantLine(name: (String) -> String, key: String, qty: Long): String =
    if (key.startsWith("gift:") || key.startsWith("costume:")) name(key) else "${name(key)} x$qty"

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
    val myUid = viewModel.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val bought = rememberLive(myUid) { viewModel.deals.observeBought(myUid) }.data.orEmpty()
    val nameOf = rememberGrantNames()
    fun itemsText(d: Deal) = d.grants.entries.joinToString("\n") { (id, q) -> "• " + grantLine(nameOf, id, q) }
    var buying by remember { mutableStateOf(false) }
    var noAd by remember { mutableStateOf(false) }
    // The video comes first; the deals show after it (a video that cannot load must not block them).
    var adDone by remember { mutableStateOf(false) }
    var adStarted by remember { mutableStateOf(false) }
    LaunchedEffect(configLive.data, activity) {
        val a = activity
        if (adStarted) return@LaunchedEffect
        if (a == null) { adDone = true; return@LaunchedEffect }
        if (configLive.data == null) return@LaunchedEffect
        adStarted = true
        com.example.ads.AdsManager.start(a, config)
        com.example.ads.AdsManager.rewarded(a, config) { adDone = true }
    }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(60_000L); adDone = true }

    LaunchedEffect(Unit) { viewModel.markDealsSeen() }
    LaunchedEffect(live.data) { if (live.data != null) viewModel.markDealsSeen() }
    LaunchedEffect(configLive.data, activity) {
        val a = activity
        if (a != null && configLive.data != null) com.example.ads.AdsManager.start(a, config)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Galaxy.Navy, contentColor = Galaxy.Text) {
            if (!adDone) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    LoadingBar()
                    Spacer(Modifier.height(12.dp))
                    Text("🔥 Loading today's deal...", color = Galaxy.Muted)
                }
            } else
            Column {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GalaxyIconButton(onDismiss, 38.dp) { GalaxyPic("gz_t_back", 22.dp, emojiSp = 16) }
                    Spacer(Modifier.width(12.dp))
                    Text("🔥 Today's Deal", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Tap a deal to see what you get.", color = Galaxy.Muted, fontSize = 13.sp,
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
                                    .clickable(enabled = deal.id !in bought) { unlocked = deal }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DealPicture(deal.image, Modifier.size(84.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(deal.title, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 2)
                                    if (deal.id in bought) Text("✅ Bought", color = Galaxy.Online, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        DealKinds.firstOrNull { it.first == deal.kind }?.second ?: "",
                                        color = Galaxy.Muted, fontSize = 12.sp
                                    )
                                    Text(
                                        deal.grants.entries.joinToString(" + ") { (id, q) -> grantLine(nameOf, id, q) },
                                        color = Galaxy.Muted, fontSize = 12.sp, maxLines = 3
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
            onDismissRequest = { if (!buying) unlocked = null },
            title = { Text(d.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("You get:\n${itemsText(d)}")
                    Text("Price: ${d.salePrice} coins (normal ${d.price})", fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                Button(enabled = !buying, onClick = {
                    buying = true
                    viewModel.runAction("Bought! The items are in your account") { me ->
                        viewModel.deals.buy(me, d.id).also {
                            buying = false
                            if (it.isSuccess) unlocked = null
                        }
                    }
                }) { Text(if (buying) "Please wait..." else "Buy for ${d.salePrice} coins") }
            },
            dismissButton = { TextButton(enabled = !buying, onClick = { unlocked = null }) { Text("Not now") } }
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
    val catalog = rememberLive("deal_admin_catalog") { viewModel.gameShop.observeCatalog() }.data
    val shopItems = catalog?.items ?: com.example.data.remote.GameShop.ITEMS
    val avatarItems = rememberLive("deal_admin_avatars") { viewModel.store.observeAvatarShop() }.data.orEmpty()
    val giftItems = rememberLive("deal_admin_gifts") { viewModel.gifts.observeShop() }.data.orEmpty()
    val vaultItems = rememberLive("deal_admin_vaults") { viewModel.vaults.observeVaults() }.data.orEmpty()
    val nameOf = rememberGrantNames()
    var group by remember { mutableStateOf("items") }
    // what the buyer gets: key (fire, authority, costume:id, gift:id, vault:id ...) -> quantity text
    var chosen by remember { mutableStateOf(mapOf<String, String>()) }
    val grants = chosen.mapNotNull { (k, v) ->
        val one = k.startsWith("gift:") || k.startsWith("costume:")
        (if (one) 1L else v.toLongOrNull()?.takeIf { it >= 1 })?.let { k to it }
    }.toMap()
    val customCount = grants.keys.count { k -> ':' !in k && k != "authority" && com.example.data.remote.GameShop.ITEMS.none { it.id == k } }
    val vaultCount = grants.keys.count { it.startsWith("vault:") }
    val shopTotal = grants.entries.sumOf { (k, q) ->
        when {
            k.startsWith("gift:") -> giftItems.firstOrNull { it.id == k.removePrefix("gift:") }?.price ?: 0L
            k.startsWith("costume:") -> avatarItems.firstOrNull { it.id == k.removePrefix("costume:") }?.price ?: 0L
            k.startsWith("vault:") -> ((vaultItems.firstOrNull { it.id == k.removePrefix("vault:") }?.priceCents ?: 0L) * q) / 100L
            k == "authority" -> 0L
            else -> (catalog?.entries?.get(k)?.price ?: 0L) * q
        }
    }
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
            Text("What the buyer gets", style = MaterialTheme.typography.titleSmall)
            Text(
                "Choose a group, tap the things of this deal, then type how many (gifts and costumes: 1 each).",
                style = MaterialTheme.typography.bodySmall
            )
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "items" to "Game items", "authority" to "Authority", "costume" to "Costumes",
                    "gift" to "Gifts", "vault" to "Vault token"
                ).forEach { (key, label) ->
                    FilterChip(selected = group == key, onClick = { group = key }, label = { Text(label) })
                }
            }
            fun toggle(key: String) { chosen = if (key in chosen) chosen - key else chosen + (key to "1") }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (group) {
                    "items" -> shopItems.forEach { i ->
                        FilterChip(selected = i.id in chosen, onClick = { toggle(i.id) }, label = { Text(i.title) })
                    }
                    "authority" -> FilterChip(selected = "authority" in chosen, onClick = { toggle("authority") }, label = { Text("Authority (stars)") })
                    "costume" -> avatarItems.filter { it.enabled }.forEach { c ->
                        FilterChip(selected = "costume:${c.id}" in chosen, onClick = { toggle("costume:${c.id}") }, label = { Text(c.name) })
                    }
                    "gift" -> giftItems.filter { it.enabled }.forEach { g ->
                        FilterChip(selected = "gift:${g.id}" in chosen, onClick = { toggle("gift:${g.id}") }, label = { Text(g.name) })
                    }
                    else -> vaultItems.forEach { v ->
                        FilterChip(selected = "vault:${v.id}" in chosen, onClick = { toggle("vault:${v.id}") }, label = { Text(v.name) })
                    }
                }
            }
            if (group == "items" && shopItems.isEmpty()) Text("Loading...", style = MaterialTheme.typography.bodySmall)
            chosen.forEach { (key, qty) ->
                if (key.startsWith("gift:") || key.startsWith("costume:")) {
                    Text("\u2022 ${nameOf(key)} (1)", style = MaterialTheme.typography.bodyMedium)
                } else {
                    DigitsField("How many: ${nameOf(key)}", qty, 6, Modifier.fillMaxWidth()) { v -> chosen = chosen + (key to v) }
                }
            }
            if (customCount > 1) Text("Use at most one Owner-made item in one deal.", color = MaterialTheme.colorScheme.error)
            if (vaultCount > 1) Text("Use only one vault token in one deal.", color = MaterialTheme.colorScheme.error)
            if (grants.isNotEmpty() && shopTotal > 0) {
                TextButton(onClick = { price = shopTotal.toString() }) { Text("Use the normal shop price: $shopTotal coins") }
            }
            DigitsField("Exact rate (coins)", price, 9, Modifier.fillMaxWidth()) { price = it }
            DigitsField("Sale rate (coins)", sale, 9, Modifier.fillMaxWidth()) { sale = it }
            DigitsField("Ends after (hours, 0 = no end)", hours, 4, Modifier.fillMaxWidth()) { hours = it }
            OutlinedButton(onClick = { picker.launch("image/*") }) {
                Text(if (picked == null) "Choose a picture" else "Picture chosen")
            }
            Button(
                enabled = !saving && title.isNotBlank() && grants.isNotEmpty() && customCount <= 1 && vaultCount <= 1 && p > 0 && s in 0 until p,
                onClick = {
                    saving = true
                    val uri = picked
                    scope.launch {
                        val bytes = if (uri == null) null else runCatching {
                            withContext(Dispatchers.Default) { VaultImageProcessor.process(context, uri) }
                        }.getOrElse { viewModel.showMessage(it.message ?: "Could not process the picture"); saving = false; return@launch }
                        viewModel.runAction("Deal added") {
                            viewModel.deals.save(null, title, kind, p, s, bytes, hours.toLongOrNull() ?: 0L, grants).also {
                                saving = false
                                if (it.isSuccess) { title = ""; price = ""; sale = ""; picked = null; chosen = emptyMap() }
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
                            d.grants.entries.joinToString(" + ") { (id, q) -> grantLine(nameOf, id, q) }.ifBlank { "No items" },
                            style = MaterialTheme.typography.bodySmall
                        )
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
