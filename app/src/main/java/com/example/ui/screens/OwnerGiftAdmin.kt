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
import androidx.compose.ui.unit.dp
import com.example.data.remote.Gift
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Owner panel: upload gifts with name and price, change, enable or disable, and see sales. */
@Composable
fun GiftAdmin() {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shop = rememberLive("admin_gifts") { viewModel.gifts.observeShop() }
    var refresh by remember { mutableIntStateOf(0) }
    val sales = rememberLoad("admin_gift_sales", refresh) { viewModel.gifts.loadSales() }

    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("1") }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var saving by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Gift?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> picked = uri }

    val items = shop.data.orEmpty()
    val allSales = sales.data.orEmpty()
    val salesByItem = allSales.groupBy { it.itemId }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard {
            Text("Naya Gift", style = MaterialTheme.typography.titleMedium)
            Text(
                "Gift ki picture chunein (transparent PNG behtar hai). App usay khud chhota kar degi " +
                    "taake Info mein achi lage.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(onClick = { picker.launch("image/*") }) {
                Text(if (picked == null) "Picture chunein" else "Picture chun li gayi (dobara chunein)")
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(40) }, label = { Text("Naam") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            DigitsField("Price (coins)", price, 9, Modifier.fillMaxWidth()) { price = it }
            Button(
                onClick = {
                    val uri = picked ?: return@Button
                    saving = true
                    scope.launch {
                        val processed = runCatching {
                            withContext(Dispatchers.Default) { GiftImageProcessor.process(context, uri) }
                        }
                        processed.onFailure {
                            saving = false
                            viewModel.showMessage(it.message ?: "Picture process nahi hui")
                        }
                        processed.onSuccess { image ->
                            viewModel.runAction("Gift shop mein add ho gaya") {
                                viewModel.gifts.saveItem(null, name, price.toLongOrNull() ?: 0L, true, image)
                                    .onSuccess {
                                        name = ""
                                        picked = null
                                    }
                                    .also { saving = false }
                            }
                        }
                    }
                },
                enabled = picked != null && name.isNotBlank() && !saving,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (saving) "Save ho raha hai..." else "Shop mein daalein") }
        }

        Text(
            "Gifts: ${items.size}   Sales: ${allSales.size}   Coins: ${allSales.sumOf { it.price }}",
            style = MaterialTheme.typography.titleSmall
        )
        shop.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        items.forEach { item ->
            SectionCard {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarThumb(item.image, item.name, Modifier.size(52.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${item.price} Coin • Sales: ${salesByItem[item.id]?.size ?: 0}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(checked = item.enabled, onCheckedChange = { on ->
                        viewModel.runAction(if (on) "Gift enable" else "Gift disable") {
                            viewModel.gifts.saveItem(item.id, item.name, item.price, on, null)
                        }
                    })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editing = item }, modifier = Modifier.weight(1f)) { Text("Badlein") }
                    OutlinedButton(onClick = {
                        viewModel.runAction("Gift delete ho gaya") {
                            viewModel.gifts.deleteItem(item.id).onSuccess { refresh++ }
                        }
                    }, modifier = Modifier.weight(1f)) { Text("Delete") }
                }
            }
        }
    }

    editing?.let { item ->
        var newName by remember(item.id) { mutableStateOf(item.name) }
        var newPrice by remember(item.id) { mutableStateOf(item.price.toString()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Gift badlein") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it.take(40) }, label = { Text("Naam") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    DigitsField("Price (coins)", newPrice, 9, Modifier.fillMaxWidth()) { newPrice = it }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val a = newName
                    val b = newPrice.toLongOrNull() ?: 0L
                    editing = null
                    viewModel.runAction("Gift save ho gaya") {
                        viewModel.gifts.saveItem(item.id, a, b, item.enabled, null)
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
}
