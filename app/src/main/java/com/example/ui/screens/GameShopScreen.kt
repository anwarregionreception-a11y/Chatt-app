package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.UserEntity
import com.example.data.remote.GameShop
import com.example.data.remote.GameShopEntry
import com.example.data.remote.GameShopItem
import com.example.data.remote.VaultKeys
import com.example.domain.CannonRules
import kotlinx.coroutines.flow.flowOf

private val GameGold = Color(0xFFFFD76A)

private fun itemEmoji(id: String) = when (id) {
    "gold" -> "🟡"
    "fire" -> "🔥"
    "explosive" -> "💥"
    "green" -> "🚦"
    "skeleton" -> "💀"
    else -> "💎"
}

/** Balls, Green Light and Vault keys: pick 1, 5 or 10, tap + to add more, or type any amount. */
@Composable
fun GameShopScreen(currentUser: UserEntity, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val me = viewModel.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val shop = rememberLive("gameShopCatalog") { viewModel.gameShop.observeCatalog() }
    val stock = rememberLive(me) { viewModel.gameShop.observeStock(me) }.data.orEmpty()
    val keys = rememberLive(me) { viewModel.gameShop.observeKeys(me) }.data ?: VaultKeys()
    val cannon = rememberLive(me) { if (me.isEmpty()) flowOf<com.example.data.remote.Live<com.example.data.remote.Maybe<com.example.data.remote.CannonState>>>() else viewModel.cannon.observe(me) }
        .data?.value
    val entries = shop.data?.entries.orEmpty()

    ListPage(title = "Game Shop", onBack = onBack) {
        item {
            Text("Your coins: ${coinText(currentUser.walletCoins)}", style = MaterialTheme.typography.titleMedium)
        }
        if (shop.error != null) item { Text(shop.error!!, color = MaterialTheme.colorScheme.error) }
        items(shop.data?.items ?: GameShop.ITEMS, key = { it.id }) { item ->
            val entry = entries[item.id]
            val owned = when (item.id) {
                "skeleton" -> keys.skeleton
                "diamond" -> keys.diamond
                else -> if (item.custom) stock[item.id] ?: 0L else cannon?.count(item.id) ?: 0L
            }
            val free = rememberAdPlay("item.${item.id}", "Get 1 free") {
                viewModel.runAction("1 ${item.title} earned") { uid ->
                    if (item.custom || item.id == "skeleton" || item.id == "diamond") viewModel.gameShop.itemWithAds(uid, item.id)
                    else viewModel.cannon.ensure(uid).fold(
                        onSuccess = { viewModel.cannon.buyWithAds(uid, item.id) },
                        onFailure = { e -> Result.failure(e) }
                    )
                }
            }
            ItemCard(item, entry, owned, currentUser.walletCoins, free) { quantity ->
                if (item.custom) {
                    viewModel.runAction("$quantity ${item.title} bought") {
                        viewModel.gameShop.buyCustom(it, item.id, quantity)
                    }
                } else if (item.id == "skeleton" || item.id == "diamond") {
                    viewModel.runAction("$quantity ${item.title} bought") {
                        viewModel.gameShop.buyKey(it, item.id, quantity)
                    }
                } else {
                    viewModel.runAction("$quantity ${item.title} bought") { uid ->
                        viewModel.cannon.ensure(uid).fold(
                            onSuccess = { viewModel.cannon.buy(uid, item.id, quantity) },
                            onFailure = { e -> Result.failure(e) }
                        )
                    }
                }
            }
        }
        item {
            Text(
                "Balls and Green Light are used in Cannon. Keys open Aqua Vaults. " +
                    "The Owner sets the prices.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun ItemCard(
    item: GameShopItem,
    entry: GameShopEntry?,
    owned: Long,
    coins: Long,
    free: AdPlay? = null,
    onBuy: (Long) -> Unit
) {
    val price = entry?.price ?: 0L
    var amount by remember { mutableStateOf("1") }
    var step by remember { mutableLongStateOf(1L) }
    val quantity = amount.toLongOrNull() ?: 0L
    val valid = quantity in 1L..GameShop.MAX_QUANTITY
    val cost = price * quantity

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    val bytes = entry?.image
                    if (bytes != null) GiftPicture("shop_${item.id}", bytes, item.title, Modifier.fillMaxSize(), animated = true)
                    else Text(itemEmoji(item.id), fontSize = 38.sp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(item.note, style = MaterialTheme.typography.bodySmall)
                    Text(
                        if (price > 0) "$price coin${if (price > 1) "s" else ""} each" else "Price not set yet",
                        color = GameGold, style = MaterialTheme.typography.bodyMedium
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("You have", style = MaterialTheme.typography.labelSmall)
                    Text("$owned", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(1L, 5L, 10L).forEach { pack ->
                    FilterChip(
                        selected = quantity == pack && step == pack,
                        onClick = { step = pack; amount = pack.toString() },
                        label = { Text("$pack") }
                    )
                }
                // + adds the last chosen pack again: 10, then 20, then 30...
                FilledTonalButton(
                    onClick = {
                        val next = (quantity + step).coerceAtMost(GameShop.MAX_QUANTITY)
                        amount = next.toString()
                    },
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) { Text("+${step}") }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { text -> amount = text.filter(Char::isDigit).take(4) },
                    label = { Text("Quantity") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Button(
                onClick = { onBuy(quantity) },
                enabled = price > 0 && valid && coins >= cost,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    when {
                        price <= 0 -> "Not for sale yet"
                        !valid -> "Quantity: 1 to ${GameShop.MAX_QUANTITY}"
                        coins < cost -> "Not enough coins ($cost)"
                        else -> "Buy $quantity for $cost coins"
                    }
                )
            }
            if (free != null) {
                OutlinedButton(onClick = free.run, modifier = Modifier.fillMaxWidth()) { Text(free.label) }
            }
        }
    }
}
