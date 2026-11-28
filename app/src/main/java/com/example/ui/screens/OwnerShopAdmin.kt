@file:OptIn(ExperimentalMaterial3Api::class)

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
import com.example.data.remote.BackgroundItem
import com.example.data.remote.BgSale
import com.example.data.remote.CloudGroup
import com.example.data.remote.CloudStoreService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Owner panel: every group with its members, favourites, background and coins spent. */
@Composable
fun GroupsAdmin() {
    val viewModel = LocalAppViewModel.current
    val groupsLive = rememberLive("admin_groups") { viewModel.groups.observeGroups() }
    var refresh by remember { mutableIntStateOf(0) }
    val sales = rememberLoad("admin_sales", refresh) { viewModel.store.loadSales() }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("coins") }

    val groups = groupsLive.data.orEmpty()
    val allSales = sales.data.orEmpty()
    val coinsByGroup = allSales.groupBy { it.groupId }.mapValues { entry -> entry.value.sumOf { it.price } }
    val now = System.currentTimeMillis()

    val shown = groups
        .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
        .sortedWith(
            when (sort) {
                "favourites" -> compareByDescending<CloudGroup> { it.favoriteCount }
                "members" -> compareByDescending<CloudGroup> { it.memberCount }
                else -> compareByDescending<CloudGroup> { coinsByGroup[it.id] ?: 0L }
            }
        )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard {
            Text("Groups: ${groups.size}", style = MaterialTheme.typography.titleMedium)
            Text("Total favourites: ${groups.sumOf { it.favoriteCount }}")
            Text("Background purchases: ${allSales.size}   Coins collected: ${allSales.sumOf { it.price }}")
            Text(
                "Pichli ${allSales.size} sales ginti gayi (zyada se zyada 500).",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(onClick = { refresh++ }) { Text("Refresh") }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(40) },
            label = { Text("Group dhoondein") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("coins" to "Coins", "favourites" to "Favourites", "members" to "Members").forEach { (key, label) ->
                FilterChip(selected = sort == key, onClick = { sort = key }, label = { Text(label) })
            }
        }
        if (groupsLive.data == null && groupsLive.error == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        groupsLive.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        sales.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        shown.forEach { group ->
            val active = group.bgId.isNotBlank() && group.bgUntil > now
            SectionCard {
                Text(group.name, style = MaterialTheme.typography.titleSmall)
                Text("ID: ${group.id}", style = MaterialTheme.typography.labelSmall)
                Text("Owner: ${group.ownerName}")
                Text("Members: ${group.memberCount}   Favourites: ${group.favoriteCount}")
                Text(
                    "Background: " + (if (active) allSales.firstOrNull { it.bgId == group.bgId }?.bgName
                        ?: "Khareeda hua" else "Free (blank)") + "   Weather: ${group.weather}"
                )
                Text("Backgrounds par coins: ${coinsByGroup[group.id] ?: 0L}")
            }
        }
    }
}

/** Owner panel: upload backgrounds, set price and days, enable or disable, and see sales. */
@Composable
fun BackgroundAdmin() {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val catalogue = rememberLive("admin_catalogue") { viewModel.store.observeCatalog() }
    var refresh by remember { mutableIntStateOf(0) }
    val sales = rememberLoad("admin_bg_sales", refresh) { viewModel.store.loadSales() }.data.orEmpty()

    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("1") }
    var days by remember { mutableStateOf("15") }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var saving by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<BackgroundItem?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> picked = uri }

    val items = catalogue.data.orEmpty()
    val salesByBackground = sales.groupBy { it.bgId }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard {
            Text("Naya Background", style = MaterialTheme.typography.titleMedium)
            Text(
                "Koi bhi picture chunein. App khud usay stage ke size (720x312) mein crop aur chhota kar degi. Chaori (landscape) picture behtar hai; upar aur neeche ka hissa kat sakta hai.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(onClick = { picker.launch("image/*") }) {
                Text(if (picked == null) "Picture chunein" else "Picture chun li gayi (dobara chunein)")
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(40) }, label = { Text("Naam") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = description, onValueChange = { description = it.take(200) },
                label = { Text("Description") }, modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = price, onValueChange = { price = it.filter(Char::isDigit).take(9) },
                    label = { Text("Coins") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = days, onValueChange = { days = it.filter(Char::isDigit).take(4) },
                    label = { Text("Din") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            Button(
                onClick = {
                    val uri = picked ?: return@Button
                    saving = true
                    scope.launch {
                        val processed = runCatching {
                            withContext(Dispatchers.Default) { BackgroundImageProcessor.process(context, uri) }
                        }
                        processed.onFailure {
                            saving = false
                            viewModel.showMessage(it.message ?: "Picture process nahi hui")
                        }
                        processed.onSuccess { (full, thumb) ->
                            viewModel.runAction("Background shop mein add ho gaya") {
                                viewModel.store.saveBackground(
                                    null, name, description,
                                    price.toLongOrNull() ?: 0L, days.toLongOrNull() ?: 15L,
                                    true, full, thumb
                                ).onSuccess {
                                    name = ""; description = ""; picked = null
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
            "Total: ${items.size}   Active: ${items.count { it.enabled }}   Disabled: ${items.count { !it.enabled }}",
            style = MaterialTheme.typography.titleSmall
        )
        OutlinedButton(onClick = { refresh++ }) { Text("Sales refresh karein") }
        if (catalogue.data == null && catalogue.error == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        catalogue.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        items.forEach { item ->
            val itemSales: List<BgSale> = salesByBackground[item.id].orEmpty()
            SectionCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ThumbImage(item.thumb, Modifier.width(110.dp).aspectRatio(STAGE_RATIO))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall)
                        Text("${item.price} Coin • ${item.days} Days", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Sales: ${itemSales.size}   Coins: ${itemSales.sumOf { it.price }}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (item.enabled) "Enabled" else "Disabled", modifier = Modifier.weight(1f))
                    Switch(checked = item.enabled, onCheckedChange = { on ->
                        viewModel.runAction(if (on) "Background enable" else "Background disable") {
                            viewModel.store.setBackgroundEnabled(item.id, on)
                        }
                    })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editing = item }, modifier = Modifier.weight(1f)) { Text("Edit") }
                    OutlinedButton(onClick = {
                        viewModel.runAction("Background delete ho gaya") { viewModel.store.deleteBackground(item.id) }
                    }, modifier = Modifier.weight(1f)) { Text("Delete") }
                }
            }
        }
    }

    editing?.let { item ->
        var newName by remember(item.id) { mutableStateOf(item.name) }
        var newDescription by remember(item.id) { mutableStateOf(item.description) }
        var newPrice by remember(item.id) { mutableStateOf(item.price.toString()) }
        var newDays by remember(item.id) { mutableStateOf(item.days.toString()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit ${item.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it.take(40) },
                        label = { Text("Naam") }, singleLine = true)
                    OutlinedTextField(value = newDescription, onValueChange = { newDescription = it.take(200) },
                        label = { Text("Description") })
                    OutlinedTextField(
                        value = newPrice, onValueChange = { newPrice = it.filter(Char::isDigit).take(9) },
                        label = { Text("Coins") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = newDays, onValueChange = { newDays = it.filter(Char::isDigit).take(4) },
                        label = { Text("Din") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val id = item.id
                    val enabled = item.enabled
                    viewModel.runAction("Save ho gaya") {
                        viewModel.store.saveBackground(
                            id, newName, newDescription,
                            newPrice.toLongOrNull() ?: 0L, newDays.toLongOrNull() ?: 15L,
                            enabled, null, null
                        )
                    }
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
}
