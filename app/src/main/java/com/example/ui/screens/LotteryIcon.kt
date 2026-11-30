package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The picture of the Lottery: two coin boxes, an arrow over each and a question between. */
@Composable
fun LotteryIcon() {
    Box(modifier = Modifier.size(46.dp), contentAlignment = Alignment.TopCenter) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            listOf(
                0.02f to Color(0xFFFF4F9A),
                0.53f to Color(0xFF22C9A8)
            ).forEach { (left, color) ->
                val box = w * 0.45f
                // Arrow pointing down at the box
                val centre = left * w + box / 2f
                val arrow = Path().apply {
                    moveTo(centre - w * 0.06f, h * 0.10f)
                    lineTo(centre + w * 0.06f, h * 0.10f)
                    lineTo(centre + w * 0.06f, h * 0.26f)
                    lineTo(centre + w * 0.13f, h * 0.26f)
                    lineTo(centre, h * 0.45f)
                    lineTo(centre - w * 0.13f, h * 0.26f)
                    lineTo(centre - w * 0.06f, h * 0.26f)
                    close()
                }
                drawPath(arrow, Color.White.copy(alpha = 0.8f))
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(color, color.copy(alpha = 0.6f))),
                    topLeft = Offset(left * w, h * 0.52f),
                    size = Size(box, h * 0.42f),
                    cornerRadius = CornerRadius(w * 0.09f)
                )
                val coin = Offset(centre, h * 0.73f)
                drawCircle(Color(0xFFB87400), w * 0.14f, coin)
                drawCircle(Color(0xFFFFC94A), w * 0.115f, coin)
                drawCircle(Color(0xFFFFE9A8), w * 0.05f, coin)
            }
        }
        Text("?", color = Color(0xFFFFC94A), fontWeight = FontWeight.Black, fontSize = 17.sp, lineHeight = 19.sp)
    }
}
