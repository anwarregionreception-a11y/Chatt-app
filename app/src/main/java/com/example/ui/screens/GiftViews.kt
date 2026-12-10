package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UserEntity
import com.example.data.remote.Gift
import com.example.data.remote.GiftSections
import androidx.compose.foundation.horizontalScroll
import com.example.data.remote.Live
import com.example.data.remote.OwnedGift

private val GiftGold = Color(0xFFFFD76A)

/** The Gifts section of the Shop: the shop itself, and the gifts this user holds. */
fun LazyListScope.giftSection(
    shop: Live<List<Gift>>,
    mine: Live<List<OwnedGift>>,
    showMine: Boolean,
    coins: Long,
    busy: Boolean,
    onShowMine: (Boolean) -> Unit,
    section: String,
    onSection: (String) -> Unit,
    sections: List<Pair<String, String>>,
    isOwner: Boolean,
    onAddSection: () -> Unit,
    onBuy: (Gift) -> Unit,
    onGive: (OwnedGift) -> Unit,
    onDelete: (OwnedGift) -> Unit
) {
    item {
        BlockTabs(
            listOf(
                BlockTab("Gift Shop", "\uD83C\uDF81", Color(0xFFFF4F9A)),
                BlockTab("My Gifts (${mine.data?.size ?: 0})", "\uD83C\uDF92", Color(0xFFA24BFF))
            ),
            if (showMine) 1 else 0
        ) { onShowMine(it == 1) }
    }
    if (!showMine) {
        item { Text("Your coins: $coins", style = MaterialTheme.typography.bodySmall) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (listOf("" to "All") + sections).forEach { (key, label) ->
                    FilterChip(selected = section == key, onClick = { onSection(key) }, label = { Text(label) })
                }
                if (isOwner) {
                    FilterChip(selected = false, onClick = onAddSection, label = { Text("+") })
                }
            }
        }
        val offers = shop.data.orEmpty().filter { it.enabled && (section.isEmpty() || it.section == section) }
        liveStatus(Live(shop.data?.let { offers }, shop.error), "No gifts in the shop yet")
        // Two large gifts in a row, so that the pictures can be seen well
        items(offers.chunked(2), key = { "shop_${it.first().id}" }) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { gift -> ShopGift(gift, busy, Modifier.weight(1f)) { onBuy(gift) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    } else {
        val pictures = shop.data.orEmpty().associate { it.id to it.image }
        liveStatus(mine, "You have no gifts yet")
        items(mine.data.orEmpty(), key = { "mine_${it.id}" }) { gift ->
            SectionCard {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GiftPicture(gift.itemId, pictures[gift.itemId], gift.name, Modifier.size(76.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(gift.name, style = MaterialTheme.typography.titleSmall)
                        if (gift.fromName.isNotBlank()) {
                            Text("From ${gift.fromName}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onGive(gift) }, modifier = Modifier.weight(1f)) { Text("Give to a friend") }
                    OutlinedButton(onClick = { onDelete(gift) }, modifier = Modifier.weight(1f)) { Text("Delete") }
                }
            }
        }
    }
}

@Composable
private fun ShopGift(gift: Gift, busy: Boolean, modifier: Modifier, onBuy: () -> Unit) {
    Column(
        modifier = modifier
            .glow(accentFor(gift.id), 0.3f)
            .clickable(enabled = !busy, onClick = onBuy)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        GiftPicture(gift.id, gift.image, gift.name, Modifier.size(124.dp), animated = true)
        Text(
            gift.name,
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text("${gift.price} Coin", color = GiftGold, fontWeight = FontWeight.Bold)
        Button(onClick = onBuy, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Buy") }
    }
}

/** Choose which friend gets [gift]. */
@Composable
fun GiveGiftDialog(gift: OwnedGift, myUid: String, friends: List<UserEntity>, onDismiss: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    var chosen by remember { mutableStateOf<UserEntity?>(null) }
    val friend = chosen

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (friend == null) "Give ${gift.name} to whom?" else "Give to ${friend.name}?") },
        text = {
            when {
                friend != null -> Text("${gift.name} will leave your gifts.")
                friends.isEmpty() -> Text("You have no friends yet.")
                else -> Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    friends.forEach { person ->
                        TextButton(onClick = { chosen = person }, modifier = Modifier.fillMaxWidth()) {
                            Text(person.name)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (friend != null) {
                Button(onClick = {
                    onDismiss()
                    viewModel.runAction("Gift given to ${friend.name}") {
                        viewModel.gifts.give(myUid, friend.id, gift.id)
                    }
                }) { Text("Yes, give") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private val GiftPink = Color(0xFFFF4F9A)

/** How many gifts the Info page shows before the section is opened. */
private const val FIRST_GIFTS = 6

/**
 * The Gifts section at the bottom of a person's Info: the newest six, and a tap opens all of
 * them. A friend can be given one of my gifts from here.
 */
@Composable
fun ProfileGifts(
    uid: String,
    name: String,
    myUid: String,
    isFriend: Boolean,
    theirs: Live<List<OwnedGift>>,
    pictures: Map<String, ByteArray?>,
    onSeeAll: () -> Unit
) {
    val viewModel = LocalAppViewModel.current
    var choosing by remember { mutableStateOf(false) }
    val list = theirs.data?.filter { !it.hidden || uid == myUid }
    val canOpen = !list.isNullOrEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glow(GiftPink)
            .clickable(enabled = canOpen, onClick = onSeeAll)
            .testTag("profile_gifts")
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (list == null) "Gifts" else "Gifts (${list.size})",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                modifier = Modifier.weight(1f)
            )
            if (canOpen) Text("See all  \u203A", color = GiftGold, style = MaterialTheme.typography.labelLarge)
        }
        when {
            theirs.error != null -> Text(theirs.error)
            list == null -> LoadingBar()
            list.isEmpty() -> Text("No gifts yet.", color = Color.White.copy(alpha = 0.6f))
            else -> list.take(FIRST_GIFTS).chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { gift -> GiftTile(gift, pictures[gift.itemId], Modifier.weight(1f)) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }

    val theirPrivacy = rememberLive(uid) { viewModel.social.observePrivacy(uid) }.data
    val acceptsGifts = when (theirPrivacy?.giftsFrom ?: "friends") {
        "none" -> false
        "everyone" -> true
        else -> isFriend
    }
    if (uid != myUid && acceptsGifts) {
        GlowButton("\uD83C\uDF81  Give a gift", GiftPink, enabled = true, tag = "give_gift") { choosing = true }
    }

    if (choosing) {
        val mine = rememberLive(myUid) { viewModel.gifts.observeOwned(myUid) }
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("Which gift for $name?") },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    val held = mine.data
                    when {
                        mine.error != null -> Text(mine.error)
                        held == null -> LoadingBar()
                        held.isEmpty() -> Text("You have no gifts. Buy one from Gifts in the Shop.")
                        else -> held.forEach { gift ->
                            TextButton(onClick = {
                                choosing = false
                                viewModel.runAction("Gift given to $name") {
                                    viewModel.gifts.give(myUid, uid, gift.id)
                                }
                            }, modifier = Modifier.fillMaxWidth()) {
                                GiftPicture(gift.itemId, pictures[gift.itemId], gift.name, Modifier.size(44.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(gift.name)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choosing = false }) { Text("Cancel") } }
        )
    }
}

/** Every gift a person holds, newest first, with who gave it. */
@Composable
fun AllGifts(
    gifts: List<OwnedGift>,
    pictures: Map<String, ByteArray?>,
    modifier: Modifier = Modifier,
    /** Set only for a Level 16 person looking at their own gifts: hides or shows a gift in Info. */
    onToggleHidden: ((OwnedGift) -> Unit)? = null
) {
    if (gifts.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No gifts yet.") }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        gridItems(gifts, key = { it.id }) { gift ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GiftTile(gift, pictures[gift.itemId], details = true, dim = gift.hidden)
                if (onToggleHidden != null) {
                    TextButton(onClick = { onToggleHidden(gift) }) {
                        Text(if (gift.hidden) "Hidden \u2013 show" else "Hide from Info", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun GiftTile(
    gift: OwnedGift,
    picture: ByteArray?,
    modifier: Modifier = Modifier,
    details: Boolean = false,
    dim: Boolean = false
) {
    Column(
        modifier = modifier
            .alpha(if (dim) 0.4f else 1f)
            .glow(accentFor(gift.itemId), 0.35f)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        GiftPicture(gift.itemId, picture, gift.name, Modifier.size(84.dp))
        SmallLine(gift.name, Color.White)
        if (details) {
            if (gift.fromName.isNotBlank()) SmallLine("From ${gift.fromName}", GiftGold)
            SmallLine(formatDate(gift.at), Color.White.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun SmallLine(text: String, color: Color) {
    Text(
        text,
        color = color,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center
    )
}
