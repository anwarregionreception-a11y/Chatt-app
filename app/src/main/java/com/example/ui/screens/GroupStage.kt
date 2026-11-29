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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.CloudGroup
import com.example.data.remote.GroupChatMessage
import com.example.data.remote.StagePerson
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

private val StageGold = Color(0xFFFFD76A)
private val AvatarWidth = 60.dp
private val AvatarHeight = 98.dp

/** Same shape on every phone: full width, 23:10, like the stored backgrounds. */
const val STAGE_RATIO = 2.3f

/**
 * The chat stage of a group: the active background (blank by default), the group's weather and
 * everyone who is in the room. In move mode the person swipes left or right to choose a spot,
 * then taps the tick.
 */
@Composable
fun GroupStage(
    group: CloudGroup,
    messages: List<GroupChatMessage>,
    people: List<StagePerson>,
    myUid: String,
    moveMode: Boolean,
    draftX: Float,
    onDrag: (Float) -> Unit,
    onConfirmMove: () -> Unit,
    onCancelMove: () -> Unit,
    modifier: Modifier = Modifier
) {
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

    var picture by remember(group.bgId, active) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(group.bgId, active) {
        picture = if (active) BackgroundCache.load(context, viewModel.store, group.bgId) else null
    }

    // Until the live room is available, show the last speakers spread evenly along the stage.
    val shown: List<StagePerson> = if (people.isNotEmpty()) people else {
        val speakers = messages.filter { !it.text.startsWith("\u0001") }
            .distinctBy { it.senderId }.take(5).reversed()
        speakers.mapIndexed { index, person ->
            StagePerson(person.senderId, person.senderName, (index + 0.5f) / speakers.size, "")
        }
    }
    val ordered = shown.sortedBy { if (it.uid == myUid) 1 else 0 }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(STAGE_RATIO)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0B0B12))
            .border(1.dp, StageGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        val travel = maxWidth - AvatarWidth
        val travelPx = with(LocalDensity.current) { travel.toPx() }

        picture?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        WeatherLayer(group.weather)

        ordered.forEach { person ->
            key(person.uid) {
                val x = if (moveMode && person.uid == myUid) draftX else person.x
                StageAvatar(
                    person = person,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = travel * x)
                        .padding(bottom = 4.dp)
                        .width(AvatarWidth)
                )
            }
        }

        if (moveMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(travelPx) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            if (travelPx > 0f) onDrag(dragAmount / travelPx)
                        }
                    }
            )
            Text(
                "Left ya right swipe karein, phir tick dabayen",
                color = StageGold,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xAA000000))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
            Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onCancelMove,
                    modifier = Modifier.size(36.dp).background(Color(0xAA000000), RoundedCornerShape(18.dp))
                ) { Icon(Icons.Filled.Close, contentDescription = "Cancel", tint = Color.White) }
                FilledIconButton(onClick = onConfirmMove, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.Check, contentDescription = "Yahan khara ho")
                }
            }
        }
    }
}

@Composable
private fun StageAvatar(person: StagePerson, modifier: Modifier = Modifier) {
    val viewModel = LocalAppViewModel.current
    var key by remember(person.uid, person.avatar) {
        mutableStateOf(person.avatar.ifBlank { viewModel.wardrobe.cachedKey(person.uid) })
    }
    LaunchedEffect(person.uid, person.avatar) {
        if (person.avatar.isBlank()) key = viewModel.wardrobe.loadKey(person.uid)
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        AvatarPicture(key, Modifier.fillMaxWidth().height(AvatarHeight))
        Text(
            person.name,
            color = StageGold,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xAA000000))
                .padding(horizontal = 5.dp, vertical = 1.dp)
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
