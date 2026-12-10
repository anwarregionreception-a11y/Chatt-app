package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp

/* Parts in the look of the Shop blocks, shared by the games and the Owner panel. */

val BlockDark = Color(0xFF111A3D)

/** A rounded card that glows in [accent] at the top. */
@Composable
fun GlowCard(accent: Color, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .glassBackground(accent, 0.22f)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

/** A small block with a picture, a big value and what it is. */
@Composable
fun StatBlock(picture: String, value: String, title: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .glassBackground(accent, 0.3f)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(picture, fontSize = 24.sp)
        Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1)
        Text(title, color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/** A wide coloured button. */
@Composable
fun GlowButton(text: String, accent: Color, enabled: Boolean, tag: String, onClick: () -> Unit) {
    val colors = if (enabled) listOf(lerp(accent, Color.White, 0.15f), lerp(accent, Color.Black, 0.35f))
    else listOf(Color(0xFF3A3A46), Color(0xFF2A2A33))
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        border = BorderStroke(1.dp, if (enabled) accent else Color(0xFF4A4A55)),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(colors))
                .clickable(enabled = enabled, onClick = onClick)
                .heightIn(min = 52.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text,
                color = if (enabled) Color.White else Color.White.copy(alpha = 0.5f),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** The usual colour of a card, and the colours that list rows take turns with. */
val BlockAccent: Color get() = com.example.ui.theme.AppPalette.secondary ?: Color(0xFF5C7CFF)

private val accents = listOf(
    Color(0xFF3AA8FF), Color(0xFF22C9A8), Color(0xFFFF4F9A), Color(0xFFA24BFF),
    Color(0xFFFFB300), Color(0xFF4CD964), Color(0xFF5C7CFF), Color(0xFFFF7A29)
)

/** A colour that stays the same for the same name or id. */
fun accentFor(key: String): Color = accents[(key.hashCode() and Int.MAX_VALUE) % accents.size]

/** The glowing rounded background of a block. */
fun Modifier.glow(accent: Color, strength: Float = 0.2f): Modifier = this.glassBackground(accent, strength)

/** GalaxyOra glass: a dark cosmic gradient tinted by [accent] with a soft glowing edge. */
fun Modifier.glassBackground(accent: Color, strength: Float = 0.2f, radius: Dp = 22.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .clip(shape)
        .background(
            Brush.linearGradient(
                listOf(lerp(BlockDark, accent, strength + 0.06f), BlockDark, lerp(BlockDark, Color(0xFF070B20), 0.5f))
            )
        )
        .waterFeel()
        .border(
            1.dp,
            Brush.linearGradient(listOf(accent.copy(alpha = 0.75f), Color.White.copy(alpha = 0.07f), accent.copy(alpha = 0.35f))),
            shape
        )
}

/** A picture in a coloured ring, as on the menu blocks. */
@Composable
fun BlockBadge(picture: String, accent: Color, size: Dp = 46.dp) {
    Surface(
        shape = CircleShape,
        color = accent.copy(alpha = 0.22f),
        border = BorderStroke(1.5.dp, accent)
    ) {
        Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
            Text(picture, fontSize = (size.value * 0.46f).sp)
        }
    }
}

/** One choice of [BlockTabs]. */
data class BlockTab(val title: String, val picture: String, val accent: Color)

/** Small blocks side by side that switch between the parts of a page. */
@Composable
fun BlockTabs(tabs: List<BlockTab>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        tabs.forEachIndexed { index, tab ->
            val chosen = index == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .glow(tab.accent, if (chosen) 0.45f else 0.1f)
                    .border(
                        1.5.dp, if (chosen) tab.accent else Color.Transparent, RoundedCornerShape(22.dp)
                    )
                    .selectable(selected = chosen, role = Role.Tab) { onSelect(index) }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BlockBadge(tab.picture, tab.accent, 38.dp)
                Text(
                    tab.title,
                    color = if (chosen) Color.White else Color.White.copy(alpha = 0.65f),
                    fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
        }
    }
}
