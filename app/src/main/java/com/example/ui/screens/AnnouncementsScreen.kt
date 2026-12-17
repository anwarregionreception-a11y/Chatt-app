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
import kotlinx.coroutines.launch

/** Messages the Owner sent to everyone. */
@Composable
fun AnnouncementsScreen(onBack: () -> Unit, onNavigate: (String) -> Unit = {}) {
    val viewModel = LocalAppViewModel.current
    val scope = rememberCoroutineScope()
    val friendRelations by viewModel.friendRelations.collectAsStateWithLifecycle()
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    var profileOf by remember { mutableStateOf<Pair<String, String>?>(null) }
    val live = rememberLive(Unit) { viewModel.community.observeAnnouncements(50) }
    val unseen by viewModel.unseenDeals.collectAsStateWithLifecycle()
    val news by viewModel.news.collectAsStateWithLifecycle()
    var shownNews by remember { mutableStateOf<List<com.example.ui.RaabtaViewModel.NewsItem>?>(null) }
    LaunchedEffect(news) {
        // new items stay on this page after they count as read; a friend request goes when it is answered
        val fresh = news.filter { it.kind != "friend" }
        val old = shownNews.orEmpty().filter { o -> o.kind != "friend" && fresh.none { it.key == o.key } }
        shownNews = fresh + old + news.filter { it.kind == "friend" }
        viewModel.markNewsSeen()
    }
    val dealsNow = rememberLive("ann_deals") { viewModel.deals.observe() }.data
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
            if (n.kind == "friend" && n.relation.isNotEmpty()) {
                val asker = n.text.removeSuffix(" wants to be your friend.")
                SectionCard {
                    Text(n.title, style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.clickable {
                        friendRelations.firstOrNull { it.id == n.relation }?.let { r ->
                            val other = if (r.userA == myUid) r.userB else r.userA
                            profileOf = other to asker
                        }
                    }) {
                        Text(asker, color = MaterialTheme.colorScheme.primary, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
                        Text(" wants to be your friend.  (tap the name)")
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GalaxyButton("Decline", false, {
                            scope.launch { viewModel.respondFriendRequest(n.relation, false).onFailure { viewModel.showMessage(it.message ?: "Could not decline") } }
                        })
                        GalaxyButton("Accept", true, {
                            scope.launch {
                                viewModel.respondFriendRequest(n.relation, true)
                                    .onSuccess { viewModel.showMessage("You are friends now") }
                                    .onFailure { viewModel.showMessage(it.message ?: "Could not accept") }
                            }
                        })
                    }
                }
            } else
            SectionCard(modifier = Modifier.clickable(enabled = n.target.isNotEmpty()) { onNavigate(n.target) }) {
                Text(n.title, style = MaterialTheme.typography.titleMedium)
                Text(n.text)
            }
        }
        liveStatus(live, "No messages yet")
        // Old messages go away by themselves; a deal message goes with its deal
        val nowMs = System.currentTimeMillis()
        val dealAlive = dealsNow?.any { it.enabled && (it.until == 0L || it.until > nowMs) } ?: true
        items(live.data.orEmpty().filter { m ->
            val isDeal = m.title.contains("deal", ignoreCase = true)
            nowMs - m.createdAt < 7L * 24L * 3_600_000L && (!isDeal || dealAlive)
        }, key = { it.id }) { message ->
            val isDeal = message.title.contains("deal", ignoreCase = true)
            SectionCard(modifier = Modifier.clickable(enabled = isDeal) { showDeals = true }) {
                Text(message.title, style = MaterialTheme.typography.titleMedium)
                Text(message.text)
                Text(formatDateTime(message.createdAt), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    profileOf?.let { (id, nm) ->
        UserProfileFor(id, nm, friendRelations, onDismiss = { profileOf = null }) { profileOf = null }
    }
}
