package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppConstants
import com.example.data.remote.AppTitle
import com.example.data.remote.TitleDirectory
import com.example.data.remote.TitleRight
import kotlinx.coroutines.launch

/** Owner panel: give any of the 25 animated rings to anyone, the Owner included. */
@Composable
fun RingsAdmin() {
    val viewModel = LocalAppViewModel.current
    val me = viewModel.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val rings by com.example.data.remote.RingDirectory.rings.collectAsStateWithLifecycle()
    var userIdText by remember { mutableStateOf("") }
    var targetUid by remember { mutableStateOf(me) }
    var targetLabel by remember { mutableStateOf("Me") }
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Animated rings", style = MaterialTheme.typography.titleLarge)
        Text(
            "Choose who gets the ring (yourself or another User ID), then tap a ring. The ring shows round their Info picture. " +
                "A ring you give replaces the gold VIP ring.",
            style = MaterialTheme.typography.bodySmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                userIdText, { userIdText = it.trim() }, label = { Text("User ID") }, singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                val id = userIdText
                if (id.isBlank()) return@Button
                scope.launch {
                    val rec = viewModel.account.findUserId(id).getOrNull()
                    if (rec == null) viewModel.showMessage("No user with this ID")
                    else { targetUid = rec.uid; targetLabel = id; viewModel.showMessage("Now choosing for $id") }
                }
            }) { Text("Select") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { targetUid = me; targetLabel = "Me" }) { Text("For me") }
            OutlinedButton(onClick = {
                viewModel.runAction("Ring removed") { viewModel.titles.setRing(targetUid, 0) }
            }) { Text("Remove ring") }
        }
        Text(
            "Choosing for: $targetLabel   (current ring: ${rings[targetUid]?.let { "#$it" } ?: "none"})",
            fontWeight = FontWeight.Bold
        )
        val shop = rememberLive("admin_ring_shop") { viewModel.titles.observeRingShop() }.data.orEmpty()
        Text(
            "Tap a ring to give it to the person above. Tap the cart under it to put it in (or take it out of) the " +
                "user shop - users only see the rings with a green cart.",
            style = MaterialTheme.typography.bodySmall
        )
        RingStyles.everything.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { style ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Column(
                            Modifier.clickable {
                                viewModel.runAction("Ring ${style.id} given") { viewModel.titles.setRing(targetUid, style.id) }
                            },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            RingPreview(style.id, 60.dp)
                            Text("${style.id}. ${style.name}", style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                        val inShop = style.id in shop
                        FilterChip(
                            selected = inShop,
                            onClick = {
                                viewModel.runAction(if (inShop) "Removed from shop" else "Added to shop") {
                                    viewModel.titles.setRingInShop(style.id, !inShop)
                                }
                            },
                            label = { Text(if (inShop) "\uD83D\uDED2 In shop" else "\uD83D\uDED2 Add") }
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        LudoPrizesAdmin()
        LudoItemPrizesAdmin()
    }
}

/** Owner panel: make titles with benefits and rights, and give them to people. */
@Composable
fun TitlesAdmin() {
    val viewModel = LocalAppViewModel.current
    val titles by TitleDirectory.titles.collectAsStateWithLifecycle()
    var editId by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("FFC83D") }
    var benefits by remember { mutableStateOf("") }
    var rights by remember { mutableStateOf(setOf<String>()) }
    var userIdText by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun clear() { editId = ""; name = ""; emoji = ""; color = "FFC83D"; benefits = ""; rights = emptySet() }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Titles", style = MaterialTheme.typography.titleLarge)
        Text(
            "Make a title: its name, what it gives, and which rights its holder has. " +
                "Staff titles (Moderator, Cop, Mentor) are given from a person's Info page; a person can hold several titles.",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedTextField(name, { name = it.take(30) }, label = { Text("Title name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(emoji, { emoji = it.take(4) }, label = { Text("Emoji") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(color, { color = it.filter { c -> c.isLetterOrDigit() }.take(6).uppercase() }, label = { Text("Colour (hex)") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(benefits, { benefits = it.take(800) }, label = { Text("Benefits (shown in Support)") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        Text("Rights", style = MaterialTheme.typography.titleMedium)
        TitleRight.entries.forEach { r ->
            Row(
                Modifier.fillMaxWidth().clickable {
                    rights = if (r.name in rights) rights - r.name else rights + r.name
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = r.name in rights, onCheckedChange = { on -> rights = if (on) rights + r.name else rights - r.name })
                Column {
                    Text(r.label, fontWeight = FontWeight.Bold)
                    Text(r.detail, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val t = AppTitle(editId, name, emoji, color, benefits, rights.toList())
                    viewModel.runAction(if (editId.isBlank()) "Title created" else "Title saved") { viewModel.titles.saveTitle(t) }
                    clear()
                },
                enabled = name.isNotBlank(), modifier = Modifier.weight(1f)
            ) { Text(if (editId.isBlank()) "Create title" else "Save changes") }
            if (editId.isNotBlank()) OutlinedButton(onClick = { clear() }) { Text("Cancel") }
        }

        Text("Your titles (${titles.size})", style = MaterialTheme.typography.titleMedium)
        titles.values.sortedBy { it.name.lowercase() }.forEach { t ->
            val c = runCatching { Color(("FF" + t.colorHex).toLong(16)) }.getOrDefault(VipGold)
            SectionCard(accent = c) {
                Text((t.emoji + " " + t.name).trim(), color = c, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                if (t.benefits.isNotBlank()) Text(t.benefits, style = MaterialTheme.typography.bodySmall)
                Text(
                    "Rights: " + (t.rights.mapNotNull { TitleRight.from(it)?.label }.joinToString(", ").ifBlank { "none" }),
                    style = MaterialTheme.typography.labelSmall
                )
                Row {
                    TextButton(onClick = {
                        editId = t.id; name = t.name; emoji = t.emoji; color = t.colorHex; benefits = t.benefits; rights = t.rights.toSet()
                    }) { Text("Edit") }
                    TextButton(onClick = { viewModel.runAction("Title deleted") { viewModel.titles.deleteTitle(t.id) } }) { Text("Delete") }
                }
            }
        }

        Text("Give titles to a person", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(userIdText, { userIdText = it.trim() }, label = { Text("User ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        var holderUid by remember { mutableStateOf<String?>(null) }
        var holderName by remember { mutableStateOf("") }
        val holders by TitleDirectory.holders.collectAsStateWithLifecycle()
        Button(onClick = {
            val id = userIdText
            if (id.isBlank()) return@Button
            scope.launch {
                val rec = viewModel.account.findUserId(id).getOrNull()
                if (rec == null) { viewModel.showMessage("No user with this ID"); return@launch }
                holderUid = rec.uid
                holderName = viewModel.account.loadCard(rec.uid).getOrNull()?.name ?: id
            }
        }) { Text("Find person") }
        holderUid?.let { uid ->
            Text("Titles of $holderName", fontWeight = FontWeight.Bold)
            val mine = holders[uid]?.titleIds.orEmpty()
            titles.values.sortedBy { it.name.lowercase() }.forEach { t ->
                FilterChip(
                    selected = t.id in mine,
                    onClick = {
                        val next = if (t.id in mine) mine - t.id else mine + t.id
                        viewModel.runAction("Titles updated") { viewModel.titles.setHolderTitles(uid, holderName, next) }
                    },
                    label = { Text((t.emoji + " " + t.name).trim()) }
                )
            }
            if (titles.isEmpty()) Text("Create a title first.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Support: what each Owner-made title gives. */
@Composable
fun OwnerTitlesInfo() {
    val titles by TitleDirectory.titles.collectAsStateWithLifecycle()
    if (titles.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        titles.values.sortedBy { it.name.lowercase() }.forEach { t ->
            val c = runCatching { Color(("FF" + t.colorHex).toLong(16)) }.getOrDefault(VipGold)
            SectionCard(accent = c) {
                Text((t.emoji + " " + t.name).trim(), color = c, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                if (t.benefits.isNotBlank()) Text(t.benefits, style = MaterialTheme.typography.bodyMedium)
                val rightsText = t.rights.mapNotNull { TitleRight.from(it)?.detail }
                if (rightsText.isNotEmpty()) Text("Rights: " + rightsText.joinToString("; "), style = MaterialTheme.typography.bodySmall)
                Text("Given by the Owner.", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}


/** Owner panel: the rings a Ludo "Play to win gifts" winner can get (a random one, by chance). */
@Composable
fun LudoPrizesAdmin() {
    val viewModel = LocalAppViewModel.current
    val allPrizes = rememberLive("admin_ludo_prizes") { viewModel.ludo.observePrizes() }.data.orEmpty()
    val prizes = allPrizes.filter { it.kind == "ring" }.associate { it.ring to (it.days to it.weight) }
    var pick by remember { mutableIntStateOf(0) }
    var days by remember { mutableStateOf("7") }
    var weight by remember { mutableStateOf("1") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("🎁 Ludo gifts", style = MaterialTheme.typography.titleLarge)
        Text(
            "The winner of a \"Play to win gifts\" game gets one of these rings at random. Chance: a ring with chance 2 " +
                "comes up twice as often as one with chance 1. The ring lasts the days you set.",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            if (allPrizes.isEmpty()) "No gift chosen yet - winners get nothing until you add some."
            else "Ring gifts now: " + (if (prizes.isEmpty()) "none" else prizes.entries.sortedBy { it.key }.joinToString("  ") {
                "#${it.key} (${it.value.first}d, chance ${it.value.second})"
            }),
            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold
        )
        Text("Tap a ring below, set days and chance, then Save. Tap a gift ring and Remove to take it out.", style = MaterialTheme.typography.bodySmall)
        RingStyles.everything.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { style ->
                    val isPrize = style.id in prizes
                    Column(
                        Modifier.weight(1f).clickable {
                            pick = style.id
                            prizes[style.id]?.let { days = it.first.toString(); weight = it.second.toString() }
                        },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        RingPreview(style.id, 48.dp)
                        Text(
                            (if (isPrize) "🎁" else "") + style.id,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (style.id == pick) FontWeight.Bold else FontWeight.Normal,
                            color = if (style.id == pick) Color(0xFFFFC83D) else Color.Unspecified
                        )
                    }
                }
                repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (pick > 0) {
            Text("Ring #$pick ${RingStyles.everything.firstOrNull { it.id == pick }?.name.orEmpty()}", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(days, { days = it.filter(Char::isDigit).take(4) }, label = { Text("Days") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(weight, { weight = it.filter(Char::isDigit).take(4) }, label = { Text("Chance") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    viewModel.runAction("Gift saved") {
                        viewModel.ludo.setPrize(pick, days.toLongOrNull() ?: 0L, weight.toLongOrNull() ?: 0L)
                    }
                }) { Text("Save as gift") }
                if (pick in prizes) OutlinedButton(onClick = {
                    viewModel.runAction("Gift removed") { viewModel.ludo.removePrize(pick.toString()) }
                }) { Text("Remove") }
            }
        }
    }
}


/** Owner panel: Ludo gifts made of items (keys, balls, tokens, authority, gifts, costumes...) with a quantity. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LudoItemPrizesAdmin() {
    val viewModel = LocalAppViewModel.current
    val all = rememberLive("admin_ludo_prizes") { viewModel.ludo.observePrizes() }.data.orEmpty().filter { it.kind == "deal" }
    val catalog = rememberLive("ludo_admin_catalog") { viewModel.gameShop.observeCatalog() }.data
    val shopItems = catalog?.items ?: com.example.data.remote.GameShop.ITEMS
    val avatarItems = rememberLive("ludo_admin_avatars") { viewModel.store.observeAvatarShop() }.data.orEmpty()
    val giftItems = rememberLive("ludo_admin_gifts") { viewModel.gifts.observeShop() }.data.orEmpty()
    val vaultItems = rememberLive("ludo_admin_vaults") { viewModel.vaults.observeVaults() }.data.orEmpty()
    val nameOf = rememberGrantNames()
    var title by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("1") }
    var group by remember { mutableStateOf("items") }
    var chosen by remember { mutableStateOf(mapOf<String, String>()) }
    val grants = chosen.mapNotNull { (k, v) ->
        val one = k.startsWith("gift:") || k.startsWith("costume:")
        (if (one) 1L else v.toLongOrNull()?.takeIf { it >= 1 })?.let { k to it }
    }.toMap()
    val customCount = grants.keys.count { k -> ':' !in k && k != "authority" && com.example.data.remote.GameShop.ITEMS.none { it.id == k } }
    val vaultCount = grants.keys.count { it.startsWith("vault:") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("🎁 Ludo item gifts", style = MaterialTheme.typography.titleLarge)
        Text(
            "Make a gift of items: Game items (Vault, Skeleton and Diamond keys, Cannon balls, Spin and Premium wheel tokens, " +
                "Claw, Basketball, Crazy Knife tokens, Lottery tickets...), Authority, Costumes, Gifts, Vault tokens - each with a " +
                "quantity. The winner gets one gift at random (a higher Chance comes up more often).",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedTextField(title, { title = it.take(40) }, label = { Text("Gift name (example: 5 Diamond keys)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("items" to "Game items", "authority" to "Authority", "costume" to "Costumes", "gift" to "Gifts", "vault" to "Vault token")
                .forEach { (key, label) -> FilterChip(selected = group == key, onClick = { group = key }, label = { Text(label) }) }
        }
        fun toggle(key: String) { chosen = if (key in chosen) chosen - key else chosen + (key to "1") }
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (group) {
                "items" -> shopItems.forEach { i -> FilterChip(selected = i.id in chosen, onClick = { toggle(i.id) }, label = { Text(i.title) }) }
                "authority" -> FilterChip(selected = "authority" in chosen, onClick = { toggle("authority") }, label = { Text("Authority (stars)") })
                "costume" -> avatarItems.filter { it.enabled }.forEach { c ->
                    FilterChip(selected = "costume:${c.id}" in chosen, onClick = { toggle("costume:${c.id}") }, label = { Text(c.name) })
                }
                "gift" -> giftItems.filter { it.enabled }.forEach { g ->
                    FilterChip(selected = "gift:${g.id}" in chosen, onClick = { toggle("gift:${g.id}") }, label = { Text(g.name) })
                }
                else -> vaultItems.forEach { v ->
                    FilterChip(selected = "vault:${v.id}" in chosen, onClick = { toggle("vault:${v.id}") }, label = { Text(v.name) })
                }
            }
        }
        chosen.forEach { (key, qty) ->
            if (key.startsWith("gift:") || key.startsWith("costume:")) Text("\u2022 ${nameOf(key)} (1)", style = MaterialTheme.typography.bodyMedium)
            else DigitsField("How many: ${nameOf(key)}", qty, 6, Modifier.fillMaxWidth()) { v -> chosen = chosen + (key to v) }
        }
        if (customCount > 1) Text("Use at most one Owner-made item in one gift.", color = MaterialTheme.colorScheme.error)
        if (vaultCount > 1) Text("Use only one vault token in one gift.", color = MaterialTheme.colorScheme.error)
        DigitsField("Chance (1 or more)", weight, 4, Modifier.fillMaxWidth()) { weight = it }
        Button(
            enabled = title.isNotBlank() && grants.isNotEmpty() && customCount <= 1 && vaultCount <= 1 && (weight.toLongOrNull() ?: 0L) >= 1L,
            onClick = {
                viewModel.runAction("Gift added") {
                    viewModel.ludo.addItemPrize(title, grants, weight.toLongOrNull() ?: 1L).also {
                        if (it.isSuccess) { title = ""; chosen = emptyMap(); weight = "1" }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Add this gift") }
        if (all.isEmpty()) Text("No item gifts yet.", style = MaterialTheme.typography.bodySmall)
        all.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("${p.title}  (chance ${p.weight})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    Text(p.grants.entries.joinToString(" + ") { (id, q) -> grantLine(nameOf, id, q) }, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(onClick = { viewModel.runAction("Gift removed") { viewModel.ludo.removePrize(p.id) } }) { Text("Remove") }
            }
        }
    }
}
