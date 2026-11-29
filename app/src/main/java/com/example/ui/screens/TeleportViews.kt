package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.AvatarPurchase
import com.example.data.remote.AvatarState
import com.example.data.remote.DAY_MS
import com.example.data.remote.Live
import com.example.domain.TeleportStyle
import com.example.domain.Teleports
import com.example.ui.components.TELEPORT_MS
import com.example.ui.components.drawTeleport
import com.example.ui.components.shownAt

private val TeleportGold = Color(0xFFFFD76A)
private const val PAUSE_MS = 1100

/** The Teleportation section of the Shop: the effects a user appears and leaves with. */
fun LazyListScope.teleportSection(
    me: String,
    state: Live<AvatarState>,
    purchases: List<AvatarPurchase>,
    now: Long,
    coins: Long,
    busy: Boolean,
    onBuy: (TeleportStyle) -> Unit,
    onWear: (AvatarPurchase) -> Unit,
    onClassic: () -> Unit
) {
    val avatar = state.data
    if (avatar == null) {
        item {
            val error = state.error
            if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        return
    }
    if (avatar.free == 0) {
        item { Text("Pehle Costume mein apna free avatar chunein, phir teleport khareedein.") }
        return
    }
    item {
        Text("Aap ke coins: $coins", style = MaterialTheme.typography.bodySmall)
        Text(
            "Group mein aate aur jaate waqt sab ko aap ka teleport nazar aata hai.",
            style = MaterialTheme.typography.bodySmall
        )
    }
    val wearing = avatar.teleport(now).id
    val look = avatar.look(me, now)
    val running = purchases.filter { it.until > now }.associateBy { it.itemId }

    items(
        (listOf(Teleports.classic) + Teleports.shop).chunked(2),
        key = { row -> "teleport_${row.first().id}" }
    ) { row ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { style ->
                val owned = running[style.id]
                SectionCard(modifier = Modifier.weight(1f)) {
                    TeleportPreview(look, me, style, Modifier.fillMaxWidth().height(140.dp))
                    Text(
                        style.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        when {
                            style.price == 0L -> "FREE"
                            owned != null -> "${((owned.until - now) / DAY_MS) + 1} din baqi"
                            else -> "${style.price} Coin • ${Teleports.DAYS} Days"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TeleportGold
                    )
                    val full = Modifier.fillMaxWidth()
                    when {
                        wearing == style.id -> Button(onClick = {}, enabled = false, modifier = full) {
                            Text("Laga hua")
                        }
                        style.price == 0L -> Button(onClick = onClassic, modifier = full) { Text("Lagayen") }
                        owned != null -> Button(onClick = { onWear(owned) }, modifier = full) { Text("Lagayen") }
                        else -> Button(onClick = { onBuy(style) }, enabled = !busy, modifier = full) {
                            Text("Khareedein")
                        }
                    }
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** The user's avatar appearing with a teleport, over and over. */
@Composable
fun TeleportPreview(look: String, uid: String, style: TeleportStyle, modifier: Modifier = Modifier) {
    val loop = rememberInfiniteTransition(label = "teleportPreview").animateFloat(
        initialValue = 0f,
        targetValue = (TELEPORT_MS + PAUSE_MS) / TELEPORT_MS.toFloat(),
        animationSpec = infiniteRepeatable(tween(TELEPORT_MS + PAUSE_MS, easing = LinearEasing)),
        label = "teleportLoop"
    )
    Box(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFF0B0B12)),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.size(80.dp, 126.dp)) {
            AvatarImage(
                look, uid, style.name,
                Modifier.fillMaxSize().graphicsLayer { alpha = shownAt(loop.value.coerceAtMost(1f)) }
            )
            Canvas(modifier = Modifier.matchParentSize()) {
                val progress = loop.value
                if (progress > 0f && progress < 1f) drawTeleport(style, progress)
            }
        }
    }
}
