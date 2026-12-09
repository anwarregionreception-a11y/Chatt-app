package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* GalaxyOra Premium Cosmic Glass: the shared building blocks of the new look. */

object Galaxy {
    val Navy = Color(0xFF070B20)
    val Cosmic = Color(0xFF101936)
    val Purple = Color(0xFF813FFF)
    val Blue = Color(0xFF278CFF)
    val Gold = Color(0xFFFFC857)
    val Text = Color(0xFFF5F5FF)
    val Muted = Color(0xFFA8AEC5)
    val Online = Color(0xFF3DDC84)

    val gold = Brush.verticalGradient(listOf(Color(0xFFFFF2B0), Gold, Color(0xFFD58A12)))
    val silver = Brush.verticalGradient(listOf(Color.White, Color(0xFFC9CEE8), Color(0xFF8C93B8)))
    val purpleButton = Brush.horizontalGradient(listOf(Color(0xFF9A5CFF), Purple, Color(0xFF5B2BD6)))
    val backdrop = Brush.verticalGradient(listOf(Navy, Color(0xFF0B1030), Cosmic, Navy))
}

/** The page background: deep midnight with a soft purple glow at the top. */
@Composable
fun GalaxyBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.fillMaxSize().background(Galaxy.backdrop)
            .background(Brush.radialGradient(listOf(Color(0x33813FFF), Color.Transparent), radius = 900f))
            .drawBehind {
                // A still field of stars (drawn once, no animation, so no battery cost)
                for (i in 0 until 45) {
                    val x = ((i * 7919) % 1000) / 1000f * size.width
                    val y = ((i * 104729) % 1000) / 1000f * size.height
                    drawCircle(Color.White.copy(alpha = 0.25f + (i % 5) * 0.12f), 0.8f + (i % 3) * 0.6f, androidx.compose.ui.geometry.Offset(x, y))
                }
            },
        content = content
    )
}

/** "Galaxy" in silver and "Ora" in gold, with the tagline underneath. */
@Composable
fun GalaxyLogo(modifier: Modifier = Modifier, size: Int = 26, tagline: Boolean = true) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Galaxy", style = TextStyle(brush = Galaxy.silver, fontSize = size.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic))
            Text("Ora", style = TextStyle(brush = Galaxy.gold, fontSize = size.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic))
        }
        if (tagline) Text("Chat • Play • Connect", color = Galaxy.Text, fontSize = (size / 2.2f).sp, fontStyle = FontStyle.Italic)
    }
}

/** A press that gently shrinks the thing. */
fun Modifier.pressScale(source: MutableInteractionSource): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/** The coin balance with a plus that opens the top-up page. */
@Composable
fun GalaxyCoinPill(text: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color(0x66101936))
            .border(1.dp, Brush.horizontalGradient(listOf(Galaxy.Purple, Galaxy.Blue)), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(Galaxy.gold), contentAlignment = Alignment.Center) {
            Text("$", color = Color(0xFF6B4300), fontWeight = FontWeight.Black, fontSize = 15.sp)
        }
        Text(text, color = Galaxy.Text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
        Box(Modifier.size(28.dp).clip(CircleShape).background(Galaxy.purpleButton), contentAlignment = Alignment.Center) {
            Text("+", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
    }
}

@Composable
fun GalaxyIconButton(onClick: () -> Unit, size: Dp = 44.dp, content: @Composable () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color(0x66101936))
            .border(1.dp, Brush.linearGradient(listOf(Galaxy.Purple, Galaxy.Blue.copy(alpha = 0.5f))), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
fun GalaxyBell(onClick: () -> Unit) {
    GalaxyIconButton(onClick) { Icon(Icons.Filled.Notifications, "Notifications", tint = Galaxy.Text) }
}

/** The search bar of the home page. */
@Composable
fun GalaxySearchBar(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier.fillMaxWidth().height(52.dp).clip(shape).background(Color(0x99101936))
            .border(1.dp, Brush.horizontalGradient(listOf(Galaxy.Purple.copy(alpha = 0.8f), Galaxy.Blue.copy(alpha = 0.5f))), shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Filled.Search, null, tint = Galaxy.Text)
        androidx.compose.foundation.text.BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            textStyle = TextStyle(color = Galaxy.Text, fontSize = 16.sp),
            cursorBrush = Brush.verticalGradient(listOf(Galaxy.Gold, Galaxy.Gold)),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(hint, color = Galaxy.Muted, fontSize = 16.sp)
                inner()
            }
        )
    }
}

/** One of the big glass cards of the home page: a picture, a title, a note and a round arrow. */
@Composable
fun GalaxyFeatureCard(
    title: String, note: String, picture: String, accent: Color,
    modifier: Modifier = Modifier, tag: String? = null, onClick: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.height(118.dp).pressScale(source).glassBackground(accent, 0.34f, 24.dp)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
    ) {
        Text(picture, fontSize = 44.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp, end = 44.dp)) {
            Text(title, color = Galaxy.Text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            Text(note, color = Galaxy.Muted, fontSize = 12.sp, maxLines = 1)
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(8.dp).size(34.dp).clip(CircleShape).background(Color(0xCC070B20))
                .border(1.dp, accent, CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.ChevronRight, null, tint = Galaxy.Text) }
    }
}

/** Accept / Decline style buttons. */
@Composable
fun GalaxyButton(text: String, primary: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Box(
        modifier.pressScale(source).height(40.dp).clip(shape)
            .then(if (primary) Modifier.background(Galaxy.purpleButton) else Modifier.background(Color(0x99070B20)))
            .border(1.dp, if (primary) Color(0xFFC9A6FF) else Galaxy.Blue.copy(alpha = 0.7f), shape)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
}

/** A section heading with a small round icon. */
@Composable
fun GalaxyHeading(icon: String, text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Color(0x55813FFF)), contentAlignment = Alignment.Center) { Text(icon, fontSize = 15.sp) }
        Text(text, color = Galaxy.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** The signed-in person at the top of the home page: avatar in a gold ring, name, level. */
@Composable
fun GalaxyProfileCard(user: com.example.data.local.UserEntity, onClick: () -> Unit) {
    val shape = RoundedCornerShape(36.dp)
    Row(
        Modifier.fillMaxWidth().glassBackground(Galaxy.Purple, 0.25f, 36.dp).clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.border(2.dp, Galaxy.gold, CircleShape).padding(3.dp)) {
            com.example.ui.components.UserAvatar(user.name, user.profileImageUri, size = 68.dp, authorityCoins = user.authorityCoins)
            Box(Modifier.align(Alignment.BottomEnd).size(14.dp).clip(CircleShape).background(Galaxy.Online).border(2.dp, Galaxy.Navy, CircleShape))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(user.name, color = Galaxy.Text, fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1)
            Text("Welcome back • Chat", color = Galaxy.Muted, fontSize = 13.sp)
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Color(0x66813FFF)).padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("⭐", fontSize = 12.sp)
                Text("Lv.${com.example.domain.AuthorityEngine.getLevel(user.authorityCoins)}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

/** The header of the Owner panel: back, a centred title with a gold underline, refresh. */
@Composable
fun GalaxyAdminHeader(title: String, onBack: () -> Unit, onRefresh: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GalaxyIconButton(onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Galaxy.Text)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Galaxy.Text, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1)
            Box(Modifier.padding(top = 3.dp).width(36.dp).height(3.dp).clip(RoundedCornerShape(50)).background(Galaxy.gold))
        }
        GalaxyIconButton(onRefresh) {
            Icon(Icons.Filled.Refresh, "Refresh", tint = Galaxy.Text)
        }
    }
}

/** A small glass statistic: picture, big number, label. */
@Composable
fun GalaxyStatCard(picture: String, value: String, label: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.glassBackground(accent, 0.3f, 24.dp).padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(picture, fontSize = 30.sp)
        Text(value, color = Galaxy.Text, fontWeight = FontWeight.Black, fontSize = 26.sp, maxLines = 1)
        Text(label, color = Galaxy.Muted, fontSize = 13.sp)
    }
}
