package com.example.ui.screens

import android.content.Context
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.data.remote.Supervisor
import com.example.domain.AvatarLooks
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

private val StageGold = Color(0xFFFFD76A)
private val TeleportBlue = Color(0xFF7FE7FF)

/** The stage is the full chat width and 65% of its earlier height; pictures are stored this size. */
const val STAGE_RATIO = 720f / 312f

private val AVATAR_HEIGHT = 93.dp
private val AVATAR_WIDTH = 62.dp
/** The least distance between two avatars, so that nobody is hidden behind another. */
private val AVATAR_GAP = 46.dp
private const val RETURN_WINDOW_MS = 2L * 60L * 1000L
private const val SETTLING_MS = 3000L
/** 1 January 2026; later arrivals get a smaller place number, so they stand further left. */
private const val PLACE_EPOCH_MS = 1_767_225_600_000L

/** The user's own state on one group's stage. */
class StagePlace(context: Context, uid: String, groupId: String) {
    private val prefs = context.getSharedPreferences("stage", Context.MODE_PRIVATE)
    private val key = "${uid}_$groupId"

    /** True while the user is choosing a new place. */
    var moving by mutableStateOf(false)

    /** People already shown, so that the teleport plays only for new arrivals. */
    val present = mutableSetOf<String>()
    val openedAt = System.currentTimeMillis()

    /** The newest arrival stands first; a short absence keeps the old place. */
    fun arrivalPlace(): Double {
        val now = System.currentTimeMillis()
        val away = now - prefs.getLong("left_$key", 0L)
        if (away < RETURN_WINDOW_MS && prefs.contains("place_$key")) {
            return Double.fromBits(prefs.getLong("place_$key", 0L))
        }
        return -((now - PLACE_EPOCH_MS) / 1000.0) * 0.0000003
    }

    fun rememberPlace(x: Double) {
        prefs.edit().putLong("place_$key", x.toBits())
            .putLong("left_$key", System.currentTimeMillis()).apply()
    }

    var lastX = 0.0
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
                place.lastX = place.arrivalPlace()
                viewModel.store.standOnStage(groupId, uid, name, place.lastX)
                while (true) {
                    delay(5L * 60L * 1000L)
                    if (viewModel.store.stayOnStage(groupId, uid).isFailure) {
                        viewModel.store.standOnStage(groupId, uid, name, place.lastX)
                    }
                }
            } finally {
                place.rememberPlace(place.lastX)
                place.moving = false
                viewModel.store.leaveStage(groupId, uid)
            }
        }
    }
}

/**
 * Where each avatar is drawn (left edges, in dp). Wanted places are kept where possible;
 * avatars that would hide each other are spread out. A crowd wider than the stage scrolls.
 */
private fun spread(wanted: List<Float>, viewport: Float, width: Float, gap: Float): List<Float> {
    if (wanted.isEmpty()) return wanted
    val places = wanted.toMutableList()
    for (i in places.indices) {
        val least = if (i == 0) 0f else places[i - 1] + gap
        places[i] = maxOf(places[i], least)
    }
    // Pull people back from beyond the right edge
    var limit = maxOf(viewport - width, gap * (places.size - 1))
    for (i in places.indices.reversed()) {
        places[i] = minOf(places[i], limit)
        limit = places[i] - gap
    }
    return places
}

/**
 * The place number that draws an avatar at [target]: between the numbers of the people drawn
 * on its left and right. [others] are everyone else with the position they are drawn at.
 */
private fun placeFor(target: Float, others: List<Pair<StagePerson, Float>>, viewport: Float): Double {
    val left = others.lastOrNull { it.second < target }?.first
    val right = others.firstOrNull { it.second >= target }?.first
    val x = target.toDouble() / viewport
    return when {
        right != null && x >= right.x ->
            if (left != null) (left.x + right.x) / 2 else right.x - 0.01
        left != null && x <= left.x ->
            if (right != null) (left.x + right.x) / 2 else left.x + 0.002
        else -> x
    }
}

/**
 * The chat stage of a group: the active background (blank by default), the group's weather and
 * the avatars of the people who are in the group now. Swiping looks along the stage. Tapping
 * an avatar opens its actions; a member moves with the buttons under the stage or by tapping
 * a place while moving. [myName] is null for visitors, who only watch.
 */
@Composable
fun GroupStage(
    group: CloudGroup,
    myUid: String,
    myName: String?,
    place: StagePlace,
    supervisors: List<Supervisor>,
    onAvatarClick: (String, String) -> Unit,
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
    // Left to right; of two people wanting one spot, the later one stands first
    val people = stage.data.orEmpty()
        .filter { it.uid == myUid || now - it.at < CloudAccountService.ACTIVITY_WINDOW_MS }
        .sortedWith(compareBy<StagePerson> { it.x }.thenByDescending { it.since })
    val mine = people.indexOfFirst { it.uid == myUid }
    if (mine >= 0) place.lastX = people[mine].x
    if (stage.data != null) place.present.retainAll(people.map { it.uid }.toSet())

    // Moves my avatar so that it is drawn at [target] (dp from the left)
    fun moveTo(target: Float, places: List<Float>, viewport: Float) {
        val name = myName ?: return
        val others = people.zip(places).filter { it.first.uid != myUid }
        place.lastX = placeFor(target, others, viewport)
        val chosen = place.lastX
        viewModel.runAction { me -> viewModel.store.standOnStage(group.id, me, name, chosen) }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(STAGE_RATIO)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF0B0B12))
                .border(1.dp, StageGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
        ) {
            val viewport = maxWidth.value
            val places = spread(
                people.map { (it.x * viewport).toFloat() },
                viewport, AVATAR_WIDTH.value, AVATAR_GAP.value
            )
            val contentWidth = maxOf(viewport, (places.lastOrNull() ?: 0f) + AVATAR_WIDTH.value).dp
            // A tap always uses the latest positions
            val tapMove by rememberUpdatedState<(Float) -> Unit> { moveTo(it, places, viewport) }

            picture?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            WeatherLayer(group.weather)

            val scroll = rememberScrollState()
            val density = LocalDensity.current
            val myLeft = places.getOrNull(mine)
            LaunchedEffect(place.moving, myLeft) {
                if (place.moving && myLeft != null) {
                    val target = with(density) { (myLeft + AVATAR_WIDTH.value / 2 - viewport / 2).dp.toPx() }
                    scroll.animateScrollTo(target.toInt().coerceAtLeast(0))
                }
            }

            Box(modifier = Modifier.fillMaxSize().horizontalScroll(scroll)) {
                Box(
                    modifier = Modifier
                        .width(contentWidth)
                        .fillMaxHeight()
                        .pointerInput(place.moving, viewport) {
                            if (place.moving) {
                                detectTapGestures { tap ->
                                    tapMove(tap.x.toDp().value - AVATAR_WIDTH.value / 2)
                                }
                            }
                        }
                ) {
                    people.forEachIndexed { index, person ->
                        key(person.uid) {
                            val left by animateFloatAsState(
                                targetValue = places[index], animationSpec = tween(500), label = "walk"
                            )
                            val badge = when {
                                person.uid == group.ownerUid -> "\uD83D\uDC51" // crown
                                supervisors.any { it.uid == person.uid } -> "\u2B50" // star
                                else -> ""
                            }
                            val arrives = remember {
                                person.uid !in place.present && (person.uid == myUid ||
                                    System.currentTimeMillis() - place.openedAt > SETTLING_MS)
                            }
                            SideEffect { place.present.add(person.uid) }
                            var tapped = Modifier.align(Alignment.BottomStart).offset(x = left.dp)
                            if (!place.moving) {
                                tapped = tapped.clickable { onAvatarClick(person.uid, person.name) }
                            }
                            StageFigure(person.uid, person.name, badge, arrives, now, tapped)
                        }
                    }
                }
            }
        }

        if (place.moving && mine >= 0) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val viewport = maxWidth.value
                val places = spread(
                    people.map { (it.x * viewport).toFloat() },
                    viewport, AVATAR_WIDTH.value, AVATAR_GAP.value
                )

                // One step passes at most one neighbour
                fun step(direction: Int) {
                    moveTo(places[mine] + direction * (AVATAR_GAP.value + 1f), places, viewport)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { step(-1) }) { Text("\u25C0 Left") }
                        Button(onClick = { place.moving = false }) { Text("Ho gaya") }
                        OutlinedButton(onClick = { step(1) }) { Text("Right \u25B6") }
                    }
                    Text("Ya stage par jahan jana ho wahan tap karein", fontSize = 11.sp, color = StageGold)
                }
            }
        }
    }
}

@Composable
private fun StageFigure(
    uid: String,
    name: String,
    badge: String,
    arrives: Boolean,
    now: Long,
    modifier: Modifier = Modifier
) {
    val viewModel = LocalAppViewModel.current
    val avatar = rememberLive(uid) { viewModel.store.observeAvatar(uid) }.data
    val look = avatar?.look(uid, now) ?: AvatarLooks.builtin(AvatarLooks.defaultNumber(uid))
    // 0 to 1: the teleport that brings a new arrival
    val progress = remember { Animatable(if (arrives) 0f else 1f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(1300, easing = LinearEasing)) }
    val shown = ((progress.value - 0.45f) / 0.55f).coerceIn(0f, 1f)

    Box(modifier = modifier.width(AVATAR_WIDTH).padding(bottom = 3.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = shown },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.height(16.dp), contentAlignment = Alignment.BottomCenter) {
                if (badge.isNotEmpty()) Text(badge, fontSize = 11.sp, lineHeight = 13.sp)
            }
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
        if (progress.value < 1f) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val p = progress.value
                val fade = if (p < 0.6f) 1f else (1f - p) / 0.4f
                val beam = size.width * 0.55f * sin((p * PI).toFloat())
                drawRect(
                    color = TeleportBlue.copy(alpha = 0.35f * fade),
                    topLeft = Offset((size.width - beam) / 2f, 0f),
                    size = Size(beam, size.height)
                )
                for (ring in 0..3) {
                    val rise = (p * 1.6f - ring * 0.18f).coerceIn(0f, 1f)
                    val width = size.width * 0.8f
                    drawOval(
                        color = TeleportBlue.copy(alpha = 0.9f * fade),
                        topLeft = Offset((size.width - width) / 2f, size.height * (0.88f - rise * 0.8f)),
                        size = Size(width, size.height * 0.07f),
                        style = Stroke(width = 3f)
                    )
                }
            }
        }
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
