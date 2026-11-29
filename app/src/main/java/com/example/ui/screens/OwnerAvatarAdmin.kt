package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.remote.AvatarItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Owner panel: upload avatars, set price and days, enable or disable, and see sales. */
@Composable
fun AvatarAdmin() {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shop = rememberLive("admin_avatars") { viewModel.store.observeAvatarShop() }
    var refresh by remember { mutableIntStateOf(0) }
    val sales = rememberLoad("admin_avatar_sales", refresh) { viewModel.store.loadAvatarSales() }
    val teleportSales = rememberLoad("admin_teleport_sales", refresh) { viewModel.store.loadTeleportSales() }.data

    val crownSales = rememberLoad("admin_crown_sales", refresh) { viewModel.store.loadCrownSales() }.data

    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("1") }
    var days by remember { mutableStateOf("15") }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var saving by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<AvatarItem?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> picked = uri }

    val items = shop.data.orEmpty()
    val allSales = sales.data.orEmpty()
    val salesByItem = allSales.groupBy { it.itemId }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard {
            Text("Naya Avatar", style = MaterialTheme.typography.titleMedium)
            Text(
                "Transparent (bina background ki) PNG ya WebP picture chunein, poora khara hua character. " +
                    "App khali jagah kaat kar usay khud chhota kar degi. App background nahi hatati.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(onClick = { picker.launch("image/*") }) {
                Text(if (picked == null) "Picture chunein" else "Picture chun li gayi (dobara chunein)")
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(40) }, label = { Text("Naam") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DigitsField("Coins", price, 9, Modifier.weight(1f)) { price = it }
                DigitsField("Din", days, 4, Modifier.weight(1f)) { days = it }
            }
            Button(
                onClick = {
                    val uri = picked ?: return@Button
                    saving = true
                    scope.launch {
                        val processed = runCatching {
                            withContext(Dispatchers.Default) { AvatarImageProcessor.process(context, uri) }
                        }
                        processed.onFailure {
                            saving = false
                            viewModel.showMessage(it.message ?: "Picture process nahi hui")
                        }
                        processed.onSuccess { (full, thumb) ->
                            viewModel.runAction("Avatar shop mein add ho gaya") {
                                viewModel.store.saveAvatarItem(
                                    null, name,
                                    price.toLongOrNull() ?: 0L, days.toLongOrNull() ?: 15L,
                                    true, full, thumb
                                ).onSuccess {
                                    name = ""
                                    picked = null
                                }.also { saving = false }
                            }
                        }
                    }
                },
                enabled = picked != null && name.isNotBlank() && !saving,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (saving) "Save ho raha hai..." else "Shop mein daalein") }
        }

        Text(
            "Uploaded: ${items.size}   Sales: ${allSales.size}   Coins: ${allSales.sumOf { it.price }}",
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            "App ke 6 avatars hamesha shop mein hain (1 coin, 15 din).",
            style = MaterialTheme.typography.bodySmall
        )
        teleportSales?.let { (count, coins) ->
            Text("Teleport sales: $count   Coins: $coins", style = MaterialTheme.typography.titleSmall)
        }
        crownSales?.let { (count, coins) ->
            Text("Crown sales: $count   Coins: $coins", style = MaterialTheme.typography.titleSmall)
        }
        OutlinedButton(onClick = { refresh++ }) { Text("Sales refresh karein") }
        if (shop.data == null && shop.error == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        shop.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        sales.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        items.forEach { item ->
            SectionCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AvatarThumb(item.thumb, item.name, Modifier.width(70.dp).height(110.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall)
                        Text("${item.price} Coin • ${item.days} Days", style = MaterialTheme.typography.bodySmall)
                        val sold = salesByItem[item.id].orEmpty()
                        Text(
                            "Sales: ${sold.size}   Coins: ${sold.sumOf { it.price }}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (item.enabled) "Enabled" else "Disabled", modifier = Modifier.weight(1f))
                    Switch(checked = item.enabled, onCheckedChange = { on ->
                        viewModel.runAction(if (on) "Avatar enable" else "Avatar disable") {
                            viewModel.store.saveAvatarItem(
                                item.id, item.name, item.price, item.days, on, null, null
                            )
                        }
                    })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editing = item }, modifier = Modifier.weight(1f)) { Text("Edit") }
                    OutlinedButton(onClick = {
                        viewModel.runAction("Avatar delete ho gaya") { viewModel.store.deleteAvatarItem(item.id) }
                    }, modifier = Modifier.weight(1f)) { Text("Delete") }
                }
            }
        }
    }

    editing?.let { item ->
        var newName by remember(item.id) { mutableStateOf(item.name) }
        var newPrice by remember(item.id) { mutableStateOf(item.price.toString()) }
        var newDays by remember(item.id) { mutableStateOf(item.days.toString()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit ${item.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it.take(40) },
                        label = { Text("Naam") }, singleLine = true
                    )
                    DigitsField("Coins", newPrice, 9) { newPrice = it }
                    DigitsField("Din", newDays, 4) { newDays = it }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.runAction("Save ho gaya") {
                        viewModel.store.saveAvatarItem(
                            item.id, newName,
                            newPrice.toLongOrNull() ?: 0L, newDays.toLongOrNull() ?: 15L,
                            item.enabled, null, null
                        )
                    }
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun DigitsField(
    label: String,
    value: String,
    length: Int,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit).take(length)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}
