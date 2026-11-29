package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.local.UserEntity
import com.example.data.remote.Gift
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
    onBuy: (Gift) -> Unit,
    onGive: (OwnedGift) -> Unit,
    onDelete: (OwnedGift) -> Unit
) {
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !showMine, onClick = { onShowMine(false) }, label = { Text("Dukaan") })
            FilterChip(
                selected = showMine,
                onClick = { onShowMine(true) },
                label = { Text("Mere Gifts (${mine.data?.size ?: 0})") }
            )
        }
    }
    if (!showMine) {
        item { Text("Aap ke coins: $coins", style = MaterialTheme.typography.bodySmall) }
        val offers = shop.data.orEmpty().filter { it.enabled }
        liveStatus(Live(shop.data?.let { offers }, shop.error), "Abhi shop mein koi gift nahi")
        items(offers, key = { "shop_${it.id}" }) { gift ->
            SectionCard {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarThumb(gift.image, gift.name, Modifier.size(64.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(gift.name, style = MaterialTheme.typography.titleSmall)
                        Text("${gift.price} Coin", color = GiftGold)
                    }
                    Button(onClick = { onBuy(gift) }, enabled = !busy) { Text("Khareedein") }
                }
            }
        }
    } else {
        val pictures = shop.data.orEmpty().associate { it.id to it.image }
        liveStatus(mine, "Aap ke paas abhi koi gift nahi")
        items(mine.data.orEmpty(), key = { "mine_${it.id}" }) { gift ->
            SectionCard {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarThumb(pictures[gift.itemId], gift.name, Modifier.size(56.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(gift.name, style = MaterialTheme.typography.titleSmall)
                        if (gift.fromName.isNotBlank()) {
                            Text("${gift.fromName} ki taraf se", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onGive(gift) }, modifier = Modifier.weight(1f)) { Text("Friend ko dein") }
                    OutlinedButton(onClick = { onDelete(gift) }, modifier = Modifier.weight(1f)) { Text("Delete") }
                }
            }
        }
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
        title = { Text(if (friend == null) "${gift.name} kis ko dein?" else "${friend.name} ko dein?") },
        text = {
            when {
                friend != null -> Text("${gift.name} aap ke paas se chala jayega.")
                friends.isEmpty() -> Text("Abhi aap ka koi friend nahi.")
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
                    viewModel.runAction("Gift ${friend.name} ko de diya") {
                        viewModel.gifts.give(myUid, friend.id, gift.id)
                    }
                }) { Text("Haan, dein") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** The gifts shown small in a person's Info. A friend can be given one of my gifts from here. */
@Composable
fun ProfileGifts(uid: String, name: String, myUid: String, isFriend: Boolean) {
    val viewModel = LocalAppViewModel.current
    val theirs = rememberLive(uid) { viewModel.gifts.observeOwned(uid) }.data.orEmpty()
    val shop = rememberLive("gift_shop") { viewModel.gifts.observeShop() }.data.orEmpty()
    val pictures = shop.associate { it.id to it.image }
    var choosing by remember { mutableStateOf(false) }

    if (theirs.isNotEmpty()) {
        Text("Gifts (${theirs.size})", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            theirs.take(30).forEach { gift ->
                AvatarThumb(pictures[gift.itemId], gift.name, Modifier.size(34.dp))
            }
        }
    }
    if (uid != myUid && isFriend) {
        OutlinedButton(onClick = { choosing = true }, modifier = Modifier.fillMaxWidth()) { Text("Gift dein") }
    }

    if (choosing) {
        val mine = rememberLive(myUid) { viewModel.gifts.observeOwned(myUid) }
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("$name ko kaun sa gift dein?") },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    val list = mine.data
                    when {
                        mine.error != null -> Text(mine.error)
                        list == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        list.isEmpty() -> Text("Aap ke paas koi gift nahi. Shop mein Gifts se khareedein.")
                        else -> list.forEach { gift ->
                            TextButton(onClick = {
                                choosing = false
                                viewModel.runAction("Gift $name ko de diya") {
                                    viewModel.gifts.give(myUid, uid, gift.id)
                                }
                            }, modifier = Modifier.fillMaxWidth()) {
                                AvatarThumb(pictures[gift.itemId], gift.name, Modifier.size(32.dp))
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
