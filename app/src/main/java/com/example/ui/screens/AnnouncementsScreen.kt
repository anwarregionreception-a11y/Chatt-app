@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.*
import androidx.compose.runtime.*

/** Messages the Owner sent to everyone. */
@Composable
fun AnnouncementsScreen(onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val live = rememberLive(Unit) { viewModel.community.observeAnnouncements(50) }
    val unseen by viewModel.unseenDeals.collectAsStateWithLifecycle()
    val news by viewModel.news.collectAsStateWithLifecycle()
    var shownNews by remember { mutableStateOf<List<com.example.ui.RaabtaViewModel.NewsItem>?>(null) }
    LaunchedEffect(news.isNotEmpty()) {
        if (shownNews == null || news.isNotEmpty()) shownNews = news
        if (news.any { it.kind != "friend" }) viewModel.markNewsSeen()
    }
    var showDeals by remember { mutableStateOf(false) }
    if (showDeals) TodaysDealDialog { showDeals = false }
    ListPage(title = "Owner Messages", onBack = onBack) {
        if (unseen > 0) {
            item {
                SectionCard {
                    Row(
                        Modifier.fillMaxWidth().clickable { showDeals = true },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RedBadge(unseen)
                        Column(Modifier.weight(1f)) {
                            Text("\uD83D\uDD25 Today's Deal", style = MaterialTheme.typography.titleMedium)
                            Text("New sale rates. Tap to see.", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("\u203A", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        items(shownNews.orEmpty(), key = { it.key }) { n ->
            SectionCard {
                Text(n.title, style = MaterialTheme.typography.titleMedium)
                Text(n.text)
            }
        }
        liveStatus(live, "No messages yet")
        items(live.data.orEmpty(), key = { it.id }) { message ->
            SectionCard {
                Text(message.title, style = MaterialTheme.typography.titleMedium)
                Text(message.text)
                Text(formatDateTime(message.createdAt), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
