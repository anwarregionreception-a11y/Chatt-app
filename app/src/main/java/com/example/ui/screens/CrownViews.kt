package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.AvatarState
import com.example.data.remote.Live
import com.example.domain.AvatarLooks
import com.example.domain.CrownStyle
import com.example.domain.Crowns
import com.example.ui.components.CrownPicture
import com.example.ui.components.drawCrown

private val CrownGold = Color(0xFFFFD76A)

/** Where the head of a picture is: its size, the head's centre (0 to 1) and its top row. */
internal class HeadSpot(
    val width: Int, val height: Int, val centre: Float, val top: Int = 0,
    /** The face found in the picture: centre x, centre y and width, in pixels (null: not found). */
    val face: FloatArray? = null
)

private val headCache = java.util.concurrent.ConcurrentHashMap<String, HeadSpot>()

/** [headOf] plus the face itself (found with the phone's face finder), so that costumes with a wide aura still show the face. */
internal suspend fun headWithFace(key: String, picture: ImageBitmap): HeadSpot {
    headCache[key]?.let { return it }
    val spot = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val base = headOf(picture)
        HeadSpot(base.width, base.height, base.centre, base.top, runCatching { findFace(picture) }.getOrNull())
    }
    headCache[key] = spot
    return spot
}

private fun findFace(picture: ImageBitmap): FloatArray? {
    val src = picture.asAndroidBitmap()
    val scale = minOf(1f, 480f / maxOf(src.width, src.height))
    val w = ((src.width * scale).toInt() and 1.inv()).coerceAtLeast(2)
    val h = (src.height * scale).toInt().coerceAtLeast(2)
    val flat = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.RGB_565)
    val canvas = android.graphics.Canvas(flat)
    canvas.drawColor(android.graphics.Color.rgb(120, 120, 120))
    canvas.drawBitmap(src, null, android.graphics.Rect(0, 0, w, h), null)
    val found = arrayOfNulls<android.media.FaceDetector.Face>(3)
    val n = android.media.FaceDetector(w, h, 3).findFaces(flat, found)
    val best = (0 until n).mapNotNull { found[it] }.filter { it.confidence() > 0.3f }.maxByOrNull { it.confidence() } ?: return null
    val mid = android.graphics.PointF()
    best.getMidPoint(mid)
    val eyes = best.eyesDistance()
    return floatArrayOf(mid.x / scale, (mid.y + 0.4f * eyes) / scale, eyes * 2.7f / scale)
}

/** The built-in avatars, measured from their pictures. */
internal val builtInHeads = listOf(
    HeadSpot(277, 640, 0.54f),
    HeadSpot(268, 640, 0.49f),
    HeadSpot(200, 640, 0.48f),
    HeadSpot(259, 640, 0.46f),
    HeadSpot(384, 640, 0.39f),
    HeadSpot(309, 640, 0.51f)
)

/** Finds the head of an uploaded avatar: the middle of what is drawn in its topmost rows. */
internal fun headOf(picture: ImageBitmap): HeadSpot {
    val bitmap = picture.asAndroidBitmap()
    val row = IntArray(bitmap.width)
    val rows = (bitmap.height / 12).coerceAtLeast(1)
    var top = -1
    var sum = 0L
    var count = 0L
    var y = 0
    while (y < bitmap.height && (top < 0 || y < top + rows)) {
        bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
        for (x in row.indices) {
            if ((row[x] ushr 24) > 128) {
                if (top < 0) top = y
                sum += x
                count++
            }
        }
        y++
    }
    val centre = if (count > 0) sum.toFloat() / count / bitmap.width else 0.5f
    return HeadSpot(bitmap.width, bitmap.height, centre, top.coerceAtLeast(0))
}

/** An avatar wearing [crown] on its head (null: no crown). The crown may reach above the box. */
@Composable
fun CrownedAvatar(
    look: String,
    uid: String,
    crown: CrownStyle?,
    description: String,
    modifier: Modifier = Modifier
) {
    val costume = StageLook.costumePercent / 100f
    // The costume and its crown scale together, standing on the same feet
    Box(
        modifier = modifier.graphicsLayer {
            scaleX = costume
            scaleY = costume
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
        }
    ) {
        AvatarImage(look, uid, description, Modifier.matchParentSize())
        if (crown != null) CrownOnHead(look, uid, crown, Modifier.matchParentSize())
    }
}

@Composable
private fun CrownOnHead(look: String, uid: String, crown: CrownStyle, modifier: Modifier) {
    val number = AvatarLooks.numberOf(look)
    var uploaded by remember(look) { mutableStateOf<HeadSpot?>(null) }
    if (number == null) {
        val viewModel = LocalAppViewModel.current
        val context = LocalContext.current
        LaunchedEffect(look) {
            uploaded = PictureCache.avatar(context, viewModel.store, look)?.let { headOf(it) }
        }
    }
    // Until an uploaded picture arrives, the built-in one standing in for it is on screen
    val head = uploaded
        ?: builtInHeads[((number ?: AvatarLooks.defaultNumber(uid)) - 1).coerceIn(0, builtInHeads.lastIndex)]
    Canvas(modifier = modifier) {
        // The same fit as AvatarImage: whole picture, standing at the bottom, centred
        val scale = minOf(size.width / head.width, size.height / head.height)
        val drawnW = head.width * scale
        val drawnH = head.height * scale
        val left = (size.width - drawnW) / 2f
        val top = size.height - drawnH + head.top * scale
        val width = minOf(drawnH * 0.17f, size.width * 0.5f) * (StageLook.crownWidthPercent / 100f)
        val heightFactor = (StageLook.crownHeightPercent / StageLook.crownWidthPercent.toFloat())
        val centreX = left + head.centre * drawnW
        val base = top + drawnH * 0.035f
        // Stretch up from the head: the crown's bottom stays on the head
        withTransform({ scale(1f, heightFactor, androidx.compose.ui.geometry.Offset(centreX, base)) }) {
            drawCrown(crown, centreX - width / 2f, base - width * 0.7f, width)
        }
    }
}

/** The Crown section of the Shop. A crown is bought once and kept for life. */
fun LazyListScope.crownSection(
    me: String,
    state: Live<AvatarState>,
    owned: Live<Set<String>>,
    now: Long,
    coins: Long,
    busy: Boolean,
    showMine: Boolean,
    onShowMine: (Boolean) -> Unit,
    onBuy: (CrownStyle) -> Unit,
    onWear: (CrownStyle) -> Unit,
    onTakeOff: () -> Unit
) {
    val avatar = state.data
    val mine = owned.data
    if (avatar == null || mine == null) {
        item {
            val error = state.error ?: owned.error
            if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            else LoadingBar()
        }
        return
    }
    if (avatar.free == 0) {
        item { Text("Choose your free avatar in Costume first, then buy a crown.") }
        return
    }
    val worn = Crowns.of(avatar.crown)
    item {
        SectionCard {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0B0B12)),
                contentAlignment = Alignment.BottomCenter
            ) {
                CrownedAvatar(avatar.look(me, now), me, worn, "My avatar", Modifier.size(100.dp, 145.dp))
            }
            Text(
                worn?.let { "Wearing: ${it.name}" } ?: "No crown on",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                "Your crown shows on your avatar's head in every group you join, until you change it.",
                style = MaterialTheme.typography.bodySmall
            )
            if (worn != null) OutlinedButton(onClick = onTakeOff) { Text("Take off") }
        }
    }
    item {
        Text("Your coins: $coins", style = MaterialTheme.typography.bodySmall)
        BlockTabs(
            listOf(
                BlockTab("All crowns (${Crowns.shop.size})", "\uD83D\uDC51", Color(0xFFFFB300)),
                BlockTab(
                    "My crowns (${Crowns.shop.count { it.id in mine }})", "\uD83C\uDF92",
                    Color(0xFFA24BFF)
                )
            ),
            if (showMine) 1 else 0
        ) { onShowMine(it == 1) }
    }
    val list = if (showMine) Crowns.shop.filter { it.id in mine } else Crowns.shop
    if (list.isEmpty()) item { Text("You have no crowns yet.") }

    items(list.chunked(2), key = { row -> "crown_${row.first().id}" }) { row ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { crown ->
                val have = crown.id in mine
                SectionCard(modifier = Modifier.weight(1f)) {
                    CrownPicture(
                        crown,
                        Modifier
                            .fillMaxWidth()
                            .height(90.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0B0B12))
                    )
                    Text(
                        crown.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (have) "Yours for life" else "${Crowns.PRICE} Coin • Lifetime",
                        style = MaterialTheme.typography.bodySmall,
                        color = CrownGold
                    )
                    val full = Modifier.fillMaxWidth()
                    when {
                        worn?.id == crown.id -> Button(onClick = {}, enabled = false, modifier = full) {
                            Text("Wearing")
                        }
                        have -> Button(onClick = { onWear(crown) }, modifier = full) { Text("Put on") }
                        else -> Button(onClick = { onBuy(crown) }, enabled = !busy, modifier = full) {
                            Text("Buy")
                        }
                    }
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}
