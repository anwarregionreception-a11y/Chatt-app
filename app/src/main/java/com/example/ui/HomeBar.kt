package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.screens.Galaxy
import com.example.ui.screens.GalaxyPic
import com.example.ui.screens.pressScale

private val HomeTab.picture: String
    get() = when (this) {
        HomeTab.CHAT -> "💬"
        HomeTab.GROUP -> "👥"
        HomeTab.MENU -> "👑"
        HomeTab.RATING -> "🏆"
        HomeTab.ADS -> "🎬"
    }

/** The GalaxyOra bar at the bottom of the home page: a glass pill, the chosen tab lit, a crown in the middle. */
@Composable
fun HomeBar(selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    val barShape = RoundedCornerShape(30.dp)
    Box(
        Modifier.fillMaxWidth().background(Galaxy.Navy)
            .windowInsetsPadding(NavigationBarDefaults.windowInsets).padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().height(64.dp).background(Color(0xE6101936), barShape)
                .border(1.dp, Brush.horizontalGradient(listOf(Galaxy.Purple, Galaxy.Blue.copy(alpha = 0.6f), Galaxy.Purple)), barShape)
                .padding(horizontal = 6.dp).selectableGroup(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HomeTab.entries.forEach { tab ->
                val chosen = tab == selected
                val source = remember { MutableInteractionSource() }
                if (tab == HomeTab.MENU) {
                    // The crown rises above the bar
                    Box(
                        Modifier.weight(1.15f).fillMaxHeight().pressScale(source)
                            .selectable(selected = chosen, role = Role.Tab, interactionSource = source, indication = null) { onSelect(tab) }
                            .testTag("nav_menu")
                    ) {
                        Box(
                            Modifier.align(Alignment.TopCenter).offset(y = (-18).dp).size(54.dp).clip(CircleShape)
                                .background(Brush.radialGradient(listOf(Color(0xFF2B1A6B), Galaxy.Navy)))
                                .border(2.dp, Galaxy.gold, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text(tab.picture, fontSize = if (chosen) 30.sp else 26.sp) }
                        Text(
                            tab.label, color = if (chosen) Galaxy.Gold else Galaxy.Muted,
                            fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
                        )
                    }
                } else {
                    Column(
                        Modifier.weight(1f).padding(horizontal = 2.dp).pressScale(source)
                            .clip(RoundedCornerShape(24.dp))
                            .then(
                                if (chosen) Modifier.background(Brush.verticalGradient(listOf(Color(0xFF8E52FF), Color(0xFF4A22B0))))
                                    .border(1.dp, Color(0xFFC9A6FF), RoundedCornerShape(24.dp))
                                else Modifier
                            )
                            .selectable(selected = chosen, role = Role.Tab, interactionSource = source, indication = null) { onSelect(tab) }
                            .testTag("nav_${tab.name.lowercase()}")
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        GalaxyPic(tab.picture, 30.dp, Modifier.scale(if (chosen) 1.12f else 1f), 22)
                        Text(
                            tab.label, color = if (chosen) Color.White else Galaxy.Muted,
                            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, fontSize = 11.sp, maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
