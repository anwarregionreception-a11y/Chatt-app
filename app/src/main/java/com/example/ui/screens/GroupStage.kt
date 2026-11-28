package com.example.ui.screens

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.remote.CloudAccountService
import com.example.data.remote.CloudGroup
import com.example.data.remote.StagePerson
import com.example.domain.AvatarLooks
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay

private val StageGold = Color(0xFFFFD76A)

/** The stage is the full chat width and 65% of its earlier height; pictures are stored this size. */
const val STAGE_RATIO = 720f / 312f

private val AVATAR_HEIGHT = 97.dp
private val AVATAR_WIDTH = 62.dp
private const val OTHERS_ON_STAGE = 7

/** Where a user stands on a stage, remembered on the phone. */
class StagePlace(context: Context, private val uid: String, groupId: String) {
    private val prefs = context.getSharedPreferences("stage", Context.MODE_PRIVATE)
    private val key = "${uid}_$groupId"

    /** False until the user has dragged the avatar once in this group. */
    var moved by mutableStateOf(prefs.contains(key))
        private set

    var x by mutableFloatStateOf(prefs.getFloat(key, startingPlace()))

    fun save() {
        prefs.edit().putFloat(key, x).apply()
        moved = true
    }

    private fun startingPlace(): Float {
        val places = floatArrayOf(0.5f, 0.3f, 0.7f, 0.15f, 0.85f, 0.4f, 0.6f)
        return places[abs(uid.hashCode() % places.size)]
    }
}

/**
 * Keeps the user on the stage while the group chat is open (also while the keyboard hides the
 * stage), and takes them off when it closes.
 */
@Composable
fun StagePresence(groupId: String, uid: String, name: String, place: StagePlace) {
    val viewModel = LocalAppViewModel.current
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(groupId, uid, name, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                while (true) {
                    viewModel.store.standOnStage(groupId, uid, name, place.x)
                    delay(5L * 60L * 1000L)
                }
            } finally {
                viewModel.store.leaveStage(groupId, uid)
            }
        }
    }
}

/**
 * The chat stage of a group: the active background (blank by default), the group's weather and
 * the avatars of the people who are in the group now. Each member drags their own avatar left
 * or right; [myName] is null for visitors, who only watch.
 */
@Composable
fun GroupStage(
    group: CloudGroup,
    myUid: String,
    myName: String?,
    place: StagePlace,
    onOpenProfile: (String, String) -> Unit,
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
        picture = if (active) PictureCache.background(context, viewModel.store, group.bgId) else null
    }

    val stage = rememberLive(group.id) { viewModel.store.observeStage(group.id) }
    val others = stage.data.orEmpty()
        .filter { it.uid != myUid && now - it.at < CloudAccountService.ACTIVITY_WINDOW_MS }
        .take(OTHERS_ON_STAGE)
        .sortedBy { it.at }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(STAGE_RATIO)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0B0B12))
            .border(1.dp, StageGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        val stageWidth = maxWidth
        val widthPx = with(LocalDensity.current) { stageWidth.toPx() }
        // Half an avatar, so that nobody can leave the stage
        val edge = (AVATAR_WIDTH / 2) / stageWidth

        picture?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        WeatherLayer(group.weather)

        others.forEach { person ->
            key(person.uid) {
                OtherAvatar(person, now, stageWidth * person.x.coerceIn(edge, 1f - edge) - AVATAR_WIDTH / 2) {
                    onOpenProfile(person.uid, person.name)
                }
            }
        }

        if (myName != null) {
            // Drawn last, so that my own avatar is in front and can always be grabbed
            StageFigure(
                uid = myUid,
                name = myName,
                now = now,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = stageWidth * place.x.coerceIn(edge, 1f - edge) - AVATAR_WIDTH / 2)
                    .pointerInput(widthPx, place) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                place.save()
                                viewModel.runAction { me ->
                                    viewModel.store.standOnStage(group.id, me, myName, place.x)
                                }
                            }
                        ) { change, amount ->
                            change.consume()
                            place.x = (place.x.coerceIn(edge, 1f - edge) + amount / widthPx)
                                .coerceIn(edge, 1f - edge)
                        }
                    }
            )
            if (!place.moved) {
                Text(
                    "Apne avatar ko pakar kar left ya right le jayen",
                    color = Color.White,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xAA000000))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

/** Someone else; the avatar glides to its new place when they move. */
@Composable
private fun BoxScope.OtherAvatar(
    person: StagePerson,
    now: Long,
    left: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    val animated by animateFloatAsState(targetValue = left.value, animationSpec = tween(500), label = "walk")
    StageFigure(
        uid = person.uid,
        name = person.name,
        now = now,
        modifier = Modifier
            .align(Alignment.BottomStart)
            .offset(x = animated.dp)
            .clickable { onClick() }
    )
}

@Composable
private fun StageFigure(uid: String, name: String, now: Long, modifier: Modifier = Modifier) {
    val viewModel = LocalAppViewModel.current
    val avatar = rememberLive(uid) { viewModel.store.observeAvatar(uid) }.data
    val look = avatar?.look(uid, now) ?: AvatarLooks.builtin(AvatarLooks.defaultNumber(uid))
    Column(
        modifier = modifier.width(AVATAR_WIDTH).padding(bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AvatarImage(look, uid, name, Modifier.fillMaxWidth().height(AVATAR_HEIGHT))
        Text(
            name,
            color = StageGold,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xAA000000))
                .padding(horizontal = 5.dp)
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
