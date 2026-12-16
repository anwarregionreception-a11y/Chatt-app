@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.UserEntity
import com.example.data.remote.GameShop
import com.example.data.remote.CannonPerson
import com.example.data.remote.CannonState
import com.example.data.remote.CloudCannonService
import com.example.data.remote.CloudCannonRoomService
import com.example.data.remote.Gift
import com.example.domain.AvatarLooks
import com.example.domain.CannonConfig
import com.example.domain.CannonPrize
import com.example.domain.CannonRules
import com.example.domain.LiveGifts
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * The Cannon game. The page assets/games/cannon.html shows the barrels and the cannon; balls,
 * barrels and rewards are saved online by CloudCannonService, which the page asks for every
 * change.
 */
@Composable
fun CannonGameScreen(currentUser: UserEntity, onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val context = LocalContext.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val uid = myUid.orEmpty()
    val scope = rememberCoroutineScope()

    val setup = rememberLive("cannon_setup") { viewModel.cannon.observeConfig() }
    val saved = rememberLive(uid) { viewModel.cannon.observe(uid) }
    val knife = rememberLive(uid) { viewModel.knife.observe(uid) }
    val shop = rememberLive("cannon_gift_shop") { viewModel.gifts.observeShop() }
    val owned = rememberLive(uid) { viewModel.gifts.observeOwned(uid) }
    val avatar = rememberLive(uid) { viewModel.store.observeAvatar(uid) }
    val config = setup.data?.value
    val setupLoaded = setup.data != null

    var pageReady by remember { mutableStateOf(false) }
    var profileOf by remember { mutableStateOf<Pair<String, String>?>(null) }
    var busy by remember { mutableStateOf(false) } // a shot is in the air or being saved
    var leaveAsked by remember { mutableLongStateOf(0L) }
    var state by remember(uid) { mutableStateOf<CannonState?>(null) }
    var startProblem by remember { mutableStateOf<String?>(null) }
    var avatarPicture by remember { mutableStateOf("") }
    val giftPictures = remember { mutableMapOf<String, String>() }
    val page = remember { mutableStateOf<WebView?>(null) }
    var session by remember { mutableStateOf<CloudCannonRoomService.Session?>(null) }
    val arena = remember { viewModel.cannonRoom.observe().catch { emit(emptyList()) } }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val sentLooks = remember { mutableSetOf<String>() }

    fun tell(call: String) {
        page.value?.evaluateJavascript("window.cannon && cannon.$call", null)
    }

    // An older state never replaces a newer one
    fun show(next: CannonState) {
        val current = state
        if (current == null || next.rev >= current.rev) state = next
    }

    LaunchedEffect(uid) {
        // Knife Tokens can be won here, so that record has to exist too
        viewModel.knife.ensure(uid)
        viewModel.cannon.ensure(uid).onFailure { startProblem = it.message }
    }

    LaunchedEffect(saved.data) { saved.data?.value?.let { show(it) } }

    val look = avatar.data?.look(uid, System.currentTimeMillis())
    LaunchedEffect(look) {
        if (look != null) avatarPicture = avatarUrl(context, viewModel.store, look)
    }

    // My place in the arena: others see my cannon and the results of my shots
    val myName = currentUser.name
    // When the phone loses the internet and gets it back, the page starts the same red-light wait as for a new player
    DisposableEffect(Unit) {
        val manager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        var online = true
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                val ok = caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (ok && !online) {
                    online = true
                    page.value?.post { tell("reconnect()") }
                } else if (!ok) online = false
            }
            override fun onLost(network: android.net.Network) { online = false }
        }
        try { manager?.registerDefaultNetworkCallback(callback) } catch (_: Exception) {}
        onDispose { try { manager?.unregisterNetworkCallback(callback) } catch (_: Exception) {} }
    }

    DisposableEffect(uid, myName, look) {
        val joined = if (uid.isNotEmpty() && look != null) {
            viewModel.cannonRoom.Session(uid, myName, look)
        } else null
        session = joined
        onDispose { joined?.close(); if (session === joined) session = null }
    }

    // The others in the arena, with their pictures
    val others = arena.value.filter { it.uid != uid }
    LaunchedEffect(pageReady, others) {
        if (!pageReady) return@LaunchedEffect
        val pictures = JSONObject()
        others.map { it.look }.filter { it.isNotEmpty() && it !in sentLooks }.distinct().take(12).forEach { picture ->
            val url = runCatching { avatarUrl(context, viewModel.store, picture, 240) }.getOrDefault("")
            if (url.isNotEmpty()) { pictures.put(picture, url); sentLooks.add(picture) }
        }
        if (pictures.length() > 0) tell("pictures($pictures)")
        val list = JSONArray()
        others.forEach { list.put(personJson(it)) }
        tell("people($list)")
    }

    // The barrels, and the gift pictures they need
    val myGifts = owned.data.orEmpty().groupingBy { it.itemId }.eachCount()
    val appSettings = rememberLive("cannon_app_config") { viewModel.appConfig.observe() }.data ?: com.example.data.remote.AppConfig()
    val shopPictures = rememberLive("cannon_shop_pics") { viewModel.gameShop.observe() }.data
    LaunchedEffect(pageReady, config, setupLoaded, shop.data, myGifts.keys, shopPictures, appSettings) {
        if (!pageReady || !setupLoaded) return@LaunchedEffect
        val items = shop.data.orEmpty().associateBy { it.id }
        val needed = config?.let { c -> (c.barrel + c.armored + c.goldArmored).filter { it.type == "gift" } }
            .orEmpty().map { it.id }.toSet() + myGifts.keys
        val gifts = JSONObject()
        needed.forEach { id ->
            val item = items[id]
            val picture = giftPictures[id] ?: giftUrl(context, id, item)?.also { giftPictures[id] = it }
            gifts.put(
                id,
                JSONObject()
                    .put("name", item?.name ?: LiveGifts.of(id)?.name ?: "Gift")
                    .put("src", picture.orEmpty())
            )
        }
        // The Owner's Game Shop pictures replace the built-in ball art inside the game
        val itemPics = JSONObject()
        shopPictures.orEmpty().forEach { (id, entry) ->
            val bytes = entry.image ?: return@forEach
            if (id !in GameShop.CANNON_ITEMS && id != "skeleton" && id != "diamond") return@forEach
            val url = withContext(Dispatchers.Default) {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.dataUrl(128)
            }
            if (url != null) itemPics.put(id, url)
        }
        tell("setup(${JSONObject().put("config", configJson(config)).put("gifts", gifts).put("itemPics", itemPics).put("welcome", appSettings.cannonWelcome).put("newcomer", appSettings.newcomerSeconds)})")
    }

    // The light is the same for everybody because it follows the server clock
    LaunchedEffect(pageReady) {
        if (pageReady) viewModel.cannonRoom.clockOffsets().collect { tell("clock($it)") }
    }

    val coins = coinText(currentUser.walletCoins)
    LaunchedEffect(pageReady, currentUser.name, coins, currentUser.authorityCoins, knife.data, myGifts, avatarPicture) {
        if (!pageReady) return@LaunchedEffect
        val counts = JSONObject()
        myGifts.forEach { (id, count) -> counts.put(id, count) }
        val player = JSONObject()
            .put("name", currentUser.name)
            .put("avatar", avatarPicture)
            .put("coins", coins)
            .put("authority", currentUser.authorityCoins)
            .put("knife", knife.data?.tokens ?: 0)
            .put("gifts", counts)
        tell("player($player)")
    }

    LaunchedEffect(pageReady, state, config) {
        val current = state
        if (pageReady && current != null) tell("state(${stateJson(current, config)})")
    }

    val problem = setup.error ?: saved.error ?: startProblem
    LaunchedEffect(pageReady, problem) {
        if (pageReady && problem != null) tell("problem(${JSONObject.quote(problem)})")
    }

    // Every change the page asks for; the new state is shown before the answer
    val latestConfig by rememberUpdatedState(config)
    fun answer(id: Int, result: JSONObject) {
        tell("reply($id,$result)")
    }

    fun done(id: Int, next: Result<CannonState>, prize: CannonPrize? = null) {
        next.onSuccess {
            show(it)
            state?.let { newest -> tell("state(${stateJson(newest, latestConfig)})") }
            val result = JSONObject().put("ok", true)
            if (prize != null) result.put("prize", prizeJson(prize))
            answer(id, result)
        }.onFailure {
            answer(id, JSONObject().put("ok", false).put("error", stepError(it, "saving the gifts")))
        }
    }

    fun received(id: Int, action: String, text: String) {
        val data = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
        val ok = JSONObject().put("ok", true)
        when (action) {
            "ready" -> {
                pageReady = true
                answer(id, ok)
            }
            "swipe" -> {
                ArenaSwipes.flow.tryEmit(data.optInt("dir", 1))
                answer(id, ok)
            }
            "place" -> {
                session?.place(data.optDouble("x", 405.0), data.optDouble("aim", 10.0), data.optString("ball"))
                answer(id, ok)
            }
            "fire" -> {
                session?.fire()
                answer(id, ok)
            }
            "profile" -> {
                val target = data.optString("uid").ifBlank { uid }
                val label = data.optString("name").ifBlank { myName }
                if (target.isNotBlank()) profileOf = target to label
                answer(id, ok)
            }
            "say" -> {
                session?.say(data.optString("text"))
                answer(id, ok)
            }
            "busy" -> {
                busy = data.optBoolean("on")
                answer(id, ok)
            }
            "layout" -> {
                val list = data.optJSONArray("layout") ?: JSONArray()
                val layout = List(list.length()) { list.optLong(it) }
                // Kept here too, so that the next state does not move barrels back
                state = state?.copy(layout = layout)
                scope.launch { viewModel.cannon.saveLayout(layout) }
                answer(id, ok)
            }
            "buy" -> scope.launch {
                done(id, viewModel.cannon.buy(uid, data.optString("ball"), data.optLong("quantity")))
            }
            "ticket" -> scope.launch {
                val sent = viewModel.cannon.enterDraw(
                    uid, data.optLong("round"), data.optString("ball"), data.optBoolean("green"),
                    data.optLong("pressAt"), state
                )
                sent.getOrNull()?.let { used ->
                    show(used)
                    state?.let { newest -> tell("state(${stateJson(newest, latestConfig)})") }
                }
                answer(
                    id,
                    JSONObject().put("ok", sent.isSuccess)
                        .put("error", stepError(sent.exceptionOrNull(), "sending the shot"))
                )
            }
            "draw" -> scope.launch {
                val result = viewModel.cannon.draw(data.optLong("round"))
                val draw = result.getOrNull()
                answer(
                    id,
                    JSONObject().put("ok", draw != null)
                        .put("error", stepError(result.exceptionOrNull(), "the draw"))
                        .put("mine", draw?.winner == uid)
                        .put("name", arena.value.firstOrNull { it.uid == draw?.winner }?.name.orEmpty())
                )
            }
            "shoot" -> scope.launch {
                val fired = viewModel.cannon.shoot(uid, data.optString("ball"), data.optBoolean("green"), data.optLong("round"))
                done(
                    id,
                    fired.exceptionOrNull()?.let { Result.failure(Exception(stepError(it, "firing"))) } ?: fired
                )
            }
            "claims" -> scope.launch {
                val list = data.optJSONArray("items") ?: JSONArray()
                val items = List(list.length()) {
                    val one = list.optJSONObject(it) ?: JSONObject()
                    CloudCannonService.ClaimItem(one.optString("k"), one.optLong("serial"))
                }
                val result = viewModel.cannon.claimMany(uid, items)
                result.onSuccess { (next, parts) ->
                    show(next)
                    state?.let { newest -> tell("state(${stateJson(newest, latestConfig)})") }
                    val array = JSONArray()
                    parts.forEach { part ->
                        val one = JSONObject().put("ok", part.ok).put("error", part.error)
                        part.prize?.let { one.put("prize", prizeJson(it)) }
                        array.put(one)
                    }
                    answer(id, JSONObject().put("ok", true).put("results", array))
                }.onFailure {
                    answer(id, JSONObject().put("ok", false).put("error", it.message ?: "Something went wrong"))
                }
            }
            "crack" -> scope.launch {
                done(id, viewModel.cannon.crack(uid, data.optLong("serial")))
            }
            "claim", "silver" -> scope.launch {
                val result = if (action == "silver") viewModel.cannon.claimSilver(uid)
                else viewModel.cannon.claim(uid, data.optLong("serial"))
                done(id, result.map { it.first }, result.getOrNull()?.second)
            }
            else -> answer(id, JSONObject().put("ok", false).put("error", "Unknown action"))
        }
    }

    // Back first closes an open sheet of the game
    fun goBack() {
        val now = SystemClock.elapsedRealtime()
        val view = page.value
        if (busy && now - leaveAsked > LEAVE_AGAIN_MS) {
            leaveAsked = now
            viewModel.showMessage("Your rewards are being saved. Press back again to leave anyway.")
        } else if (view == null || !pageReady) {
            onBack()
        } else {
            view.evaluateJavascript("window.cannon ? cannon.back() : false") { closed ->
                if (closed != "true") onBack()
            }
        }
    }

    BackHandler { goBack() }

    profileOf?.let { (who, label) ->
        ProfileDialog(uid = who, fallbackName = label, onDismiss = { profileOf = null }, isFriend = false)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cannon") },
                navigationIcon = {
                    IconButton(onClick = { goBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        CannonPage(
            onCreated = { page.value = it },
            onMessage = { id, action, data -> received(id, action, data) },
            modifier = Modifier.fillMaxSize().padding(padding)
        )
    }
}

private const val LEAVE_AGAIN_MS = 4_000L

private fun personJson(person: CannonPerson) = JSONObject()
    .put("uid", person.uid).put("name", person.name).put("look", person.look)
    .put("x", person.x).put("aim", person.aim).put("ball", person.ball)
    .put("since", person.since).put("fire", person.fire).put("said", person.said).put("text", person.text)

private fun prizeJson(prize: CannonPrize) =
    JSONObject().put("t", prize.type).put("id", prize.id).put("n", prize.amount)

private fun configJson(config: CannonConfig?): JSONObject {
    val prices = JSONObject()
    CannonRules.SHOP.forEach { prices.put(it, config?.price(it) ?: 0L) }
    val json = JSONObject().put("ready", config?.isReady == true).put("price", prices)
    CannonRules.LISTS.forEach { name ->
        val list = JSONArray()
        config?.list(name).orEmpty().forEach { list.put(prizeJson(it)) }
        json.put(name, list)
    }
    return json
}

private fun stateJson(state: CannonState, config: CannonConfig?): JSONObject {
    val stock = JSONObject()
    state.stock.forEach { (ball, count) -> stock.put(ball, count) }
    val barrels = JSONArray()
    state.alive.forEach { serial ->
        val kind = if (serial == state.special) CannonRules.specialKind(state.born, serial) else "normal"
        val prize = config?.let { CannonRules.prize(it, state.born, state.special, serial) }
        barrels.put(
            JSONObject()
                .put("s", serial)
                .put("kind", kind)
                .put("prize", prize?.let { prizeJson(it) } ?: JSONObject.NULL)
        )
    }
    return JSONObject()
        .put("rev", state.rev)
        .put("stock", stock)
        .put("shots", state.shots)
        .put("claimed", state.claimed)
        .put("special", state.special)
        .put("specialHits", state.specialHits)
        .put("layout", JSONArray(state.layout))
        .put("barrels", barrels)
}

private fun Bitmap.dataUrl(maxHeight: Int): String {
    val small = if (height <= maxHeight) this
    else Bitmap.createScaledBitmap(this, (width * maxHeight / height).coerceAtLeast(1), maxHeight, true)
    val bytes = ByteArrayOutputStream()
    small.compress(Bitmap.CompressFormat.PNG, 100, bytes)
    return "data:image/png;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
}

/** The avatar the user is wearing, for the page. */
private suspend fun avatarUrl(
    context: Context,
    store: com.example.data.remote.CloudStoreService,
    look: String,
    height: Int = 360
): String {
    val number = AvatarLooks.numberOf(look)
    val picture = if (number == null) PictureCache.avatar(context, store, look)?.asAndroidBitmap() else null
    return withContext(Dispatchers.Default) {
        val bitmap = picture
            ?: BitmapFactory.decodeResource(context.resources, AvatarRes.of(number ?: 1))
        bitmap?.dataUrl(height).orEmpty()
    }
}

/** A gift picture for the page: the app's own gifts, or the one the Owner uploaded. */
private suspend fun giftUrl(context: Context, id: String, item: Gift?): String? =
    withContext(Dispatchers.Default) {
        val own = LiveGifts.of(id)
        val uploaded = item?.image
        when {
            own != null && gemSheetOf(own) != null -> BitmapFactory.decodeResource(context.resources, gemSheetOf(own)!!)?.let {
                // One picture of the turning diamond: the sixth of 32
                Bitmap.createBitmap(it, 5 * GEM_FRAME_SIZE, 0, GEM_FRAME_SIZE, GEM_FRAME_SIZE).dataUrl(128)
            }
            own != null -> BitmapFactory.decodeResource(context.resources, pictureOf(own))?.dataUrl(128)
            // Animated gifts stay still inside Cannon: only the first picture, small
            uploaded != null -> BitmapFactory.decodeByteArray(uploaded, 0, uploaded.size)?.dataUrl(128)
            else -> null
        }
    }

/** What the game page asks the app. These calls arrive on a background thread. */
private class CannonBridge(private val received: (Int, String, String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun send(id: Int, action: String, data: String) {
        main.post { received(id, action, data) }
    }
}

@Composable
private fun CannonPage(
    onCreated: (WebView) -> Unit,
    onMessage: (Int, String, String) -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    val message by rememberUpdatedState(onMessage)
    val webView = remember {
        val bridge = CannonBridge { id, action, data -> message(id, action, data) }
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // Without a full size here the page is given no height and stays blank
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(0xFF0B111D.toInt())
            webViewClient = WebViewClient()
            addJavascriptInterface(bridge, "CannonApp")
            loadUrl("file:///android_asset/games/cannon.html")
        }.also(onCreated)
    }
    DisposableEffect(webView) { onDispose { webView.destroy() } }
    AndroidView(factory = { webView }, modifier = modifier)
}

/** Swipes made on the barrel game; the arena moves its camera to the next or previous stop. */
object ArenaSwipes {
    val flow = kotlinx.coroutines.flow.MutableSharedFlow<Int>(extraBufferCapacity = 4)
}


/** The same message, but a refused write also says which step it was, so a problem can be found quickly. */
private fun stepError(e: Throwable?, step: String): String {
    val message = e?.message ?: return ""
    return if (message.startsWith("Permission denied")) "$message (while $step)" else message
}
