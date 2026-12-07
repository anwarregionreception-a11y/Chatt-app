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
import com.example.data.remote.GiftSections
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.example.domain.LiveGifts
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
    var section by remember { mutableStateOf("love") }
    val sections = rememberLive("gift_sections_admin") { viewModel.gifts.observeSections() }.data ?: GiftSections
    var addingSection by remember { mutableStateOf(false) }
    if (addingSection) NewGiftSectionDialog { addingSection = false }
    var collectionPrice by remember { mutableStateOf("2") }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var saving by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Gift?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> picked = uri }

    val items = shop.data.orEmpty()
    val allSales = sales.data.orEmpty()
    val salesByItem = allSales.groupBy { it.itemId }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // The app's own gifts that are not in the shop yet
        val missing = shop.data?.let { list -> LiveGifts.all.count { gift -> list.none { it.id == gift.id } } }
        SectionCard {
            Text("Animated Gifts", style = MaterialTheme.typography.titleMedium)
            Text(
                when (missing) {
                    null -> "Loading..."
                    0 -> "All ${LiveGifts.all.size} animated gifts are in the shop. " +
                        "You can edit or disable each one below."
                    else -> "$missing of ${LiveGifts.all.size} animated gifts are not in the shop yet."
                },
                style = MaterialTheme.typography.bodySmall
            )
            if (missing != null && missing > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiveGifts.all.take(5).forEach {
                        GiftPicture(it.id, null, it.name, Modifier.weight(1f).aspectRatio(1f))
                    }
                }
                DigitsField("Price of each (coins)", collectionPrice, 9, Modifier.fillMaxWidth()) {
                    collectionPrice = it
                }
                Button(
                    onClick = {
                        saving = true
                        viewModel.runAction("Animated gifts added to the shop") {
                            viewModel.gifts.addLiveGifts(collectionPrice.toLongOrNull() ?: 0L)
                                .also { saving = false }
                        }
                    },
                    enabled = !saving && (collectionPrice.toLongOrNull() ?: 0L) >= 1L,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (saving) "Saving..." else "Add $missing animated gifts") }
            }
        }

        SectionCard {
            Text("New Gift", style = MaterialTheme.typography.titleMedium)
            Text(
                "Choose the gift picture (a transparent PNG is best). The app shrinks it " +
                    "so that it looks good in Info. An animated GIF (up to 250 KB) keeps moving.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(onClick = { picker.launch("image/*") }) {
                Text(if (picked == null) "Choose a picture" else "Picture selected (choose again)")
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(40) }, label = { Text("Name") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            DigitsField("Price (coins)", price, 9, Modifier.fillMaxWidth()) { price = it }
            Text("Shop section", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                sections.forEach { (key, label) ->
                    FilterChip(selected = section == key, onClick = { section = key }, label = { Text(label) })
                }
                FilterChip(selected = false, onClick = { addingSection = true }, label = { Text("+") })
            }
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
                            viewModel.showMessage(it.message ?: "Could not process the picture")
                        }
                        processed.onSuccess { image ->
                            viewModel.runAction("Gift added to the shop") {
                                viewModel.gifts.saveItem(null, name, price.toLongOrNull() ?: 0L, true, image, section)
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
            ) { Text(if (saving) "Saving..." else "Add to shop") }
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
                    GiftPicture(item.id, item.image, item.name, Modifier.size(60.dp), animated = true)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${item.price} Coin • ${sections.firstOrNull { it.first == item.section }?.second ?: "No section"} • Sales: ${salesByItem[item.id]?.size ?: 0}",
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
                    OutlinedButton(onClick = { editing = item }, modifier = Modifier.weight(1f)) { Text("Edit") }
                    OutlinedButton(onClick = {
                        viewModel.runAction("Gift deleted") {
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
        var newSection by remember(item.id) { mutableStateOf(item.section) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit gift") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it.take(40) }, label = { Text("Name") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    DigitsField("Price (coins)", newPrice, 9, Modifier.fillMaxWidth()) { newPrice = it }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        sections.forEach { (key, label) ->
                            FilterChip(selected = newSection == key, onClick = { newSection = key }, label = { Text(label) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val a = newName
                    val b = newPrice.toLongOrNull() ?: 0L
                    editing = null
                    viewModel.runAction("Gift saved") {
                        viewModel.gifts.saveItem(item.id, a, b, item.enabled, null, newSection)
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
}
