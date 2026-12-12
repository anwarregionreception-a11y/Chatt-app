@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppConstants
import com.example.data.local.UserEntity
import com.example.data.remote.BackgroundItem
import com.example.data.remote.CloudGroup
import kotlinx.coroutines.delay

private val ShopGold = Color(0xFFFFD76A)

/**
 * Backgrounds bought with coins for a group, opened from Group Info.
 * [initialGroupId] is that group.
 */
@Composable
fun ShopScreen(currentUser: UserEntity, initialGroupId: String?, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val me = myUid.orEmpty()
    val isAppOwner = me == AppConstants.OWNER_UID

    val groupsLive = rememberLive(me) { viewModel.groups.observeGroups() }
    val myGroups = groupsLive.data.orEmpty()
        .filter { isAppOwner || it.ownerUid == me }
        .sortedBy { it.name.lowercase() }

    var pickedId by remember { mutableStateOf(initialGroupId) }
    val group: CloudGroup? = myGroups.firstOrNull { it.id == pickedId } ?: myGroups.firstOrNull()

    val catalogue = rememberLive("catalogue") { viewModel.store.observeCatalog() }
    val purchases = rememberLive(group?.id) {
        if (group != null) viewModel.store.observePurchases(group.id)
        else kotlinx.coroutines.flow.flowOf(
            com.example.data.remote.Live<List<com.example.data.remote.BgPurchase>>(emptyList())
        )
    }.data.orEmpty()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }

    var confirm by remember { mutableStateOf<BackgroundItem?>(null) }
    var preview by remember { mutableStateOf<BackgroundItem?>(null) }
    var bought by remember { mutableStateOf<BackgroundItem?>(null) }
    var busy by remember { mutableStateOf(false) }

    ListPage(title = "Group Backgrounds", onBack = onBack) {
        item {
            Text("Your coins: ${coinText(currentUser.walletCoins)}", style = MaterialTheme.typography.titleMedium)
        }
        if (groupsLive.data != null && myGroups.isEmpty()) {
            item {
                Text("Create your own group to use this shop: tap \"New Group\" in the Group tab.")
            }
        }
        if (group == null) return@ListPage

        item {
            SectionCard {
                Text("Choose group", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    myGroups.take(MAX_GROUP_CHIPS).forEach { candidate ->
                        FilterChip(
                            selected = candidate.id == group.id,
                            onClick = { pickedId = candidate.id },
                            label = { Text(candidate.name, maxLines = 1) }
                        )
                    }
                }
            }
        }

        item { Text("Backgrounds", style = MaterialTheme.typography.titleMedium) }
        item {
            Text(
                "Every new group gets a free blank background. Other backgrounds cost coins.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (catalogue.error != null) item { Text(catalogue.error, color = MaterialTheme.colorScheme.error) }
        if (catalogue.data == null && catalogue.error == null) {
            item { LoadingBar() }
        }
        val shop = catalogue.data.orEmpty().filter { it.enabled }
        if (catalogue.data != null && shop.isEmpty()) item { Text("No backgrounds in the shop yet") }
        items(shop, key = { it.id }) { item ->
            val mine = purchases.filter { it.bgId == item.id }
            val running = mine.firstOrNull { it.until > now }
            val isActive = running != null && group.bgPid == running.id && group.bgUntil > now
            SectionCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ThumbImage(item.thumb, Modifier.width(120.dp).aspectRatio(STAGE_RATIO))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${item.price} Coin • ${item.days} Days",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShopGold
                        )
                        Text(
                            when {
                                isActive -> "Active • ${daysLeft(running!!, now)} days left"
                                running != null -> "Owned • ${daysLeft(running, now)} days left"
                                mine.isNotEmpty() -> "Expired"
                                else -> "New"
                            },
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                if (item.description.isNotBlank()) Text(item.description, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { preview = item }, modifier = Modifier.weight(1f)) { Text("Preview") }
                    when {
                        isActive -> Button(onClick = {}, enabled = false, modifier = Modifier.weight(1f)) {
                            Text("Active")
                        }
                        running != null -> Button(onClick = {
                            viewModel.runAction("Background applied") {
                                viewModel.store.activateBackground(group.id, running.id)
                            }
                        }, modifier = Modifier.weight(1f)) { Text("Activate") }
                        else -> Button(
                            onClick = { confirm = item },
                            enabled = !busy,
                            modifier = Modifier.weight(1f)
                        ) { Text("Buy") }
                    }
                }
            }
        }
    }

    confirm?.let { item ->
        val target = group
        // The group owner may pay from the group fund
        val fundEnough = target != null && target.ownerUid == me && item.price > 0L && target.fund >= item.price

        fun buy(fromFund: Boolean) {
            confirm = null
            if (target != null && !busy) {
                busy = true
                viewModel.runAction { uid ->
                    viewModel.store.buyBackground(target.id, target.name, uid, item, fromFund)
                        .onSuccess { bought = item }
                        .also { busy = false }
                }
            }
        }

        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Buy background?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${item.name}\n${item.price} Coin • ${item.days} Days\nGroup: ${target?.name.orEmpty()}")
                    val free = rememberAdPlay("background." + item.id, "Get free") {
                        confirm = null
                        if (target != null && !busy) {
                            busy = true
                            viewModel.runAction { uid ->
                                viewModel.store.buyBackgroundWithAds(target.id, uid, item)
                                    .onSuccess { bought = item }
                                    .also { busy = false }
                            }
                        }
                    }
                    if (free != null) {
                        OutlinedButton(onClick = free.run, enabled = target != null, modifier = Modifier.fillMaxWidth()) {
                            Text(free.label + if (free.days > 0) " • ${free.days} days" else "")
                        }
                    }
                    if (target != null && target.ownerUid == me) {
                        Text("Group Fund: ${target.fund} coins", color = ShopGold)
                        OutlinedButton(
                            onClick = { buy(true) },
                            enabled = fundEnough && !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Buy with Group Fund") }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { buy(false) }, enabled = target != null && !busy) { Text("With my coins") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } }
        )
    }

    preview?.let { item ->
        var picture by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
        var failed by remember(item.id) { mutableStateOf(false) }
        LaunchedEffect(item.id) {
            picture = PictureCache.background(context, viewModel.store, item.id)
            failed = picture == null
        }
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(item.name) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(STAGE_RATIO)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0B0B12)),
                    contentAlignment = Alignment.Center
                ) {
                    val shown = picture
                    when {
                        shown != null -> Image(
                            bitmap = shown,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        failed -> Text("Picture did not load", color = Color.White)
                        else -> LoadingSpinner(Modifier.size(44.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { preview = null }) { Text("Close") } }
        )
    }

    bought?.let { item ->
        AlertDialog(
            onDismissRequest = { bought = null },
            title = { Text("BACKGROUND PURCHASED!", color = ShopGold) },
            text = { Text("${item.name}\nCost: ${item.price} Coin\nDuration: ${item.days} Days") },
            confirmButton = { Button(onClick = { bought = null }) { Text("OK") } }
        )
    }
}

/** A small preview picture; a dark box while there is none. */
@Composable
fun ThumbImage(bytes: ByteArray?, modifier: Modifier = Modifier) {
    val image = remember(bytes) { bytes?.let { PictureCache.decode(it) } }
    Box(
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF0B0B12)),
        contentAlignment = Alignment.Center
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private const val MAX_GROUP_CHIPS = 6
