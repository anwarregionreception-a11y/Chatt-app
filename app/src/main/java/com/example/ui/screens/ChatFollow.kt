package com.example.ui.screens

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * For a chat list laid out from the bottom (newest first): new messages scroll into view by
 * themselves. Someone who has swiped back to older messages is not moved, but gets a button.
 * [newestIsMine] always brings the list to the newest message.
 */
@Composable
fun BoxScope.FollowNewest(listState: LazyListState, newestId: String?, newestIsMine: Boolean) {
    // Read before the list lays out the new message, so it tells where the reader was
    val wasAtNewest = remember(newestId) {
        Snapshot.withoutReadObservation { listState.firstVisibleItemIndex == 0 }
    }
    var shownBefore by remember { mutableStateOf(false) }
    var unseen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(newestId) {
        if (newestId == null) return@LaunchedEffect
        val first = !shownBefore
        shownBefore = true
        when {
            first -> listState.scrollToItem(0)
            wasAtNewest || newestIsMine -> {
                unseen = false
                listState.animateScrollToItem(0)
            }
            else -> unseen = true
        }
    }

    val atNewest by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    LaunchedEffect(atNewest) { if (atNewest) unseen = false }

    if (unseen && !atNewest) {
        FilledTonalButton(
            onClick = { scope.launch { listState.animateScrollToItem(0) } },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
        ) { Text("↓ Naye messages") }
    }
}
