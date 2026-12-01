@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.Gift
import com.example.domain.CannonConfig
import com.example.domain.CannonPrize
import com.example.domain.CannonRules
import java.util.Locale

private val ListTabs = listOf(
    BlockTab("Barrels", "🛢️", Color(0xFFE0914F)),
    BlockTab("Armored", "⚙️", Color(0xFF9FB4CC)),
    BlockTab("Gold Armored", "👑", Color(0xFFFFC94A))
)

private val PRIZE_TYPES = listOf("gift" to "Gift", "item" to "Game item", "star" to "Authority", "coin" to "Coins")

/** The Silver Star has its own barrel, so it cannot be put into a list. */
private val LIST_STARS = CannonRules.STARS.keys.filter { it != CannonRules.SILVER }

/** Owner panel: the price of every ball and what the barrels of the Cannon game hold. */
@Composable
fun CannonAdmin() {
    val viewModel = LocalAppViewModel.current
    val saved = rememberLive("admin_cannon") { viewModel.cannon.observeConfig() }
    val loaded = saved.data
    if (loaded == null) {
        Text(saved.error ?: "Loading...")
    } else {
        // The form starts from what is saved and is then edited here
        val start = remember { loaded.value }
        CannonForm(start)
    }
}

@Composable
private fun CannonForm(start: CannonConfig?) {
    val viewModel = LocalAppViewModel.current
    val shop = rememberLive("admin_cannon_gifts") { viewModel.gifts.observeShop() }
    val gifts = shop.data.orEmpty()

    var prices by remember {
        mutableStateOf(CannonRules.SHOP.associateWith { ball ->
            start?.price(ball)?.takeIf { it > 0 }?.toString().orEmpty()
        })
    }
    var lists by remember {
        mutableStateOf(CannonRules.LISTS.associateWith { start?.list(it).orEmpty() })
    }
    var tab by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Int?>(null) } // place in the list that is being chosen
    var changed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val setup = CannonConfig(
        prices = prices.mapValues { it.value.toLongOrNull() ?: 0L },
        barrel = lists.getValue(CannonRules.NORMAL),
        armored = lists.getValue(CannonRules.ARMORED),
        goldArmored = lists.getValue(CannonRules.GOLD_ARMORED)
    )
    val name = CannonRules.LISTS[tab]
    val list = lists.getValue(name)

    fun put(next: List<CannonPrize>) {
        lists = lists + (name to next)
        changed = true
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard {
            Text("Ball prices (coins)", style = MaterialTheme.typography.titleMedium)
            CannonRules.SHOP.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { ball ->
                        DigitsField(
                            CannonRules.ballName(ball).removeSuffix(" Cannon Ball"),
                            prices.getValue(ball), 6, Modifier.weight(1f).testTag("cannon_price_$ball")
                        ) {
                            prices = prices + (ball to it)
                            changed = true
                        }
                    }
                }
            }
            Text(
                "One Gold or Fire ball can win up to 4 barrels, one Explosive ball every barrel (up to 10).",
                style = MaterialTheme.typography.bodySmall
            )
            CannonAdvice(setup)
        }

        BlockTabs(ListTabs, tab) { tab = it }
        SectionCard {
            Text(
                "${ListTabs[tab].title} rewards: ${list.size} of ${CannonRules.SLOTS}",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                if (name == CannonRules.NORMAL) "Each wooden barrel shows one of these rewards."
                else "Breaking this barrel gives one of these rewards at random.",
                style = MaterialTheme.typography.bodySmall
            )
            list.forEachIndexed { index, prize ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PrizePicture(prize, gifts, Modifier.size(40.dp))
                    Text(
                        prizeText(prize, gifts), modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    TextButton(onClick = { editing = index }) { Text("Change") }
                    TextButton(onClick = { put(list.filterIndexed { i, _ -> i != index }) }) { Text("Remove") }
                }
            }
            if (list.size < CannonRules.SLOTS) {
                OutlinedButton(
                    onClick = { editing = list.size },
                    modifier = Modifier.fillMaxWidth().testTag("cannon_add")
                ) { Text("Add reward") }
            }
        }

        if (!setup.isReady) {
            Text(
                "To open the game, set all four prices and add at least one reward to each of the three lists.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall
            )
        } else if (changed) {
            Text("Press Save to use your changes.", style = MaterialTheme.typography.bodySmall)
        }
        GlowButton(
            if (saving) "Saving..." else "Save Cannon game", Color(0xFF3FBF5F),
            setup.isReady && !saving, "cannon_save"
        ) {
            saving = true
            viewModel.runAction("Cannon game saved") {
                viewModel.cannon.saveConfig(setup)
                    .onSuccess { changed = false }
                    .also { saving = false }
            }
        }
    }

    editing?.let { place ->
        PrizeDialog(
            current = list.getOrNull(place),
            gifts = gifts,
            onDismiss = { editing = null }
        ) { prize ->
            editing = null
            put(if (place < list.size) list.mapIndexed { i, old -> if (i == place) prize else old } else list + prize)
        }
    }
}

/** Warns the Owner when the prices let players win more than they pay. */
@Composable
private fun CannonAdvice(setup: CannonConfig) {
    val average = if (setup.barrel.isEmpty()) 0.0
    else setup.barrel.sumOf { if (it.type == "coin") it.amount else 0L }.toDouble() / setup.barrel.size
    val gold = setup.price(CannonRules.GOLD)
    val explosive = setup.price(CannonRules.EXPLOSIVE)
    val silver = CannonRules.STARS.getValue(CannonRules.SILVER)
    if (average > 0) {
        Text(
            "Coins in wooden barrels: ${String.format(Locale.US, "%.2f", average)} on average per barrel.",
            style = MaterialTheme.typography.bodySmall
        )
    }
    if (gold > 0 && average * CannonRules.shotClaims(CannonRules.GOLD) >= gold) {
        Text(
            "Warning: players can win more coins than a Gold ball costs.",
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall
        )
    }
    if (explosive in 1L..silver) {
        Text(
            "Warning: every Explosive ball wins the Silver Star ($silver authority). " +
                "Its price should be well above $silver coins.",
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall
        )
    } else {
        Text(
            "The Silver Star ($silver authority) is always on the board. An Explosive ball always wins it, " +
                "and Gold and Fire balls can reach it.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

private fun prizeText(prize: CannonPrize, gifts: List<Gift>): String = when (prize.type) {
    "coin" -> "${prize.amount} Coin"
    "item" -> "${CannonRules.ballName(prize.id)} x${prize.amount}"
    "star" -> "${CannonRules.starName(prize.id)} (+${CannonRules.STARS[prize.id] ?: 0})"
    else -> gifts.find { it.id == prize.id }?.name ?: "Gift that is no longer in the shop"
}

@Composable
private fun PrizePicture(prize: CannonPrize, gifts: List<Gift>, modifier: Modifier) {
    if (prize.type == "gift") {
        val gift = gifts.find { it.id == prize.id }
        GiftPicture(prize.id, gift?.image, gift?.name.orEmpty(), modifier)
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                when {
                    prize.type == "coin" -> "🪙"
                    prize.type == "star" -> "⭐"
                    prize.id == CannonRules.GOLD -> "🟡"
                    prize.id == CannonRules.FIRE -> "🔥"
                    prize.id == CannonRules.EXPLOSIVE -> "💣"
                    prize.id == CannonRules.GREEN -> "🟢"
                    else -> "🔪"
                },
                fontSize = 22.sp, textAlign = TextAlign.Center
            )
        }
    }
}

/** Chooses one reward: a shop gift, a game item, an authority star or coins. */
@Composable
private fun PrizeDialog(
    current: CannonPrize?,
    gifts: List<Gift>,
    onDismiss: () -> Unit,
    onChoose: (CannonPrize) -> Unit
) {
    var type by remember { mutableStateOf(current?.type ?: "gift") }
    var id by remember { mutableStateOf(current?.id.orEmpty()) }
    var amount by remember { mutableStateOf((current?.amount ?: 1L).toString()) }
    val number = amount.toLongOrNull() ?: 0L

    val choice: CannonPrize? = when (type) {
        "gift" -> if (gifts.any { it.id == id }) CannonPrize(type, id, 1L) else null
        "star" -> if (id in LIST_STARS) CannonPrize(type, id, 1L) else null
        "item" -> if (id in CannonRules.ITEMS && number >= 1L) CannonPrize(type, id, number) else null
        else -> if (number >= 1L) CannonPrize(type, "", number) else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a reward") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PRIZE_TYPES.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (key, title) ->
                            FilterChip(
                                selected = type == key,
                                onClick = {
                                    if (type != key) {
                                        type = key
                                        id = ""
                                    }
                                },
                                label = { Text(title) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                if (type == "item" || type == "coin") {
                    DigitsField(
                        if (type == "coin") "Coins" else "How many", amount, 5, Modifier.fillMaxWidth()
                    ) { amount = it }
                }
                val options: List<CannonPrize> = when (type) {
                    "gift" -> gifts.map { CannonPrize(type, it.id, 1L) }
                    "star" -> LIST_STARS.map { CannonPrize(type, it, 1L) }
                    "item" -> CannonRules.ITEMS.map { CannonPrize(type, it, number.coerceAtLeast(1L)) }
                    else -> emptyList()
                }
                if (type == "gift" && gifts.isEmpty()) {
                    Text("There are no gifts yet. Add them in Owner panel > Gifts.")
                }
                Column(
                    modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())
                ) {
                    options.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(selected = id == option.id) { id = option.id }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = id == option.id, onClick = null)
                            PrizePicture(option, gifts, Modifier.size(36.dp))
                            Text(
                                if (type == "item") CannonRules.ballName(option.id) else prizeText(option, gifts),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { choice?.let(onChoose) }, enabled = choice != null) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
