package com.example.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import com.example.ui.components.AvatarAura
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.domain.AuthorityEngine
import com.example.ui.components.AuthorityBadgesRow
import com.example.ui.components.LevelPill
import com.example.ui.components.RolePill
import com.example.ui.components.UserAvatar
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.sp

@Composable
fun MenuTab(
    currentUser: UserEntity,
    onInvestAuthority: (Long) -> Unit,
    userId: String,
    onOpenProfile: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenGames: () -> Unit,
    onOpenShop: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenBuyCoins: () -> Unit,
    onOpenAuthorityGuide: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onOpenFaq: () -> Unit,
    onOpenDonation: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showBoostDialog by remember { mutableStateOf(false) }
    val level = AuthorityEngine.getLevel(currentUser.authorityCoins)
    val isStaff = currentUser.role == UserRoles.OWNER

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header: avatar in a gold ring, name, ID, level and role, the wallet and the security shield
        item {
            Column(
                Modifier.fillMaxWidth().glassBackground(Galaxy.Purple, 0.22f, 30.dp).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.border(2.dp, Galaxy.gold, CircleShape).padding(3.dp)) {
                        UserAvatar(currentUser.name, currentUser.profileImageUri, size = 66.dp, authorityCoins = currentUser.authorityCoins)
                        Box(Modifier.align(Alignment.BottomEnd).size(14.dp).clip(CircleShape).background(Galaxy.Online).border(2.dp, Galaxy.Navy, CircleShape))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(currentUser.name, color = Galaxy.Text, fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1)
                        Text(
                            text = if (userId.isBlank()) "User ID: create it in My Profile" else "User ID: $userId",
                            color = Galaxy.Muted, fontSize = 13.sp, maxLines = 1
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LevelPill(level)
                            RolePill(currentUser)
                        }
                    }
                    GalaxyIconButton(onOpenProfile) { Text("\uD83D\uDEE1\uFE0F", fontSize = 20.sp) }
                }

                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(50)).background(Color(0x66070B20))
                            .border(1.dp, Brush.horizontalGradient(listOf(Galaxy.Purple, Galaxy.Blue)), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(Galaxy.gold), contentAlignment = Alignment.Center) {
                            Text("$", color = Color(0xFF6B4300), fontWeight = FontWeight.Black, fontSize = 15.sp)
                        }
                        Column {
                            Text(
                                text = if (currentUser.showCoinsOnProfile) coinText(currentUser.walletCoins) else "Hidden (${coinText(currentUser.walletCoins)})",
                                color = Galaxy.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1
                            )
                            Text("Available Wallet Coins", color = Galaxy.Muted, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                    Box(Modifier.testTag("boost_authority_button")) {
                        GalaxyButton("\u2728 Boost", true, { showBoostDialog = true })
                    }
                }

                Text("Authority Badges (Level $level)", color = Galaxy.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                AuthorityBadgesRow(authorityCoins = currentUser.authorityCoins)
            }
        }

        item {
            val blocks = listOfNotNull(
                MenuBlock(ShopBlock("My Profile", "gx_menu_profile", null, Color(0xFF3AA8FF), "ID, country, privacy", "menu_profile"), onOpenProfile),
                MenuBlock(ShopBlock("App Users", "gx_menu_users", null, Color(0xFF22C9A8), "By country", "menu_people"), onOpenPeople),
                MenuBlock(ShopBlock("Shop", "gx_menu_shop", null, Color(0xFFA24BFF), "Costumes and crowns", "menu_shop"), onOpenShop),
                MenuBlock(ShopBlock("Games", "gx_menu_games", null, Color(0xFF278CFF), "Spin and Knife", "menu_games"), onOpenGames),
                MenuBlock(ShopBlock("Donation", "gx_menu_donation", null, Color(0xFFFFC857), "Help and become VIP", "menu_donation"), onOpenDonation),
                MenuBlock(ShopBlock("Support", "gx_menu_support", null, Color(0xFF3DDC84), "Contact or apply", "menu_support"), onOpenSupport),
                MenuBlock(ShopBlock("ID Switch", "gx_menu_idswitch", null, Color(0xFF5C7CFF), "Add or switch IDs", "menu_accounts"), onOpenAccounts),
                MenuBlock(ShopBlock("Top-up", "gx_menu_topup", null, Color(0xFFFFB300), "Buy coins", "menu_buy_coins"), onOpenBuyCoins),
                MenuBlock(ShopBlock("Authority Levels", "\uD83C\uDFC5", null, Color(0xFFFF7A29), "16 levels and benefits", "menu_authority_guide"), onOpenAuthorityGuide),
                MenuBlock(ShopBlock("FAQ", "\u2753", null, Color(0xFF8FA3B8), "Questions and answers", "menu_faq"), onOpenFaq)
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                blocks.chunked(2).forEachIndexed { r, row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEachIndexed { c, m ->
                            val b = m.block
                            GalaxyFeatureCard(
                                b.title, b.note ?: "", b.picture, b.accent,
                                Modifier.weight(1f).testTag(b.tag ?: "menu_${r * 2 + c}"), onClick = m.open
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        if (isStaff) {
            item {
                Row(
                    Modifier.fillMaxWidth().height(92.dp).glassBackground(Galaxy.Purple, 0.4f, 26.dp)
                        .clickable(onClick = onOpenAdminPanel).testTag("menu_admin_panel").padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("\uD83D\uDEE1\uFE0F", fontSize = 40.sp)
                    Column(Modifier.weight(1f)) {
                        Text("Owner Panel", color = Galaxy.Text, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text("Admin tools", color = Galaxy.Muted, fontSize = 13.sp)
                    }
                    Text("\uD83D\uDC51", fontSize = 26.sp)
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(Color(0xCC070B20)).border(1.dp, Galaxy.Gold, CircleShape),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.ChevronRight, null, tint = Galaxy.Gold) }
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().height(50.dp).glassBackground(Color(0xFFFF4F9A), 0.18f, 50.dp)
                    .clickable(onClick = onLogout).testTag("logout_button"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = Color(0xFFFF6FB0))
                Spacer(Modifier.width(8.dp))
                Text("Logout", color = Color(0xFFFF6FB0), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }

    if (showBoostDialog) {
        var amountInput by remember { mutableStateOf("50") }
        AlertDialog(
            onDismissRequest = { showBoostDialog = false },
            title = { Text("Increase Authority Level") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Spend Wallet Coins to upgrade your Authority Badges & Level. Available: ${coinText(currentUser.walletCoins)} Coins.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it.filter { c -> c.isDigit() } },
                        label = { Text("Coins to Invest") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountInput.toLongOrNull() ?: 0L
                    onInvestAuthority(amt)
                    showBoostDialog = false
                }) { Text("Upgrade Authority") }
            },
            dismissButton = {
                TextButton(onClick = { showBoostDialog = false }) { Text("Cancel") }
            }
        )
    }
}

/** A block of the menu and what tapping it does. */
private class MenuBlock(val block: ShopBlock, val open: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthorityGuideScreen(
    currentUser: UserEntity,
    onBack: () -> Unit
) {
    val myLevel = AuthorityEngine.getLevel(currentUser.authorityCoins)
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("16 Authority Levels") }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Box(modifier = Modifier.fillMaxWidth().glow(Color(0xFFFFB300), 0.35f)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Your Current Authority: Level $myLevel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Each level's aura shows behind your avatar in groups.", style = MaterialTheme.typography.bodySmall)
                        AuthorityBadgesRow(authorityCoins = currentUser.authorityCoins)
                    }
                }
            }

            items(AuthorityEngine.levelThresholds.reversed(), key = { it.level }) { item ->
                val mine = item.level == myLevel
                val accent = if (mine) Color(0xFFFFB300) else accentFor("level ${item.level}")
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glow(accent, if (mine) 0.4f else 0.18f)
                        .border(
                            1.5.dp, if (mine) accent else Color.Transparent, RoundedCornerShape(22.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LevelPill(item.level)
                            Text(
                                text = "Authority ${item.minCoins}+",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AuthorityBadgesRow(authorityCoins = item.minCoins)
                        // The aura of this level, moving as it does on the group stage
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0B0B12))
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AvatarAura(item.level, Modifier.size(128.dp, 144.dp))
                        }
                        Text("Benefits", style = MaterialTheme.typography.titleSmall)
                        BenefitList(item.level)
                    }
                }
            }
        }
    }
}
