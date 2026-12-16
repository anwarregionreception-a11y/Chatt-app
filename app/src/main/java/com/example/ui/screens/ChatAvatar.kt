package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    // Where the head of this costume is, so that the circle shows the face of any costume,
    // also wide ones with an aura (built-in ones are measured, uploaded ones are looked up)
    val number = AvatarLooks.numberOf(look)
    val context = androidx.compose.ui.platform.LocalContext.current
    var spot by remember(look) {
        mutableStateOf(builtInHeads[((number ?: AvatarLooks.defaultNumber(uid)) - 1).coerceIn(0, builtInHeads.lastIndex)])
    }
    if (number == null) {
        LaunchedEffect(look) {
            PictureCache.avatar(context, viewModel.store, look)?.let { spot = headWithFace(look, it) }
        }
    }
    val circle = 44f
    // The face is about a quarter of the figure's height; it fills the circle
    val face = spot.face
    val k = if (face != null) circle * 0.8f / face[2] else circle / (0.26f * spot.height)
    val boxSize = k * maxOf(spot.width, spot.height)
    val drawnW = spot.width * k
    val drawnH = spot.height * k
    val headX = (boxSize - drawnW) / 2f + (if (face != null) face[0] / spot.width else spot.centre) * drawnW
    val faceY = (boxSize - drawnH) + (if (face != null) face[1] else spot.top + 0.14f * spot.height) * k
    Box(modifier = modifier.size(44.dp)) {
        Box(modifier = Modifier.matchParentSize().clip(CircleShape).background(Color(0x33FFFFFF))) {
            // unbounded: the picture is far bigger than the circle and must start at its top-left corner
            Box(Modifier.fillMaxSize().wrapContentSize(Alignment.TopStart, unbounded = true)) {
                AvatarImage(
                    look, uid, name,
                    Modifier.size(boxSize.dp).offset(x = (circle / 2f - headX).dp, y = (circle / 2f - faceY).dp)
                )
            }
        }
        if (top != null) {
            GemPicture(top, Modifier.align(Alignment.BottomEnd).offset(x = 3.dp, y = 3.dp).size(20.dp))
        }
    }
}
