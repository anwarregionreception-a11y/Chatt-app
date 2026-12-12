@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.data.remote.Gift
import com.example.data.remote.OwnedGift
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.UserEntity
import com.example.data.remote.AvatarItem
import com.example.data.remote.GiftSections
import com.example.data.remote.CloudStoreService
import com.example.domain.AvatarLooks
import com.example.domain.CrownStyle
import com.example.domain.Crowns
import com.example.domain.TeleportStyle
import com.example.domain.Teleports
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
fun AvatarScreen(currentUser: UserEntity, friends: List<UserEntity>, onBack: () -> Unit) {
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
    var giftTab by remember { mutableStateOf("") }
    var addingSection by remember { mutableStateOf(false) }
    if (addingSection) NewGiftSectionDialog { addingSection = false }
    val giftSections = rememberLive("gift_sections") { viewModel.gifts.observeSections() }.data ?: GiftSections
    var costumeTab by remember { mutableStateOf(if (viewModel.mySettings.value?.gender == "female") "female" else "male") }
    var busy by remember { mutableStateOf(false) }

    // -1: the blocks, 0: Costume, 1: Gifts, 2: Teleportation, 3: Crown
    var section by rememberSaveable { mutableIntStateOf(-1) }
    BackHandler(enabled = section >= 0) { section = -1 }
    val teleports = rememberLive(me) { viewModel.store.observeTeleportPurchases(me) }.data.orEmpty()
    var buyTeleport by remember { mutableStateOf<TeleportStyle?>(null) }
    val crowns = rememberLive("crowns_$me") { viewModel.store.observeCrowns(me) }
    var buyCrown by remember { mutableStateOf<CrownStyle?>(null) }
    var showMyCrowns by rememberSaveable { mutableStateOf(false) }
    var showMyGifts by rememberSaveable { mutableStateOf(false) }
    val giftShop = rememberLive("gift_shop") { viewModel.gifts.observeShop() }
    val myGifts = rememberLive(me) { viewModel.gifts.observeOwned(me) }
    var buyGift by remember { mutableStateOf<Gift?>(null) }
    var giveGift by remember { mutableStateOf<OwnedGift?>(null) }
    var deleteGift by remember { mutableStateOf<OwnedGift?>(null) }

    val title = listOf("Costume", "Gifts", "Teleportation", "Crown", "Profile Rings").getOrNull(section) ?: "Shop"
    // Each page keeps its own scroll position
    key(section) {
    ListPage(title = title, onBack = { if (section >= 0) section = -1 else onBack() }) {
        if (section < 0) {
            item {
                Text("Your coins: ${coinText(currentUser.walletCoins)}", style = MaterialTheme.typography.titleMedium)
            }
            item {
                val costumes = shop.data?.let { list -> builtInAvatars.size + list.count { it.enabled } }
                val gifts = giftShop.data?.count { it.enabled }
                ShopBlocks(
                    listOf(
                        ShopBlock("Costume", "\uD83D\uDC55", costumes, Color(0xFF3AA8FF)),
                        ShopBlock("Gifts", "\uD83C\uDF81", gifts, Color(0xFFFF4F9A)),
                        ShopBlock("Teleportation", "\uD83C\uDF00", Teleports.shop.size, Color(0xFFA24BFF)),
                        ShopBlock("Crown", "\uD83D\uDC51", Crowns.shop.size, Color(0xFFFFB300)),
                        ShopBlock("Profile Rings", "\uD83D\uDCAB", null, Color(0xFF00C2A8))
                    )
                ) { section = it }
            }
            return@ListPage
        }
        if (section == 4) {
            ringSection(me, now)
            return@ListPage
        }
        if (section == 3) {
            crownSection(
                me = me,
                state = state,
                owned = crowns,
                now = now,
                coins = currentUser.walletCoins.toLong(),
                busy = busy,
                showMine = showMyCrowns,
                onShowMine = { showMyCrowns = it },
                onBuy = { buyCrown = it },
                onWear = { crown ->
                    viewModel.runAction("Crown put on") { uid -> viewModel.store.wearCrown(uid, crown.id) }
                },
                onTakeOff = {
                    viewModel.runAction("Crown taken off") { uid -> viewModel.store.wearCrown(uid, "") }
                }
            )
            return@ListPage
        }
        if (section == 2) {
            teleportSection(
                me = me,
                state = state,
                purchases = teleports,
                now = now,
                coins = currentUser.walletCoins.toLong(),
                busy = busy,
                onBuy = { buyTeleport = it },
                onWear = { owned ->
                    viewModel.runAction("Teleport applied") { uid ->
                        viewModel.store.wearTeleport(uid, owned.id)
                    }
                },
                onClassic = {
                    viewModel.runAction("Free teleport applied") { uid ->
                        viewModel.store.wearClassicTeleport(uid)
                    }
                }
            )
            return@ListPage
        }
        if (section == 1) {
            giftSection(
                shop = giftShop,
                mine = myGifts,
                showMine = showMyGifts,
                coins = currentUser.walletCoins.toLong(),
                busy = busy,
                onShowMine = { showMyGifts = it },
                section = giftTab,
                onSection = { giftTab = it },
                sections = giftSections,
                isOwner = currentUser.id == com.example.data.local.AppConstants.OWNER_UID,
                onAddSection = { addingSection = true },
                onBuy = { buyGift = it },
                onGive = { giveGift = it },
                onDelete = { deleteGift = it }
            )
            return@ListPage
        }

        val avatar = state.data
        if (avatar == null) {
            item {
                val error = state.error
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
                else LoadingBar()
            }
            return@ListPage
        }

        if (avatar.free == 0) {
            item {
                Text("Choose your FREE avatar", style = MaterialTheme.typography.titleMedium)
                Text(
                    "This is once only, for life. Later, other avatars cost coins and last for some days.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            val knownGender = viewModel.mySettings.value?.gender.orEmpty()
            if (knownGender == "male" || knownGender == "female") {
                item { FreeRow(AvatarLooks.forGender(knownGender)) { chooseFree = it } }
            } else {
                item { FreeRow(listOf(1, 2, 3)) { chooseFree = it } }
                item { FreeRow(listOf(4, 5, 6)) { chooseFree = it } }
            }
            return@ListPage
        }

        val bought = avatar.isBoughtActive(now)
        item {
            SectionCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AvatarImage(avatar.look(me, now), me, "My avatar", Modifier.width(90.dp).height(140.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("You are wearing this avatar", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (bought) "Bought • ${((avatar.until - now) / 86_400_000L) + 1} days left"
                            else "Your free avatar"
                        )
                        if (bought) {
                            OutlinedButton(onClick = {
                                viewModel.runAction("Free avatar applied") { uid ->
                                    viewModel.store.wearFreeAvatar(uid)
                                }
                            }) { Text("Wear free avatar") }
                        }
                    }
                }
            }
        }
        item {
            Text("Costume", style = MaterialTheme.typography.titleMedium)
            Text("Your coins: ${coinText(currentUser.walletCoins)}", style = MaterialTheme.typography.bodySmall)
        }
        shop.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }

        val running = purchases.filter { it.until > now }.associateBy { it.itemId }
        val isLevel16 = com.example.domain.AuthorityEngine.getLevel(currentUser.authorityCoins) >= 16
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("male" to "Male", "female" to "Female", "level16" to "Level 16").forEach { (key, label) ->
                    FilterChip(selected = costumeTab == key, onClick = { costumeTab = key }, label = { Text(label) })
                }
            }
        }
        if (costumeTab == "level16" && !isLevel16) {
            item {
                Text(
                    "\uD83D\uDD12 Level 16 costumes are only for Level 16 users. You can still see them when someone wears one.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            return@ListPage
        }
        val offers = builtInAvatars.filter {
            it.id != AvatarLooks.builtin(avatar.free) &&
                (AvatarLooks.numberOf(it.id) ?: 0) in AvatarLooks.forGender(costumeTab)
        } + shop.data.orEmpty().filter {
            (it.enabled || it.id in running) &&
                (it.section == costumeTab || (it.section.isBlank() && costumeTab != "level16"))
        }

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
                                "${((owned.until - now) / 86_400_000L) + 1} days left",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        when {
                            wearing -> Button(onClick = {}, enabled = false) { Text("Wearing") }
                            owned != null -> Button(onClick = {
                                viewModel.runAction("Avatar applied") { uid ->
                                    viewModel.store.wearAvatar(uid, owned.id)
                                }
                            }) { Text("Put on") }
                            else -> Button(onClick = { confirm = item }, enabled = !busy) { Text("Buy") }
                        }
                    }
                }
            }
        }
    }

    }

    buyCrown?.let { crown ->
        AlertDialog(
            onDismissRequest = { buyCrown = null },
            title = { Text("Buy crown?") },
            text = {
                val free = rememberAdPlay("crown." + crown.id, "Get free") {
                    buyCrown = null
                    if (!busy) {
                        busy = true
                        viewModel.runAction("Crown earned and put on") { uid ->
                            viewModel.store.buyCrownWithAds(uid, crown).also { busy = false }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${crown.name}\n${Crowns.PRICE} Coin • Lifetime")
                    if (free != null) OutlinedButton(onClick = free.run, modifier = Modifier.fillMaxWidth()) { Text(free.label) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    buyCrown = null
                    if (!busy) {
                        busy = true
                        viewModel.runAction("Crown bought and put on") { uid ->
                            viewModel.store.buyCrown(uid, crown).also { busy = false }
                        }
                    }
                }) { Text("Buy") }
            },
            dismissButton = { TextButton(onClick = { buyCrown = null }) { Text("Cancel") } }
        )
    }

    buyTeleport?.let { style ->
        AlertDialog(
            onDismissRequest = { buyTeleport = null },
            title = { Text("Buy teleport?") },
            text = {
                val free = rememberAdPlay("teleport." + style.id, "Get free") {
                    buyTeleport = null
                    if (!busy) {
                        busy = true
                        viewModel.runAction("Teleport earned") { uid ->
                            viewModel.store.buyTeleportWithAds(uid, style).also { busy = false }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${style.name}\n${style.price} Coin • ${Teleports.DAYS} Days")
                    if (free != null) {
                        OutlinedButton(onClick = free.run, modifier = Modifier.fillMaxWidth()) {
                            Text(free.label + if (free.days > 0) " • ${free.days} days" else "")
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    buyTeleport = null
                    if (!busy) {
                        busy = true
                        viewModel.runAction("Teleport bought") { uid ->
                            viewModel.store.buyTeleport(uid, style).also { busy = false }
                        }
                    }
                }) { Text("Buy") }
            },
            dismissButton = { TextButton(onClick = { buyTeleport = null }) { Text("Cancel") } }
        )
    }

    buyGift?.let { gift ->
        AlertDialog(
            onDismissRequest = { buyGift = null },
            title = { Text("Buy gift?") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    GiftPicture(gift.id, gift.image, gift.name, Modifier.size(150.dp), animated = true)
                    Text("${gift.name}\n${gift.price} Coin", textAlign = TextAlign.Center)
                    val free = rememberAdPlay("gift." + gift.id, "Get free") {
                        buyGift = null
                        if (!busy) {
                            busy = true
                            viewModel.runAction("The gift is now in My Gifts") { uid ->
                                viewModel.gifts.buyWithAds(uid, gift).also { busy = false }
                            }
                        }
                    }
                    if (free != null) {
                        OutlinedButton(onClick = free.run, modifier = Modifier.fillMaxWidth()) { Text(free.label) }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    buyGift = null
                    if (!busy) {
                        busy = true
                        viewModel.runAction("The gift is now in My Gifts") { uid ->
                            viewModel.gifts.buy(uid, gift).also { busy = false }
                        }
                    }
                }) { Text("Buy") }
            },
            dismissButton = { TextButton(onClick = { buyGift = null }) { Text("Cancel") } }
        )
    }

    giveGift?.let { gift -> GiveGiftDialog(gift, me, friends) { giveGift = null } }

    deleteGift?.let { gift ->
        AlertDialog(
            onDismissRequest = { deleteGift = null },
            title = { Text("Delete gift?") },
            text = { Text("${gift.name} will be removed forever. Coins are not returned.") },
            confirmButton = {
                Button(onClick = {
                    deleteGift = null
                    viewModel.runAction("Gift deleted") { viewModel.gifts.delete(gift.id) }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteGift = null }) { Text("Cancel") } }
        )
    }

    chooseFree?.let { number ->
        AlertDialog(
            onDismissRequest = { chooseFree = null },
            title = { Text("Avatar $number for life?") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    AvatarImage(AvatarLooks.builtin(number), me, "Avatar $number", Modifier.fillMaxWidth().height(220.dp))
                    Text("The free avatar cannot be changed again.")
                }
            },
            confirmButton = {
                Button(onClick = {
                    chooseFree = null
                    viewModel.runAction("Free avatar chosen") { uid ->
                        viewModel.store.chooseFreeAvatar(uid, number)
                    }
                }) { Text("Yes, this one") }
            },
            dismissButton = { TextButton(onClick = { chooseFree = null }) { Text("Cancel") } }
        )
    }

    confirm?.let { item ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Buy avatar?") },
            text = {
                val free = rememberAdPlay("costume." + item.id, "Get free") {
                    confirm = null
                    if (!busy) {
                        busy = true
                        viewModel.runAction("Avatar earned") { uid ->
                            viewModel.store.buyAvatarWithAds(uid, item).also { busy = false }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${item.name}\n${item.price} Coin • ${item.days} Days")
                    if (free != null) {
                        OutlinedButton(onClick = free.run, modifier = Modifier.fillMaxWidth()) {
                            Text(free.label + if (free.days > 0) " • ${free.days} days" else "")
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    confirm = null
                    if (!busy) {
                        busy = true
                        viewModel.runAction("Avatar bought") { uid ->
                            viewModel.store.buyAvatar(uid, item).also { busy = false }
                        }
                    }
                }) { Text("Buy") }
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


/** The Owner names a new section of the Gift Shop. */
@Composable
fun NewGiftSectionDialog(onDone: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("New gift section") },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(30) }, label = { Text("Section name") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = {
                val label = name
                onDone()
                viewModel.runAction("Section added") { viewModel.gifts.addSection(label) }
            }, enabled = name.isNotBlank()) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } }
    )
}
