package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.State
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

/** One clock for the water feel of every glass card, button and pill (read only while drawing). */
val LocalWaterClock = androidx.compose.runtime.staticCompositionLocalOf<State<Float>> { mutableStateOf(0f) }

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWater(t: Float, phase: Float) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val tau = (2 * Math.PI).toFloat()
    fun wave(base: Float, amp: Float, freq: Float, speed: Float, alpha: Float) {
        val path = androidx.compose.ui.graphics.Path()
        val step = (w / 14f).coerceAtLeast(6f)
        var x = 0f
        path.moveTo(0f, h)
        while (x <= w + step) {
            val y = h * base + h * amp * kotlin.math.sin(x / w * tau * freq + (t * speed) * tau + phase)
            path.lineTo(x, y)
            x += step
        }
        path.lineTo(w + step, h)
        path.close()
        drawPath(path, Brush.verticalGradient(listOf(Color.White.copy(alpha = alpha), Color.White.copy(alpha = alpha * 0.2f)), h * (base - amp), h))
    }
    wave(0.62f, 0.05f, 1.4f, 1f, 0.07f)
    wave(0.78f, 0.04f, 2.1f, -1f, 0.06f)
    // a soft glint drifting across, like light on moving water
    val gx = ((t + phase / tau) % 1f) * (w * 2.2f) - w * 0.6f
    drawRect(
        Brush.linearGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.09f), Color.Transparent),
            androidx.compose.ui.geometry.Offset(gx, 0f), androidx.compose.ui.geometry.Offset(gx + w * 0.5f, h)
        )
    )
}

/** Makes a rounded thing feel like it holds clear moving water. Put it after the clip and background. */
fun Modifier.waterFeel(): Modifier = composed {
    val clock = LocalWaterClock.current
    val phase = remember { (Math.random() * 6.28).toFloat() }
    this.drawBehind { drawWater(clock.value, phase) }
}

private const val RING_CX = 400f
private const val RING_CY = 160f
private const val RING_RX = 384f
private const val RING_RY = 92f
private const val RING_TILT = -8.4f
private const val STAR_HOME = -35f

/** How much of the ring can be seen at this angle (in degrees); behind the letters it is hidden. */
private fun ringVisible(deg: Float): Float {
    var a = deg % 360f
    if (a > 180f) a -= 360f
    if (a < -180f) a += 360f
    fun bump(lo: Float, hi: Float): Float {
        val d = when { a < lo -> lo - a; a > hi -> a - hi; else -> 0f }
        return (1f - d / 14f).coerceIn(0f, 1f)
    }
    return maxOf(bump(-180f, -152f), bump(-108f, 25f), bump(115f, 180f))
}

private fun ringPoint(deg: Float, scale: Float): androidx.compose.ui.geometry.Offset {
    val a = Math.toRadians(deg.toDouble())
    val t = Math.toRadians(RING_TILT.toDouble())
    val x = RING_RX * kotlin.math.cos(a)
    val y = RING_RY * kotlin.math.sin(a)
    return androidx.compose.ui.geometry.Offset(
        ((RING_CX + x * kotlin.math.cos(t) - y * kotlin.math.sin(t)) * scale).toFloat(),
        ((RING_CY + x * kotlin.math.sin(t) + y * kotlin.math.cos(t)) * scale).toFloat()
    )
}

/**
 * The GalaxyOra logo. Its golden ring does not turn: a shine runs along it, and a golden star travels
 * round it, comes back to its own place, twinkles and goes again.
 */
@Composable
fun GalaxyLogo(modifier: Modifier = Modifier, height: Dp = 48.dp) {
    val clock = androidx.compose.animation.core.rememberInfiniteTransition(label = "logo").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(9000, easing = androidx.compose.animation.core.LinearEasing)
        ),
        label = "logoClock"
    )
    Box(modifier.height(height).aspectRatio(800f / 300f)) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(com.rabbta.chatapp.v1.R.drawable.gx_logo), "GalaxyOra",
            Modifier.fillMaxSize()
        )
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val t = clock.value
            val scale = size.width / 800f
            val gold = Color(0xFFFFD87A)
            val white = Color(0xFFFFF7D6)
            var starDeg = STAR_HOME
            var twinkle = 0.55f
            when {
                t < 0.40f -> {   // the star goes once round the ring
                    val u = t / 0.40f
                    val e = u * u * (3f - 2f * u)
                    starDeg = STAR_HOME + 360f * e
                    twinkle = 0.7f
                    // a short tail behind it
                    for (k in 1..9) {
                        val d = starDeg - k * 3.2f
                        val vis = ringVisible(d)
                        if (vis > 0f) drawCircle(gold.copy(alpha = 0.5f * vis * (1f - k / 10f)), (5f - k * 0.4f) * scale * 1.6f, ringPoint(d, scale))
                    }
                }
                t < 0.55f -> {   // back home: it flashes
                    val u = (t - 0.40f) / 0.15f
                    twinkle = 0.55f + 0.9f * kotlin.math.sin(u * Math.PI.toFloat())
                }
                else -> twinkle = 0.55f + 0.12f * kotlin.math.sin(t * 40f)
            }
            // the ring's shine: a bright spot running along the visible ring
            if (t in 0.55f..0.88f) {
                val u = (t - 0.55f) / 0.33f
                val centre = 115f + 270f * u
                for (i in -10..10) {
                    val d0 = centre + i * 1.8f
                    val d1 = centre + (i + 1) * 1.8f
                    val fall = 1f - kotlin.math.abs(i) / 10.5f
                    val vis = minOf(ringVisible(d0), ringVisible(d1))
                    if (vis > 0f) {
                        val a = ringPoint(d0, scale)
                        val b = ringPoint(d1, scale)
                        drawLine(gold.copy(alpha = 0.35f * fall * vis), a, b, 7f * scale * fall + 1f)
                        drawLine(white.copy(alpha = 0.9f * fall * vis), a, b, 2.6f * scale)
                    }
                }
            }
            // the star
            val vis = if (t < 0.40f) ringVisible(starDeg) else 1f
            if (vis > 0f) {
                val c = ringPoint(starDeg, scale)
                val r = 19f * scale * twinkle
                drawCircle(gold.copy(alpha = 0.28f * vis * twinkle), r * 1.5f, c)
                val star = androidx.compose.ui.graphics.Path()
                val inner = r * 0.2f
                for (i in 0 until 8) {
                    val rr = if (i % 2 == 0) (if (i % 4 == 0) r else r * 0.62f) else inner
                    val ang = i * Math.PI.toFloat() / 4f - Math.PI.toFloat() / 2f
                    val x = c.x + kotlin.math.cos(ang) * rr
                    val y = c.y + kotlin.math.sin(ang) * rr
                    if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
                }
                star.close()
                drawPath(star, white.copy(alpha = vis))
                drawCircle(Color.White.copy(alpha = vis), r * 0.14f, c)
            }
        }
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
        Modifier.clip(RoundedCornerShape(50)).background(Color(0x66101936)).waterFeel()
            .border(1.dp, Brush.horizontalGradient(listOf(Galaxy.Purple, Galaxy.Blue)), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(start = 5.dp, end = 3.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        GalaxyPic("gz_coins", 24.dp)
        Text(text, color = Galaxy.Text, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
        Box(Modifier.size(24.dp).clip(CircleShape).background(Galaxy.purpleButton), contentAlignment = Alignment.Center) {
            Text("+", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
    }
}

@Composable
fun GalaxyIconButton(onClick: () -> Unit, size: Dp = 44.dp, content: @Composable () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color(0x66101936))
            .waterFeel()
            .border(1.dp, Brush.linearGradient(listOf(Galaxy.Purple, Galaxy.Blue.copy(alpha = 0.5f))), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
fun GalaxyBell(size: Dp = 44.dp, badge: Int = 0, onClick: () -> Unit) {
    Box {
        GalaxyIconButton(onClick, size) { GalaxyPic("gz_bell", size * 0.62f, emojiSp = 18) }
        if (badge > 0) RedBadge(badge, Modifier.align(Alignment.TopEnd))
    }
}

/** A small red circle with a number, for things nobody has read yet. */
@Composable
fun RedBadge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.defaultMinSize(minWidth = 18.dp, minHeight = 18.dp).clip(CircleShape).background(Color(0xFFFF1F1F))
            .border(1.dp, Color.White, CircleShape).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) { Text(if (count > 9) "9+" else count.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}

/** The search bar of the home page. */
@Composable
fun GalaxySearchBar(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier.fillMaxWidth().height(52.dp).clip(shape).background(Color(0x99101936)).waterFeel()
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
    modifier: Modifier = Modifier, tag: String? = null, badge: Int = 0, pulse: Boolean = false, onClick: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val zoom = if (pulse) {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "pulse")
        t.animateFloat(
            1f, 1.06f,
            androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(700), androidx.compose.animation.core.RepeatMode.Reverse
            ), label = "zoom"
        ).value
    } else 1f
    Box(
        modifier.height(118.dp).graphicsLayer { scaleX = zoom; scaleY = zoom }.pressScale(source).glassBackground(accent, 0.34f, 24.dp)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
    ) {
        GalaxyPic(picture, 66.dp, Modifier.align(Alignment.TopCenter).padding(top = 6.dp), 44)
        if (badge > 0) RedBadge(badge, Modifier.align(Alignment.TopEnd).padding(10.dp))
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
            .waterFeel()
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
        Box {
            RingedPicture(user.id, user.name, 80.dp, user.authorityCoins)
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
            GalaxyPic("gz_t_back", 24.dp, emojiSp = 18)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Galaxy.Text, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1)
            Box(Modifier.padding(top = 3.dp).width(36.dp).height(3.dp).clip(RoundedCornerShape(50)).background(Galaxy.gold))
        }
        GalaxyIconButton(onRefresh) {
            GalaxyPic("gz_t_refresh", 24.dp, emojiSp = 18)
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
        GalaxyPic(picture, 40.dp, emojiSp = 30)
        Text(value, color = Galaxy.Text, fontWeight = FontWeight.Black, fontSize = 26.sp, maxLines = 1)
        Text(label, color = Galaxy.Muted, fontSize = 13.sp)
    }
}

/** A 3D icon from res/drawable-nodpi named [name] (gx_...), or the text itself (an emoji) when it is not one. */
@Composable
fun GalaxyPic(picture: String, size: Dp, modifier: Modifier = Modifier, emojiSp: Int = 36) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val id = remember(picture) {
        if (picture.startsWith("gx_") || picture.startsWith("gz_")) context.resources.getIdentifier(picture, "drawable", context.packageName) else 0
    }
    if (id != 0) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(id), null, modifier.size(size),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit
        )
    } else {
        Box(modifier.size(size), contentAlignment = Alignment.Center) { Text(picture, fontSize = emojiSp.sp) }
    }
}
