package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.CloudGroup
import com.example.data.remote.StagePerson
import com.example.data.remote.Supervisor
import com.example.domain.AvatarLooks
import com.example.room.StageRoom
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

private val StageGold = Color(0xFFFFD76A)
private val TeleportBlue = Color(0xFF7FE7FF)

/** The stage is the full chat width and 65% of its earlier height; pictures are stored this size. */
const val STAGE_RATIO = 720f / 312f

private val AVATAR_HEIGHT = 93.dp
private val AVATAR_WIDTH = 62.dp
/** The usual distance between people who have just arrived. */
private val AVATAR_GAP = 46.dp
/** People already in the room when the screen opens do not teleport in again. */
private const val SETTLING_MS = 3000L
private const val ARRIVING_MS = 8000L
private const val DEPARTURE_MS = 4000L
private const val OFFLINE_HINT_MS = 8000L
private const val MOVE_SEND_MS = 150L

/** Who is on a stage, and why it may be incomplete. [people] is null while loading. */
data class RoomView(val people: List<StagePerson>?, val problem: String?)

/** The live stage of a group. Only real members are shown, under their member names. */
@Composable
fun rememberRoomView(groupId: String): RoomView {
    val viewModel = LocalAppViewModel.current

    var denied by remember(groupId) { mutableStateOf(false) }
    val raw by remember(groupId) {
        viewModel.stage.observe(groupId).catch {
            denied = true
            emit(emptyList())
        }
    }.collectAsStateWithLifecycle<List<StagePerson>?>(initialValue = null)

    val connected by remember { viewModel.stage.observeConnected() }
        .collectAsStateWithLifecycle(initialValue = false)
    var offline by remember { mutableStateOf(false) }
    LaunchedEffect(connected) {
        offline = false
        if (!connected) {
            delay(OFFLINE_HINT_MS)
            offline = true
        }
    }

    // Empty name: not a member
    val names = remember(groupId) { mutableStateMapOf<String, String>() }
    raw?.forEach { person ->
        key(person.uid) {
            val membership = rememberLive(groupId, person.uid) {
                viewModel.groups.observeMembership(groupId, person.uid)
            }.data
            if (membership != null) {
                SideEffect { names[person.uid] = membership.value?.name.orEmpty() }
            }
        }
    }

    val people = raw?.mapNotNull { person ->
        names[person.uid]?.takeIf { it.isNotEmpty() }?.let { person.copy(name = it) }
    }
    val problem = when {
        denied -> "Live stage band hai: Realtime Database ke rules Publish karein."
        offline -> "Live stage se connection nahi (internet ya Realtime Database check karein)."
        else -> null
    }
    return RoomView(people, problem)
}

/** Someone who has just left, shown for a moment while teleporting away. */
data class Departure(val person: StagePerson, val place: Float, val number: Long)

/** What one group screen remembers about its stage, for arrivals and departures. */
class StageScene {
    val openedAt = System.currentTimeMillis()

    /** People already drawn, so the teleport plays only for new arrivals. */
    val present = mutableSetOf<String>()

    /** Where each person was last drawn, 0 (left) to 1 (right). */
    val drawn = mutableMapOf<String, Float>()

    val departures: SnapshotStateList<Departure> = mutableStateListOf()
    private var last = emptyMap<String, StagePerson>()
    private var count = 0L

    /** Takes the newest list and returns those who have just left. */
    fun update(people: List<StagePerson>): List<Departure> {
        val current = people.associateBy { it.uid }
        departures.removeAll { it.person.uid in current }
        val left = last.values.filter { it.uid !in current }
            .map { Departure(it, drawn[it.uid] ?: 0f, ++count) }
        left.forEach { present.remove(it.person.uid) }
        departures.addAll(left)
        last = current
        return left
    }
}

@Composable
fun rememberStageScene(groupId: String, people: List<StagePerson>?): StageScene {
    val scene = remember(groupId) { StageScene() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(scene, people) {
        if (people == null) return@LaunchedEffect
        scene.update(people).forEach { departure ->
            scope.launch {
                delay(DEPARTURE_MS)
                scene.departures.remove(departure)
            }
        }
    }
    return scene
}

/** "Anwar left the group", shown over the chat for a moment. */
@Composable
fun DepartureNotices(scene: StageScene, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        scene.departures.takeLast(3).forEach { departure ->
            Text(
                "${departure.person.name} left the group",
                color = TeleportBlue,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xDD000000))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

/**
 * Where everyone is drawn (left edges, in dp). A person who has moved stands exactly there, even
 * over others. Those who only arrived line up from the left, the newest first.
 */
private fun placesFor(people: List<StagePerson>, travel: Float): Map<String, Float> {
    val arrived = people.filter { it.x < 0f }.sortedByDescending { it.since }
    val step = if (arrived.size > 1) minOf(AVATAR_GAP.value, travel / (arrived.size - 1)) else 0f
    val places = mutableMapOf<String, Float>()
    arrived.forEachIndexed { index, person -> places[person.uid] = index * step }
    people.filter { it.x >= 0f }.forEach { places[it.uid] = it.x * travel }
    return places
}

/**
 * The chat stage of a group: the active background (blank by default), the group's weather and
 * the avatars of the people who are in the room now. A member swipes left or right anywhere on
 * the stage to move their own avatar. Tapping an avatar opens its actions; [onAvatarClick] also
 * gets the others standing at the same spot. [myName] is null for visitors, who only watch.
 */
@Composable
fun GroupStage(
    group: CloudGroup,
    myUid: String,
    myName: String?,
    room: RoomView,
    scene: StageScene,
    supervisors: List<Supervisor>,
    onAvatarClick: (StagePerson, List<StagePerson>) -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val current by StageRoom.current.collectAsStateWithLifecycle()
    val inRoom = myName != null && current?.groupId == group.id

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

    // Where my finger has put my avatar, while swiping
    var dragX by remember(group.id) { mutableStateOf<Float?>(null) }

    var hint by remember(group.id) { mutableStateOf(true) }
    LaunchedEffect(group.id) {
        delay(6000L)
        hint = false
    }

    var people = room.people.orEmpty()
    // Without a connection a member still sees their own avatar
    if (inRoom && room.problem != null && people.none { it.uid == myUid }) {
        people = people + StagePerson(myUid, myName.orEmpty(), StagePerson.ARRIVED, 0L)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(STAGE_RATIO)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0B0B12))
            .border(1.dp, StageGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        val travel = (maxWidth - AVATAR_WIDTH).value.coerceAtLeast(1f)
        val travelPx = with(LocalDensity.current) { travel.dp.toPx() }
        val places = placesFor(people, travel)
        val myPlace by rememberUpdatedState((places[myUid] ?: 0f) / travel)

        val swipe = if (inRoom) {
            Modifier
                .systemGestureExclusion()
                .pointerInput(group.id, travelPx) {
                    var sentAt = 0L
                    fun release() {
                        dragX?.let { StageRoom.moveTo(it) }
                        dragX = null
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { dragX = myPlace.coerceIn(0f, 1f) },
                        onDragEnd = { release() },
                        onDragCancel = { release() }
                    ) { change, amount ->
                        change.consume()
                        val next = ((dragX ?: myPlace) + amount / travelPx).coerceIn(0f, 1f)
                        dragX = next
                        // Others see the walk while it happens
                        val time = change.uptimeMillis
                        if (time - sentAt >= MOVE_SEND_MS) {
                            sentAt = time
                            StageRoom.moveTo(next)
                        }
                    }
                }
        } else {
            Modifier
        }

        picture?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        WeatherLayer(group.weather)

        Box(modifier = Modifier.fillMaxSize().then(swipe)) {
            val ghosts = scene.departures.filter { it.person.uid !in places }
            // The later arrival is drawn on top; my avatar is on top while I move it
            val everyone = (people + ghosts.map { it.person })
                .sortedWith(
                    compareBy<StagePerson> { if (dragX != null && it.uid == myUid) 1 else 0 }
                        .thenBy { it.since }
                )
            everyone.forEach { person ->
                key(person.uid) {
                    val ghost = ghosts.firstOrNull { it.person.uid == person.uid }
                    val dragging = person.uid == myUid && dragX != null
                    val target = when {
                        ghost != null -> ghost.place * travel
                        dragging -> (dragX ?: 0f) * travel
                        else -> places[person.uid] ?: 0f
                    }
                    if (ghost == null) SideEffect { scene.drawn[person.uid] = target / travel }
                    val left by animateFloatAsState(
                        targetValue = target,
                        animationSpec = if (dragging) snap() else tween(300),
                        label = "walk"
                    )
                    val badge = when {
                        person.uid == group.ownerUid -> "\uD83D\uDC51" // crown
                        supervisors.any { it.uid == person.uid } -> "\u2B50" // star
                        else -> ""
                    }
                    val arrives = remember {
                        val opened = System.currentTimeMillis()
                        person.uid !in scene.present && ghost == null &&
                            if (person.uid == myUid) {
                                opened - StageRoom.enteredAt < ARRIVING_MS
                            } else {
                                opened - scene.openedAt > SETTLING_MS
                            }
                    }
                    if (ghost == null) SideEffect { scene.present.add(person.uid) }
                    var tapped = Modifier.align(Alignment.BottomStart).offset(x = left.dp)
                    if (ghost == null) {
                        tapped = tapped.clickable {
                            val here = people.filter {
                                it.uid != person.uid &&
                                    abs((places[it.uid] ?: 0f) - target) < AVATAR_WIDTH.value * 0.7f
                            }
                            onAvatarClick(person, here)
                        }
                    }
                    StageFigure(person.uid, person.name, badge, arrives, ghost != null, now, tapped)
                }
            }
        }

        val message = room.problem ?: if (hint && inRoom) "\u2194 Swipe karke apna avatar move karein" else null
        if (message != null) {
            Text(
                message,
                color = StageGold,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xAA000000))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

/** One avatar. [arrives] plays the teleport in; [leaving] plays it backwards. */
@Composable
private fun StageFigure(
    uid: String,
    name: String,
    badge: String,
    arrives: Boolean,
    leaving: Boolean,
    now: Long,
    modifier: Modifier = Modifier
) {
    val viewModel = LocalAppViewModel.current
    val avatar = rememberLive(uid) { viewModel.store.observeAvatar(uid) }.data
    val look = avatar?.look(uid, now) ?: AvatarLooks.builtin(AvatarLooks.defaultNumber(uid))
    // 0: away, 1: here
    val progress = remember { Animatable(if (arrives) 0f else 1f) }
    LaunchedEffect(leaving) {
        progress.animateTo(if (leaving) 0f else 1f, tween(1300, easing = LinearEasing))
    }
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
        if (progress.value > 0f && progress.value < 1f) {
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
