package com.example.ui.screens

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.LocalAppViewModel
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

/** Owner panel: how many video ads every reward needs (0 or empty = not offered with ads). */
@Composable
fun AdGoalsAdmin() {
    val vm = LocalAppViewModel.current
    val scope = rememberCoroutineScope()
    val goals = rememberLive("admin_adGoals") { vm.adGoals.observeGoals() }.data.orEmpty()
    val vaults = rememberLive("admin_goal_vaults") { vm.vaults.observeVaults() }.data.orEmpty()
    val costumes = rememberLive("admin_goal_costumes") { vm.store.observeAvatarShop() }.data.orEmpty()
    val gifts = rememberLive("admin_goal_gifts") { vm.gifts.observeShop() }.data.orEmpty()
    val items = rememberLive("admin_goal_items") { vm.gameShop.observeCatalog() }.data?.items
        ?: com.example.data.remote.GameShop.ITEMS

    // key, title, does it need days
    val rows = buildList {
        add(Triple("spin.free", "Free Spin (daily wheel)", false))
        add(Triple("knife", "Crazy Knife token", false))
        add(Triple("lottery", "Lottery play", false))
        vaults.sortedBy { it.id }.forEach { add(Triple("vault.${it.id}", "Vault / machine: ${it.name}", false)) }
        items.forEach { add(Triple("item.${it.id}", "Game item: ${it.title}", false)) }
        costumes.forEach { add(Triple("costume.${it.id}", "Costume: ${it.name}", true)) }
        gifts.forEach { add(Triple("gift.${it.id}", "Gift: ${it.name}", false)) }
    }
    androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.Text(
            "How many video ads for each reward. 0 = not offered with ads. A user's watched ads stay saved " +
                "until they take the reward. For a costume also set the days it lasts.",
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall
        )
        rows.forEach { (key, title, needsDays) ->
            val goal = goals[key]
            var ads by remember(key, goal?.ads) { mutableStateOf((goal?.ads ?: 0L).toString()) }
            var days by remember(key, goal?.days) { mutableStateOf((goal?.days ?: 0L).toString()) }
            SectionCard {
                androidx.compose.material3.Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.layout.Row(
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    androidx.compose.material3.OutlinedTextField(
                        ads, { ads = it.filter(Char::isDigit).take(3) }, label = { androidx.compose.material3.Text("Ads") },
                        singleLine = true, modifier = androidx.compose.ui.Modifier.weight(1f)
                    )
                    if (needsDays) androidx.compose.material3.OutlinedTextField(
                        days, { days = it.filter(Char::isDigit).take(4) }, label = { androidx.compose.material3.Text("Days") },
                        singleLine = true, modifier = androidx.compose.ui.Modifier.weight(1f)
                    )
                    androidx.compose.material3.Button(onClick = {
                        val a = ads.toLongOrNull() ?: 0L
                        val d = days.toLongOrNull() ?: 0L
                        if (needsDays && a > 0L && d < 1L) vm.showMessage("Set the days for this costume")
                        else scope.launch {
                            vm.adGoals.saveGoal(key, a, d)
                                .onSuccess { vm.showMessage("Saved") }
                                .onFailure { vm.showMessage(it.message ?: "Could not save") }
                        }
                    }) { androidx.compose.material3.Text("Save") }
                }
            }
        }
    }
}
