package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.GameShop
import com.example.data.remote.GameShopEntry
import com.example.data.remote.GameShopItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Owner panel > Game Shop: the price and the picture (PNG or GIF) of every Game Shop item. */
@Composable
fun GameShopAdmin() {
    val viewModel = LocalAppViewModel.current
    val shop = rememberLive("gameShopAdminCatalog") { viewModel.gameShop.observeCatalog() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Game Shop", style = MaterialTheme.typography.titleLarge)
        Text(
            "Set each item's price in coins. A picture can be PNG or GIF (a GIF stays animated, up to 250 KB). " +
                "Ball and Green Light prices are the same as in the Cannon section.",
            style = MaterialTheme.typography.bodySmall
        )
        shop.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        NewItemCard()
        (shop.data?.items ?: GameShop.ITEMS).forEach { item ->
            AdminItem(item, shop.data?.entries?.get(item.id))
        }
    }
}

@Composable
private fun AdminItem(item: GameShopItem, entry: GameShopEntry?) {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var price by remember(entry?.price) { mutableStateOf((entry?.price ?: 0L).toString()) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var saving by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> picked = uri }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                    val bytes = entry?.image
                    if (bytes != null) GiftPicture("shop_${item.id}", bytes, item.title, Modifier.fillMaxSize(), animated = true)
                    else Text("No picture", fontSize = 11.sp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, fontWeight = FontWeight.Bold)
                    Text(item.note, style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                DigitsField("Price (coins)", price, 9, Modifier.weight(1f)) { price = it }
                Button(
                    onClick = {
                        viewModel.runAction("${item.title} price saved") {
                            viewModel.gameShop.setPrice(item.id, price.toLongOrNull() ?: 0L)
                        }
                    }
                ) { Text("Save price") }
            }
            if (item.custom) {
                TextButton(onClick = {
                    viewModel.runAction("${item.title} deleted") { viewModel.gameShop.deleteItem(item.id) }
                }) { Text("Delete this item") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { picker.launch("image/*") }) {
                    Text(if (picked == null) "Choose picture" else "Picture chosen")
                }
                Button(
                    enabled = picked != null && !saving,
                    onClick = {
                        val uri = picked ?: return@Button
                        saving = true
                        scope.launch {
                            val processed = runCatching {
                                withContext(Dispatchers.Default) { GiftImageProcessor.process(context, uri) }
                            }
                            processed.onFailure {
                                saving = false
                                viewModel.showMessage(it.message ?: "Could not process the picture")
                            }
                            processed.onSuccess { image ->
                                viewModel.runAction("${item.title} picture saved") {
                                    viewModel.gameShop.setPicture(item.id, image)
                                        .onSuccess { picked = null }
                                        .also { saving = false }
                                }
                            }
                        }
                    }
                ) { Text(if (saving) "Saving..." else "Save picture") }
                if (entry?.image != null) {
                    TextButton(onClick = {
                        viewModel.runAction("Picture removed") { viewModel.gameShop.removePicture(item.id) }
                    }) { Text("Remove") }
                }
            }
        }
    }
}

/** Adds a new Game Item: it shows in the Game Shop and in everybody's Info > Game items. */
@Composable
private fun NewItemCard() {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var saving by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> picked = uri }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Add a new Game Item", fontWeight = FontWeight.Bold)
            Text(
                "It appears at once in the Game Shop and in every person's Info > Game items.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(title, { title = it.take(30) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(note, { note = it.take(80) }, label = { Text("Short note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            DigitsField("Price (coins)", price, 9, Modifier.fillMaxWidth()) { price = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { picker.launch("image/*") }) {
                    Text(if (picked == null) "Choose picture" else "Picture chosen")
                }
                Button(
                    enabled = title.isNotBlank() && !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            val image = picked?.let { uri ->
                                runCatching { withContext(Dispatchers.Default) { GiftImageProcessor.process(context, uri) } }
                                    .getOrElse { saving = false; viewModel.showMessage(it.message ?: "Could not process the picture"); return@launch }
                            }
                            viewModel.runAction("$title added") {
                                viewModel.gameShop.addItem(title, note, price.toLongOrNull() ?: 0L, image)
                                    .onSuccess { title = ""; note = ""; price = ""; picked = null }
                                    .also { saving = false }
                            }
                        }
                    }
                ) { Text(if (saving) "Saving..." else "Add item") }
            }
        }
    }
}
