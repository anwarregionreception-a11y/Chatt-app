package com.example.ui

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AccountStore
import com.example.data.RaabtaRepository
import com.example.data.SavedAccount
import com.example.data.local.*
import com.example.data.remote.Announcement
import com.example.data.remote.ChatBan
import com.example.data.remote.CloudAccountService
import com.example.data.remote.CloudAuthService
import com.example.data.remote.CloudChatService
import com.example.data.remote.CloudCommunityService
import com.example.data.remote.CloudGiftService
import com.example.data.remote.CloudProfileMediaService
import com.example.data.remote.CloudGroupService
import com.example.data.remote.CloudStageService
import com.example.data.remote.CloudStoreService
import com.example.data.remote.CloudVaultService
import com.example.room.StageRoom
import com.example.data.remote.CloudPresenceService
import com.example.data.remote.CloudUser
import com.example.domain.UserNames
import com.example.data.remote.PresenceUser
import com.example.data.remote.PrivateSettings
import com.example.data.remote.PublicProfile
import com.example.data.remote.StaffMember
import com.example.data.remote.StaffRole
import com.example.data.remote.TitleDirectory
import com.example.data.remote.RingDirectory
import com.example.data.remote.readableCloudError
import com.example.data.remote.searchKeywords
import com.example.domain.FloodDecision
import com.example.domain.FloodGuard
import com.example.domain.LinkFilter
import com.example.domain.UserIds
import com.example.notify.Notifier
import com.example.security.PasswordHasher
import com.example.ui.screens.formatDateTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class AuthUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val infoMessage: String? = null
)

data class OwnerPanelState(
    val isLoading: Boolean = false,
    val total: Long = 0L,
    val online: Long = 0L,
    val users: List<PresenceUser> = emptyList(),
    val hasMore: Boolean = false,
    val error: String? = null,
    val deviceAccounts: List<PresenceUser>? = null
)

data class FriendSearchState(
    val isSearching: Boolean = false,
    val results: List<UserEntity> = emptyList(),
    val message: String? = null
)

class RaabtaViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getInstance(application).appDao()
    val repository = RaabtaRepository(dao)
    private val cloud = CloudAuthService()
    private val chat = CloudChatService()
    val account = CloudAccountService()
    val knife = com.example.data.remote.CloudKnifeService()
    val lottery = com.example.data.remote.CloudLotteryService()
    val cannon = com.example.data.remote.CloudCannonService()
    val groups = CloudGroupService()
    val community = CloudCommunityService()
    val store = CloudStoreService()
    val stage = CloudStageService()
    val cannonRoom = com.example.data.remote.CloudCannonRoomService()
    val gifts = CloudGiftService()
    val media = CloudProfileMediaService()
    val themes = com.example.data.remote.CloudThemeService()
    val blocks = com.example.data.remote.CloudBlockService()
    val match = com.example.data.remote.CloudMatchService()
    val ads = com.example.data.remote.CloudAdsService()
    val donations = com.example.data.remote.CloudDonationService()
    val titles = com.example.data.remote.CloudTitleService()
    val vaults = CloudVaultService()
    val gameShop = com.example.data.remote.CloudGameShopService()
    val appConfig = com.example.data.remote.CloudAppConfigService()
    val admin = com.example.data.remote.CloudAdminService()
    val daily = com.example.data.remote.CloudDailyService()
    val leaderboard = com.example.data.remote.CloudLeaderboardService()
    val ttt = com.example.data.remote.CloudTttService()
    val moderation = com.example.data.remote.CloudModerationService()
    val powers = com.example.data.remote.CloudPowerService()
    val social = com.example.data.remote.CloudSocialService()
    val deals = com.example.data.remote.CloudDealService()
    val tttEarn = com.example.data.remote.CloudTttEarnService()
    val wins = com.example.data.remote.CloudWinService()
    val ludo = com.example.data.remote.CloudLudoService()
    val adGoals = com.example.data.remote.CloudAdGoalService()
    private val accounts = AccountStore(application)
    private val notices = application.getSharedPreferences("notices", Context.MODE_PRIVATE)
    private var syncJob: Job? = null
    private val refreshedPeers = mutableSetOf<String>()

    val presence = CloudPresenceService()
    private var lastHeartbeat: Pair<String, Long>? = null
    private val floodGuards = mutableMapOf<String, FloodGuard>()

    private val _ownerPanel = MutableStateFlow(OwnerPanelState())
    val ownerPanel: StateFlow<OwnerPanelState> = _ownerPanel.asStateFlow()
    private var ownerListLimit = OWNER_PAGE_SIZE

    private val _friendSearch = MutableStateFlow(FriendSearchState())
    val friendSearch: StateFlow<FriendSearchState> = _friendSearch.asStateFlow()
    private var searchJob: Job? = null

    private val _currentUserId = MutableStateFlow<String?>(null)
    val currentUserId: StateFlow<String?> = _currentUserId.asStateFlow()

    /** null while loading, "" when no User ID has been chosen. */
    /** Hundredths of a coin in the signed-in user's wallet (the whole coins are on the user). */
    private val _walletCents = MutableStateFlow(0L)
    val walletCents: StateFlow<Long> = _walletCents.asStateFlow()

    private val _myUserId = MutableStateFlow<String?>(null)
    val myUserId: StateFlow<String?> = _myUserId.asStateFlow()

    private val _myPrivacy = MutableStateFlow(com.example.data.remote.PrivacySettings())
    val myPrivacy: StateFlow<com.example.data.remote.PrivacySettings> = _myPrivacy.asStateFlow()

    private val activeDealIds = MutableStateFlow<Set<String>>(emptySet())
    private val _unseenDeals = MutableStateFlow(0)
    /** Deals the user has not opened yet (shown in red on the bell and on the Today's Deal card). */
    val unseenDeals: StateFlow<Int> = _unseenDeals.asStateFlow()

    /** The user opened Today's Deal: everything that is there now counts as read. */
    fun markDealsSeen() {
        val uid = currentUserId.value ?: return
        val seen = notices.getStringSet("dealsSeen_$uid", emptySet()).orEmpty()
        notices.edit().putStringSet("dealsSeen_$uid", seen + activeDealIds.value).apply()
        _unseenDeals.value = 0
    }

    /** Something new in the app (costume, gift, game, update) that the user has not looked at yet. */
    data class NewsItem(val key: String, val kind: String, val title: String, val text: String, val target: String = "", val relation: String = "")

    private val newsFresh = MutableStateFlow<Map<String, List<NewsItem>>>(emptyMap())
    private val newsAll = HashMap<String, Set<String>>()
    private val _friendRequests = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    private val friendSeen = MutableStateFlow<Set<String>>(emptySet())
    /** Names of the people who asked to be my friend and wait for an answer. */
    val friendRequests: StateFlow<List<Pair<String, String>>> = _friendRequests.asStateFlow()
    val news: StateFlow<List<NewsItem>> = kotlinx.coroutines.flow.combine(newsFresh, _friendRequests) { n, f ->
        n.values.flatten() + f.map { (id, name) -> NewsItem("fr_$id", "friend", "Friend request", "$name wants to be your friend.", "people", relation = id) }
    }.stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())
    /** Everything behind the red number on the bell. */
    val bellCount: StateFlow<Int> = kotlinx.coroutines.flow.combine(news, _unseenDeals, friendSeen) { n, d, seen -> n.count { !(it.kind == "friend" && it.key in seen) } + d }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, 0)

    private fun trackNews(uid: String, cat: String, current: Map<String, NewsItem>) {
        newsAll[cat] = current.keys
        val knownKey = "newsKnown_${uid}_$cat"
        val known = notices.getStringSet(knownKey, null)
        if (known == null) {
            notices.edit().putStringSet(knownKey, current.keys.toSet()).apply()
            newsFresh.value = newsFresh.value + (cat to emptyList())
            return
        }
        val fresh = current.filterKeys { it !in known }.values.toList()
        val notifiedKey = "newsNotified_${uid}_$cat"
        val notified = notices.getStringSet(notifiedKey, null) ?: known
        fresh.filter { it.key !in notified }.forEach {
            Notifier.show(getApplication<Application>(), 7200 + (it.key.hashCode() and 0xFFF), it.title, it.text)
        }
        notices.edit().putStringSet(notifiedKey, notified + fresh.map { it.key }).apply()
        newsFresh.value = newsFresh.value + (cat to fresh)
    }

    /** The user opened the bell: what is new now counts as read (friend requests stay until answered). */
    fun markNewsSeen() {
        val uid = currentUserId.value ?: return
        val edit = notices.edit()
        newsAll.forEach { (cat, ids) ->
            val key = "newsKnown_${uid}_$cat"
            edit.putStringSet(key, (notices.getStringSet(key, emptySet()).orEmpty()) + ids)
        }
        edit.apply()
        newsFresh.value = newsFresh.value.mapValues { emptyList() }
        // a friend request that was looked at stops counting on the bell (it stays until answered)
        friendSeen.value = friendSeen.value + _friendRequests.value.map { "fr_${it.first}" }
    }

    private val _invites = MutableStateFlow<List<com.example.data.remote.GroupInvite>>(emptyList())
    val invites: StateFlow<List<com.example.data.remote.GroupInvite>> = _invites.asStateFlow()
    private var lastPublishedFriends: List<String>? = null

    private val _mySettings = MutableStateFlow<PrivateSettings?>(null)
    val mySettings: StateFlow<PrivateSettings?> = _mySettings.asStateFlow()

    private val _myRole = MutableStateFlow<StaffRole?>(null)
    val myRole: StateFlow<StaffRole?> = _myRole.asStateFlow()
    private val _myRoles = MutableStateFlow<Set<StaffRole>>(emptySet())
    val myRoles: StateFlow<Set<StaffRole>> = _myRoles.asStateFlow()

    private val _myBan = MutableStateFlow<ChatBan?>(null)
    val myBan: StateFlow<ChatBan?> = _myBan.asStateFlow()

    private val _savedAccounts = MutableStateFlow(accounts.list())
    val savedAccounts: StateFlow<List<SavedAccount>> = _savedAccounts.asStateFlow()

    private val _authState = MutableStateFlow(AuthUiState())
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    val allUsers: StateFlow<List<UserEntity>> = repository.observeAllUsers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentUser: StateFlow<UserEntity?> = _currentUserId
        .flatMapLatest { uid ->
            if (uid == null) flowOf(null) else repository.observeUser(uid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val friendRelations: StateFlow<List<FriendRelationEntity>> = _currentUserId
        .flatMapLatest { uid ->
            if (uid == null) flowOf(emptyList()) else repository.observeFriendRelations(uid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userDirectMessages: StateFlow<List<DirectMessageEntity>> = _currentUserId
        .flatMapLatest { uid ->
            if (uid == null) flowOf(emptyList()) else repository.observeUserDirectMessages(uid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allRatings: StateFlow<List<AppRatingEntity>> = repository.observeAllRatings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** True when a login from an earlier launch is being restored (the splash waits for it). */
    val hasSavedSession: Boolean = cloud.currentUser() != null

    init {
        // Stay signed in between app launches.
        cloud.currentUser()?.let { user ->
            viewModelScope.launch {
                // A Google account that never finished choosing its Username goes back to that step
                if (cloud.currentIsGoogle() && account.hasUserId(user.uid).getOrDefault(true) == false) {
                    _pendingGoogle.value = user
                } else openSession(user)
            }
        }
    }

    private val _pendingGoogle = MutableStateFlow<CloudUser?>(null)
    /** A person who signed in with Google and still has to choose Username, costume and gender. */
    val pendingGoogle: StateFlow<CloudUser?> = _pendingGoogle.asStateFlow()

    fun googleSignIn(context: android.content.Context) {
        viewModelScope.launch {
            _authState.value = AuthUiState(isLoading = true)
            val token = cloud.googleIdToken(context).getOrElse {
                showAuthError(it.message?.takeIf { m -> m.isNotBlank() } ?: "Google sign-in was cancelled")
                return@launch
            }
            cloud.signInWithGoogle(token)
                .onSuccess { user ->
                    if (account.hasUserId(user.uid).getOrDefault(true)) {
                        openSession(user)
                    } else {
                        _authState.value = AuthUiState()
                        _pendingGoogle.value = user
                    }
                }
                .onFailure { showAuthError(it.message) }
        }
    }

    /** Links Google to the account that is open now, so both the password and Google open the same account. */
    fun linkGoogle(context: android.content.Context) {
        viewModelScope.launch {
            val token = cloud.googleIdToken(context).getOrElse {
                _toastMessage.value = it.message?.takeIf { m -> m.isNotBlank() } ?: "Google link was cancelled"
                return@launch
            }
            cloud.linkGoogle(token)
                .onSuccess { _toastMessage.value = "Google is linked. You can now use Continue with Google for this account." }
                .onFailure { _toastMessage.value = it.message ?: "Could not link Google" }
        }
    }

    fun googleLinked(): Boolean = cloud.currentIsGoogle()

    fun cancelGoogleSetup() {
        _pendingGoogle.value = null
        cloud.signOut()
    }

    fun finishGoogleSetup(name: String, userId: String, gender: String, avatar: Int, referral: String) {
        val user = _pendingGoogle.value ?: return
        val cleanName = name.trim().take(50)
        val display = userId.trim()
        val problem = when {
            UserNames.problem(cleanName) != null -> UserNames.problem(cleanName)
            UserIds.changeProblem(display) != null -> UserIds.changeProblem(display)
            else -> null
        }
        if (problem != null) { _toastMessage.value = problem; return }
        viewModelScope.launch {
            _authState.value = AuthUiState(isLoading = true)
            val claim = account.claimUserId(user.uid, display, null)
            if (claim.isFailure) {
                _authState.value = AuthUiState()
                _toastMessage.value = claim.exceptionOrNull()?.message ?: "Could not save the User ID"
                return@launch
            }
            cloud.setDisplayName(cleanName)
            val named = user.copy(name = cleanName)
            _pendingGoogle.value = null
            openSession(named)
            if (gender == "male" || gender == "female") account.setGender(user.uid, gender)
            if (referral.isNotBlank()) account.claimReferral(user.uid, referral)
            if (avatar in 1..com.example.domain.AvatarLooks.COUNT) store.chooseFreeAvatar(user.uid, avatar)
            _toastMessage.value = "Welcome $cleanName!"
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showMessage(msg: String) {
        _toastMessage.value = msg
    }

    fun clearAuthError() {
        _authState.update { it.copy(error = null) }
    }

    fun clearInfoMessage() {
        _authState.update { it.copy(infoMessage = null) }
    }

    /** The address the account signs in with; empty for accounts without a real email. */
    fun realLoginEmail(): String =
        cloud.currentUser()?.email?.takeUnless { UserIds.isSynthetic(it) }.orEmpty()

    private suspend fun openSession(user: CloudUser) {
        val email = user.email.takeUnless { UserIds.isSynthetic(it) }.orEmpty()
        val isNewOnThisPhone = repository.saveSignedInUser(user.uid, user.name, email)
        resetAccountState()
        _currentUserId.value = user.uid
        _authState.value = AuthUiState()
        startSync(user, isNewOnThisPhone)
    }

    private fun resetAccountState() {
        clearFriendSearch()
        _myUserId.value = null
        _mySettings.value = null
        _myRole.value = null
        _myRoles.value = emptySet()
        _myBan.value = null
        _ownerPanel.value = OwnerPanelState()
        ownerListLimit = OWNER_PAGE_SIZE
    }

    /** Keeps the profile, friend list and messages in step while the app is running. */
    private fun startSync(user: CloudUser, isNewOnThisPhone: Boolean) {
        val uid = user.uid
        syncJob?.cancel()
        lastPublishedFriends = null
        refreshedPeers.clear()
        syncJob = viewModelScope.launch {
            launch { syncOwnProfile(user) }
            launch {
                deals.observe().collect { live ->
                    val all = live.data ?: return@collect
                    val now = System.currentTimeMillis()
                    val active = all.filter { it.enabled && (it.until == 0L || it.until > now) }
                    activeDealIds.value = active.map { it.id }.toSet()
                    val seen = notices.getStringSet("dealsSeen_$uid", emptySet()).orEmpty()
                    _unseenDeals.value = active.count { it.id !in seen }
                    val key = "dealsNotified_$uid"
                    val notified = notices.getStringSet(key, null)
                    if (notified != null) {
                        active.filter { it.id !in notified }.forEach {
                            Notifier.show(
                                getApplication<Application>(), 7100 + (it.id.hashCode() and 0xFF),
                                "Today's Deal \uD83D\uDD25", "${it.title} - now ${it.salePrice} coins (was ${it.price})"
                            )
                        }
                    }
                    notices.edit().putStringSet(key, active.map { it.id }.toSet() + (notified ?: emptySet())).apply()
                }
            }
            launch {
                store.observeAvatarShop().collect { l ->
                    val items = l.data ?: return@collect
                    trackNews(uid, "costume", items.filter { it.enabled }.associate {
                        it.id to NewsItem("c_${it.id}", "costume", "New costume \uD83D\uDC57", "${it.name} is now in the Avatar shop. Tap to see.", "avatar")
                    })
                }
            }
            launch {
                gifts.observeShop().collect { l ->
                    val items = l.data ?: return@collect
                    trackNews(uid, "gift", items.filter { it.enabled }.associate {
                        it.id to NewsItem("g_${it.id}", "gift", "New gift \uD83C\uDF81", "${it.name} is now in the Gift shop. Tap to see.", "avatar")
                    })
                }
            }
            launch {
                vaults.observeVaults().collect { l ->
                    val items = l.data ?: return@collect
                    trackNews(uid, "game", items.filter { it.enabled }.associate {
                        it.id to NewsItem("v_${it.id}", "game", "New game \uD83C\uDFAE", "${it.name} is ready to play. Tap to play.",
                            when { it.id.startsWith("claw") -> "claw"; it.id.startsWith("hoop") -> "hoop"; it.id.startsWith("wheel") -> "wheel"; else -> "vaults" })
                    })
                }
            }
            launch {
                appConfig.observe().collect { l ->
                    val c = l.data ?: return@collect
                    val text = listOf(c.updateText, c.banner, c.gameNotice).filter { it.isNotBlank() }
                    trackNews(uid, "setting", text.associate {
                        it.hashCode().toString() to NewsItem("s_${it.hashCode()}", "setting", "Update \uD83D\uDCE2", it.take(140))
                    })
                }
            }
            launch { social.observePrivacy(uid).collect { l -> l.data?.let { _myPrivacy.value = it } } }
            launch {
                social.observeInvites(uid).collect { l ->
                    val now = System.currentTimeMillis()
                    _invites.value = l.data.orEmpty().filter { now - it.at < 24L * 60 * 60 * 1000 }
                }
            }
            launch {
                val app = getApplication<Application>()
                val id = android.provider.Settings.Secure.getString(app.contentResolver, android.provider.Settings.Secure.ANDROID_ID)
                    ?: "unknown"
                social.registerDevice(
                    uid, id.takeLast(16).ifBlank { "unknown" },
                    "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim(), "Android ${android.os.Build.VERSION.RELEASE}"
                )
            }
            launch {
                chat.observeFriendships(uid)
                    .catch { _toastMessage.value = readableCloudError(it) }
                    .collect { online ->
                        repository.syncFriendships(uid, online)
                        _friendRequests.value = online.items.filter { it.status == "PENDING" && it.requestedBy != uid }
                            .map { f -> f.id to (f.names[f.requestedBy] ?: "Someone") }
                        if (online.fromServer) {
                            val ids = online.items.filter { it.status == "ACCEPTED" }
                                .flatMap { it.members }.filter { it != uid }.distinct().sorted()
                            if (ids != lastPublishedFriends) {
                                lastPublishedFriends = ids
                                launch { social.publishFriends(uid, ids) }
                            }
                        }
                        // One profile read per friend each time the app starts
                        online.items.flatMap { it.members }
                            .filter { it != uid && refreshedPeers.add(it) }
                            .forEach { peerId -> launch { loadProfile(peerId) } }
                    }
            }
            launch {
                chat.observeInbox(uid)
                    .catch { _toastMessage.value = readableCloudError(it) }
                    .collect { messages ->
                        if (messages.isNotEmpty()) {
                            val app = getApplication<Application>()
                            val shown = messages.maxOf { it.sentAt }
                            if (shown > notices.getLong("inbox_$uid", 0L)) {
                                notices.edit().putLong("inbox_$uid", shown).apply()
                                val first = messages.maxByOrNull { it.sentAt }!!
                                Notifier.show(
                                    app, 7002, if (messages.size > 1) "${messages.size} new messages" else "New message",
                                    first.text.take(120), message = true
                                )
                            }
                            messages.forEach { repository.saveMessage(uid, it) }
                            chat.removeDelivered(uid, messages.map { it.id })
                        }
                    }
            }
            launch {
                donations.observeDonors().collect { live ->
                    val now = System.currentTimeMillis()
                    live.data?.let { list ->
                        com.example.data.remote.VipDirectory.active.value = list.filter { it.isVip(now) }.map { it.uid }.toSet()
                    }
                }
            }
            launch {
                community.observeSpin(uid).collect { live ->
                    val st = live.data?.value ?: return@collect
                    com.example.notify.Reminders.scheduleSpin(
                        getApplication<Application>(), st.lastSpin + com.example.domain.SpinReward.COOLDOWN_MS
                    )
                }
            }
            launch {
                ads.observeTasks().collect { live ->
                    val tasks = live.data?.filter { it.enabled } ?: return@collect
                    val key = "tasks_$uid"
                    val seen = notices.getStringSet(key, null)
                    val ids = tasks.map { it.id }.toSet()
                    if (seen != null) {
                        tasks.firstOrNull { it.id !in seen }?.let {
                            Notifier.show(getApplication<Application>(), 7003, "New reward ad \uD83C\uDF81", "${it.title} - open Ads and earn 1 coin.")
                        }
                    }
                    notices.edit().putStringSet(key, ids).apply()
                }
            }
            launch {
                community.observeOwnRoles(uid).collect { live ->
                    live.data?.let { _myRoles.value = it; _myRole.value = it.firstOrNull() }
                }
            }
            launch { titles.observeTitles().collect { l -> l.data?.let { TitleDirectory.titles.value = it.associateBy { t -> t.id } } } }
            launch {
                titles.observeHolders().collect { l ->
                    l.data?.let {
                        TitleDirectory.holders.value = it.associateBy { h -> h.uid }
                        TitleDirectory.myRights.value = it.firstOrNull { h -> h.uid == uid }?.rights?.toSet().orEmpty()
                    }
                }
            }
            launch { titles.observeRings().collect { l -> l.data?.let { RingDirectory.rings.value = it } } }
            launch { community.observeBan(uid).collect { _myBan.value = it.data } }
            launch {
                community.observeAnnouncements(1).collect { live ->
                    live.data?.firstOrNull()?.let { notifyOnce(it) }
                }
            }
        }
    }

    private fun notifyOnce(message: Announcement) {
        if (notices.getString("last", null) == message.id) return
        if (System.currentTimeMillis() - message.createdAt > NOTICE_MAX_AGE_MS) return
        notices.edit().putString("last", message.id).apply()
        Notifier.show(getApplication<Application>(), message.id.hashCode(), message.title, message.text)
    }

    /** The online wallet and settings are the source; the public profile is built from them. */
    private suspend fun syncOwnProfile(user: CloudUser) {
        val uid = user.uid
        _walletCents.value = 0L
        val loginEmail = user.email.takeUnless { UserIds.isSynthetic(it) }
        account.ensureWallet(uid).onFailure {
            _toastMessage.value = "Wallet did not load: ${it.message}"
        }
        account.ensureSettings(uid, user.name, loginEmail.orEmpty()).onFailure {
            _toastMessage.value = "Profile did not load: ${it.message}"
        }
        combine(
            account.observeSettings(uid),
            account.observeWallet(uid),
            account.observeOwnUserId(uid)
        ) { settings, wallet, userId -> Triple(settings, wallet, userId) }
            .distinctUntilChanged()
            .collect { (settingsState, walletState, userIdState) ->
                (settingsState.error ?: walletState.error ?: userIdState.error)?.let {
                    _toastMessage.value = it
                }
                val settings = settingsState.data ?: return@collect
                val wallet = walletState.data ?: return@collect
                val userId = userIdState.data ?: return@collect
                _mySettings.value = settings
                _myUserId.value = userId
                _walletCents.value = wallet.cents
                accounts.setUserId(uid, userId)
                _savedAccounts.value = accounts.list()
                repository.applyOwnAccount(
                    uid, settings.name, settings.showCoins, wallet.coins, wallet.authority
                )
                account.publishCard(
                    uid, loginEmail, settings, wallet, userId, user.registeredAt,
                    searchKeywords(settings.name)
                ).onFailure {
                    _toastMessage.value = "Profile was not saved online: ${it.message}"
                }
            }
    }

    private suspend fun loadProfile(peerId: String) {
        cloud.fetchProfile(peerId).getOrNull()?.let {
            repository.applyProfile(peerId, it, isOwnAccount = false)
        }
    }

    /** Fetches the latest public details of another user. */
    fun refreshProfile(peerId: String) {
        if (peerId == _currentUserId.value) return
        viewModelScope.launch { loadProfile(peerId) }
    }

    /** Records that the app is open. Called on screen and then every few minutes. */
    fun heartbeat() {
        val user = cloud.currentUser() ?: return
        val now = System.currentTimeMillis()
        val last = lastHeartbeat
        // Quick app switching should not cost extra database writes.
        if (last != null && last.first == user.uid && now - last.second < MIN_HEARTBEAT_GAP_MS) return
        lastHeartbeat = user.uid to now
        val deviceId = Settings.Secure.getString(
            getApplication<Application>().contentResolver,
            Settings.Secure.ANDROID_ID
        ).orEmpty()
        viewModelScope.launch {
            social.touch(user.uid)
            presence.heartbeat(user.uid, user.name, deviceId, user.registeredAt)
                .onFailure { lastHeartbeat = null }
        }
    }

    fun loadOwnerPanel(more: Boolean = false) {
        if (_currentUserId.value != AppConstants.OWNER_UID) return
        if (more) ownerListLimit += OWNER_PAGE_SIZE
        viewModelScope.launch {
            _ownerPanel.update { it.copy(isLoading = true, error = null) }
            presence.loadDirectory(ownerListLimit)
                .onSuccess { directory ->
                    _ownerPanel.update {
                        it.copy(
                            isLoading = false,
                            total = directory.total,
                            online = directory.online,
                            users = directory.users,
                            hasMore = directory.users.size < directory.total
                        )
                    }
                }
                .onFailure { e -> _ownerPanel.update { it.copy(isLoading = false, error = e.message) } }
        }
    }

    fun showDeviceAccounts(deviceId: String) {
        viewModelScope.launch {
            presence.accountsOnDevice(deviceId)
                .onSuccess { accounts -> _ownerPanel.update { it.copy(deviceAccounts = accounts) } }
                .onFailure { e -> _ownerPanel.update { it.copy(error = e.message) } }
        }
    }

    fun closeDeviceAccounts() {
        _ownerPanel.update { it.copy(deviceAccounts = null) }
    }

    suspend fun setOwnerBalance(userId: String, coins: Long, authority: Long): Result<Unit> {
        if (userId != AppConstants.OWNER_UID) {
            return Result.failure(IllegalAccessException("Only the Owner can do this"))
        }
        return account.setWallet(userId, coins, authority)
    }

    /** Ban, link and flooding rules shared by direct and group chat. */
    private fun chatRuleProblem(senderId: String, text: String, isGroup: Boolean): String? {
        val ban = _myBan.value
        if (ban != null && ban.isActive && (isGroup || ban.allChat)) {
            return "You are banned from chat until ${formatDateTime(ban.until)}"
        }
        if (LinkFilter.containsLink(text)) return "Website and app links are not allowed in chat"
        val guard = floodGuards.getOrPut(senderId) { FloodGuard() }
        return when (val decision = guard.check(SystemClock.elapsedRealtime())) {
            FloodDecision.Allowed -> null
            FloodDecision.Warning ->
                "Warning: do not send messages so fast, or you will be banned for 90 seconds"
            is FloodDecision.Blocked ->
                "Flooding: you can send again in ${decision.secondsLeft} seconds"
        }
    }

    suspend fun sendGroupMessage(
        senderId: String,
        senderName: String,
        groupId: String,
        text: String,
        toId: String = ""
    ): Result<Unit> {
        val clean = text.trim().take(2000)
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("The message is empty"))
        chatRuleProblem(senderId, clean, isGroup = true)?.let {
            return Result.failure(IllegalStateException(it))
        }
        if (toId.isNotBlank() && toId != senderId) {
            val theirs = social.privacyOf(toId)
            val isFriend = friendRelations.value.any {
                it.status == "ACCEPTED" && (it.userA == toId || it.userB == toId)
            }
            if (theirs.msgFrom == "friends" && !isFriend) {
                return Result.failure(IllegalStateException("This person accepts private messages from friends only"))
            }
        }
        return groups.sendMessage(groupId, senderId, senderName, clean, toId)
    }

    /** Opens a chat with a staff member; [onReady] runs when messages can be sent. */
    fun contactStaff(staff: StaffMember, onReady: () -> Unit) {
        runAction { uid ->
            repository.savePeer(staff.uid, staff.name, "")
            val result = community.openStaffContact(uid, staff.uid, staff.name)
            if (result.isSuccess) {
                loadProfile(staff.uid)
                onReady()
            }
            result
        }
    }

    /** Makes sure a local record exists before a chat with this person is opened. */
    fun rememberPerson(uid: String, name: String) {
        viewModelScope.launch {
            repository.savePeer(uid, name, "")
            loadProfile(uid)
        }
    }

    suspend fun requestFriend(fromUserId: String, toUserId: String, toName: String): Result<Unit> {
        repository.savePeer(toUserId, toName, "")
        return sendFriendRequest(fromUserId, toUserId)
    }

    suspend fun sendFriendRequest(fromUserId: String, toUserId: String): Result<Unit> {
        if (fromUserId == toUserId) {
            return Result.failure(IllegalArgumentException("You cannot add yourself"))
        }
        val existing = repository.findFriendRelation(fromUserId, toUserId)
        if (existing != null) {
            val reason = if (existing.status == "ACCEPTED") "You are already friends" else "A request is already pending"
            return Result.failure(IllegalStateException(reason))
        }
        val target = repository.getUserById(toUserId)
            ?: return Result.failure(IllegalArgumentException("User not found"))
        return chat.sendRequest(fromUserId, toUserId, target.name)
    }

    suspend fun respondFriendRequest(relationId: String, accept: Boolean): Result<Unit> =
        if (accept) chat.acceptRequest(relationId) else chat.removeFriendship(relationId)

    suspend fun sendMessage(senderId: String, receiverId: String, text: String): Result<Unit> {
        val clean = text.trim().take(2000)
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("The message is empty"))
        val relation = repository.findFriendRelation(senderId, receiverId)
        if (relation == null || relation.status != "ACCEPTED") {
            return Result.failure(IllegalStateException("The friend request must be accepted first"))
        }
        chatRuleProblem(senderId, clean, isGroup = false)?.let {
            return Result.failure(IllegalStateException(it))
        }
        return chat.sendMessage(senderId, receiverId, relation.id, clean).fold(
            onSuccess = {
                repository.saveMessage(receiverId, it)
                Result.success(Unit)
            },
            onFailure = { Result.failure(it) }
        )
    }

    private fun showAuthError(message: String?) {
        _authState.update { it.copy(isLoading = false, error = message) }
    }

    private fun rememberAccount(user: CloudUser, password: String, userId: String?) {
        accounts.save(user.uid, user.name, user.email, password)
        if (userId != null) accounts.setUserId(user.uid, userId)
        _savedAccounts.value = accounts.list()
    }

    /** [identifier] is an email address or a User ID. */
    fun login(identifier: String, password: String) {
        if (identifier.isBlank() || password.isBlank()) {
            showAuthError("Enter your email or User ID and password")
            return
        }
        viewModelScope.launch {
            _authState.value = AuthUiState(isLoading = true)
            val typed = identifier.trim()
            var userId: String? = null
            val email = if (typed.contains("@")) {
                typed
            } else {
                val id = UserIds.normalise(typed)
                if (UserIds.loginProblem(id) != null) {
                    showAuthError("Wrong User ID or email")
                    return@launch
                }
                val record = account.findUserId(id).getOrElse {
                    showAuthError(it.message)
                    return@launch
                }
                if (record == null) {
                    showAuthError("User ID not found")
                    return@launch
                }
                userId = id
                record.loginEmail ?: accounts.emailForUserId(id) ?: UserIds.syntheticEmail(id)
            }
            cloud.signIn(email, password)
                .onSuccess {
                    rememberAccount(it, password, userId)
                    openSession(it)
                }
                .onFailure {
                    showAuthError(
                        if (userId == null) it.message
                        else "${it.message}. If the account was made with an email, log in with the email."
                    )
                }
        }
    }

    fun register(name: String, userId: String, email: String, password: String, idLogin: Boolean, avatar: Int = 0, gender: String = "", referral: String = "") {
        val cleanName = name.trim().take(50)
        val display = userId.trim()
        val id = UserIds.normalise(userId)
        val mail = email.trim()
        val problem = when {
            cleanName.isBlank() -> "Enter your name"
            UserIds.changeProblem(display) != null -> UserIds.changeProblem(display)
            mail.isBlank() && !Regex("^[a-z0-9._=-]+$").matches(id) -> "Without an email use only letters, digits and . _ - ="

            else -> PasswordHasher.validateNewPassword(password)
        }
        if (problem != null) {
            showAuthError(problem)
            return
        }
        viewModelScope.launch {
            _authState.value = AuthUiState(isLoading = true)
            val taken = account.findUserId(id).getOrElse {
                showAuthError(it.message)
                return@launch
            }
            if (taken != null) {
                showAuthError("User ID already taken")
                return@launch
            }
            val authEmail = mail.ifBlank { UserIds.syntheticEmail(id) }
            cloud.signUp(cleanName, authEmail, password)
                .onSuccess { user ->
                    val loginEmail = if (mail.isNotBlank() && idLogin) user.email else null
                    val claim = account.claimUserId(user.uid, display, loginEmail)
                    rememberAccount(user, password, if (claim.isSuccess) id else null)
                    openSession(user)
                    if (gender == "male" || gender == "female") account.setGender(user.uid, gender)
                    if (referral.isNotBlank()) account.claimReferral(user.uid, referral)
                    if (avatar in 1..com.example.domain.AvatarLooks.COUNT) store.chooseFreeAvatar(user.uid, avatar)
                    _toastMessage.value = claim.exceptionOrNull()?.let {
                        "Account created, but the User ID was not saved: ${it.message}"
                    } ?: "Welcome ${user.name}!"
                }
                .onFailure {
                    showAuthError(
                        if (mail.isBlank() && it.message == EMAIL_IN_USE) "User ID already taken"
                        else it.message
                    )
                }
        }
    }

    fun requestForgotPassword(identifier: String) {
        val typed = identifier.trim()
        if (!typed.contains("@")) {
            showAuthError("Enter your email. Accounts without an email cannot reset the password.")
            return
        }
        viewModelScope.launch {
            _authState.value = AuthUiState(isLoading = true)
            cloud.sendPasswordReset(typed)
                .onSuccess {
                    _authState.value = AuthUiState(
                        infoMessage = "If this email has an account, a reset link has been sent. Check your spam folder too."
                    )
                }
                .onFailure { showAuthError(it.message) }
        }
    }

    suspend fun changePassword(current: String, newPassword: String, confirm: String): Result<Unit> {
        if (newPassword != confirm) {
            return Result.failure(IllegalArgumentException("Passwords do not match"))
        }
        PasswordHasher.validateNewPassword(newPassword)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        val result = cloud.changePassword(current, newPassword)
        if (result.isSuccess) {
            cloud.currentUser()?.let { rememberAccount(it, newPassword, null) }
        }
        return result
    }

    /** Signs in to an account saved on this phone. */
    fun switchAccount(uid: String) {
        val saved = _savedAccounts.value.firstOrNull { it.uid == uid } ?: return
        val password = accounts.password(uid)
        if (password == null) {
            _toastMessage.value = "No saved password for this ID. Please log in again."
            return
        }
        viewModelScope.launch {
            _authState.value = AuthUiState(isLoading = true)
            syncJob?.cancel()
            StageRoom.leave(getApplication<Application>())
            cloud.signIn(saved.email, password)
                .onSuccess {
                    openSession(it)
                    _toastMessage.value = "You are now using ${it.name}'s ID"
                }
                .onFailure { error ->
                    _authState.value = AuthUiState()
                    _toastMessage.value = error.message
                    cloud.currentUser()?.let { startSync(it, false) }
                }
        }
    }

    fun forgetAccount(uid: String) {
        accounts.remove(uid)
        _savedAccounts.value = accounts.list()
    }

    /** Goes to the login screen and keeps this account saved for switching back. */
    fun addAnotherAccount() {
        cloud.currentUser()?.let { user ->
            if (accounts.password(user.uid) == null) {
                _toastMessage.value = "This ID was not saved; log in with the password to return"
            }
        }
        signOutToLogin()
    }

    fun searchUsers(query: String) {
        val uid = _currentUserId.value ?: return
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _friendSearch.value = FriendSearchState(message = "Enter at least 2 characters")
            return
        }
        searchJob = viewModelScope.launch {
            _friendSearch.value = FriendSearchState(isSearching = true)
            findPeople(query)
                .onSuccess { found ->
                    val people = found.filter { it.uid != uid }
                        .map { person ->
                            val saved = repository.savePeer(person.uid, person.name, person.email)
                            person.profile?.let {
                                repository.applyProfile(person.uid, it, isOwnAccount = false)
                            }
                            repository.getUserById(person.uid) ?: saved
                        }
                    _friendSearch.value = FriendSearchState(
                        results = people,
                        message = if (people.isEmpty()) "No user found" else null
                    )
                }
                .onFailure { _friendSearch.value = FriendSearchState(message = it.message) }
        }
    }

    /** Search by User ID, email or name. */
    private suspend fun findPeople(query: String): Result<List<CloudUser>> {
        val byName = cloud.searchUsers(query)
        val id = UserIds.normalise(query)
        if (UserIds.problem(id) != null) return byName
        val record = account.findUserId(id).getOrNull() ?: return byName
        val profile = cloud.fetchProfile(record.uid).getOrNull() ?: return byName
        val match = CloudUser(record.uid, profile.name, "", profile)
        return Result.success(
            listOf(match) + byName.getOrDefault(emptyList()).filter { it.uid != record.uid }
        )
    }

    fun clearFriendSearch() {
        searchJob?.cancel()
        _friendSearch.value = FriendSearchState()
    }

    /** Logs out and removes this account from the phone's saved list. */
    fun logout() {
        _currentUserId.value?.let { forgetAccount(it) }
        signOutToLogin()
    }

    private fun signOutToLogin() {
        syncJob?.cancel()
        StageRoom.leave(getApplication<Application>())
        _currentUserId.value?.let { account.clearActivity(it) }
        cloud.signOut()
        resetAccountState()
        _currentUserId.value = null
        _authState.value = AuthUiState()
    }

    fun observeConversation(peerId: String): Flow<List<DirectMessageEntity>> {
        val uid = _currentUserId.value ?: return flowOf(emptyList())
        return repository.observeConversation(uid, peerId)
    }

    // Generic action runner
    fun runAction(successMessage: String? = null, block: suspend (String) -> Result<Any>) {
        val uid = _currentUserId.value ?: return
        viewModelScope.launch {
            block(uid)
                .onSuccess { res ->
                    if (successMessage != null) {
                        _toastMessage.value = successMessage
                    } else if (res is String && res.isNotBlank()) {
                        _toastMessage.value = res
                    }
                }
                .onFailure { e ->
                    _toastMessage.value = e.message ?: "Action failed"
                }
        }
    }

    private companion object {
        const val OWNER_PAGE_SIZE = 200L
        const val MIN_HEARTBEAT_GAP_MS = 4L * 60L * 1000L
        const val NOTICE_MAX_AGE_MS = 3L * 24L * 60L * 60L * 1000L
        const val EMAIL_IN_USE = "An account with this email already exists"
    }
}
