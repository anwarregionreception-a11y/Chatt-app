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
    var section by remember { mutableStateOf("male") }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var saving by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<AvatarItem?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> picked = uri }

    val items = shop.data.orEmpty()
    val allSales = sales.data.orEmpty()
    val salesByItem = allSales.groupBy { it.itemId }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard {
            Text("New Avatar", style = MaterialTheme.typography.titleMedium)
            Text(
                "Choose a transparent PNG or WebP picture of a full standing character. " +
                    "The app trims empty space and shrinks it. It does not remove backgrounds. " +
                    "In the Level 16 section you may upload an animated GIF or animated WebP (under 700 KB): it moves on the stage.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(onClick = { picker.launch("image/*") }) {
                Text(if (picked == null) "Choose a picture" else "Picture selected (choose again)")
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(40) }, label = { Text("Name") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("male" to "Male", "female" to "Female", "level16" to "Level 16").forEach { (key, label) ->
                    FilterChip(selected = section == key, onClick = { section = key }, label = { Text(label) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DigitsField("Coins", price, 9, Modifier.weight(1f)) { price = it }
                DigitsField("Days", days, 4, Modifier.weight(1f)) { days = it }
            }
            Button(
                onClick = {
                    val uri = picked ?: return@Button
                    saving = true
                    scope.launch {
                        val processed = runCatching {
                            withContext(Dispatchers.Default) {
                                // Level 16 costumes may be animated (GIF or animated WebP): kept as they are
                                (if (section == "level16") AvatarImageProcessor.processAnimated(context, uri) else null)
                                    ?: AvatarImageProcessor.process(context, uri)
                            }
                        }
                        processed.onFailure {
                            saving = false
                            viewModel.showMessage(it.message ?: "Could not process the picture")
                        }
                        processed.onSuccess { (full, thumb) ->
                            viewModel.runAction("Avatar added to the shop") {
                                viewModel.store.saveAvatarItem(
                                    null, name,
                                    price.toLongOrNull() ?: 0L, days.toLongOrNull() ?: 15L,
                                    true, full, thumb, section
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
            ) { Text(if (saving) "Saving..." else "Add to shop") }
        }

        Text(
            "Uploaded: ${items.size}   Sales: ${allSales.size}   Coins: ${allSales.sumOf { it.price }}",
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            "The app's 6 avatars are always in the shop (1 coin, 15 days).",
            style = MaterialTheme.typography.bodySmall
        )
        teleportSales?.let { (count, coins) ->
            Text("Teleport sales: $count   Coins: $coins", style = MaterialTheme.typography.titleSmall)
        }
        crownSales?.let { (count, coins) ->
            Text("Crown sales: $count   Coins: $coins", style = MaterialTheme.typography.titleSmall)
        }
        OutlinedButton(onClick = { refresh++ }) { Text("Refresh sales") }
        if (shop.data == null && shop.error == null) LoadingBar()
        shop.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        sales.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        items.forEach { item ->
            SectionCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AvatarThumb(item.thumb, item.name, Modifier.width(70.dp).height(110.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall)
                        Text("${item.price} Coin • ${item.days} Days • ${item.section.ifBlank { "male+female" }}", style = MaterialTheme.typography.bodySmall)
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
                        viewModel.runAction("Avatar deleted") { viewModel.store.deleteAvatarItem(item.id) }
                    }, modifier = Modifier.weight(1f)) { Text("Delete") }
                }
            }
        }
    }

    editing?.let { item ->
        var newName by remember(item.id) { mutableStateOf(item.name) }
        var newPrice by remember(item.id) { mutableStateOf(item.price.toString()) }
        var newDays by remember(item.id) { mutableStateOf(item.days.toString()) }
        var newSection by remember(item.id) { mutableStateOf(item.section) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit ${item.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it.take(40) },
                        label = { Text("Name") }, singleLine = true
                    )
                    DigitsField("Coins", newPrice, 9) { newPrice = it }
                    DigitsField("Days", newDays, 4) { newDays = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("male" to "Male", "female" to "Female", "level16" to "Level 16").forEach { (key, label) ->
                            FilterChip(selected = newSection == key, onClick = { newSection = key }, label = { Text(label) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.runAction("Saved") {
                        viewModel.store.saveAvatarItem(
                            item.id, newName,
                            newPrice.toLongOrNull() ?: 0L, newDays.toLongOrNull() ?: 15L,
                            item.enabled, null, null, newSection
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
