package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppConstants
import com.example.data.remote.CloudDonationService
import com.example.data.remote.Donor
import com.example.data.remote.VipDirectory
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val VipGold = Color(0xFFFFC83D)
private val VipGoldDark = Color(0xFFB8860B)

fun usdText(v: Double): String = "$" + String.format(java.util.Locale.US, "%,.2f", v)

/** True while [uid] holds the VIP title. */
@Composable
fun rememberIsVip(uid: String): Boolean {
    val set by VipDirectory.active.collectAsStateWithLifecycle()
    return uid.isNotBlank() && uid in set
}

/** A gold ring that shines: a bright spot circles round it and sparkles twinkle. */
@Composable
fun Modifier.vipShine(vip: Boolean): Modifier {
    if (!vip) return this
    val t by rememberInfiniteTransition(label = "vip").animateFloat(
        0f, 360f, infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart), label = "spin"
    )
    return this.drawWithContent {
        drawContent()
        val w = 7.dp.toPx()
        val r = size.minDimension / 2 - w / 2
        val c = Offset(size.width / 2, size.height / 2)
        rotate(t, c) {
            drawCircle(
                Brush.sweepGradient(listOf(VipGoldDark, VipGold, Color.White, VipGold, VipGoldDark, VipGold, VipGoldDark), c),
                r, c, style = Stroke(w)
            )
        }
        for (k in 0 until 10) {
            val a = (t + k * 36f) * PI / 180.0
            val tw = (sin((t * 2f + k * 70f) * PI / 180.0).toFloat() + 1f) / 2f
            drawCircle(
                Color.White.copy(alpha = 0.25f + 0.75f * tw), (1.5f + 2.5f * tw).dp.toPx(),
                Offset(c.x + cos(a).toFloat() * r, c.y + sin(a).toFloat() * r)
            )
        }
    }
}

/** "VIP name appeared in your Group", in shining animated gold. */
@Composable
fun VipAppeared(text: String) {
    val t by rememberInfiniteTransition(label = "vipText").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse), label = "shine"
    )
    Text(
        "👑 $text 👑",
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        fontWeight = FontWeight.ExtraBold,
        fontSize = (15f + 3f * t).sp,
        style = androidx.compose.ui.text.TextStyle(
            brush = Brush.horizontalGradient(
                listOf(VipGoldDark, VipGold, Color.White.copy(alpha = 0.5f + 0.5f * t), VipGold, VipGoldDark)
            )
        )
    )
}

/** The top of Rating: the donors, the highest donation first. */
@Composable
fun DonorsSection() {
    val viewModel = LocalAppViewModel.current
    val donors = rememberLive("donorsRating") { viewModel.donations.observeDonors() }
    SectionCard(accent = VipGold) {
        Text("💖 Donation - Top Donors", style = MaterialTheme.typography.titleLarge, color = VipGold)
        val list = donors.data.orEmpty().filter { it.usd > 0.0 }
        if (donors.data == null) Text(donors.error ?: "Loading...", style = MaterialTheme.typography.bodySmall)
        else if (list.isEmpty()) Text("No donations yet. Donors are ranked here by what they gave.", style = MaterialTheme.typography.bodySmall)
        list.take(20).forEachIndexed { i, d ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    when (i) { 0 -> "🥇"; 1 -> "🥈"; 2 -> "🥉"; else -> "#${i + 1}" },
                    modifier = Modifier.width(36.dp), fontSize = 18.sp
                )
                Column(Modifier.weight(1f)) {
                    Text(d.name.ifBlank { d.userId }, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (d.isVip()) Text("👑 VIP", color = VipGold, style = MaterialTheme.typography.labelSmall)
                }
                Text(usdText(d.usd), color = VipGold, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The Donation section of the Menu. */
@Composable
fun DonationScreen(onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val me = viewModel.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val mine = rememberLive(me) { viewModel.donations.observeDonor(me) }.data
    var open by remember { mutableStateOf(false) }
    var applying by remember { mutableStateOf(false) }
    ListPage(title = "Donation", onBack = onBack) {
        item {
            SectionCard(accent = VipGold) {
                Text("💖 Help families in need", style = MaterialTheme.typography.titleLarge, color = VipGold)
                Text(
                    "Every donation is used to help poor people in need. Donors are ranked in Rating by the amount they give: " +
                        "the highest donation is at the top and the other donors follow below.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Donors can also receive the VIP title. The Owner records each donation in US dollars.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        item {
            val donor = mine
            val vip = donor?.isVip() == true
            SectionCard(accent = VipGold, modifier = Modifier.clickable { open = !open }) {
                Text("👑 VIP title" + if (vip) "  •  Active" else "", style = MaterialTheme.typography.titleLarge, color = VipGold)
                Text("Your donation: " + usdText(donor?.usd ?: 0.0), style = MaterialTheme.typography.titleMedium)
                when {
                    donor?.permanent == true -> Text("Permanent VIP. Thank you!", color = VipGold)
                    vip -> Text("Active until " + formatDateTime(donor!!.vipUntil))
                    else -> Text("Tap to see how far you are from the permanent title.", style = MaterialTheme.typography.bodySmall)
                }
                if (open) {
                    val given = donor?.usd ?: 0.0
                    val left = (CloudDonationService.PERMANENT_USD - given).coerceAtLeast(0.0)
                    LinearProgressIndicator(
                        progress = { (given / CloudDonationService.PERMANENT_USD).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(10.dp), color = VipGold
                    )
                    Text("Permanent VIP at ${usdText(CloudDonationService.PERMANENT_USD)}. Remaining: ${usdText(left)}")
                }
            }
        }
        item { DonorsSection() }
        item {
            Button(onClick = { applying = true }, modifier = Modifier.fillMaxWidth()) { Text("Apply for VIP") }
        }
    }
    if (applying) VipApplyDialog { applying = false }
}

/** The VIP application form. It goes straight to the Owner. */
@Composable
fun VipApplyDialog(onDismiss: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val settings by viewModel.mySettings.collectAsStateWithLifecycle()
    val userId by viewModel.myUserId.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf(settings?.name.orEmpty()) }
    var country by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var methods by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Apply for VIP") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(60) }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(country, { country = it.take(60) }, label = { Text("Country") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(amount, { amount = it.take(40) }, label = { Text("Amount you will pay (US dollars)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(methods, { methods = it.take(200) }, label = { Text("Payment methods you can use") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Text("The Owner receives this form and will contact you.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && country.isNotBlank() && amount.isNotBlank() && methods.isNotBlank(),
                onClick = {
                    val n = name; val c = country; val a = amount; val m = methods
                    onDismiss()
                    viewModel.runAction("VIP application sent to the Owner") { me ->
                        viewModel.donations.apply(me, n, userId.orEmpty(), c, a, m)
                    }
                }
            ) { Text("Submit") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** The VIP section of Support: the benefits and the way to apply. */
@Composable
fun VipSupportCard() {
    var applying by remember { mutableStateOf(false) }
    SectionCard(accent = VipGold) {
        Text("👑 VIP", style = MaterialTheme.typography.titleLarge, color = VipGold)
        Text(CloudDonationService.VIP_DETAILS, style = MaterialTheme.typography.bodyMedium)
        Text(
            "To apply, fill in your name, country, the amount you will pay and the payment methods you can use. " +
                "The form goes directly to the app Owner, who will contact you.",
            style = MaterialTheme.typography.bodySmall
        )
        Button(onClick = { applying = true }, modifier = Modifier.fillMaxWidth()) { Text("Apply for VIP") }
    }
    if (applying) VipApplyDialog { applying = false }
}

/** Owner panel: donors, their amounts, the VIP title and the applications. */
@Composable
fun DonationAdmin() {
    val viewModel = LocalAppViewModel.current
    val donors = rememberLive("donorsAdmin") { viewModel.donations.observeDonors() }
    val apps = rememberLive("vipAppsAdmin") { viewModel.donations.observeApplications() }
    var userIdText by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun withUser(block: suspend (uid: String, name: String, userId: String) -> Result<Any>, ok: String) {
        val id = userIdText.trim()
        if (id.isBlank()) { viewModel.showMessage("Write the User ID first"); return }
        scope.launch {
            val record = viewModel.account.findUserId(id).getOrNull()
            if (record == null) { viewModel.showMessage("No user with this ID"); return@launch }
            val card = viewModel.account.loadCard(record.uid).getOrNull()
            block(record.uid, card?.name.orEmpty(), card?.userId ?: id)
                .onSuccess { viewModel.showMessage(ok) }
                .onFailure { viewModel.showMessage(it.message ?: "Could not save") }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Donors and VIP", style = MaterialTheme.typography.titleLarge)
        Text(
            "Write the donor's User ID and the total amount they gave in US dollars. Ranking follows the amount. " +
                "The title lasts one week; 1,000,000 dollars makes it permanent.",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedTextField(userIdText, { userIdText = it.trim() }, label = { Text("Donor User ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(amountText, { amountText = it.filter { c -> c.isDigit() || c == '.' }.take(14) }, label = { Text("Total donated (US dollars)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = {
                val usd = amountText.toDoubleOrNull()
                if (usd == null) viewModel.showMessage("Enter the amount in dollars")
                else withUser({ uid, name, id -> viewModel.donations.setDonation(uid, name, id, usd) }, "Donation saved")
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save donation amount") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { withUser({ uid, n, id -> viewModel.donations.giveWeek(uid, n, id) }, "VIP given for one week") }, modifier = Modifier.weight(1f)) { Text("VIP 1 week") }
            OutlinedButton(onClick = { withUser({ uid, n, id -> viewModel.donations.makePermanent(uid, n, id) }, "VIP is permanent") }, modifier = Modifier.weight(1f)) { Text("Permanent") }
        }
        OutlinedButton(onClick = { withUser({ uid, _, _ -> viewModel.donations.takeVip(uid) }, "VIP taken away") }, modifier = Modifier.fillMaxWidth()) { Text("Take VIP away") }

        Text("Applications", style = MaterialTheme.typography.titleMedium)
        if (apps.data == null) Text(apps.error ?: "Loading...", style = MaterialTheme.typography.bodySmall)
        else if (apps.data!!.isEmpty()) Text("No applications.", style = MaterialTheme.typography.bodySmall)
        apps.data.orEmpty().forEach { a ->
            SectionCard(accent = VipGold, modifier = Modifier.clickable { userIdText = a.userId }) {
                Text("${a.name}  (ID: ${a.userId})", fontWeight = FontWeight.Bold)
                Text("Country: ${a.country}")
                Text("Amount: ${a.amount}")
                Text("Methods: ${a.methods}")
                Text(formatDateTime(a.createdAt), style = MaterialTheme.typography.labelSmall)
                Text("Tap the card to put this User ID in the form above.", style = MaterialTheme.typography.labelSmall)
                TextButton(onClick = { viewModel.runAction("Application removed") { viewModel.donations.deleteApplication(a.uid) } }) { Text("Delete application") }
            }
        }

        Text("Donors (${donors.data?.size ?: 0})", style = MaterialTheme.typography.titleMedium)
        donors.data.orEmpty().forEach { d: Donor ->
            Row(Modifier.fillMaxWidth().clickable { userIdText = d.userId; amountText = d.usd.toString() }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(d.name.ifBlank { d.userId } + "  (${d.userId})", fontWeight = FontWeight.Bold)
                    Text(
                        usdText(d.usd) + when {
                            d.permanent -> "  • VIP permanent"
                            d.isVip() -> "  • VIP until " + formatDateTime(d.vipUntil)
                            else -> "  • no VIP"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(onClick = { viewModel.runAction("Donor removed") { viewModel.donations.removeDonor(d.uid) } }) { Text("Remove") }
            }
        }
    }
}

/** "VIP" in gold that keeps shining, shown next to the person's title. */
@Composable
fun VipTag() {
    val t by rememberInfiniteTransition(label = "vipTag").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse), label = "shine"
    )
    Text(
        "VIP",
        fontWeight = FontWeight.ExtraBold,
        fontSize = (15f + 2f * t).sp,
        style = androidx.compose.ui.text.TextStyle(
            brush = Brush.horizontalGradient(
                listOf(VipGoldDark, VipGold, Color.White.copy(alpha = 0.6f + 0.4f * t), VipGold, VipGoldDark)
            ),
            shadow = androidx.compose.ui.graphics.Shadow(VipGold.copy(alpha = 0.5f + 0.4f * t), blurRadius = 10f + 8f * t)
        )
    )
}

@Composable
fun hasTitleRight(uid: String, right: String): Boolean {
    val holders by com.example.data.remote.TitleDirectory.holders.collectAsStateWithLifecycle()
    return holders[uid]?.rights?.contains(right) == true
}

/** The titles the Owner made that this person holds. */
@Composable
fun TitleLabels(uid: String) {
    val holders by com.example.data.remote.TitleDirectory.holders.collectAsStateWithLifecycle()
    val titles by com.example.data.remote.TitleDirectory.titles.collectAsStateWithLifecycle()
    val mine = holders[uid]?.titleIds.orEmpty().mapNotNull { titles[it] }
    if (mine.isEmpty()) return
    Row(
        Modifier.padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        mine.forEach { t ->
            val color = runCatching { Color(("FF" + t.colorHex).toLong(16)) }.getOrDefault(VipGold)
            Text(
                (t.emoji + " " + t.name).trim(), color = color, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}
