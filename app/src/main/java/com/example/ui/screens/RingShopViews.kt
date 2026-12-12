package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.RingDirectory

/** The Profile Rings section of the Shop: only the rings the Owner put in the shop. */
fun LazyListScope.ringSection(me: String, now: Long) {
    item { RingShopHeader(me, now) }
    item { RingShopList(me, now) }
}

@Composable
private fun RingShopHeader(me: String, now: Long) {
    val vm = LocalAppViewModel.current
    val rings by RingDirectory.rings.collectAsStateWithLifecycle()
    val mine = rings[me]
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "Animated rings round your Info picture. Watch the video ads and the ring is yours for the days shown.",
            style = MaterialTheme.typography.bodySmall
        )
        if (mine != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RingPreview(mine, 48.dp)
                Text("Wearing: ${RingStyles.of(mine)?.name.orEmpty()}", Modifier.weight(1f))
                OutlinedButton(onClick = { vm.runAction("Ring taken off") { uid -> vm.titles.takeOffRing(uid) } }) { Text("Take off") }
            }
        }
    }
}

@Composable
private fun RingShopList(me: String, now: Long) {
    val vm = LocalAppViewModel.current
    val shop = rememberLive("ring_shop") { vm.titles.observeRingShop() }.data.orEmpty()
    val buys = rememberLive("ring_buys_$me") { vm.titles.observeMyRingBuys(me) }.data.orEmpty()
    val list = RingStyles.everything.filter { it.id in shop }
    if (list.isEmpty()) {
        Text("No rings in the shop yet.", style = MaterialTheme.typography.bodyMedium)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        list.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { style ->
                    Box(Modifier.weight(1f)) { RingCard(style, me, now, buys.filter { it.second == style.id && it.third > now }.maxByOrNull { it.third }) }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RingCard(style: RingStyle, me: String, now: Long, owned: Triple<String, Int, Long>?) {
    val vm = LocalAppViewModel.current
    val play = rememberAdPlay("ring.${style.id}", "Get free") {
        vm.runAction("Ring is yours") { uid -> vm.titles.buyRingWithAds(uid, style.id) }
    }
    SectionCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RingPreview(style.id, 64.dp)
            Text(style.name, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            if (owned != null) {
                val daysLeft = ((owned.third - now) / 86_400_000L).coerceAtLeast(0L) + 1L
                Text("Yours - $daysLeft day(s) left", style = MaterialTheme.typography.labelSmall)
                Button(onClick = { vm.runAction("Ring put on") { uid -> vm.titles.wearRing(uid, owned.first) } }) { Text("Wear") }
            } else if (play != null) {
                Text("${play.days} day(s)", style = MaterialTheme.typography.labelSmall)
                Button(onClick = { play.run() }, modifier = Modifier.fillMaxWidth()) {
                    Text(play.label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
                }
            } else Text("Coming soon", style = MaterialTheme.typography.labelSmall)
        }
    }
}
