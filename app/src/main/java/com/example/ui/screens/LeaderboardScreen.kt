@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.remote.Live
import com.example.domain.AuthorityEngine
import com.example.domain.Countries
import androidx.compose.ui.graphics.Color

private data class Rank(
    val id: String,
    val name: String,
    val detail: String,
    val isGroup: Boolean = false
)

private val tabs = listOf(
    BlockTab("Coin Buyers", "\uD83D\uDCB0", Color(0xFFFFB300)),
    BlockTab("Authority", "\uD83C\uDFC5", Color(0xFFFF7A29)),
    BlockTab("Groups", "\uD83E\uDE90", Color(0xFF3AA8FF)),
    BlockTab("Cannon", "\uD83D\uDCA3", Color(0xFFB07CFF)),
    BlockTab("Tic-Tac-Toe", "\u274C", Color(0xFF42A5F5)),
    BlockTab("App Review", "\u2B50", Color(0xFFFF4F9A))
)

/** The order of the buttons: Authority users first, then Groups, then the rest. */
private val tabOrder = listOf(1, 2, 0, 3, 4, 5)

private val medals = listOf("\uD83E\uDD47", "\uD83E\uDD48", "\uD83E\uDD49")
private val medalColors = listOf(Color(0xFFFFC400), Color(0xFFB8C4D6), Color(0xFFD07A3A))

/** Top 10 lists, plus the app review page. */
@Composable
fun LeaderboardTab(
    onOpenGroup: (String) -> Unit,
    onOpenProfile: (String, String) -> Unit,
    reviews: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    var position by remember { mutableIntStateOf(0) }
    val tab = tabOrder[position]
    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp)) {
            BlockTabs(tabOrder.map { tabs[it] }, position) { position = it }
        }
        if (tab == 5) {
            reviews()
        } else if (tab == 4) {
            TttBoard(onOpenProfile)
        } else if (tab == 3) {
            CannonBoard(onOpenProfile)
        } else {
            TopTen(tab, onOpenGroup, onOpenProfile)
        }
    }
}

@Composable
private fun TopTen(tab: Int, onOpenGroup: (String) -> Unit, onOpenProfile: (String, String) -> Unit) {
    val viewModel = LocalAppViewModel.current
    val ranks: Live<List<Rank>> = rememberLoad(tab) {
        when (tab) {
            0 -> viewModel.community.topBuyers().map { list ->
                list.map { Rank(it.uid, it.name, "${it.totalCoins} coins bought") }
            }
            1 -> viewModel.account.topAuthority().map { list ->
                list.map {
                    Rank(
                        it.uid,
                        "${it.name} ${Countries.flag(it.country)}",
                        "Authority ${it.authority} • Level ${AuthorityEngine.getLevel(it.authority)}"
                    )
                }
            }
            else -> viewModel.groups.topGroups().map { list ->
                list.map { Rank(it.id, it.name, "${it.memberCount} members", isGroup = true) }
            }
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        liveStatus(ranks, "The list is empty")
        val list = ranks.data.orEmpty()
        items(list, key = { it.id }) { rank ->
            val place = list.indexOf(rank)
            PersonRow(
                name = "#${place + 1}  ${rank.name}",
                subtitle = rank.detail,
                // Gold, silver and bronze for the first three
                picture = medals.getOrNull(place),
                uid = if (rank.isGroup) null else rank.id,
                accent = medalColors.getOrNull(place) ?: tabs[tab].accent,
                onClick = {
                    if (rank.isGroup) onOpenGroup(rank.id) else onOpenProfile(rank.id, rank.name)
                }
            )
        }
    }
}

/** Barrels won in the Cannon: this week (with the Owner's prizes) or all time. */
@Composable
private fun CannonBoard(onOpenProfile: (String, String) -> Unit) {
    val viewModel = LocalAppViewModel.current
    val week = rememberLive("leaderboardWeek") { viewModel.leaderboard.observeWeek() }
    var thisWeek by remember { mutableStateOf(true) }
    val info = week.data
    val ranks = rememberLoad(thisWeek, info?.startedAt) {
        viewModel.leaderboard.cannon(info ?: com.example.data.remote.WeekInfo(), thisWeek)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(thisWeek, { thisWeek = true }, label = { Text("This week") })
                FilterChip(!thisWeek, { thisWeek = false }, label = { Text("All time") })
            }
        }
        if (thisWeek && info != null && info.prizes.any { it > 0L }) {
            item {
                SectionCard {
                    Text("Weekly prizes", style = MaterialTheme.typography.titleSmall)
                    Text(
                        info.prizes.mapIndexedNotNull { i, v -> if (v > 0L) "${medals[i]} $v coins" else null }.joinToString("   "),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (info.startedAt > 0L) {
                        Text(
                            "Week started ${android.text.format.DateFormat.format("d MMM, h:mm a", info.startedAt)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        if (ranks.data == null && ranks.error == null) item { LoadingBar() }
        ranks.error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        if (ranks.data?.isEmpty() == true) item { Text("Nobody has won a barrel ${if (thisWeek) "this week" else "yet"}.") }
        itemsIndexed(ranks.data.orEmpty(), key = { _, r -> r.uid }) { place, rank ->
            PersonRow(
                name = "#${place + 1}  ${rank.name}",
                subtitle = if (thisWeek) "${rank.score} barrels this week \u2022 ${rank.total} in all" else "${rank.score} barrels won",
                picture = medals.getOrNull(place),
                uid = rank.uid,
                accent = medalColors.getOrNull(place) ?: tabs[3].accent,
                onClick = { onOpenProfile(rank.uid, rank.name) }
            )
        }
    }
}

/** Tic-Tac-Toe players with the most wins. */
@Composable
private fun TttBoard(onOpenProfile: (String, String) -> Unit) {
    val viewModel = LocalAppViewModel.current
    val ranks = rememberLoad("ttt") { viewModel.ttt.topWins() }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (ranks.data == null && ranks.error == null) item { LoadingBar() }
        ranks.error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        if (ranks.data?.isEmpty() == true) item { Text("Nobody has won a game yet.") }
        itemsIndexed(ranks.data.orEmpty(), key = { _, r -> r.first }) { place, (uid, name, st) ->
            PersonRow(
                name = "#${place + 1}  $name",
                subtitle = "${st.wins} wins \u2022 ${st.draws} draws \u2022 ${st.losses} losses",
                picture = medals.getOrNull(place),
                uid = uid,
                accent = medalColors.getOrNull(place) ?: tabs[4].accent,
                onClick = { onOpenProfile(uid, name) }
            )
        }
    }
}
