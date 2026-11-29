package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.screens.BlockDark

private val HomeTab.picture: String
    get() = when (this) {
        HomeTab.CHAT -> "\uD83D\uDCAC"
        HomeTab.GROUP -> "\uD83D\uDC65"
        HomeTab.MENU -> "\uD83E\uDDE9"
        HomeTab.RATING -> "\uD83C\uDFC6"
        HomeTab.ADS -> "\uD83C\uDFAC"
    }

private val HomeTab.accent: Color
    get() = when (this) {
        HomeTab.CHAT -> Color(0xFF3AA8FF)
        HomeTab.GROUP -> Color(0xFF22C9A8)
        HomeTab.MENU -> Color(0xFFA24BFF)
        HomeTab.RATING -> Color(0xFFFFB300)
        HomeTab.ADS -> Color(0xFFFF4F9A)
    }

/** The bar at the bottom of the home page, in the look of the menu blocks. */
@Composable
fun HomeBar(selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    Surface(color = BlockDark, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(NavigationBarDefaults.windowInsets)
                .padding(horizontal = 6.dp, vertical = 8.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            HomeTab.entries.forEach { tab ->
                val chosen = tab == selected
                val accent = tab.accent
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.verticalGradient(
                                if (chosen) listOf(lerp(BlockDark, accent, 0.4f), BlockDark)
                                else listOf(BlockDark, BlockDark)
                            )
                        )
                        .selectable(selected = chosen, role = Role.Tab) { onSelect(tab) }
                        .testTag("nav_${tab.name.lowercase()}")
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = accent.copy(alpha = if (chosen) 0.35f else 0.12f),
                        border = BorderStroke(1.5.dp, accent.copy(alpha = if (chosen) 1f else 0.35f))
                    ) {
                        Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            Text(
                                tab.picture,
                                fontSize = if (chosen) 22.sp else 19.sp,
                                modifier = Modifier.alpha(if (chosen) 1f else 0.75f)
                            )
                        }
                    }
                    Text(
                        tab.label,
                        color = if (chosen) Color.White else Color.White.copy(alpha = 0.6f),
                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
