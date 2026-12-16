package com.example.ui.screens

import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import com.example.ui.components.TELEPORT_MS
import com.example.ui.components.shownAt
import com.example.ui.components.drawTeleport
import com.example.domain.Crowns
import com.example.domain.Teleports
import com.example.data.remote.AvatarState
import com.example.ui.components.AvatarAura
import com.example.domain.AuthorityEngine
import androidx.compose.ui.zIndex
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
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

/** The stage is the full chat width; background pictures are stored in this shape. */
const val STAGE_RATIO = 720f / 400f

/** The sizes the Owner sets in App Control (percent). Everything on the stage follows them. */
object StageLook {
    var avatarPercent by mutableIntStateOf(100)
    var heightPercent by mutableIntStateOf(100)
    var widthPercent by mutableIntStateOf(100)
    var costumePercent by mutableIntStateOf(100)
    var crownWidthPercent by mutableIntStateOf(100)
    var crownHeightPercent by mutableIntStateOf(100)
}

private val avatarScale: Float get() = StageLook.avatarPercent / 100f
private val AVATAR_HEIGHT: androidx.compose.ui.unit.Dp get() = (120f * avatarScale).dp
private val AVATAR_WIDTH: androidx.compose.ui.unit.Dp get() = (80f * avatarScale).dp
/** The aura reaches only a little beyond the avatar. */
private val AURA_WIDTH: androidx.compose.ui.unit.Dp get() = (96f * avatarScale).dp
private val AURA_HEIGHT: androidx.compose.ui.unit.Dp get() = (108f * avatarScale).dp
/** From the bottom of the stage up to the feet: the room of the name label. */
private val AURA_LIFT: androidx.compose.ui.unit.Dp get() = (14f * avatarScale).dp
/** The usual distance between people who have just arrived. */
private val AVATAR_GAP: androidx.compose.ui.unit.Dp get() = (58f * avatarScale).dp
/** People already in the room when the screen opens do not teleport in again. */
private const val SETTLING_MS = 3000L
private const val ARRIVING_MS = 8000L
private const val DEPARTURE_MS = 4000L
private const val OFFLINE_HINT_MS = 8000L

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
        denied -> "The live stage is off: publish the Realtime Database rules."
        offline -> "No connection to the live stage (check internet or the Realtime Database)."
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

    /** When (on this phone) each person last got a new spot: the one who moved last stands in front. */
    val moveStamp = mutableMapOf<String, Long>()
    private val lastSpot = mutableMapOf<String, Float>()
    private var stampCount = 0L

    fun noteSpot(uid: String, spot: Float, since: Long) {
        val before = lastSpot.put(uid, spot)
        if (before == null) moveStamp[uid] = since
        else if (abs(before - spot) > 1f) moveStamp[uid] = 1_000_000_000_000_000L + ++stampCount
    }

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

/** The Cannon arena is three screens wide: barrels, the cannon with its flag, then the crowd. */
const val ARENA_BOARD = "__board"
private const val ARENA_SCREENS = 3
private const val ARENA_ZONE_LEFT = 0.355f
private const val ARENA_FLAG = 0.655f
private val ARENA_HEIGHT: androidx.compose.ui.unit.Dp get() = (270f * StageLook.heightPercent / 100f).dp

/** Holders of a ball stand on the cannon, between the barrels and the flag; the rest right of the flag. */
private fun arenaSpot(x: Float, hasBall: Boolean): Float =
    if (hasBall) x.coerceIn(ARENA_ZONE_LEFT, ARENA_FLAG - 0.075f)
    else x.coerceIn(ARENA_FLAG + 0.03f, 0.96f)

private fun arenaPlaces(people: List<StagePerson>, holders: Set<String>, travel: Float): Map<String, Float> {
    val places = mutableMapOf<String, Float>()
    for (holds in listOf(true, false)) {
        val group = people.filter { (it.uid in holders) == holds }
        val low = if (holds) ARENA_ZONE_LEFT else ARENA_FLAG + 0.03f
        val high = if (holds) ARENA_FLAG - 0.075f else 0.96f
        val arrived = group.filter { it.x < 0f }.sortedByDescending { it.since }
        arrived.forEachIndexed { index, person ->
            val share = if (arrived.size > 1) index.toFloat() / (arrived.size - 1) else 0f
            places[person.uid] = (low + (high - low) * share) * travel
        }
        group.filter { it.x >= 0f }.forEach { places[it.uid] = arenaSpot(it.x, holds) * travel }
    }
    return places
}

/**
 * The chat stage of a group: the active background (blank by default), the group's weather and
 * the avatars of the people who are in the room now. In move mode ([moving]) a member swipes
 * left or right to choose a spot ([draft]). Otherwise tapping an avatar opens its actions; [onAvatarClick] also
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
    moving: Boolean,
    draft: Float?,
    onDraft: (Float) -> Unit,
    onAvatarClick: (StagePerson, List<StagePerson>) -> Unit,
    modifier: Modifier = Modifier,
    /** A swipe over the stage: -1 to the left, 1 to the right (not while moving). */
    onSwipe: (Int) -> Unit = {},
    /** Cannon arena only: who holds a loaded ball. Null in every other group. */
    holders: Set<String>? = null,
    /** Cannon arena only: the barrel game shown as the first screen of the arena. */
    board: (@Composable () -> Unit)? = null,
    /** Cannon arena only: the person (or [ARENA_BOARD]) the camera looks at. */
    focus: String? = null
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

    var people = room.people.orEmpty()
    // Without a connection a member still sees their own avatar
    if (inRoom && room.problem != null && people.none { it.uid == myUid }) {
        people = people + StagePerson(myUid, myName.orEmpty(), StagePerson.ARRIVED, 0L)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .fillMaxWidth(if (holders != null) 1f else StageLook.widthPercent / 100f)
            .then(
                if (holders != null) Modifier.height(ARENA_HEIGHT)
                else Modifier.aspectRatio(STAGE_RATIO / (StageLook.heightPercent / 100f))
            )
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0B0B12))
            .border(1.dp, StageGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        val viewW = maxWidth
        val worldW = if (holders != null) viewW * ARENA_SCREENS else viewW
        val travel = (worldW - AVATAR_WIDTH).value.coerceAtLeast(1f)
        val travelPx = with(LocalDensity.current) { travel.dp.toPx() }
        val places = if (holders == null) placesFor(people, travel) else arenaPlaces(people, holders, travel)
        // The camera: it slides to the person the swipe chose
        val camera = remember { Animatable(0f) }
        val lookAt = if (focus == null || focus == ARENA_BOARD) 0f
            else ((places[focus] ?: 0f) + AVATAR_WIDTH.value / 2 - viewW.value / 2)
                .coerceIn(0f, viewW.value * (ARENA_SCREENS - 1))
        LaunchedEffect(lookAt) { camera.animateTo(lookAt, tween(450)) }
        val myPlace by rememberUpdatedState((places[myUid] ?: 0f) / travel)

        val move by rememberUpdatedState(onDraft)
        val chosen by rememberUpdatedState(draft)
        val swipe = if (inRoom && moving) {
            Modifier
                .systemGestureExclusion()
                .pointerInput(group.id, travelPx, true) {
                    var at = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { at = (chosen ?: myPlace).coerceIn(0f, 1f) }
                    ) { change, amount ->
                        change.consume()
                        at = (at + amount * (if (holders != null) ARENA_SCREENS.toFloat() else 1f) / travelPx).coerceIn(0f, 1f)
                        move(at)
                    }
                }
        } else {
            val swiped by rememberUpdatedState(onSwipe)
            Modifier.pointerInput(group.id, travelPx, false) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (abs(total) > 60f) {
                            val dir = if (total < 0f) -1 else 1
                            swiped(if (holders != null) -dir else dir)
                        }
                    }
                ) { _, amount -> total += amount }
            }
        }

        Box(
            modifier = if (holders == null) Modifier.fillMaxSize()
            else Modifier.requiredWidth(worldW).fillMaxHeight()
                .offset(x = (-camera.value).dp)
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
        if (holders != null) {
            ArenaBackdrop(viewW, worldW)
            if (board != null) Box(Modifier.width(viewW).fillMaxHeight()) { board() }
        }

        // Double tap on the stage: my avatar walks there. The next double tap works after 2 seconds.
        var lastDoubleTap by remember { mutableLongStateOf(0L) }
        val walkTo = if (inRoom && !moving && holders == null) {
            Modifier.pointerInput(group.id, travelPx) {
                detectTapGestures(onDoubleTap = { tap ->
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastDoubleTap >= 2000L) {
                        lastDoubleTap = nowMs
                        val spot = (tap.x - AVATAR_WIDTH.toPx() / 2f) / travelPx
                        StageRoom.moveTo(spot.coerceIn(0f, 1f))
                    }
                })
            }
        } else Modifier

        Box(modifier = (if (holders == null) Modifier.fillMaxSize() else Modifier.fillMaxSize()).then(walkTo).then(swipe)) {
            val ghosts = scene.departures.filter { it.person.uid !in places }
            // The later arrival is drawn on top; my avatar is on top while I move it
            people.forEach { scene.noteSpot(it.uid, places[it.uid] ?: 0f, it.since) }
            val everyone = (people + ghosts.map { it.person })
                .sortedWith(
                    compareBy<StagePerson> { if (moving && it.uid == myUid) 1 else 0 }
                        .thenBy { scene.moveStamp[it.uid] ?: it.since }
                )
            everyone.forEach { person ->
                key(person.uid) {
                    val ghost = ghosts.firstOrNull { it.person.uid == person.uid }
                    val dragging = moving && person.uid == myUid && draft != null
                    val target = when {
                        ghost != null -> ghost.place * travel
                        dragging -> (if (holders == null) (draft ?: 0f) else arenaSpot(draft ?: 0f, person.uid in holders)) * travel
                        else -> places[person.uid] ?: 0f
                    }
                    if (ghost == null) SideEffect { scene.drawn[person.uid] = target / travel }
                    // A far spot takes longer; the avatar hops along the way and lands flat
                    val tracker = remember { floatArrayOf(target, 0f) }
                    if (tracker[0] != target) { tracker[1] = abs(target - tracker[0]); tracker[0] = target }
                    val moveMs = (380 + tracker[1] * 2.4f).toInt().coerceIn(380, 1500)
                    val left by animateFloatAsState(
                        targetValue = target,
                        animationSpec = if (dragging) tween(140, easing = LinearEasing) else tween(moveMs, easing = androidx.compose.animation.core.LinearOutSlowInEasing),
                        label = "walk"
                    )
                    val travelling by animateFloatAsState(
                        if (abs(left - target) > 2f) 1f else 0f, tween(160), label = "travelling"
                    )
                    val hop = (travelling * 15f * abs(sin(PI * left / 38.0)).toFloat()).dp
                    // Landing on someone's spot: stand a little above them, in front
                    val myStamp = if (dragging) Long.MAX_VALUE else (scene.moveStamp[person.uid] ?: person.since)
                    val standsOnTop = ghost == null && (person.x >= 0f || dragging) && people.any {
                        it.uid != person.uid && abs((places[it.uid] ?: 0f) - target) < AVATAR_WIDTH.value * 0.7f &&
                            (scene.moveStamp[it.uid] ?: it.since) < myStamp
                    }
                    val stack by androidx.compose.animation.core.animateDpAsState(
                        if (standsOnTop) 24.dp else 0.dp, tween(260), label = "stack"
                    )
                    val badge = when {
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
                    // 0: away, 1: here
                    val progress = remember { Animatable(if (arrives) 0f else 1f) }
                    val leaving = ghost != null
                    val worn = rememberLive(person.uid) { viewModel.store.observeAvatar(person.uid) }
                    val known by rememberUpdatedState(worn.data != null || worn.error != null)
                    LaunchedEffect(leaving) {
                        // Wait a moment, so that the arrival plays this person's own teleport
                        if (arrives && !leaving) {
                            withTimeoutOrNull(1200L) { snapshotFlow { known }.first { it } }
                        }
                        progress.animateTo(
                            if (leaving) 0f else 1f,
                            tween(TELEPORT_MS, easing = LinearEasing)
                        )
                    }
                    val card = rememberLive(person.uid) { viewModel.account.observeCard(person.uid) }.data
                    // Behind every avatar, so that no aura hides a neighbour
                    AvatarAura(
                        level = AuthorityEngine.getLevel(card?.authority ?: 0L),
                        modifier = Modifier
                            .zIndex(-1f)
                            .align(Alignment.BottomStart)
                            .offset(x = left.dp - (AURA_WIDTH - AVATAR_WIDTH) / 2, y = -AURA_LIFT - hop - stack)
                            .size(AURA_WIDTH, AURA_HEIGHT)
                            .graphicsLayer { alpha = shownAt(progress.value) }
                    )
                    var tapped = Modifier.align(Alignment.BottomStart).offset(x = left.dp, y = -hop - stack)
                    if (ghost == null && !moving) {
                        tapped = tapped.clickable {
                            val here = people.filter {
                                it.uid != person.uid &&
                                    abs((places[it.uid] ?: 0f) - target) < AVATAR_WIDTH.value * 0.7f
                            }
                            onAvatarClick(person, here)
                        }
                    }
                    StageFigure(person.uid, person.name, badge, worn.data, progress.value, now, tapped, chosen = ghost == null && person.uid == focus && person.uid != myUid)
                }
            }
        }

        }

        val message = when {
            moving -> "\u2194 Swipe left or right, then tap Done"
            else -> room.problem
        }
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

/** One avatar. [progress] runs from 0 (away) to 1 (here) while teleporting. */
@Composable
private fun StageFigure(
    uid: String,
    name: String,
    badge: String,
    avatar: AvatarState?,
    progress: Float,
    now: Long,
    modifier: Modifier = Modifier,
    chosen: Boolean = false
) {
    val teleport = avatar?.teleport(now) ?: Teleports.classic
    val look = avatar?.look(uid, now) ?: AvatarLooks.builtin(AvatarLooks.defaultNumber(uid))
    val shown = shownAt(progress)

    Box(modifier = modifier.width(AVATAR_WIDTH).padding(bottom = 3.dp)) {
        if (chosen) Box(
            Modifier.align(Alignment.BottomCenter).offset(y = 2.dp).size(AVATAR_WIDTH, 12.dp)
                .clip(androidx.compose.foundation.shape.CircleShape).background(StageGold.copy(alpha = 0.55f))
        )
        Column(
            modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = shown },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Room above the head: the badge on top, a crown below it
            Box(modifier = Modifier.height(26.dp), contentAlignment = Alignment.TopCenter) {
                if (chosen) {
                    val pulse by rememberInfiniteTransition(label = "chosen").animateFloat(
                        0f, 5f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "bob"
                    )
                    Text("\u25BC", color = StageGold, fontSize = 15.sp, modifier = Modifier.offset(y = pulse.dp))
                } else if (badge.isNotEmpty()) Text(badge, fontSize = 11.sp, lineHeight = 13.sp)
            }
            CrownedAvatar(
                look, uid, avatar?.let { Crowns.of(it.crown) }, name,
                Modifier.fillMaxWidth().height(AVATAR_HEIGHT)
            )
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
        if (progress > 0f && progress < 1f) {
            Canvas(modifier = Modifier.matchParentSize()) { drawTeleport(teleport, progress) }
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


/**
 * The night sea behind the arena: the barrels' frame at the left, the big cannon on a ship deck in
 * the middle, the pirate flag where the cannon zone ends and open deck for the crowd to its right.
 */
@Composable
private fun BoxScope.ArenaBackdrop(viewW: androidx.compose.ui.unit.Dp, worldW: androidx.compose.ui.unit.Dp) {
    Canvas(modifier = Modifier.requiredWidth(worldW).fillMaxHeight()) {
        val w = size.width
        val h = size.height
        val horizon = h * 0.58f
        drawRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(Color(0xFF070B22), Color(0xFF16284F), Color(0xFF1E4560)), 0f, horizon
            ),
            size = Size(w, horizon)
        )
        drawRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(Color(0xFF0E3B4A), Color(0xFF06222C)), horizon, h
            ),
            topLeft = Offset(0f, horizon), size = Size(w, h - horizon)
        )
        // stars
        var seed = 7L
        repeat(70) {
            seed = (seed * 1103515245L + 12345L) and 0x7fffffffL
            val sx = (seed % 1000L) / 1000f * w
            seed = (seed * 1103515245L + 12345L) and 0x7fffffffL
            val sy = (seed % 1000L) / 1000f * horizon * 0.8f
            drawCircle(Color.White.copy(alpha = 0.55f), radius = 1.3f, center = Offset(sx, sy))
        }
        // moon and a ship far away
        val one = w / ARENA_SCREENS
        drawCircle(Color(0xFFF4F0DC), radius = h * 0.06f, center = Offset(one * 0.88f, h * 0.2f))
        val mast = Offset(one * 1.12f, horizon)
        drawRect(Color(0xFF101828), Offset(mast.x - 2f, mast.y - h * 0.3f), Size(4f, h * 0.3f))
        drawRect(Color(0xFF101828), Offset(mast.x - h * 0.13f, mast.y - h * 0.26f), Size(h * 0.26f, h * 0.12f))
        drawRect(Color(0xFF101828), Offset(mast.x - h * 0.16f, mast.y - 6f), Size(h * 0.32f, 12f))
        // the deck
        val deckTop = h * 0.8f
        drawRect(Color(0xFF4A2D18), Offset(one * 1f, deckTop), Size(w - one, h - deckTop))
        for (n in 0..40) {
            val x = one + n * ((w - one) / 40f)
            drawLine(Color(0xFF2E1A0C), Offset(x, deckTop), Offset(x, h), strokeWidth = 2f)
        }
        // the big cannon, mouth to the left
        val cx = one * 1.5f
        val base = deckTop + 6f
        val bodyH = h * 0.2f
        val tubeW = one * 0.62f
        rotateCannon(cx, base - bodyH * 1.45f, tubeW, bodyH)
        drawRoundRect(
            Color(0xFF5B3A1E), Offset(cx - one * 0.2f, base - bodyH * 0.8f), Size(one * 0.52f, bodyH * 0.8f),
            androidx.compose.ui.geometry.CornerRadius(10f)
        )
        for (dx in listOf(-0.11f, 0.2f)) {
            drawCircle(Color(0xFF2B1A0C), radius = bodyH * 0.55f, center = Offset(cx + one * dx, base - bodyH * 0.45f))
            drawCircle(Color(0xFFB9852F), radius = bodyH * 0.4f, center = Offset(cx + one * dx, base - bodyH * 0.45f), style = Stroke(5f))
            drawCircle(Color(0xFFB9852F), radius = bodyH * 0.1f, center = Offset(cx + one * dx, base - bodyH * 0.45f))
        }
        // the pirate flag where the cannon zone ends
        val fx = w * ARENA_FLAG
        drawRect(Color(0xFFD9C79A), Offset(fx, h * 0.34f), Size(5f, h * 0.5f))
        drawRect(Color(0xFF0C0C10), Offset(fx + 5f, h * 0.34f), Size(one * 0.2f, h * 0.17f))
        drawCircle(Color.White, radius = h * 0.03f, center = Offset(fx + 5f + one * 0.1f, h * 0.405f))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.rotateCannon(cx: Float, cy: Float, length: Float, thick: Float) {
    rotate(-9f, Offset(cx, cy)) {
        drawRoundRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(Color(0xFFD9A441), Color(0xFF8A5F1E), Color(0xFF3A260D)), cy - thick / 2, cy + thick / 2
            ),
            Offset(cx - length * 0.6f, cy - thick / 2), Size(length, thick),
            androidx.compose.ui.geometry.CornerRadius(thick / 2.2f)
        )
        drawCircle(Color(0xFF120A04), radius = thick * 0.36f, center = Offset(cx - length * 0.6f, cy))
        drawRect(Color(0xFFB9852F), Offset(cx - length * 0.3f, cy - thick / 2), Size(10f, thick))
    }
}
