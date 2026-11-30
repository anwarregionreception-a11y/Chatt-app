package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border

/**
 * One block of the Shop, Games or Menu page. The small line under the title is [note], or else
 * the number of items [count].
 */
data class ShopBlock(
    val title: String,
    val picture: String,
    val count: Int?,
    val accent: Color,
    val note: String? = null,
    val tag: String? = null,
    val selected: Boolean = false,
    /** A drawn picture, shown instead of [picture]. */
    val art: (@Composable () -> Unit)? = null
)

/** The blocks two in a row (a last single one is wide); [onOpen] gets the tapped position. */
@Composable
fun ShopBlocks(blocks: List<ShopBlock>, onOpen: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.chunked(2).forEachIndexed { rowNumber, row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEachIndexed { column, block ->
                    val index = rowNumber * 2 + column
                    val tag = block.tag ?: "shop_block_$index"
                    Block(block, Modifier.weight(1f).testTag(tag)) { onOpen(index) }
                }
            }
        }
    }
}

@Composable
private fun Block(block: ShopBlock, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(listOf(block.accent.copy(alpha = 0.28f), Color(0xFF151520)))
            )
            .border(2.dp, if (block.selected) block.accent else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 18.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = block.accent.copy(alpha = 0.22f),
            border = BorderStroke(1.5.dp, block.accent)
        ) {
            Box(modifier = Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                val art = block.art
                if (art != null) art() else Text(block.picture, fontSize = 28.sp)
            }
        }
        Text(
            block.title,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 1
        )
        Text(
            block.note ?: block.count?.let { "Total $it" } ?: "...",
            color = Color.White.copy(alpha = 0.6f),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
