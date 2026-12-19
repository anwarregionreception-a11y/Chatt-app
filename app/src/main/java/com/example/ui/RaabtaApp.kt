package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.AppConstants
import com.example.data.local.UserEntity
import com.example.data.local.UserRoles
import com.example.data.remote.CloudPresenceService
import com.example.ui.screens.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateFloat
import kotlinx.coroutines.flow.first

object Routes {
    const val HOME = "home"
    const val DIRECT_CHAT = "chat/{peerId}"
    const val GROUP_CHAT = "group/{groupId}"
    const val ANNOUNCEMENTS = "announcements"
    const val TOP_UP = "top_up"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val PEOPLE = "people"
    const val MATCH = "match"
    const val SPIN = "spin"
    const val GAMES = "games"
    const val GAME_KNIFE = "game_knife"
    const val GAME_LOTTERY = "game_lottery"
    const val VAULTS = "vaults"
    const val VAULT = "vault/{vaultId}"
    const val GAME_CANNON = "game_cannon"
    const val GAME_SHOP = "game_shop"
    const val DAILY = "game_daily"
    const val TTT = "game_ttt"
    const val LUDO = "game_ludo"
    const val CLAW = "game_claw"
    const val HOOP = "game_hoop"
    const val CLAW_MACHINE = "claw/{machineId}"
    const val HOOP_MACHINE = "hoop/{machineId}"
    const val WHEEL = "game_wheel"
    const val WHEEL_MACHINE = "wheel/{machineId}"
    const val SUGGESTIONS = "suggestions"
    const val SUPPORT = "support"
    const val DONATION = "donation"
    const val ACCOUNTS = "accounts"
    const val AUTHORITY_GUIDE = "authority_guide"
    const val ADMIN_PANEL = "admin_panel"
    const val FAQ = "faq"
    const val GROUP_INFO = "group_info/{groupId}"
    const val SHOP = "shop?groupId={groupId}"
    const val GROUP_SETTINGS = "groupSettings/{groupId}"
    fun groupSettings(groupId: String) = "groupSettings/$groupId"
    const val AVATAR = "avatar"

    fun directChat(peerId: String) = "chat/$peerId"
    fun groupChat(groupId: String) = "group/$groupId"
    fun vault(vaultId: String) = "vault/$vaultId"
    fun groupInfo(groupId: String) = "group_info/$groupId"
    fun shop(groupId: String? = null) = if (groupId == null) "shop" else "shop?groupId=$groupId"
}

enum class HomeTab(val label: String) {
    CHAT("Chat"),
    GROUP("Group"),
    MENU("Menu"),
    RATING("Rating"),
    ADS("Ads")
}

@Composable
fun RaabtaAppRoot(viewModel: RaabtaViewModel) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val toastMsg by viewModel.toastMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Android 13 and newer ask before notifications can be shown
    val context = LocalContext.current
    val askNotifications = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(currentUser != null) {
        if (currentUser != null && Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val savedAccounts by viewModel.savedAccounts.collectAsStateWithLifecycle()

    // A newer build for people who installed the APK by hand (stores update their own installs)
    var update by remember { mutableStateOf<com.example.AppUpdate?>(null) }
    var updateShown by remember { mutableStateOf(false) }
    LaunchedEffect(currentUser != null) {
        if (currentUser != null && !updateShown) {
            updateShown = true
            update = com.example.UpdateCheck.find(context)
        }
    }
    update?.let { u ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { update = null },
            title = { Text("New version available") },
            text = { Text(if (u.notes.isNotBlank()) u.notes else "A newer version of GalaxyOra is ready to download.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u.url))) }
                    update = null
                }) { Text("Download") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { update = null }) { Text("Later") } }
        )
    }

    // Report "online" only while the app is visible
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(currentUser?.id, lifecycleOwner) {
        if (currentUser != null) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    viewModel.heartbeat()
                    delay(CloudPresenceService.HEARTBEAT_MS)
                }
            }
        }
    }

    LaunchedEffect(toastMsg) {
        toastMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    val walletCents by viewModel.walletCents.collectAsStateWithLifecycle()
    var configReady by remember { mutableStateOf(false) }
    val appConfig by produceState(com.example.data.remote.AppConfig()) {
        viewModel.appConfig.observe().collect { live -> live.data?.let { value = it; configReady = true } }
    }
    val bootUsers by viewModel.allUsers.collectAsStateWithLifecycle()
    LaunchedEffect(appConfig) {
        com.example.ui.screens.StageLook.avatarPercent = appConfig.avatarPercent.toInt()
        com.example.ui.screens.StageLook.heightPercent = appConfig.stageHeightPercent.toInt()
        com.example.ui.screens.StageLook.widthPercent = appConfig.stageWidthPercent.toInt()
        com.example.ui.screens.StageLook.costumePercent = appConfig.costumePercent.toInt()
        com.example.ui.screens.StageLook.crownWidthPercent = appConfig.crownWidthPercent.toInt()
        com.example.ui.screens.StageLook.crownHeightPercent = appConfig.crownHeightPercent.toInt()
    }
    val myBuild = remember {
        com.example.data.remote.buildNumberOf(
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
        )
    }
    LaunchedEffect(Unit) {
        viewModel.appConfig.observeWords().collect { live -> live.data?.let { com.example.data.remote.WordFilter.words = it } }
    }
    val isOwner = currentUser?.id == AppConstants.OWNER_UID
    var bannerHidden by remember(appConfig.banner) { mutableStateOf(false) }

    val shopImages by produceState<Map<String, ByteArray?>>(emptyMap(), currentUser?.id) {
        if (currentUser != null) {
            viewModel.gameShop.observe().collect { live -> live.data?.let { map -> value = map.mapValues { it.value.image } } }
        }
    }
    val waterClock = androidx.compose.animation.core.rememberInfiniteTransition(label = "water").animateFloat(
        0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(9000, easing = androidx.compose.animation.core.LinearEasing)), label = "waterClock"
    )
    CompositionLocalProvider(
        LocalAppViewModel provides viewModel, LocalCoinCents provides walletCents, LocalShopImages provides shopImages,
        com.example.ui.screens.LocalWaterClock provides waterClock
    ) {
    if (currentUser != null) KickNoticePopup()
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.imePadding()) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        // The screens end above the keyboard; the window itself must not be pushed up
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).imePadding()) {
        if (appConfig.banner.isNotBlank() && currentUser != null && !bannerHidden) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(appConfig.banner, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { bannerHidden = true }) { Text("OK") }
                }
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val myBlock by produceState<com.example.data.remote.AccountBlock?>(null, currentUser?.id) {
                val id = currentUser?.id
                if (id == null) value = null
                else viewModel.blocks.observe(id).collect { live -> value = live.data }
            }
            when {
                currentUser != null && !isOwner && myBlock != null -> {
                    val block = myBlock!!
                    Column(
                        modifier = Modifier.fillMaxSize().padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("\uD83D\uDEAB", style = MaterialTheme.typography.displayMedium)
                        Spacer(Modifier.height(12.dp))
                        Text("This ID is blocked", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        if (block.reason.isNotBlank()) {
                            Text(block.reason, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Spacer(Modifier.height(8.dp))
                        }
                        Text(
                            if (block.permanent) "This block is permanent."
                            else "To unblock it, another ID has to pay ${block.fine} coins. " +
                                "They open your profile (Info) and press Unblock.",
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(onClick = viewModel::logout) { Text("Log out") }
                    }
                }
                currentUser != null && !isOwner && appConfig.maintenance -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("\uD83D\uDEE0\uFE0F", style = MaterialTheme.typography.displayMedium)
                        Spacer(Modifier.height(12.dp))
                        Text("Under maintenance", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            appConfig.maintenanceText.ifBlank { "We are improving the app. Please come back soon." },
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
                currentUser != null && !isOwner && appConfig.minBuild > myBuild -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("\u2B07\uFE0F", style = MaterialTheme.typography.displayMedium)
                        Spacer(Modifier.height(12.dp))
                        Text("Please update the app", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            appConfig.updateText.ifBlank { "A new version is needed to continue." },
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        if (appConfig.updateUrl.isNotBlank()) {
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse(appConfig.updateUrl)
                                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }) { Text("Download") }
                        }
                    }
                }
                currentUser == null -> {
                    LoginScreen(
                        authState = authState,
                        onLogin = viewModel::login,
                        onRegister = { n, i, e, p, l, a, g, r -> viewModel.register(n, i, e, p, l, a, g, r) },
                        savedAccounts = savedAccounts,
                        onSelectAccount = viewModel::switchAccount,
                        onForgotPassword = viewModel::requestForgotPassword,
                        onClearError = viewModel::clearAuthError,
                        onClearInfo = viewModel::clearInfoMessage
                    )
                }
                else -> {
                    val user = currentUser!!
                    key(user.id) {
                        AuthenticatedNavHost(user = user, viewModel = viewModel, config = appConfig)
                    }
                }
            }
        }
        }
    }
    // The GalaxyOra splash: its bar shows how far the real start-up is (Firebase config, sign-in, data)
    var splash by remember { mutableStateOf(true) }
    var restoring by remember { mutableStateOf(viewModel.hasSavedSession) }
    val steps = listOf(
        true,
        configReady,
        !restoring || currentUser != null,
        !restoring || bootUsers.isNotEmpty()
    )
    val target = 0.08f + steps.drop(1).zip(listOf(0.30f, 0.34f, 0.28f)).sumOf { (done, w) -> if (done) w.toDouble() else 0.0 }.toFloat()
    val realShown by androidx.compose.animation.core.animateFloatAsState(
        if (splash) target else 1f, androidx.compose.animation.core.tween(650), label = "boot"
    )
    // The bar climbs 1% to 100% over the splash time, but never ahead of the real start-up
    val timeBar = remember { androidx.compose.animation.core.Animatable(0f) }
    var firstLaunch by remember { mutableStateOf(true) }
    val shown = minOf(realShown, timeBar.value)
    val bootStatus = when {
        !steps[1] -> "Connecting to Firebase..."
        !steps[2] -> "Signing you in..."
        !steps[3] -> "Loading your universe..."
        else -> "Loading Your Universe..."
    }
    val bootReady = steps.all { it }
    val latestReady by androidx.compose.runtime.rememberUpdatedState(bootReady)
    LaunchedEffect(currentUser?.id) {
        splash = true
        // The first opening of the app shows the splash for 7 seconds; a later login only briefly
        val total = if (firstLaunch) 7000 else 1800
        timeBar.snapTo(0.01f)
        val climb = launch { timeBar.animateTo(1f, androidx.compose.animation.core.tween(total, easing = androidx.compose.animation.core.LinearEasing)) }
        kotlinx.coroutines.withTimeoutOrNull(total + 6000L) {
            androidx.compose.runtime.snapshotFlow { latestReady }.first { it }
        }
        climb.join()
        delay(600)
        firstLaunch = false
        restoring = false
        splash = false
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = splash,
        enter = androidx.compose.animation.EnterTransition.None,
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(450))
    ) {
        Box(
            Modifier.fillMaxSize()
                .clickable(enabled = true, indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {}
        ) { com.example.ui.screens.GalaxySplash(progress = shown, status = bootStatus) }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedNavHost(
    user: UserEntity,
    viewModel: RaabtaViewModel,
    config: com.example.data.remote.AppConfig
) {
    val navController = rememberNavController()
    val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
    val friendRelations by viewModel.friendRelations.collectAsStateWithLifecycle()
    val directMessages by viewModel.userDirectMessages.collectAsStateWithLifecycle()
    val myUserId by viewModel.myUserId.collectAsStateWithLifecycle()
    val allRatings by viewModel.allRatings.collectAsStateWithLifecycle()

    val friendSearch by viewModel.friendSearch.collectAsStateWithLifecycle()

    val ownerPanel by viewModel.ownerPanel.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(HomeTab.CHAT) }
    var rankedProfile by remember { mutableStateOf<Pair<String, String>?>(null) }
    var askedForUserId by rememberSaveable { mutableStateOf(false) }

    // Accounts made before User IDs existed are invited to choose one
    if (myUserId == "" && !askedForUserId) {
        AlertDialog(
            onDismissRequest = { askedForUserId = true },
            title = { Text("Create your User ID") },
            text = { Text("People can find you by your User ID, and you can log in with it.") },
            confirmButton = {
                Button(onClick = {
                    askedForUserId = true
                    navController.navigate(Routes.PROFILE)
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { askedForUserId = true }) { Text("Later") } }
        )
    }

    // Dialogs such as a person's Info can open pages through this
    val openRoute: (String) -> Unit = { route ->
        navController.navigate(route) { launchSingleTop = true }
    }
    CompositionLocalProvider(LocalOpenRoute provides openRoute) {
    com.example.ui.screens.MatchPlaceKeeper(user.id, user.name)
    com.example.ui.screens.GroupInvitePopup { gid -> navController.navigate(Routes.groupChat(gid)) }
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            com.example.ui.screens.GalaxyBackdrop {
            Scaffold(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                topBar = {
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.ui.screens.GalaxyLogo(height = 46.dp)
                        Spacer(Modifier.weight(1f))
                        com.example.ui.screens.GalaxyCoinPill(coinText(user.walletCoins)) { navController.navigate(Routes.TOP_UP) }
                        val unseenDeals by viewModel.bellCount.collectAsStateWithLifecycle()
                        com.example.ui.screens.GalaxyBell(36.dp, unseenDeals) { navController.navigate(Routes.ANNOUNCEMENTS) }
                    }
                },
                bottomBar = { HomeBar(selectedTab) { selectedTab = it } }
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                    when (selectedTab) {
                        HomeTab.CHAT -> ChatsTab(
                            currentUser = user,
                            allUsers = allUsers,
                            friendRelations = friendRelations,
                            directMessages = directMessages,
                            friendSearch = friendSearch,
                            onSearchUsers = viewModel::searchUsers,
                            onClearSearch = viewModel::clearFriendSearch,
                            onViewProfile = viewModel::refreshProfile,
                            onOpenDirectChat = { peerId -> navController.navigate(Routes.directChat(peerId)) },
                            onOpenSystemInbox = { navController.navigate(Routes.ANNOUNCEMENTS) },
                            onOpenGroup = { gid -> navController.navigate(Routes.groupChat(gid)) },
                            onOpenSuggestions = { navController.navigate(Routes.SUGGESTIONS) },
                            onAcceptFriend = { relId ->
                                viewModel.runAction("Friend request accepted") {
                                    viewModel.respondFriendRequest(relId, true)
                                }
                            },
                            onDeclineFriend = { relId ->
                                viewModel.runAction("Request declined") {
                                    viewModel.respondFriendRequest(relId, false)
                                }
                            },
                            onSendFriendRequest = { targetId ->
                                viewModel.runAction("Friend request sent") { uid ->
                                    viewModel.sendFriendRequest(uid, targetId)
                                }
                            }
                        )
                        HomeTab.GROUP -> OnlineGroupsTab(
                            onOpenGroup = { gid -> navController.navigate(Routes.groupChat(gid)) },
                            onOpenInfo = { gid -> navController.navigate(Routes.groupInfo(gid)) }
                        )
                        HomeTab.MENU -> MenuTab(
                            currentUser = user,
                            onInvestAuthority = { amt ->
                                viewModel.runAction("Authority upgraded!") { uid ->
                                    viewModel.account.investAuthority(uid, amt)
                                }
                            },
                            userId = myUserId.orEmpty(),
                            onOpenProfile = { navController.navigate(Routes.PROFILE) },
                            onOpenPeople = { navController.navigate(Routes.PEOPLE) },
                            onOpenMatch = { navController.navigate(Routes.MATCH) },
                            onOpenGames = { navController.navigate(Routes.GAMES) },
                            onOpenShop = { navController.navigate(Routes.AVATAR) },
                            onOpenSupport = { navController.navigate(Routes.SUPPORT) },
                            onOpenDonation = { navController.navigate(Routes.DONATION) },
                            onOpenAccounts = { navController.navigate(Routes.ACCOUNTS) },
                            onOpenBuyCoins = { navController.navigate(Routes.TOP_UP) },
                            onOpenAuthorityGuide = { navController.navigate(Routes.AUTHORITY_GUIDE) },
                            onOpenAdminPanel = { navController.navigate(Routes.ADMIN_PANEL) },
                            onOpenFaq = { navController.navigate(Routes.FAQ) },
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                            onLogout = viewModel::logout
                        )
                        HomeTab.RATING -> LeaderboardTab(
                            onOpenGroup = { gid -> navController.navigate(Routes.groupChat(gid)) },
                            onOpenProfile = { uid, name ->
                                viewModel.rememberPerson(uid, name)
                                rankedProfile = uid to name
                            },
                            reviews = {
                                RatingTab(
                                    ratings = allRatings,
                                    onSubmitRating = { stars, comment ->
                                        viewModel.runAction("Thanks for rating GalaxyOra!") { uid ->
                                            viewModel.repository.submitAppRating(uid, stars, comment)
                                        }
                                    }
                                )
                            }
                        )
                        HomeTab.ADS -> AdsTab(currentUser = user)
                    }
                }
            }
            }
        }

        composable(
            route = Routes.DIRECT_CHAT,
            arguments = listOf(navArgument("peerId") { type = NavType.StringType })
        ) { entry ->
            val peerId = entry.arguments?.getString("peerId") ?: return@composable
            val peer = allUsers.firstOrNull { it.id == peerId }
            val messages by viewModel.observeConversation(peerId).collectAsStateWithLifecycle(emptyList())
            val isFriend = friendRelations.any {
                it.status == "ACCEPTED" && (it.userA == peerId || it.userB == peerId)
            }
            LaunchedEffect(peerId) { viewModel.refreshProfile(peerId) }
            DirectChatScreen(
                currentUser = user,
                peer = peer,
                messages = messages,
                isFriend = isFriend,
                onBack = { navController.popBackStack() },
                onSendMessage = { text ->
                    viewModel.runAction { uid -> viewModel.sendMessage(uid, peerId, text) }
                },
                onSendFriendRequest = { targetId ->
                    viewModel.runAction("Friend request sent") { uid ->
                        viewModel.sendFriendRequest(uid, targetId)
                    }
                }
            )
        }

        composable(
            route = Routes.GROUP_CHAT,
            arguments = listOf(navArgument("groupId") { type = NavType.StringType })
        ) { entry ->
            val groupId = entry.arguments?.getString("groupId") ?: return@composable
            OnlineGroupScreen(
                groupId = groupId,
                friendRelations = friendRelations,
                onBack = { navController.popBackStack() },
                onOpenChat = { peerId -> navController.navigate(Routes.directChat(peerId)) },
                onOpenInfo = { navController.navigate(Routes.groupInfo(groupId)) },
                onSwitchGroup = { newId ->
                    navController.navigate(Routes.groupChat(newId)) {
                        popUpTo(Routes.GROUP_CHAT) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Routes.GROUP_INFO,
            arguments = listOf(navArgument("groupId") { type = NavType.StringType })
        ) { entry ->
            val groupId = entry.arguments?.getString("groupId") ?: return@composable
            GroupInfoScreen(
                groupId = groupId,
                onBack = { navController.popBackStack() },
                onOpenShop = { id -> navController.navigate(Routes.shop(id)) },
                onOpenSettings = { id -> navController.navigate(Routes.groupSettings(id)) },
                friendRelations = friendRelations,
                onOpenChat = { peerId -> navController.navigate(Routes.directChat(peerId)) }
            )
        }

        composable(
            route = Routes.GROUP_SETTINGS,
            arguments = listOf(navArgument("groupId") { type = NavType.StringType })
        ) { entry ->
            val groupId = entry.arguments?.getString("groupId") ?: return@composable
            GroupSettingsScreen(groupId = groupId, onBack = { navController.popBackStack() })
        }

        composable(
            route = Routes.SHOP,
            arguments = listOf(
                navArgument("groupId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { entry ->
            ShopScreen(
                currentUser = user,
                initialGroupId = entry.arguments?.getString("groupId"),
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.AVATAR) {
            val friendIds = friendRelations.filter { it.status == "ACCEPTED" }
                .map { if (it.userA == user.id) it.userB else it.userA }.toSet()
            AvatarScreen(
                currentUser = user,
                friends = allUsers.filter { it.id in friendIds && it.id != user.id }
                    .sortedBy { it.name.lowercase() },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.ANNOUNCEMENTS) {
            AnnouncementsScreen(
                onBack = { navController.popBackStack() },
                onNavigate = { target ->
                    when (target) {
                        "people" -> navController.navigate(Routes.PEOPLE)
                        "avatar" -> navController.navigate(Routes.AVATAR)
                        "claw" -> navController.navigate(Routes.CLAW)
                        "hoop" -> navController.navigate(Routes.HOOP)
                        "wheel" -> navController.navigate(Routes.WHEEL)
                        "vaults" -> navController.navigate(Routes.VAULTS)
                    }
                }
            )
        }

        composable(Routes.TOP_UP) {
            TopUpScreen(currentUser = user, onBack = { navController.popBackStack() })
        }

        composable(Routes.PROFILE) {
            ProfileScreen(currentUser = user, onBack = { navController.popBackStack() })
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() }, onOpenProfile = { navController.navigate(Routes.PROFILE) })
        }

        composable(Routes.MATCH) {
            MatchScreen(
                friendRelations = friendRelations,
                onBack = { navController.popBackStack() },
                onOpenChat = { peerId -> navController.navigate(Routes.directChat(peerId)) }
            )
        }

        composable(Routes.PEOPLE) {
            PeopleScreen(
                friendRelations = friendRelations,
                onBack = { navController.popBackStack() },
                onOpenChat = { peerId -> navController.navigate(Routes.directChat(peerId)) }
            )
        }

        composable(Routes.SPIN) {
            SpinScreen(currentUser = user, onBack = { navController.popBackStack() }, onOpenPremium = { navController.navigate(Routes.WHEEL) })
        }

        composable(Routes.GAMES) {
            val closedFor = { key: String -> key in config.closedGames && user.id != AppConstants.OWNER_UID }
            val open = { key: String, route: String ->
                if (closedFor(key)) {
                    viewModel.showMessage(config.gameNotice.ifBlank { "This game is closed for now." })
                } else navController.navigate(route)
            }
            GamesScreen(
                onBack = { navController.popBackStack() },
                onOpenSpin = { open("spin", Routes.SPIN) },
                onOpenKnife = { open("knife", Routes.GAME_KNIFE) },
                onOpenLottery = { open("lottery", Routes.GAME_LOTTERY) },
                onOpenVaults = { open("vaults", Routes.VAULTS) },
                onOpenCannon = { open("cannon", Routes.GAME_CANNON) },
                onOpenGameShop = { open("shop", Routes.GAME_SHOP) },
                onOpenDaily = { open("daily", Routes.DAILY) },
                onOpenTtt = { open("ttt", Routes.TTT) },
                onOpenLudo = { open("ludo", Routes.LUDO) },
                onOpenClaw = { open("claw", Routes.CLAW) },
                onOpenHoop = { open("hoop", Routes.HOOP) },
                closed = config.closedGames
            )
        }

        composable(Routes.CLAW) {
            ArcadeLobbyScreen(Arcade.CLAW, onBack = { navController.popBackStack() }) { id -> navController.navigate("claw/$id") }
        }
        composable(Routes.WHEEL) {
            ArcadeLobbyScreen(Arcade.WHEEL, onBack = { navController.popBackStack() }) { id -> navController.navigate("wheel/$id") }
        }
        composable(
            route = Routes.WHEEL_MACHINE,
            arguments = listOf(navArgument("machineId") { type = NavType.StringType })
        ) { entry ->
            val id = entry.arguments?.getString("machineId") ?: return@composable
            WheelScreen(id, onBack = { navController.popBackStack() })
        }
        composable(Routes.HOOP) {
            ArcadeLobbyScreen(Arcade.HOOP, onBack = { navController.popBackStack() }) { id -> navController.navigate("hoop/$id") }
        }
        composable(
            route = Routes.CLAW_MACHINE,
            arguments = listOf(navArgument("machineId") { type = NavType.StringType })
        ) { entry ->
            val id = entry.arguments?.getString("machineId") ?: return@composable
            ClawScreen(id, onBack = { navController.popBackStack() })
        }
        composable(
            route = Routes.HOOP_MACHINE,
            arguments = listOf(navArgument("machineId") { type = NavType.StringType })
        ) { entry ->
            val id = entry.arguments?.getString("machineId") ?: return@composable
            HoopScreen(id, onBack = { navController.popBackStack() })
        }

        composable(Routes.LUDO) {
            LudoScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.TTT) {
            TicTacToeScreen(currentUser = user, onBack = { navController.popBackStack() })
        }

        composable(Routes.DAILY) {
            DailyCheckInScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.GAME_SHOP) {
            GameShopScreen(currentUser = user, onBack = { navController.popBackStack() })
        }

        composable(Routes.GAME_CANNON) {
            CannonGameScreen(currentUser = user, onBack = { navController.popBackStack() })
        }

        composable(Routes.VAULTS) {
            VaultsScreen(
                onBack = { navController.popBackStack() },
                onOpen = { id -> navController.navigate(Routes.vault(id)) }
            )
        }

        composable(
            route = Routes.VAULT,
            arguments = listOf(navArgument("vaultId") { type = NavType.StringType })
        ) { entry ->
            val vaultId = entry.arguments?.getString("vaultId") ?: return@composable
            VaultScreen(vaultId = vaultId, onBack = { navController.popBackStack() })
        }

        composable(Routes.GAME_LOTTERY) {
            LotteryScreen(currentUser = user, onBack = { navController.popBackStack() })
        }

        composable(Routes.GAME_KNIFE) {
            KnifeGameScreen(currentUser = user, onBack = { navController.popBackStack() })
        }

        composable(Routes.SUGGESTIONS) {
            if (user.id == AppConstants.OWNER_UID) {
                var selected by remember { mutableStateOf<Pair<String, String>?>(null) }
                SuggestionsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenProfile = { uid, name ->
                        viewModel.rememberPerson(uid, name)
                        selected = uid to name
                    }
                )
                selected?.let { (uid, name) ->
                    UserProfileFor(
                        uid = uid,
                        name = name,
                        friendRelations = friendRelations,
                        onDismiss = { selected = null },
                        onChat = {
                            selected = null
                            navController.navigate(Routes.directChat(uid))
                        }
                    )
                }
            }
        }

        composable(Routes.DONATION) {
            DonationScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.SUPPORT) {
            SupportScreen(
                onBack = { navController.popBackStack() },
                onOpenChat = { peerId -> navController.navigate(Routes.directChat(peerId)) }
            )
        }

        composable(Routes.ACCOUNTS) {
            AccountsScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.AUTHORITY_GUIDE) {
            AuthorityGuideScreen(
                currentUser = user,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.ADMIN_PANEL) {
            if (user.role == UserRoles.OWNER) {
                OwnerPanelScreen(
                    currentUser = user,
                    state = ownerPanel,
                    onBack = { navController.popBackStack() },
                    onRefresh = { viewModel.loadOwnerPanel() },
                    onLoadMore = { viewModel.loadOwnerPanel(more = true) },
                    onSaveBalance = { coins, authority ->
                        viewModel.runAction("Saved") { uid ->
                            viewModel.setOwnerBalance(uid, coins, authority)
                        }
                    },
                    onShowDevice = viewModel::showDeviceAccounts,
                    onCloseDevice = viewModel::closeDeviceAccounts
                )
            }
        }

        composable(Routes.FAQ) {
            FaqScreen(onBack = { navController.popBackStack() })
        }
    }

    rankedProfile?.let { (uid, name) ->
        UserProfileFor(
            uid = uid,
            name = name,
            friendRelations = friendRelations,
            onDismiss = { rankedProfile = null },
            onChat = {
                rankedProfile = null
                navController.navigate(Routes.directChat(uid))
            }
        )
    }
    }
}
