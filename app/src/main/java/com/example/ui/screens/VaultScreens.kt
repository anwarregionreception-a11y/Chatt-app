@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.Gift
import com.example.data.remote.KnifeState
import com.example.data.remote.VaultInfo
import com.example.data.remote.VaultKeys
import com.example.data.remote.VaultPlay
import com.example.data.remote.VaultPrize
import com.example.domain.VaultRules
import com.rabbta.chatapp.v1.R
import kotlinx.coroutines.delay

/** The pictures of the Game Shop items (keys, cannon balls), by item id. */
val LocalShopImages = androidx.compose.runtime.compositionLocalOf<Map<String, ByteArray?>> { emptyMap() }

private val VaultGold = Color(0xFFFFD76A)
private val VaultPanel = Color(0xFF1E2438)

/** "3.99" for 399 hundredths of a coin. */
fun priceText(cents: Long): String = "%d.%02d".format(cents / 100L, cents % 100L)

/** The picture of a vault. A vault without its own picture shows the Aqua Vault chest. */
@Composable
fun VaultPicture(bytes: ByteArray?, modifier: Modifier = Modifier) {
    val image = remember(bytes) {
        bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    if (image != null) {
        Image(bitmap = image, contentDescription = null, contentScale = ContentScale.Fit, modifier = modifier)
    } else {
        Image(
            painter = painterResource(id = R.drawable.vault_aqua),
            contentDescription = "Aqua Vault",
            contentScale = ContentScale.Fit,
            modifier = modifier
        )
    }
}

private fun emojiOf(kind: String): String = when (kind) {
    VaultRules.AUTHORITY -> "\u2B50"
    VaultRules.KNIFE -> "\uD83D\uDD2A"
    VaultRules.SKELETON -> "\uD83D\uDDDD\uFE0F"
    VaultRules.DIAMOND -> "\uD83D\uDC8E"
    VaultRules.NONE -> "\uD83E\uDDF8"
    VaultRules.GOLD -> "\uD83D\uDFE1"
    VaultRules.FIRE -> "\uD83D\uDD25"
    VaultRules.EXPLOSIVE -> "\uD83D\uDCA5"
    VaultRules.GREEN -> "\uD83D\uDEA6"
    VaultRules.SPIN -> "\uD83C\uDFA1"
    else -> "\uD83C\uDF81"
}

fun prizeName(prize: VaultPrize, gifts: List<Gift>): String = when (prize.kind) {
    VaultRules.AUTHORITY -> "${prize.amount} Authority"
    VaultRules.KNIFE -> "${prize.amount} Knife token"
    VaultRules.SKELETON -> "${prize.amount} Skeleton Key"
    VaultRules.DIAMOND -> "${prize.amount} Diamond Key"
    VaultRules.GOLD -> "${prize.amount} Gold Cannon Ball"
    VaultRules.FIRE -> "${prize.amount} Fire Cannon Ball"
    VaultRules.EXPLOSIVE -> "${prize.amount} Explosive Cannon Ball"
    VaultRules.GREEN -> "${prize.amount} Green Light"
    VaultRules.SPIN -> "${prize.amount} Spin token"
    VaultRules.GIFT -> gifts.firstOrNull { it.id == prize.itemId }?.name ?: "Gift"
    else -> "Nothing (plush toy)"
}

/** One prize as a small picture. Gifts are shrunk to this size automatically. */
@Composable
fun PrizeChipWithChance(prize: VaultPrize, gifts: List<Gift>, size: androidx.compose.ui.unit.Dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PrizeChip(prize, gifts, size)
        if (prize.chance > 0) Text("${prize.chance}%", style = MaterialTheme.typography.labelSmall, color = VaultGold)
    }
}

@Composable
fun PrizeChip(prize: VaultPrize, gifts: List<Gift>, size: androidx.compose.ui.unit.Dp = 44.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(VaultPanel)
            .border(1.dp, VaultGold.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (prize.kind == VaultRules.GIFT) {
            val gift = gifts.firstOrNull { it.id == prize.itemId }
            GiftPicture(prize.itemId, gift?.image, gift?.name.orEmpty(), Modifier.size(size - 8.dp))
        } else {
            val picture = LocalShopImages.current[prize.kind]
            if (picture != null) GiftPicture("shop_${prize.kind}", picture, prize.kind, Modifier.size(size - 8.dp))
            else Text(emojiOf(prize.kind), fontSize = (size.value * 0.5f).sp)
        }
        if (prize.kind != VaultRules.GIFT && prize.amount > 1L) {
            Text(
                "x${prize.amount}",
                fontSize = 10.sp,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(Color(0xCC000000), RoundedCornerShape(6.dp))
                    .padding(horizontal = 3.dp)
            )
        }
    }
}

/** All vaults, each with the prizes that are inside it. */
@Composable
fun VaultsScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val me = myUid.orEmpty()
    val vaults = rememberLive("vaults") { viewModel.vaults.observeVaults() }
    val gifts = rememberLive("vault_gifts") { viewModel.gifts.observeShop() }.data.orEmpty()
    val keys = rememberLive(me) { viewModel.vaults.observeKeys(me) }.data ?: VaultKeys()
    val shown = vaults.data.orEmpty().filter { it.enabled && Regex("v\\d+").matches(it.id) }

    ListPage(title = "Vaults", onBack = onBack) {
        item {
            SectionCard {
                Text("Your keys", style = MaterialTheme.typography.titleSmall)
                KeyCount("skeleton", "\uD83D\uDDDD\uFE0F", "Skeleton Keys", keys.skeleton)
                KeyCount("diamond", "\uD83D\uDC8E", "Diamond Keys", keys.diamond)
                Text(
                    "A vault opens with coins, a Skeleton Key or a Diamond Key.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        if (vaults.error != null) item { Text(vaults.error, color = MaterialTheme.colorScheme.error) }
        if (vaults.data == null && vaults.error == null) {
            item { LoadingBar() }
        }
        if (vaults.data != null && shown.isEmpty()) item { Text("No vault is ready yet. The Owner will add them soon.") }
        items(shown, key = { it.id }) { vault ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onOpen(vault.id) },
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = VaultPanel)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VaultPicture(vault.image, Modifier.size(width = 96.dp, height = 72.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                vault.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${priceText(vault.priceCents)} coin", color = VaultGold)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            vault.prizes.forEach { PrizeChipWithChance(it, gifts, 38.dp) }
                        }
                    }
                }
            }
        }
    }
}

/** One vault: open it with coins, a Skeleton Key or a Diamond Key. */
@Composable
fun VaultScreen(vaultId: String, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val me = myUid.orEmpty()
    val vaults = rememberLive("vaults") { viewModel.vaults.observeVaults() }
    val vault = vaults.data.orEmpty().firstOrNull { it.id == vaultId }
    val gifts = rememberLive("vault_gifts") { viewModel.gifts.observeShop() }.data.orEmpty()
    val keys = rememberLive(me) { viewModel.vaults.observeKeys(me) }.data ?: VaultKeys()
    val play = rememberLive(me) { viewModel.vaults.observePlay(me) }.data
    val tokens = rememberLive("tok_$me") { viewModel.vaults.observeTokens(me) }.data?.get(vaultId) ?: 0L
    val myCoins = rememberLive(me) { viewModel.account.observeWallet(me) }.data

    var opening by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<VaultPlay?>(null) }
    val shake = remember { Animatable(0f) }
    val pop = remember { Animatable(1f) }

    LaunchedEffect(opening) {
        if (opening) {
            while (true) {
                shake.animateTo(8f, tween(70))
                shake.animateTo(-8f, tween(70))
            }
        } else {
            shake.animateTo(0f, tween(150))
        }
    }
    LaunchedEffect(result) {
        if (result != null) {
            pop.animateTo(1.18f, tween(160))
            pop.animateTo(1f, tween(220))
        }
    }

    fun begin(method: String) {
        val chosen = vault ?: return
        opening = true
        viewModel.runAction { uid ->
            val opened = viewModel.vaults.open(uid, chosen, method)
            if (opened.isFailure) {
                opening = false
                opened
            } else {
                delay(1500)
                viewModel.vaults.claim(uid).also { opening = false }.onSuccess { result = it }
            }
        }
    }

    ListPage(title = vault?.name ?: "Vault", onBack = onBack) {
        if (vaults.error != null) item { Text(vaults.error, color = MaterialTheme.colorScheme.error) }
        if (vaults.data != null && (vault == null || !vault.enabled)) item { Text("This vault is closed for now.") }
        if (vault == null) return@ListPage

        item {
            Box(
                modifier = Modifier.fillMaxWidth().height(230.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(230.dp)
                        .background(
                            Brush.radialGradient(listOf(VaultGold.copy(alpha = 0.35f), Color.Transparent)),
                            RoundedCornerShape(200.dp)
                        )
                )
                VaultPicture(
                    vault.image,
                    Modifier.size(width = 260.dp, height = 190.dp).rotate(shake.value).scale(pop.value)
                )
            }
        }
        item {
            SectionCard {
                Text("Prizes in this vault", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    vault.prizes.forEach { PrizeChipWithChance(it, gifts, 52.dp) }
                }
                Text("Each time you open it you win one of these prizes.", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (play != null && !play.claimed) {
            item {
                SectionCard {
                    Text("You opened the last vault, but its prize is still waiting.")
                    Button(onClick = {
                        opening = true
                        viewModel.runAction { uid ->
                            viewModel.vaults.claim(uid).also { opening = false }.onSuccess { result = it }
                        }
                    }, enabled = !opening, modifier = Modifier.fillMaxWidth()) { Text("Collect prize") }
                }
            }
        }
        item {
            val adPlay = rememberAdPlay("vault." + vault.id, "Open free") { begin("ad") }
            if (adPlay != null) {
                OutlinedButton(
                    onClick = adPlay.run,
                    enabled = !opening && (play == null || play.claimed),
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) { Text(adPlay.label, style = MaterialTheme.typography.titleMedium) }
            }
        }
        if (tokens >= 1L) {
            item {
                Button(
                    onClick = { begin(VaultRules.TOKEN) },
                    enabled = !opening && (play == null || play.claimed),
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) { Text("Open with a Vault Token (you have $tokens)", style = MaterialTheme.typography.titleMedium) }
            }
        }
        item {
            Button(
                onClick = { begin(VaultRules.COINS) },
                enabled = !opening && (play == null || play.claimed),
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) { Text("Open - ${priceText(vault.priceCents)} coin", style = MaterialTheme.typography.titleMedium) }
        }
        if (myCoins != null) {
            item {
                Text(
                    "Your coins: ${myCoins.coins}.${"%02d".format(myCoins.cents)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        item {
            KeyButton(
                kind = "skeleton",
                title = "Open with a Skeleton Key",
                emoji = "\uD83D\uDDDD\uFE0F",
                chance = vault.skeletonChance,
                owned = keys.skeleton,
                enabled = !opening && keys.skeleton >= 1L && (play == null || play.claimed)
            ) { begin(VaultRules.SKELETON) }
        }
        item {
            KeyButton(
                kind = "diamond",
                title = "Open with a Diamond Key",
                emoji = "\uD83D\uDC8E",
                chance = vault.diamondChance,
                owned = keys.diamond,
                enabled = !opening && keys.diamond >= 1L && (play == null || play.claimed)
            ) { begin(VaultRules.DIAMOND) }
        }
    }

    result?.let { won ->
        val vaultPrizes = vault?.prizes.orEmpty()
        AlertDialog(
            onDismissRequest = { result = null },
            title = {
                Text(
                    if (won.kind == VaultRules.NONE) "The vault did not open" else "Congratulations!",
                    color = VaultGold
                )
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    if (won.kind == VaultRules.NONE) {
                        Text(
                            if (won.method == VaultRules.COINS) "Nothing this time."
                            else "The vault did not open (the chance was low). The key was used up. Try again.",
                            textAlign = TextAlign.Center
                        )
                    } else {
                        val prize = VaultPrize(won.kind, won.amount, won.itemId)
                        PrizeChip(prize, gifts, 88.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(prizeName(prize, gifts), style = MaterialTheme.typography.titleMedium)
                        Text(
                            when (won.kind) {
                                VaultRules.AUTHORITY -> "Your authority went up."
                                VaultRules.GIFT -> "The gift is now in your Info."
                                else -> "This is now in your Info > Game items."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            },
            confirmButton = { Button(onClick = { result = null }) { Text("OK") } }
        )
    }
}

@Composable
private fun KeyCount(kind: String, emoji: String, label: String, count: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val picture = LocalShopImages.current[kind]
        if (picture != null) GiftPicture("shop_$kind", picture, label, Modifier.size(36.dp))
        else Text(emoji, fontSize = 26.sp)
        Spacer(Modifier.width(10.dp))
        Text("$label: $count", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun KeyButton(kind: String, title: String, emoji: String, chance: Long, owned: Long, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        val picture = LocalShopImages.current[kind]
        if (picture != null) GiftPicture("shop_$kind", picture, title, Modifier.size(40.dp))
        else Text(emoji, fontSize = 22.sp)
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title)
            Text("Chance to open: $chance%", style = MaterialTheme.typography.labelSmall)
        }
        Text("x$owned", color = VaultGold)
    }
}

/** "Game items" of a person's Info: tap the title to see every item with its picture and quantity. */
@Composable
fun GameItemsSection(uid: String) {
    val viewModel = LocalAppViewModel.current
    val catalog = rememberLive("infoCatalog") { viewModel.gameShop.observeCatalog() }.data
    val keys = rememberLive(uid) { viewModel.vaults.observeKeys(uid) }.data ?: VaultKeys()
    val knife = rememberLive(uid) { viewModel.knife.observe(uid) }.data ?: KnifeState()
    val stock = rememberLive(uid) { viewModel.gameShop.observeStock(uid) }.data.orEmpty()
    val cannon = rememberLive(uid) { viewModel.cannon.observe(uid) }.data?.value
    val spinTokens = rememberLive(uid) { viewModel.community.observeSpinTokens(uid) }.data ?: 0L
    var open by remember { mutableStateOf(false) }

    val items = catalog?.items ?: com.example.data.remote.GameShop.ITEMS
    val rows = items.map { item ->
        val count = when {
            item.custom -> stock[item.id] ?: 0L
            item.id == "skeleton" -> keys.skeleton
            item.id == "diamond" -> keys.diamond
            else -> cannon?.count(item.id) ?: 0L
        }
        Triple(item, catalog?.entries?.get(item.id)?.image, count)
    } + Triple(
        com.example.data.remote.GameShopItem("knife", "Knife token", "", false), null, knife.tokens
    ) + Triple(
        com.example.data.remote.GameShopItem("spin", "Spin token", "", false), null, spinTokens
    )
    val total = rows.sumOf { it.third }
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { open = !open },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Game items", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("$total", color = VaultGold)
            Text(if (open) "  \u25B2" else "  \u25BC", style = MaterialTheme.typography.labelSmall)
        }
        if (open) {
            rows.chunked(3).forEach { line ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    line.forEach { (item, image, count) ->
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            GameItemCell(item.id, item.title, image, count)
                        }
                    }
                    repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private fun infoEmoji(id: String) = when (id) {
    "gold" -> "\uD83D\uDFE1"
    "fire" -> "\uD83D\uDD25"
    "explosive" -> "\uD83D\uDCA5"
    "green" -> "\uD83D\uDEA6"
    "skeleton" -> "\uD83D\uDDDD\uFE0F"
    "diamond" -> "\uD83D\uDC8E"
    "knife" -> "\uD83D\uDD2A"
    "spin" -> "\uD83C\uDFA1"
    else -> "\uD83C\uDF81"
}

@Composable
private fun GameItemCell(id: String, label: String, image: ByteArray?, count: Long) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(vertical = 6.dp).alpha(if (count > 0) 1f else 0.45f)
    ) {
        Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            if (image != null) GiftPicture("shop_$id", image, label, Modifier.fillMaxSize())
            else Text(infoEmoji(id), fontSize = 28.sp)
        }
        Text("$count", style = MaterialTheme.typography.titleMedium, color = VaultGold)
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}


/** Who won most and who won last in a game, with picture, ring and the prize. */
@Composable
fun WinnersBoard(game: String) {
    val viewModel = LocalAppViewModel.current
    val list = rememberLive("winners_$game") { viewModel.wins.observe(game) }.data.orEmpty()
    if (list.isEmpty()) return
    val top = list.filter { it.best > 0L }.sortedByDescending { it.best }.take(5)
    val last = list.sortedByDescending { it.at }.take(5)
    SectionCard {
        if (top.isNotEmpty()) {
            Text("\uD83C\uDFC6 Top winners", style = MaterialTheme.typography.titleSmall)
            top.forEachIndexed { i, w ->
                WinnerLine("#${i + 1}", w, "won ${com.example.domain.formatCoins(w.best)} coins")
            }
            Spacer(Modifier.height(6.dp))
        }
        Text("\uD83D\uDD52 Last winners", style = MaterialTheme.typography.titleSmall)
        last.forEach { w -> WinnerLine(formatDateTime(w.at), w, "won ${w.prize}") }
    }
}

@Composable
private fun WinnerLine(tag: String, w: com.example.data.remote.WinEntry, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RingedPicture(w.uid, w.name, 40.dp)
        Column(Modifier.weight(1f)) {
            Text(w.name, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFD76A))
        }
        Text(tag, style = MaterialTheme.typography.labelSmall)
    }
}
