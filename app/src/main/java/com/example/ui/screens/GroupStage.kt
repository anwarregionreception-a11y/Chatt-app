package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.CloudGroup
import com.example.data.remote.GroupChatMessage
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

private val StageGold = Color(0xFFFFD76A)

/** Same height on every phone: the width of the screen at a 3:2 ratio, like the stored pictures. */
const val STAGE_RATIO = 1.5f

/**
 * The chat stage of a group: the active background (blank by default), the group's weather and
 * the avatars of the last five people who spoke.
 */
@Composable
fun GroupStage(group: CloudGroup, messages: List<GroupChatMessage>, modifier: Modifier = Modifier) {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }
    // An expired background simply stops showing; the free blank stage is always there.
    val active = group.bgId.isNotBlank() && group.bgUntil > now

    var picture by remember(group.bgId, active) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(group.bgId, active) {
        picture = if (active) BackgroundCache.load(context, viewModel.store, group.bgId) else null
    }

    // messages are newest first; show the five latest different speakers, oldest on the left
    val speakers = remember(messages) { messages.distinctBy { it.senderId }.take(5).reversed() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(STAGE_RATIO)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0B0B12))
            .border(1.dp, StageGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        picture?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        WeatherLayer(group.weather)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.Bottom
        ) {
            speakers.forEach { person ->
                StageAvatar(person.senderId, person.senderName, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StageAvatar(uid: String, name: String, modifier: Modifier = Modifier) {
    val viewModel = LocalAppViewModel.current
    var number by remember(uid) { mutableIntStateOf(viewModel.store.cachedAvatar(uid)) }
    LaunchedEffect(uid) { number = viewModel.store.loadAvatar(uid) }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painter = painterResource(id = AvatarRes.of(number)),
            contentDescription = name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(150.dp)
        )
        Text(
            name,
            color = StageGold,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xAA000000))
                .padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}

/** Falling snow or rain over the stage. "simple" draws nothing. */
@Composable
private fun WeatherLayer(weather: String) {
    if (weather != "snow" && weather != "rain") return
    val snow = weather == "snow"
    val transition = rememberInfiniteTransition(label = "weather")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (snow) 9000 else 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "weatherProgress"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val count = if (snow) 45 else 70
        for (i in 0 until count) {
            val seedX = ((i * 37) % 100) / 100f
            val seedY = ((i * 53) % 100) / 100f
            val y = ((seedY + progress) % 1f) * size.height
            if (snow) {
                val sway = sin((progress * 2f * PI + i).toFloat()) * 8f
                val radius = 2f + (i % 3)
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = radius,
                    center = Offset(seedX * size.width + sway, y)
                )
            } else {
                val x = seedX * size.width
                drawLine(
                    color = Color(0xFFB8D8FF).copy(alpha = 0.6f),
                    start = Offset(x, y),
                    end = Offset(x - 4f, y + 20f),
                    strokeWidth = 2f
                )
            }
        }
    }
}
