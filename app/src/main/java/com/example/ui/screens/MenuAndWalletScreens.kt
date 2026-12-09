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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        UserAvatar(currentUser.name, currentUser.profileImageUri, size = 60.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(currentUser.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = if (userId.isBlank()) "User ID: create it in My Profile" else "User ID: $userId",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                LevelPill(level)
                                RolePill(currentUser)
                            }
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Available Wallet Coins", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (currentUser.showCoinsOnProfile) "${coinText(currentUser.walletCoins)} Coins" else "Hidden on Profile (${coinText(currentUser.walletCoins)})",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        FilledTonalButton(
                            onClick = { showBoostDialog = true },
                            modifier = Modifier.testTag("boost_authority_button")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Boost Authority")
                        }
                    }

                    Text("Authority Badges (Level $level):", style = MaterialTheme.typography.labelLarge)
                    AuthorityBadgesRow(authorityCoins = currentUser.authorityCoins)
                }
            }
        }

        item {
            val blocks = listOfNotNull(
                MenuBlock(
                    ShopBlock("My Profile", "👤", null, Color(0xFF3AA8FF), "ID, country, privacy", "menu_profile"),
                    onOpenProfile
                ),
                MenuBlock(
                    ShopBlock("App Users", "👥", null, Color(0xFF22C9A8), "By country", "menu_people"),
                    onOpenPeople
                ),
                MenuBlock(
                    ShopBlock("Shop", "🛍️", null, Color(0xFFFF4F9A), "Costumes and crowns", "menu_shop"),
                    onOpenShop
                ),
                MenuBlock(
                    ShopBlock("Games", "🎮", null, Color(0xFFA24BFF), "Spin and Knife", "menu_games"),
                    onOpenGames
                ),
                MenuBlock(
                    ShopBlock("Donation", "\uD83D\uDC96", null, Color(0xFFFFC83D), "Help and become VIP", "menu_donation"),
                    onOpenDonation
                ),
                MenuBlock(
                    ShopBlock("Support", "🎧", null, Color(0xFF4CD964), "Contact or apply", "menu_support"),
                    onOpenSupport
                ),
                MenuBlock(
                    ShopBlock("ID Switch", "🔄", null, Color(0xFF5C7CFF), "Add or switch IDs", "menu_accounts"),
                    onOpenAccounts
                ),
                MenuBlock(
                    ShopBlock("Top-up", "💰", null, Color(0xFFFFB300), "Buy coins", "menu_buy_coins"),
                    onOpenBuyCoins
                ),
                MenuBlock(
                    ShopBlock("Authority Levels", "🏅", null, Color(0xFFFF7A29), "16 levels and benefits", "menu_authority_guide"),
                    onOpenAuthorityGuide
                ),
                MenuBlock(
                    ShopBlock("FAQ", "❓", null, Color(0xFF8FA3B8), "Questions and answers", "menu_faq"),
                    onOpenFaq
                ),
                if (isStaff) {
                    MenuBlock(
                        ShopBlock("Owner Panel", "🛡️", null, Color(0xFFFF5252), "Admin tools", "menu_admin_panel"),
                        onOpenAdminPanel
                    )
                } else null
            )
            ShopBlocks(blocks.map { it.block }) { index -> blocks[index].open() }
        }

        item {
            OutlinedButton(
                onClick = onLogout,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("logout_button"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Logout")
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
