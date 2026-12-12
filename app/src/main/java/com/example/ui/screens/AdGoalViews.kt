package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.domain.Crowns
import com.example.domain.Teleports
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** A reward that is earned with video ads: the button text and what happens when it is pressed. */
class AdPlay(val label: String, val ads: Long, val days: Long, val run: () -> Unit)

/**
 * The Owner decides how many ads a reward needs (adGoals/[key]). Returns null when the reward is
 * not offered with ads. Every press shows one ad and saves it; when enough ads are saved,
 * [onReward] is called (it must spend them, see AdTicket).
 */
@Composable
fun rememberAdPlay(key: String, title: String, onReward: () -> Unit): AdPlay? {
    val vm = LocalAppViewModel.current
    val uid = vm.currentUserId.collectAsStateWithLifecycle().value.orEmpty()
    val goals = rememberLive("adGoals") { vm.adGoals.observeGoals() }.data.orEmpty()
    val progress = rememberLive("adProgress_$uid") { vm.adGoals.observeProgress(uid) }.data.orEmpty()
    val adGate = rememberAdGate(strict = true)
    val scope = rememberCoroutineScope()
    val goal = goals[key]?.takeIf { it.ads > 0L }
    if (goal == null || uid.isBlank()) return null
    val count = progress[key] ?: 0L
    val label = if (goal.ads <= 1L) "📺 $title (watch 1 ad)"
    else "📺 $title - watch ${goal.ads} ads (${minOf(count, goal.ads)}/${goal.ads})"
    return AdPlay(label, goal.ads, goal.days) {
        if (count >= goal.ads) onReward()
        else adGate({
            scope.launch {
                vm.adGoals.addAd(uid, key)
                    .onSuccess { n ->
                        if (n >= goal.ads) onReward()
                        else vm.showMessage("Ad $n of ${goal.ads} done. ${goal.ads - n} more to go (your progress is saved).")
                    }
                    .onFailure { vm.showMessage(it.message ?: "Could not save the ad") }
            }
        }) { vm.showMessage("No video ad could be shown. ${com.example.ads.AdsManager.lastError}") }
    }
}

private class GoalRow(val key: String, val title: String)
private class GoalSection(val icon: String, val name: String, val needsDays: Boolean, val note: String, val rows: List<GoalRow>)

/** Owner panel: how many video ads every reward needs (0 = not offered with ads), grouped by kind. */
@Composable
fun AdGoalsAdmin() {
    val vm = LocalAppViewModel.current
    val scope = rememberCoroutineScope()
    val goals = rememberLive("admin_adGoals") { vm.adGoals.observeGoals() }.data.orEmpty()
    val vaults = rememberLive("admin_goal_vaults") { vm.vaults.observeVaults() }.data.orEmpty().sortedBy { it.id }
    val costumes = rememberLive("admin_goal_costumes") { vm.store.observeAvatarShop() }.data.orEmpty()
    val gifts = rememberLive("admin_goal_gifts") { vm.gifts.observeShop() }.data.orEmpty()
    val backgrounds = rememberLive("admin_goal_bgs") { vm.store.observeCatalog() }.data.orEmpty()
    val items = rememberLive("admin_goal_items") { vm.gameShop.observeCatalog() }.data?.items
        ?: com.example.data.remote.GameShop.ITEMS

    fun vaultRows(prefix: String?) = vaults.filter { v ->
        val special = listOf("claw", "hoop", "wheel").any { v.id.startsWith(it) }
        if (prefix == null) !special else v.id.startsWith(prefix)
    }.map { GoalRow("vault.${it.id}", it.name) }

    val sections = listOf(
        GoalSection("\uD83C\uDFAE", "Daily & Games", false, "Free spin, Crazy Knife tokens and Lottery tickets.", listOf(
            GoalRow("spin.free", "Free Spin (daily wheel)"),
            GoalRow("knife", "Crazy Knife - 1 token"),
            GoalRow("lottery", "Lottery - 1 ticket"),
            GoalRow("ludo", "Ludo - video ads shown before each game (0 = none)")
        )),
        GoalSection("\uD83D\uDD10", "Vaults", false, "Opening a vault with video ads.", vaultRows(null)),
        GoalSection("\uD83C\uDFA1", "Wheels", false, "Premium wheel plays.", vaultRows("wheel")),
        GoalSection("\uD83E\uDDF8", "Claw", false, "Claw machine plays.", vaultRows("claw")),
        GoalSection("\uD83C\uDFC0", "Basketball", false, "Basketball plays.", vaultRows("hoop")),
        GoalSection("\uD83C\uDFAF", "Game items", false, "1 ball, Green Light, key or item for the ads.",
            items.map { GoalRow("item.${it.id}", it.title) }),
        GoalSection("\uD83D\uDC57", "Costumes", true, "Costume for the days you set.",
            costumes.map { GoalRow("costume.${it.id}", it.name) }),
        GoalSection("\uD83D\uDDBC\uFE0F", "Backgrounds", true, "Group background for the days you set.",
            backgrounds.filter { it.enabled }.map { GoalRow("background.${it.id}", it.name) }),
        GoalSection("\uD83C\uDF00", "Teleports", true, "Teleport for the days you set.",
            Teleports.shop.map { GoalRow("teleport.${it.id}", it.name) }),
        GoalSection("\uD83D\uDC51", "Crowns", false, "A crown for life.",
            Crowns.shop.map { GoalRow("crown.${it.id}", it.name) }),
        GoalSection("\uD83D\uDCAB", "Rings", true, "Profile ring for the days you set (only rings you put in the shop show to users).",
            RingStyles.everything.map { GoalRow("ring.${it.id}", "${it.id}. ${it.name}") }),
        GoalSection("\uD83C\uDF81", "Gifts", false, "1 gift for the ads.",
            gifts.map { GoalRow("gift.${it.id}", it.name) })
    )

    var selected by remember { mutableStateOf(0) }
    val section = sections[selected.coerceIn(0, sections.lastIndex)]

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "How many video ads each reward needs. 0 = not offered with ads. A user's watched ads stay saved " +
                "until the reward is taken.",
            style = MaterialTheme.typography.bodySmall
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            sections.forEachIndexed { i, sec ->
                val on = goalsOn(sec, goals)
                FilterChip(
                    selected = i == selected, onClick = { selected = i },
                    label = { Text("${sec.icon} ${sec.name}" + if (on > 0) " ($on)" else "") }
                )
            }
        }
        Text(section.note, style = MaterialTheme.typography.labelMedium)

        // Apply one number to every row of this section
        if (section.rows.size > 1) {
            var allAds by remember(selected) { mutableStateOf("") }
            var allDays by remember(selected) { mutableStateOf("") }
            SectionCard {
                Text("Apply to all ${section.name}", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        allAds, { allAds = it.filter(Char::isDigit).take(3) }, label = { Text("Ads") },
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    if (section.needsDays) OutlinedTextField(
                        allDays, { allDays = it.filter(Char::isDigit).take(4) }, label = { Text("Days") },
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                }
                Button(
                    onClick = {
                        val a = allAds.toLongOrNull()
                        val d = allDays.toLongOrNull() ?: 0L
                        when {
                            a == null -> vm.showMessage("Write the number of ads")
                            section.needsDays && a > 0L && d < 1L -> vm.showMessage("Write the days too")
                            else -> scope.launch {
                                vm.adGoals.saveGoals(section.rows.map { it.key }, a, d)
                                    .onSuccess { vm.showMessage("Applied to ${section.rows.size} items") }
                                    .onFailure { vm.showMessage(it.message ?: "Could not save") }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Apply to all (${section.rows.size})") }
            }
        }

        var query by remember { mutableStateOf("") }
        OutlinedTextField(
            query, { query = it }, label = { Text("Search any item") }, singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        val q = query.trim()
        val shown: List<Pair<GoalRow, Boolean>> = if (q.isEmpty()) section.rows.map { it to section.needsDays }
        else sections.flatMap { sec ->
            sec.rows.filter { it.title.contains(q, true) || it.key.contains(q, true) }.map { it to sec.needsDays }
        }
        if (shown.isEmpty()) Text(if (q.isEmpty()) "Nothing here yet." else "No match found.", style = MaterialTheme.typography.bodySmall)
        shown.forEach { (row, needsDays) ->
            val goal = goals[row.key]
            var ads by remember(row.key, goal?.ads) { mutableStateOf((goal?.ads ?: 0L).toString()) }
            var days by remember(row.key, goal?.days) { mutableStateOf((goal?.days ?: 0L).toString()) }
            SectionCard {
                Text(row.title, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        ads, { ads = it.filter(Char::isDigit).take(3) }, label = { Text("Ads") },
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    if (needsDays) OutlinedTextField(
                        days, { days = it.filter(Char::isDigit).take(4) }, label = { Text("Days") },
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        val a = ads.toLongOrNull() ?: 0L
                        val d = days.toLongOrNull() ?: 0L
                        if (needsDays && a > 0L && d < 1L) vm.showMessage("Set the days first")
                        else scope.launch {
                            vm.adGoals.saveGoal(row.key, a, d)
                                .onSuccess { vm.showMessage("Saved") }
                                .onFailure { vm.showMessage(it.message ?: "Could not save") }
                        }
                    }) { Text("Save") }
                }
            }
        }
    }
}

private fun goalsOn(sec: GoalSection, goals: Map<String, com.example.data.remote.AdGoal>) =
    sec.rows.count { (goals[it.key]?.ads ?: 0L) > 0L }
