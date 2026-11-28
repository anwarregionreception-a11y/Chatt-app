@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.UserEntity
import com.example.data.remote.AvatarItem
import com.example.data.remote.CloudStoreService
import com.example.domain.AvatarLooks
import kotlinx.coroutines.delay

private val AvatarGold = Color(0xFFFFD76A)

private val builtInAvatars = (1..AvatarLooks.COUNT).map { number ->
    AvatarItem(AvatarLooks.builtin(number), "Avatar $number", 1L, CloudStoreService.DEFAULT_DAYS, true, null)
}

/**
 * The user's avatar: one is chosen free for life, any other is bought with coins for a number
 * of days. Afterwards the free one comes back by itself.
 */
@Composable
fun AvatarScreen(currentUser: UserEntity, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val me = myUid ?: return

    val state = rememberLive(me) { viewModel.store.observeAvatar(me) }
    val shop = rememberLive("avatar_shop") { viewModel.store.observeAvatarShop() }
    val purchases = rememberLive(me) { viewModel.store.observeAvatarPurchases(me) }.data.orEmpty()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }

    var chooseFree by remember { mutableStateOf<Int?>(null) }
    var confirm by remember { mutableStateOf<AvatarItem?>(null) }
    var busy by remember { mutableStateOf(false) }

    ListPage(title = "Avatar", onBack = onBack) {
        val avatar = state.data
        if (avatar == null) {
            item {
                val error = state.error
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
                else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            return@ListPage
        }

        if (avatar.free == 0) {
            item {
                Text("Apna FREE avatar chunein", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Yeh sirf ek dafa, hamesha ke liye hai. Baad mein doosra avatar coins se kuch dinon ke liye milega.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            item { FreeRow(listOf(1, 2, 3)) { chooseFree = it } }
            item { FreeRow(listOf(4, 5, 6)) { chooseFree = it } }
            return@ListPage
        }

        val bought = avatar.isBoughtActive(now)
        item {
            SectionCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AvatarImage(avatar.look(me, now), me, "Mera avatar", Modifier.width(90.dp).height(140.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Abhi yeh avatar laga hai", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (bought) "Khareeda hua • ${((avatar.until - now) / 86_400_000L) + 1} din baqi"
                            else "Aap ka free avatar"
                        )
                        if (bought) {
                            OutlinedButton(onClick = {
                                viewModel.runAction("Free avatar lag gaya") { uid ->
                                    viewModel.store.wearFreeAvatar(uid)
                                }
                            }) { Text("Free avatar lagayen") }
                        }
                    }
                }
            }
        }
        item {
            Text("Doosre Avatar", style = MaterialTheme.typography.titleMedium)
            Text("Aap ke coins: ${currentUser.walletCoins}", style = MaterialTheme.typography.bodySmall)
        }
        shop.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }

        val running = purchases.filter { it.until > now }.associateBy { it.itemId }
        val offers = builtInAvatars.filter { it.id != AvatarLooks.builtin(avatar.free) } +
            shop.data.orEmpty().filter { it.enabled || it.id in running }

        items(offers, key = { it.id }) { item ->
            val owned = running[item.id]
            val wearing = bought && avatar.activeId == item.id
            SectionCard {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val number = AvatarLooks.numberOf(item.id)
                    if (number != null) {
                        AvatarImage(item.id, me, item.name, Modifier.width(70.dp).height(110.dp))
                    } else {
                        AvatarThumb(item.thumb, item.name, Modifier.width(70.dp).height(110.dp))
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${item.price} Coin • ${item.days} Days",
                            style = MaterialTheme.typography.bodySmall,
                            color = AvatarGold
                        )
                        if (owned != null) {
                            Text(
                                "${((owned.until - now) / 86_400_000L) + 1} din baqi",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        when {
                            wearing -> Button(onClick = {}, enabled = false) { Text("Laga hua") }
                            owned != null -> Button(onClick = {
                                viewModel.runAction("Avatar lag gaya") { uid ->
                                    viewModel.store.wearAvatar(uid, owned.id)
                                }
                            }) { Text("Lagayen") }
                            else -> Button(onClick = { confirm = item }, enabled = !busy) { Text("Khareedein") }
                        }
                    }
                }
            }
        }
    }

    chooseFree?.let { number ->
        AlertDialog(
            onDismissRequest = { chooseFree = null },
            title = { Text("Avatar $number hamesha ke liye?") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    AvatarImage(AvatarLooks.builtin(number), me, "Avatar $number", Modifier.fillMaxWidth().height(220.dp))
                    Text("Free avatar dobara nahi badla ja sakta.")
                }
            },
            confirmButton = {
                Button(onClick = {
                    chooseFree = null
                    viewModel.runAction("Free avatar chun liya gaya") { uid ->
                        viewModel.store.chooseFreeAvatar(uid, number)
                    }
                }) { Text("Haan, yahi") }
            },
            dismissButton = { TextButton(onClick = { chooseFree = null }) { Text("Cancel") } }
        )
    }

    confirm?.let { item ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Avatar khareedein?") },
            text = { Text("${item.name}\n${item.price} Coin • ${item.days} Days") },
            confirmButton = {
                Button(onClick = {
                    confirm = null
                    if (!busy) {
                        busy = true
                        viewModel.runAction("Avatar khareed liya gaya") { uid ->
                            viewModel.store.buyAvatar(uid, item).also { busy = false }
                        }
                    }
                }) { Text("Khareedein") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun FreeRow(numbers: List<Int>, onPick: (Int) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        numbers.forEach { number ->
            Card(
                modifier = Modifier.weight(1f).clickable { onPick(number) },
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                AvatarImage(
                    AvatarLooks.builtin(number), "", "Avatar $number",
                    Modifier.padding(8.dp).fillMaxWidth().height(170.dp)
                )
            }
        }
    }
}

/** The small preview of an uploaded avatar, with its transparent background. */
@Composable
fun AvatarThumb(bytes: ByteArray?, description: String, modifier: Modifier = Modifier) {
    val image = remember(bytes) { bytes?.let { PictureCache.decode(it) } }
    Box(modifier = modifier) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = description,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
