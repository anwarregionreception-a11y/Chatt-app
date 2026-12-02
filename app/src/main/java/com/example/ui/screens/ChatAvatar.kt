package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.AuthorityEngine
import com.example.domain.AvatarLooks
import com.example.ui.components.GemPicture

/**
 * The face of a person next to their chat message, with the biggest star or gem of their
 * authority on its corner. Their picture and authority are read live.
 */
@Composable
fun ChatAvatar(uid: String, name: String, modifier: Modifier = Modifier) {
    val viewModel = LocalAppViewModel.current
    val worn = rememberLive(uid) { viewModel.store.observeAvatar(uid) }.data
    val card = rememberLive(uid) { viewModel.account.observeCard(uid) }.data
    val now = remember { System.currentTimeMillis() }
    val look = worn?.look(uid, now) ?: AvatarLooks.builtin(AvatarLooks.defaultNumber(uid))
    val top = AuthorityEngine.coinsToBadges(card?.authority ?: 0L).firstOrNull()?.badge
    Box(modifier = modifier.size(44.dp)) {
        Box(modifier = Modifier.matchParentSize().clip(CircleShape).background(Color(0x33FFFFFF))) {
            // The whole figure is drawn larger than the circle, so that the head and shoulders show
            AvatarImage(look, uid, name, Modifier.requiredSize(118.dp).align(Alignment.TopCenter).offset(y = 2.dp))
        }
        if (top != null) {
            GemPicture(top, Modifier.align(Alignment.BottomEnd).offset(x = 3.dp, y = 3.dp).size(20.dp))
        }
    }
}
