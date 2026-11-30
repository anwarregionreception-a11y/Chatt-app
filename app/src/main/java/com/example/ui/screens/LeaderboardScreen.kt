@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
    BlockTab("App Review", "\u2B50", Color(0xFFFF4F9A))
)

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
    var tab by remember { mutableIntStateOf(0) }
    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp)) {
            BlockTabs(tabs, tab) { tab = it }
        }
        if (tab == 3) {
            reviews()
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
                accent = medalColors.getOrNull(place) ?: tabs[tab].accent,
                onClick = {
                    if (rank.isGroup) onOpenGroup(rank.id) else onOpenProfile(rank.id, rank.name)
                }
            )
        }
    }
}
