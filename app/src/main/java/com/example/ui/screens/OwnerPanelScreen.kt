package com.example.ui.screens

import androidx.compose.ui.platform.testTag
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.UserEntity
import com.example.data.remote.CloudPresenceService
import com.example.data.remote.PresenceUser
import com.example.domain.AuthorityEngine
import com.example.ui.OwnerPanelState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerPanelScreen(
    currentUser: UserEntity,
    state: OwnerPanelState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onSaveBalance: (Long, Long) -> Unit,
    onShowDevice: (String) -> Unit,
    onCloseDevice: () -> Unit
) {
    val viewModel = LocalAppViewModel.current
    var tab by remember { mutableIntStateOf(PANEL_HOME) }
    var profile by remember { mutableStateOf<Pair<String, String>?>(null) }
    var managed by remember { mutableStateOf<com.example.data.remote.PresenceUser?>(null) }
    val data = rememberAdminData(tab)
    val openProfile = { uid: String, name: String -> profile = uid to name }
    var coins by remember(currentUser.walletCoins) { mutableStateOf(currentUser.walletCoins.toString()) }
    var authority by remember(currentUser.authorityCoins) { mutableStateOf(currentUser.authorityCoins.toString()) }
    var search by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { onRefresh() }

    val perDevice = remember(state.users) { state.users.groupingBy { it.deviceId }.eachCount() }
    val shown = state.users.filter { search.isBlank() || it.name.contains(search, ignoreCase = true) }

    // Inside a section "back" returns to the blocks
    fun goBack() {
        if (tab == PANEL_HOME) {
            onBack()
            return
        }
        tab = PANEL_HOME
    }
    BackHandler(enabled = tab != PANEL_HOME) { tab = PANEL_HOME }

    managed?.let { person -> UserControlDialog(person) { managed = null } }
    val scheme = MaterialTheme.colorScheme
    // Every card of the panel gets the rounded look of the blocks
    MaterialTheme(
        colorScheme = scheme.copy(surfaceContainerHighest = Color(0xFF15204A)),
        shapes = MaterialTheme.shapes.copy(medium = RoundedCornerShape(22.dp))
    ) {
    GalaxyBackdrop {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            GalaxyAdminHeader(
                title = panelSections.getOrNull(tab)?.title ?: "Owner Admin Panel",
                onBack = { goBack() }, onRefresh = onRefresh
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
        // Each section starts at its top
        val listState = remember(tab) { LazyListState() }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (tab) {
                PANEL_HOME -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GalaxyStatCard("\uD83D\uDC65", "${state.total}", "Users", Color(0xFF3AA8FF), Modifier.weight(1f))
                            GalaxyStatCard("\uD83D\uDFE2", "${state.online}", "Online", Color(0xFF3DDC84), Modifier.weight(1f))
                            GalaxyStatCard(
                                "\uD83C\uDF19", "${(state.total - state.online).coerceAtLeast(0L)}", "Offline",
                                Color(0xFFFFC857), Modifier.weight(1f)
                            )
                        }
                    }
                    item {
                        // Two columns; the Message card (4) spans the whole row
                        val rows = remember {
                            val list = mutableListOf<List<Int>>()
                            var pending = mutableListOf<Int>()
                            panelSections.indices.forEach { i ->
                                if (i == 4) {
                                    if (pending.isNotEmpty()) { list.add(pending); pending = mutableListOf() }
                                    list.add(listOf(i))
                                } else {
                                    pending.add(i)
                                    if (pending.size == 2) { list.add(pending); pending = mutableListOf() }
                                }
                            }
                            if (pending.isNotEmpty()) list.add(pending)
                            list
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            rows.forEach { row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    row.forEach { index ->
                                        val section = panelSections[index]
                                        GalaxyFeatureCard(
                                            section.title, section.note, adminPic(section), section.accent,
                                            Modifier.weight(1f).testTag("admin_block_$index")
                                        ) { tab = index }
                                    }
                                    if (row.size == 1 && row[0] != 4) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                1 -> reportSection(viewModel, data, openProfile)
                2 -> staffSection(viewModel, data, openProfile)
                3 -> topUpSection(viewModel, data)
                4 -> messageSection(viewModel, data)
                5 -> item { GroupsAdmin() }
                6 -> item { BackgroundAdmin() }
                7 -> item { AvatarAdmin() }
                8 -> item { GiftAdmin() }
                11 -> item { CannonAdmin() }
                12 -> item { GameShopAdmin() }
                13 -> item { AppControlAdmin() }
                14 -> item { AuditLogAdmin() }
                15 -> item { WordFilterAdmin() }
                16 -> item { StatisticsAdmin() }
                17 -> item { BonusAdmin() }
                18 -> item { DailyAdmin() }
                19 -> item { LeaderboardAdmin() }
                20 -> item { ArcadeAdmin(Arcade.CLAW) }
                21 -> item { ArcadeAdmin(Arcade.HOOP) }
                22 -> item { TestAccountsAdmin() }
                23 -> item { VerificationAdmin() }
                24 -> item { AdsAdmin() }
                25 -> item { ThemesAdmin() }
                26 -> item { ArcadeAdmin(Arcade.WHEEL) }
                27 -> item { DonationAdmin() }
                28 -> item { RingsAdmin() }
                29 -> item { TitlesAdmin() }
                30 -> item { DealsAdmin() }
                31 -> item { AdGoalsAdmin() }
                9 -> item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("My Coins and Authority", style = MaterialTheme.typography.titleMedium)
                        NumberField("Coins", coins) { coins = it }
                        NumberField("Authority coins", authority) { authority = it }
                        Text(
                            "Level ${AuthorityEngine.getLevel(authority.toLongOrNull() ?: 0L)}. " +
                                "For Level 16: ${AuthorityEngine.levelThresholds.first().minCoins}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = {
                                val newCoins = coins.toLongOrNull()
                                val newAuthority = authority.toLongOrNull()
                                if (newCoins != null && newAuthority != null) {
                                    onSaveBalance(newCoins, newAuthority)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save") }
                    }
                }
                }
                10 -> item { VaultAdmin() }
                else -> {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Registered Users: ${state.total}", style = MaterialTheme.typography.titleMedium)
                        Text("Online: ${state.online}", color = MaterialTheme.colorScheme.primary)
                        Text("Offline: ${(state.total - state.online).coerceAtLeast(0L)}")
                        Text(
                            "Only users who have opened the new app are counted.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search the list by name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (state.isLoading) {
                item { LoadingBar() }
            }
            state.error?.let { message ->
                item { Text(message, color = MaterialTheme.colorScheme.error) }
            }
            items(shown, key = { it.uid }) { person ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onShowDevice(person.deviceId) }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        PresenceDetails(person)
                        Text(
                            "IDs on this device: ${perDevice[person.deviceId] ?: 1} (tap)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row {
                            TextButton(onClick = { openProfile(person.uid, person.name) }) {
                                Text("Profile / Staff appoint")
                            }
                            TextButton(onClick = { managed = person }) { Text("Manage") }
                        }
                    }
                }
            }
            if (state.hasMore) {
                item {
                    OutlinedButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth()) {
                        Text("Show more users")
                    }
                }
            }
                }
            }
        }
        }
    }
    }

    }

    profile?.let { (uid, name) ->
        ProfileDialog(
            uid = uid,
            fallbackName = name,
            onDismiss = { profile = null },
            isFriend = false
        )
    }

    state.deviceAccounts?.let { accounts ->
        AlertDialog(
            onDismissRequest = onCloseDevice,
            title = { Text("${accounts.size} IDs on this device") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(accounts, key = { it.uid }) { Column { PresenceDetails(it) } }
                }
            },
            confirmButton = { TextButton(onClick = onCloseDevice) { Text("Close") } }
        )
    }
}

private const val PANEL_HOME = -1

private class PanelSection(val title: String, val picture: String, val note: String, val accent: Color)

/** The blocks of the panel; the position is the section number used above. */
private val panelSections = listOf(
    PanelSection("Users", "\uD83D\uDC64", "List and search", Color(0xFF3AA8FF)),
    PanelSection("Reports", "\uD83D\uDEA8", "From Cops", Color(0xFFFF5252)),
    PanelSection("Staff", "\uD83E\uDDD1\u200D\u2708\uFE0F", "Appoint and apply", Color(0xFF22C9A8)),
    PanelSection("Top-up", "\uD83D\uDCB3", "Orders and payment", Color(0xFFFFB300)),
    PanelSection("Message", "\uD83D\uDCE2", "Send to all", Color(0xFFFF7A29)),
    PanelSection("Groups", "\uD83E\uDE90", "All groups", Color(0xFF5C7CFF)),
    PanelSection("Backgrounds", "\uD83D\uDDBC\uFE0F", "Shop pictures", Color(0xFF4CD964)),
    PanelSection("Costumes", "\uD83D\uDC55", "Avatars", Color(0xFFA24BFF)),
    PanelSection("Gifts", "\uD83C\uDF81", "Gift shop", Color(0xFFFF4F9A)),
    PanelSection("My Wallet", "\uD83D\uDC51", "Coins and authority", Color(0xFFFFD76A)),
    PanelSection("Vaults", "\uD83D\uDDDD\uFE0F", "Chests, keys, chances", Color(0xFF00BCD4)),
    PanelSection("Cannon", "\uD83D\uDCA3", "Prices and rewards", Color(0xFFB07CFF)),
    PanelSection("Game Shop", "\uD83D\uDED2", "Balls, keys, prices", Color(0xFFFFB300)),
    PanelSection("App Control", "\u2699\uFE0F", "Maintenance, update, games", Color(0xFF8E8EA9)),
    PanelSection("Audit Log", "\uD83D\uDCDC", "Who did what", Color(0xFF7ED957)),
    PanelSection("Word Filter", "\uD83E\uDD2C", "Blocked chat words", Color(0xFFFF6B6B)),
    PanelSection("Statistics", "\uD83D\uDCCA", "Totals of the app", Color(0xFF4DB6AC)),
    PanelSection("Bonus", "\uD83C\uDF89", "Coins for everyone", Color(0xFFFFA726)),
    PanelSection("Daily Check-in", "\uD83D\uDCC5", "Daily rewards", Color(0xFF66BB6A)),
    PanelSection("Leaderboard", "\uD83C\uDFC6", "Weekly prizes", Color(0xFFFFCA28)),
    PanelSection("Claw Machine", "\uD83E\uDDF8", "Prices and gifts", Color(0xFFEC407A)),
    PanelSection("Basketball", "\uD83C\uDFC0", "Prices and gifts", Color(0xFFFF7043)),
    PanelSection("Test accounts", "\uD83E\uDDEA", "IDs for testing in groups", Color(0xFF26A69A)),
    PanelSection("Verification", "\u2714\uFE0F", "Applications and the Verified badge", Color(0xFF1DA1F2)),
    PanelSection("Ads", "\uD83D\uDCFA", "AdMob, Unity and task ads", Color(0xFFFFB300)),
    PanelSection("Themes", "\uD83C\uDFA8", "Look of the whole app", Color(0xFF713BFF)),
    PanelSection("Premium Wheel", "\uD83C\uDFA1", "Price and gifts of the luxury wheel", Color(0xFFB8860B)),
    PanelSection("Donors and VIP", "\uD83D\uDC51", "Donations, VIP title, applications", Color(0xFFFFC83D)),
    PanelSection("Animated Rings", "\uD83D\uDCAB", "25 rings for the Info picture", Color(0xFFE5173F)),
    PanelSection("Titles", "\uD83C\uDFF7\uFE0F", "Make titles, benefits and rights", Color(0xFF00B35A)),
    PanelSection("Today's Deal", "\uD83D\uDD25", "Sale items with a video ad", Color(0xFFFF7A29)),
    PanelSection("Ad Goals", "\uD83D\uDCFA", "How many ads for each reward", Color(0xFF00B8D4))
)

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onChange(text.filter { it.isDigit() }.take(15)) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun PresenceDetails(person: PresenceUser) {
    val online = System.currentTimeMillis() - person.lastSeen < CloudPresenceService.ONLINE_WINDOW_MS
    Text(person.name, style = MaterialTheme.typography.titleSmall)
    Text(
        text = if (online) "● Online" else "Offline, last seen ${formatDateTime(person.lastSeen)}",
        style = MaterialTheme.typography.bodySmall,
        color = if (online) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text("Registration: ${formatDateTime(person.registeredAt)}", style = MaterialTheme.typography.bodySmall)
    Text("ID: ${person.uid}", style = MaterialTheme.typography.labelSmall)
}

/** The 3D icon of an admin module (the emoji where there is no drawn icon yet). */
private fun adminPic(section: PanelSection): String = when (section.title) {
    "Users" -> "gx_admin_users"; "Reports" -> "gx_admin_reports"; "Staff" -> "gx_admin_staff"
    "Top-up" -> "gx_admin_topup"; "Message" -> "gz_messages"; "Groups" -> "gz_groups"
    "Backgrounds" -> "gz_backgrounds"; "Costumes" -> "gz_costumes"; "Gifts" -> "gz_gifts"
    "My Wallet" -> "gz_wallet"; "Vaults" -> "gz_vaults"; "Cannon" -> "gz_cannon"
    "Game Shop" -> "gz_gameshop"; "App Control" -> "gz_appcontrol"; "Audit Log" -> "gz_auditlog"
    "Word Filter" -> "gz_wordfilter"; "Statistics" -> "gz_statistics"; "Bonus" -> "gz_bonus"
    "Daily Check-in" -> "gz_daily"; "Leaderboard" -> "gz_leaderboard"
    "Claw Machine" -> "gz_claw"; "Basketball" -> "gz_basketball"
    "Test accounts" -> "gz_tests"; "Verification" -> "gz_verification"; "Ads" -> "gz_ads"
    "Themes" -> "gz_themes"; "Premium Wheel" -> "gz_wheel"; "Donors and VIP" -> "gz_vip"
    "Animated Rings" -> "gz_rings"; "Titles" -> "gz_titles"; "Today's Deal" -> "gz_bonus"
    else -> section.picture
}
