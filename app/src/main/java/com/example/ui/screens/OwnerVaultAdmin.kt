@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.remote.Gift
import com.example.data.remote.VaultInfo
import com.example.data.remote.VaultPrize
import com.example.domain.VaultRules
import java.io.ByteArrayOutputStream
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A vault picture is shrunk to fit 480 x 360 (never stretched) and saved small as WebP. */
object VaultImageProcessor {
    private const val MAX_W = 480
    private const val MAX_H = 360
    private const val MAX_BYTES = 90_000

    fun process(context: Context, uri: Uri): ByteArray {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "The picture could not be read" }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_W && bounds.outHeight / (sample * 2) >= MAX_H) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val source = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("The picture could not be read")
        val scale = minOf(MAX_W.toFloat() / source.width, MAX_H.toFloat() / source.height, 1f)
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        return compress(Bitmap.createScaledBitmap(source, width, height, true))
    }

    @Suppress("DEPRECATION")
    private fun compress(bitmap: Bitmap): ByteArray {
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY
        else Bitmap.CompressFormat.WEBP
        var quality = 90
        while (true) {
            val out = ByteArrayOutputStream()
            bitmap.compress(format, quality, out)
            if (out.size() <= MAX_BYTES || quality <= 25) return out.toByteArray()
            quality -= 10
        }
    }
}

private val KindChoices = listOf(
    VaultRules.GIFT to "Gift",
    VaultRules.AUTHORITY to "Authority",
    VaultRules.KNIFE to "Knife token",
    VaultRules.SKELETON to "Skeleton Key",
    VaultRules.DIAMOND to "Diamond Key",
    VaultRules.GOLD to "Gold Cannon Ball",
    VaultRules.FIRE to "Fire Cannon Ball",
    VaultRules.EXPLOSIVE to "Explosive Cannon Ball",
    VaultRules.GREEN to "Green Light",
    VaultRules.SPIN to "Spin token"
)

/**
 * Owner panel: the ten vault slots. For each one: name, picture, price, the chance that a
 * Skeleton or a Diamond key opens it, and up to five prizes (gifts are picked from the gift shop).
 */
@Composable
fun VaultAdmin() {
    val viewModel = LocalAppViewModel.current
    val live = rememberLive("admin_vaults") { viewModel.vaults.observeVaults() }
    val byId = live.data.orEmpty().associateBy { it.id }
    val gifts = rememberLive("admin_vault_gifts") { viewModel.gifts.observeShop() }.data.orEmpty()
    var openSlot by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard {
            Text("Vaults", style = MaterialTheme.typography.titleMedium)
            Text(
                "There are 10 vault slots. Set each one's name, picture, price, Skeleton and Diamond key chance and 5 prizes here. " +
                    "A vault always opens with coins; with a key it opens only by chance.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (live.error != null) Text(live.error, color = MaterialTheme.colorScheme.error)
        for (number in 1..VaultRules.SLOTS) {
            val id = VaultRules.slotId(number)
            VaultSlot(
                id = id,
                number = number,
                vault = byId[id],
                gifts = gifts,
                expanded = openSlot == id,
                onToggle = { openSlot = if (openSlot == id) null else id }
            )
        }
        GiveKeysTool()
    }
}

@Composable
private fun VaultSlot(
    id: String,
    number: Int,
    vault: VaultInfo?,
    gifts: List<Gift>,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember(vault?.name) { mutableStateOf(vault?.name ?: if (number == 1) "Aqua Vault" else "") }
    var price by remember(vault?.priceCents) { mutableStateOf(vault?.let { priceText(it.priceCents) } ?: "1.00") }
    var skeleton by remember(vault?.skeletonChance) { mutableStateOf((vault?.skeletonChance ?: 30L).toString()) }
    var diamond by remember(vault?.diamondChance) { mutableStateOf((vault?.diamondChance ?: 60L).toString()) }
    var enabled by remember(vault?.enabled) { mutableStateOf(vault?.enabled ?: false) }
    var prizes by remember(vault?.prizes) { mutableStateOf(vault?.prizes.orEmpty()) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var picking by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> picked = uri }

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onToggle() },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VaultPicture(vault?.image, Modifier.size(width = 64.dp, height = 48.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Vault $number", style = MaterialTheme.typography.titleSmall)
                Text(
                    when {
                        vault == null -> "Not ready yet"
                        vault.enabled -> "${vault.name} • ${priceText(vault.priceCents)} coin • on"
                        else -> "${vault.name} • off"
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(if (expanded) "\u25B2" else "\u25BC")
        }
        if (expanded) {
            OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                Text(if (picked == null) "Choose the vault picture" else "Picture chosen (tap to choose again)")
            }
            Text(
                "Leave empty to use the Aqua Vault picture. The picture is shrunk automatically.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(30) }, label = { Text("Vault name") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = price, onValueChange = { price = it.filter { c -> c.isDigit() || c == '.' }.take(8) },
                label = { Text("Price (coins, e.g. 3.99)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = skeleton, onValueChange = { skeleton = it.filter(Char::isDigit).take(3) },
                    label = { Text("Skeleton Key chance %") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = diamond, onValueChange = { diamond = it.filter(Char::isDigit).take(3) },
                    label = { Text("Diamond Key chance %") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            Text("Prizes (at most 5)", style = MaterialTheme.typography.labelLarge)
            Text(
                "Chance %: how likely each prize is. They must add up to 100 (now ${prizes.sumOf { it.chance }}). " +
                    "Give big prizes a small %. Leave all empty for equal chances.",
                style = MaterialTheme.typography.bodySmall
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (index in 0 until VaultRules.MAX_PRIZES) {
                    val prize = prizes.getOrNull(index)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (prize != null) PrizeChip(prize, gifts, 52.dp)
                        if (prize != null) {
                            OutlinedTextField(
                                value = if (prize.chance == 0) "" else prize.chance.toString(),
                                onValueChange = { text ->
                                    val value = text.filter { it.isDigit() }.take(3).toIntOrNull() ?: 0
                                    prizes = prizes.mapIndexed { i, old -> if (i == index) old.copy(chance = value.coerceAtMost(100)) else old }
                                },
                                label = { Text("%") },
                                singleLine = true,
                                modifier = Modifier.width(76.dp)
                            )
                        }
                        else OutlinedButton(onClick = { picking = index }, modifier = Modifier.size(52.dp), contentPadding = PaddingValues(0.dp)) {
                            Text("+")
                        }
                        if (prize != null) {
                            Row {
                                TextButton(onClick = { picking = index }, contentPadding = PaddingValues(4.dp)) { Text("Badlein") }
                                TextButton(
                                    onClick = { prizes = prizes.filterIndexed { i, _ -> i != index } },
                                    contentPadding = PaddingValues(4.dp)
                                ) { Text("X") }
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (enabled) "On (users can see it)" else "Off", modifier = Modifier.weight(1f))
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            Button(
                onClick = {
                    val cents = ((price.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                    val chosen = picked
                    saving = true
                    scope.launch {
                        val image = if (chosen != null) {
                            runCatching { withContext(Dispatchers.Default) { VaultImageProcessor.process(context, chosen) } }
                        } else Result.success(null)
                        if (image.isFailure) {
                            saving = false
                            viewModel.showMessage(image.exceptionOrNull()?.message ?: "The picture could not be processed")
                        } else {
                            viewModel.runAction("Vault saved") {
                                viewModel.vaults.saveVault(
                                    id, name, cents,
                                    skeleton.toLongOrNull() ?: 0L, diamond.toLongOrNull() ?: 0L,
                                    enabled, prizes, image.getOrNull(), VaultRules.MAX_PRIZES, true
                                ).onSuccess { picked = null }.also { saving = false }
                            }
                        }
                    }
                },
                enabled = !saving && name.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (saving) "Saving..." else "Save") }
            if (vault != null) {
                OutlinedButton(onClick = {
                    viewModel.runAction("Vault removed") { viewModel.vaults.deleteVault(id) }
                }, modifier = Modifier.fillMaxWidth()) { Text("Remove this vault") }
            }
        }
    }

    picking?.let { index ->
        PrizePicker(
            gifts = gifts,
            onDismiss = { picking = null },
            onPick = { prize ->
                prizes = if (index < prizes.size) prizes.mapIndexed { i, old -> if (i == index) prize.copy(chance = old.chance) else old }
                else (prizes + prize).take(VaultRules.MAX_PRIZES)
                picking = null
            }
        )
    }
}

/** Choose what a vault prize is: a gift from the gift shop, authority, knife tokens or keys. */
@Composable
internal fun PrizePicker(gifts: List<Gift>, onDismiss: () -> Unit, allowNone: Boolean = false, onPick: (VaultPrize) -> Unit) {
    var kind by remember { mutableStateOf(VaultRules.GIFT) }
    var amount by remember { mutableStateOf("1") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a prize") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ((if (allowNone) listOf(VaultRules.NONE to "Nothing (plush toy)") else emptyList()) + KindChoices).forEach { (key, label) ->
                        FilterChip(selected = kind == key, onClick = { kind = key }, label = { Text(label) })
                    }
                }
                if (kind == VaultRules.GIFT) {
                    if (gifts.isEmpty()) Text("There is no gift in the gift shop yet. Add a gift from the Gifts tab first.")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        gifts.filter { it.enabled }.forEach { gift ->
                            Column(
                                modifier = Modifier.clickable { onPick(VaultPrize(VaultRules.GIFT, 1L, gift.id)) },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                PrizeChip(VaultPrize(VaultRules.GIFT, 1L, gift.id), gifts, 52.dp)
                                Text(gift.name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                } else if (kind == VaultRules.NONE) {
                    Text("A plush toy in the machine. If the machine picks it, the player wins nothing.", style = MaterialTheme.typography.bodySmall)
                } else {
                    OutlinedTextField(
                        value = amount, onValueChange = { amount = it.filter(Char::isDigit).take(4) },
                        label = { Text("Kitne") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
        },
        confirmButton = {
            if (kind != VaultRules.GIFT) {
                Button(
                    onClick = { onPick(if (kind == VaultRules.NONE) VaultPrize(VaultRules.NONE, 0L, "") else VaultPrize(kind, (amount.toLongOrNull() ?: 1L).coerceAtLeast(1L), "")) }
                ) { Text("OK") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** The Owner gives Skeleton or Diamond keys to a user (by User ID). */
@Composable
private fun GiveKeysTool() {
    val viewModel = LocalAppViewModel.current
    var userId by remember { mutableStateOf("") }
    var skeleton by remember { mutableStateOf("0") }
    var diamond by remember { mutableStateOf("0") }
    SectionCard {
        Text("Give keys", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = userId, onValueChange = { userId = it.trim().take(20) }, label = { Text("User ID") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = skeleton, onValueChange = { skeleton = it.filter(Char::isDigit).take(5) },
                label = { Text("Skeleton Keys") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = diamond, onValueChange = { diamond = it.filter(Char::isDigit).take(5) },
                label = { Text("Diamond Keys") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
            )
        }
        Button(
            onClick = {
                val id = userId.lowercase()
                val s = skeleton.toLongOrNull() ?: 0L
                val d = diamond.toLongOrNull() ?: 0L
                viewModel.runAction("Keys given") { _ ->
                    val target = viewModel.account.findUserId(id).getOrNull()?.uid
                    if (target == null) Result.failure<Unit>(IllegalStateException("This User ID was not found"))
                    else viewModel.vaults.giveKeys(target, s, d)
                }
            },
            enabled = userId.isNotBlank() && (skeleton != "0" || diamond != "0"),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Give keys") }
    }
}
