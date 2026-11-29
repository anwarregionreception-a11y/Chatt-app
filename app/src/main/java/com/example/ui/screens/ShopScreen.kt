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
import com.example.data.remote.Gift
import com.example.data.remote.Costume
import com.example.data.remote.AvatarState
import kotlinx.coroutines.delay

private val ShopGold = Color(0xFFFFD76A)

/**
 * The shop: free weather for a group, and backgrounds bought with coins.
 * [initialGroupId] is the group it was opened from; from the menu the person picks one of their groups.
 */
@Composable
fun ShopScreen(currentUser: UserEntity, initialGroupId: String?, onBack: () -> Unit, onOpenMyGifts: () -> Unit) {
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

    var tab by remember { mutableIntStateOf(if (initialGroupId != null) 0 else 1) }
    val costumeCatalogue = rememberLive("costume_catalogue") { viewModel.wardrobe.observeCostumes() }
    val myCostumes = rememberLive(me) { viewModel.wardrobe.observeMyCostumes(me) }.data.orEmpty()
    val avatarState = rememberLive(me) { viewModel.wardrobe.observeAvatar(me) }.data ?: AvatarState()
    val giftCatalogue = rememberLive("gift_catalogue") { viewModel.wardrobe.observeGiftCatalogue() }
    var confirmCostume by remember { mutableStateOf<Costume?>(null) }
    var confirmGift by remember { mutableStateOf<Gift?>(null) }
    var purchasedText by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<BackgroundItem?>(null) }
    var preview by remember { mutableStateOf<BackgroundItem?>(null) }
    var bought by remember { mutableStateOf<BackgroundItem?>(null) }
    var busy by remember { mutableStateOf(false) }

    ListPage(title = "Shop", onBack = onBack) {
        item {
            Text("Aap ke coins: ${currentUser.walletCoins}", style = MaterialTheme.typography.titleMedium)
        }
        if (tab == 0 && groupsLive.data != null && myGroups.isEmpty()) {
            item {
                Text("Shop use karne ke liye pehle apna group banayen. Group tab mein \"Naya Group\" dabayen.")
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Backgrounds", "Costume", "Gifts").forEachIndexed { index, label ->
                    FilterChip(selected = tab == index, onClick = { tab = index }, label = { Text(label) })
                }
            }
        }
        if (tab == 0 && group != null) {
        item {
            SectionCard {
                Text("Group chunein", style = MaterialTheme.typography.titleSmall)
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

        item {
            SectionCard {
                Text("Free: Weather", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Group ke stage par mausam. Simple mein koi weather nahi hota.",
                    style = MaterialTheme.typography.bodySmall
                )
                listOf("simple" to "Simple", "snow" to "Snow", "rain" to "Rain").forEach { (key, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, modifier = Modifier.weight(1f))
                        if (group.weather == key) {
                            Text("Active", color = MaterialTheme.colorScheme.primary)
                        } else {
                            OutlinedButton(onClick = {
                                viewModel.runAction("$label lag gaya") {
                                    viewModel.store.setWeather(group.id, key)
                                }
                            }) { Text("Apply") }
                        }
                    }
                }
            }
        }

        item { Text("Backgrounds", style = MaterialTheme.typography.titleMedium) }
        item {
            Text(
                "Har naye group ko free blank background milta hai. Baqi backgrounds coins se milte hain.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (catalogue.error != null) item { Text(catalogue.error, color = MaterialTheme.colorScheme.error) }
        if (catalogue.data == null && catalogue.error == null) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }
        val shop = catalogue.data.orEmpty().filter { it.enabled }
        if (catalogue.data != null && shop.isEmpty()) item { Text("Abhi shop mein koi background nahi") }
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
                                isActive -> "Active • ${daysLeft(running!!, now)} din baqi"
                                running != null -> "Owned • ${daysLeft(running, now)} din baqi"
                                mine.isNotEmpty() -> "Expired"
                                else -> "Naya"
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
                            viewModel.runAction("Background lag gaya") {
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
        if (tab == 1) {
            val ownCatalogue = costumeCatalogue.data.orEmpty().filter { it.enabled }
            val builtIn = (1..6).filter { it != avatarState.base }.map {
                Costume("b$it", "Avatar $it", 1L, 15L, true, null)
            }
            item {
                Text(
                    "Costume 15 din ke liye milta hai. Khatam hone par aap ka free avatar wapas aa jata hai.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (avatarState.base == 0) {
                item { Text("Pehle Menu mein Avatar se apna free avatar chunein.") }
            }
            if (costumeCatalogue.error != null) {
                item { Text(costumeCatalogue.error, color = MaterialTheme.colorScheme.error) }
            }
            items(builtIn + ownCatalogue, key = { it.key }) { costume ->
                val running = myCostumes.firstOrNull { it.key == costume.key && it.until > now }
                val wearing = running != null && avatarState.costumeKey == costume.key &&
                    avatarState.costumeUntil > now
                SectionCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (costume.thumb != null) FitImage(costume.thumb, Modifier.width(80.dp).height(110.dp))
                        else AvatarPicture(costume.key, Modifier.width(80.dp).height(110.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(costume.name, style = MaterialTheme.typography.titleSmall)
                            Text("${costume.price} Coin • ${costume.days} Days", color = ShopGold)
                            Text(
                                when {
                                    wearing -> "Pehna hua • ${daysLeft(running!!.until, now)} din baqi"
                                    running != null -> "Owned • ${daysLeft(running.until, now)} din baqi"
                                    else -> "Naya"
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    when {
                        wearing -> Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                            Text("Pehna hua")
                        }
                        running != null -> Button(onClick = {
                            viewModel.runAction("Costume lag gayi") {
                                viewModel.wardrobe.wearCostume(me, running.id)
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Pehnein") }
                        else -> Button(
                            onClick = { confirmCostume = costume },
                            enabled = avatarState.base != 0 && !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Buy") }
                    }
                }
            }
        }
        if (tab == 2) {
            val shopGifts = giftCatalogue.data.orEmpty().filter { it.enabled }
            item {
                OutlinedButton(onClick = onOpenMyGifts, modifier = Modifier.fillMaxWidth()) { Text("My Gifts") }
            }
            item {
                Text(
                    "Gift khareed kar apne paas rakhein ya kisi friend ko dein. Gift hamesha aap ke paas rehta hai.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (giftCatalogue.data != null && shopGifts.isEmpty()) item { Text("Abhi shop mein koi gift nahi") }
            items(shopGifts, key = { it.id }) { gift ->
                SectionCard {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FitImage(gift.image, Modifier.size(64.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(gift.name, style = MaterialTheme.typography.titleSmall)
                            Text("${gift.price} Coin", color = ShopGold)
                        }
                        Button(onClick = { confirmGift = gift }, enabled = !busy) { Text("Buy") }
                    }
                }
            }
        }
    }

    confirmCostume?.let { costume ->
        AlertDialog(
            onDismissRequest = { confirmCostume = null },
            title = { Text("Costume khareedein?") },
            text = { Text("${costume.name}\n${costume.price} Coin • ${costume.days} Days") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmCostume = null
                        if (!busy) {
                            busy = true
                            viewModel.runAction { uid ->
                                viewModel.wardrobe.buyCostume(uid, costume)
                                    .onSuccess {
                                        purchasedText = "${costume.name}\nCost: ${costume.price} Coin\nDuration: ${costume.days} Days"
                                    }
                                    .also { busy = false }
                            }
                        }
                    },
                    enabled = !busy
                ) { Text("Buy") }
            },
            dismissButton = { TextButton(onClick = { confirmCostume = null }) { Text("Cancel") } }
        )
    }

    confirmGift?.let { gift ->
        AlertDialog(
            onDismissRequest = { confirmGift = null },
            title = { Text("Gift khareedein?") },
            text = { Text("${gift.name}\n${gift.price} Coin") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmGift = null
                        if (!busy) {
                            busy = true
                            viewModel.runAction { uid ->
                                viewModel.wardrobe.buyGift(uid, gift)
                                    .onSuccess {
                                        purchasedText = "${gift.name}\nCost: ${gift.price} Coin\nAb yeh My Gifts mein hai."
                                    }
                                    .also { busy = false }
                            }
                        }
                    },
                    enabled = !busy
                ) { Text("Buy") }
            },
            dismissButton = { TextButton(onClick = { confirmGift = null }) { Text("Cancel") } }
        )
    }

    purchasedText?.let { text ->
        AlertDialog(
            onDismissRequest = { purchasedText = null },
            title = { Text("PURCHASED!", color = ShopGold) },
            text = { Text(text) },
            confirmButton = { Button(onClick = { purchasedText = null }) { Text("OK") } }
        )
    }

    confirm?.let { item ->
        val target = group
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Background khareedein?") },
            text = {
                Text("${item.name}\n${item.price} Coin • ${item.days} Days\nGroup: ${target?.name.orEmpty()}")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirm = null
                        if (target != null && !busy) {
                            busy = true
                            viewModel.runAction { uid ->
                                viewModel.store.buyBackground(target.id, target.name, uid, item)
                                    .onSuccess { bought = item }
                                    .also { busy = false }
                            }
                        }
                    },
                    enabled = target != null && !busy
                ) { Text("Buy") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } }
        )
    }

    preview?.let { item ->
        var picture by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
        var failed by remember(item.id) { mutableStateOf(false) }
        LaunchedEffect(item.id) {
            picture = BackgroundCache.load(context, viewModel.store, item.id)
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
                        failed -> Text("Picture load nahi hui", color = Color.White)
                        else -> CircularProgressIndicator()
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
    val image = remember(bytes) { bytes?.let { BackgroundCache.decode(it) } }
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

/** A picture shown whole inside its box (not cropped), for costumes and gifts. */
@Composable
fun FitImage(bytes: ByteArray?, modifier: Modifier = Modifier) {
    val image = remember(bytes) { bytes?.let { BackgroundCache.decode(it) } }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
