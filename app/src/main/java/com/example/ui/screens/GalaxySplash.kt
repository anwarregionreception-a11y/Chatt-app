package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The GalaxyOra start screen. The picture is res/drawable-nodpi/splash_v1.jpg ... splash_v10.jpg: every
 * time the app opens, one of the pictures that exist is chosen at random. All of them must have the same
 * layout as splash_v1 (G logo and crown at the top, planets, castle with its waterfall, the robot,
 * the five promises at the bottom); only the person sitting on the rock changes.
 *
 * The picture is 941 x 1672. Everything below is placed in those picture coordinates.
 * The loading bar is real: it shows the progress (0f..1f) that the caller measures from the start-up.
 */

private const val W = 941f
private const val H = 1672f

/** Pictures whose girl has long hair that can blow in the wind. */
private val windyHair = setOf(1)

private val Gold = Color(0xFFFFC857)
private val Purple = Color(0xFF813FFF)

@Composable
fun GalaxySplash(progress: Float, status: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Which person sits on the rock this time
    val variant = remember {
        val found = (1..10).filter { context.resources.getIdentifier("splash_v$it", "drawable", context.packageName) != 0 }
        found.randomOrNull() ?: 1
    }
    val resId = remember(variant) { context.resources.getIdentifier("splash_v$variant", "drawable", context.packageName) }
    val picture: ImageBitmap = ImageBitmap.imageResource(resId)
    val mask: ImageBitmap = ImageBitmap.imageResource(com.rabbta.chatapp.v1.R.drawable.splash_mask)
    val hair = variant in windyHair

    val infinite = rememberInfiniteTransition(label = "splash")
    val planet = infinite.animateFloat(0f, 360f, infiniteRepeatable(tween(120000, easing = LinearEasing)), label = "planet")
    val flow = infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "flow")
    val crown = infinite.animateFloat(0.08f, 0.62f, infiniteRepeatable(tween(1300), RepeatMode.Reverse), label = "crown")
    val lights = infinite.animateFloat(0.25f, 1f, infiniteRepeatable(tween(1700), RepeatMode.Reverse), label = "lights")
    val blink = infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(3400, easing = LinearEasing)), label = "blink")
    val wind = infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "wind")
    val shine = infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "shine")

    BoxWithConstraints(modifier.fillMaxSize().background(Color(0xFF04051A))) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val s = max(wPx / W, hPx / H)
        val ox = (wPx - W * s) / 2f
        val oy = (hPx - H * s) / 2f

        Canvas(Modifier.fillMaxSize()) {
            val dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt())
            val dstSize = IntSize((W * s).roundToInt(), (H * s).roundToInt())
            fun p(x: Float, y: Float) = Offset(ox + x * s, oy + y * s)

            drawImage(picture, dstOffset = dstOffset, dstSize = dstSize, filterQuality = FilterQuality.High)

            // 1. The big planet turns slowly (the picture of its disc is turned inside the disc, fading at the rim)
            run {
                val c = p(53f, 233f)
                val r = 158f * s
                val bounds = Rect(c.x - r, c.y - r, c.x + r, c.y + r)
                drawIntoCanvas { canvas ->
                    canvas.saveLayer(bounds, Paint())
                    rotate(planet.value, c) {
                        drawImage(picture, dstOffset = dstOffset, dstSize = dstSize, filterQuality = FilterQuality.Medium)
                    }
                    drawRect(
                        Brush.radialGradient(0f to Color.Black, 0.8f to Color.Black, 1f to Color.Transparent, center = c, radius = r),
                        topLeft = bounds.topLeft, size = bounds.size, blendMode = BlendMode.DstIn
                    )
                    canvas.restore()
                }
            }

            // 2. The golden light over the crown gets stronger and weaker
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFFFFC23A).copy(alpha = crown.value), Color.Transparent),
                    center = p(420f, 105f), radius = 120f * s
                ),
                radius = 120f * s, center = p(420f, 105f), blendMode = BlendMode.Plus
            )

            // 3. GalaxyOra shines: a bright band sweeps over the letters (through the letters' own shape)
            run {
                val u = shine.value
                if (u < 0.55f) {
                    val x0 = 140f
                    val y0 = 315f
                    val bounds = Rect(p(x0, y0), Size(660f * s, 185f * s))
                    val bx = bounds.left + (u / 0.55f) * (bounds.width + 240f * s) - 120f * s
                    drawIntoCanvas { canvas ->
                        canvas.saveLayer(bounds, Paint())
                        drawImage(
                            mask, dstOffset = IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()),
                            dstSize = IntSize(bounds.width.roundToInt(), bounds.height.roundToInt()),
                            colorFilter = ColorFilter.tint(Color.White, BlendMode.SrcIn)
                        )
                        drawRect(
                            Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.85f), Color.Transparent),
                                start = Offset(bx - 70f * s, bounds.top), end = Offset(bx + 70f * s, bounds.top + 60f * s)
                            ),
                            topLeft = bounds.topLeft, size = bounds.size, blendMode = BlendMode.DstIn
                        )
                        canvas.restore()
                    }
                }
            }

            // 4. The castle's lights breathe
            for ((x, y) in listOf(700f to 640f, 748f to 590f, 790f to 560f, 835f to 575f, 868f to 520f, 905f to 640f)) {
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFFFFB347).copy(alpha = 0.35f * lights.value), Color.Transparent), center = p(x, y), radius = 34f * s),
                    radius = 34f * s, center = p(x, y), blendMode = BlendMode.Plus
                )
            }

            // 5. Water falls slowly down the castle's cliffs
            for (r in listOf(Rect(668f, 752f, 712f, 860f), Rect(792f, 760f, 834f, 1020f), Rect(836f, 760f, 872f, 1010f))) {
                clipRect(ox + r.left * s, oy + r.top * s, ox + r.right * s, oy + r.bottom * s) {
                    val streaks = 5
                    for (i in 0 until streaks) {
                        val phase = (flow.value + i / streaks.toFloat()) % 1f
                        val len = 46f
                        val y = r.top - len + phase * (r.height + len)
                        val x = r.left + (i + 0.5f) / streaks * r.width + sin(i * 2.3f) * 2f
                        val a = 0.45f * sin(phase * PI.toFloat())
                        drawLine(
                            Brush.verticalGradient(listOf(Color.Transparent, Color(0xFFDDEEFF).copy(alpha = a), Color.Transparent), p(x, y).y, p(x, y + len).y),
                            p(x, y), p(x, y + len), strokeWidth = 3f * s
                        )
                    }
                }
            }

            // 6. The robot blinks: its smiling eyes flatten for a moment
            run {
                val b = blink.value
                if (b in 0.90f..0.97f) {
                    val dark = Color(0xFF02020F)
                    val lineColor = Color(0xFF39D5FF)
                    drawRoundRect(dark, p(596f, 912f), Size(58f * s, 34f * s), CornerRadius(10f * s))
                    drawRoundRect(dark, p(672f, 906f), Size(38f * s, 34f * s), CornerRadius(10f * s))
                    drawLine(lineColor, p(606f, 937f), p(644f, 937f), 4f * s)
                    drawLine(lineColor, p(678f, 933f), p(704f, 933f), 4f * s)
                }
            }

            // 7. The girl's hair moves in the wind: thin strips of the picture are shifted a little
            if (hair) {
                val t = wind.value * 2f * PI.toFloat()
                val strip = 6
                var y = 800
                while (y < 1170) {
                    val rise = ((y - 800) / 150f).coerceIn(0f, 1f)
                    val fall = (1f - (y - 1100) / 70f).coerceIn(0f, 1f)
                    val amp = 4.5f * rise * fall
                    for ((x0, x1, k) in listOf(Triple(40, 140, 1f), Triple(140, 230, 0.5f))) {
                        val shift = amp * k * sin(t + y * 0.021f + x0 * 0.01f)
                        drawImage(
                            picture,
                            srcOffset = IntOffset(x0, y), srcSize = IntSize(x1 - x0, strip),
                            dstOffset = IntOffset((ox + (x0 + shift) * s).roundToInt(), (oy + y * s).roundToInt()),
                            dstSize = IntSize(((x1 - x0) * s).roundToInt(), (strip * s).roundToInt() + 1),
                            filterQuality = FilterQuality.Medium
                        )
                    }
                    y += strip
                }
            }

            // The loading panel covers the drawn bar and its text, and shows the real progress
            drawRoundRect(Color(0xF2090D28), p(135f, 1332f), Size(690f * s, 158f * s), CornerRadius(30f * s))
            drawRoundRect(Purple.copy(alpha = 0.7f), p(135f, 1332f), Size(690f * s, 158f * s), CornerRadius(30f * s), style = Stroke(2f * s))
            val barLeft = 175f
            val barWidth = 590f
            val barTop = 1404f
            val barH = 26f
            drawRoundRect(Color(0x33FFFFFF), p(barLeft, barTop), Size(barWidth * s, barH * s), CornerRadius(barH * s / 2f))
            val fill = (progress.coerceIn(0f, 1f) * barWidth).coerceAtLeast(barH)
            drawRoundRect(
                Brush.horizontalGradient(
                    listOf(Purple, Color(0xFFB86BFF), Gold),
                    startX = p(barLeft, 0f).x, endX = p(barLeft + barWidth, 0f).x
                ),
                p(barLeft, barTop), Size(fill * s, barH * s), CornerRadius(barH * s / 2f)
            )
            // a little star at the tip of the bar
            val tip = p(barLeft + fill - 6f, barTop + barH / 2f)
            val star = Path()
            for (i in 0 until 10) {
                val rr = (if (i % 2 == 0) 17f else 7f) * s
                val ang = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
                val px = tip.x + kotlin.math.cos(ang) * rr
                val py = tip.y + kotlin.math.sin(ang) * rr
                if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
            }
            star.close()
            drawPath(star, Gold)
        }

        // The words of the loading panel
        val textWidth = with(density) { (690f * s).toDp() }
        Text(
            "$status 🚀",
            color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
            modifier = Modifier.width(textWidth).offset { IntOffset((ox + 135f * s).roundToInt(), (oy + 1346f * s).roundToInt()) }
        )
        Text(
            "${(progress.coerceIn(0f, 1f) * 100).toInt()}%",
            color = Color(0xFFFFF1C2), fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
            modifier = Modifier.width(textWidth).offset { IntOffset((ox + 135f * s).roundToInt(), (oy + 1446f * s).roundToInt()) }
        )
    }
}
