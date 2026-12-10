package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.CloudProfileMediaService
import com.example.data.remote.ProfilePics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Makes a normal-size picture for Info: at most 640 px on the long side, JPEG, under 200 KB. */
object ProfilePictureProcessor {
    fun process(context: Context, uri: Uri): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1280) sample *= 2
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Could not read the picture")
        val scale = 640f / maxOf(decoded.width, decoded.height)
        val bitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true)
        } else decoded
        var quality = 80
        while (true) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= 190_000 || quality <= 35) return out.toByteArray()
            quality -= 10
        }
    }
}

/** The blue tick next to a name or a picture. */
@Composable
fun VerifiedBadge(size: Dp = 18.dp) {
    Box(
        modifier = Modifier.size(size).background(Color(0xFF1DA1F2), CircleShape),
        contentAlignment = Alignment.Center
    ) { Text("✔", color = Color.White, fontSize = (size.value * 0.62f).sp, fontWeight = FontWeight.Bold) }
}

/** Whether this person has the Verified badge. */
@Composable
fun rememberVerified(uid: String): Boolean {
    val viewModel = LocalAppViewModel.current
    val live = rememberLive(uid) { viewModel.media.observeVerified(uid) }
    // The Owner always has the badge
    return uid == com.example.data.local.AppConstants.OWNER_UID || live.data == true
}

/** The profile picture of a person (null until they have one), with the Verified badge. */
@Composable
fun ProfilePicture(uid: String, size: Dp, modifier: Modifier = Modifier, fallback: @Composable () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val live = rememberLive(uid) { viewModel.media.observePics(uid) }
    val verified = rememberVerified(uid)
    val bytes = live.data?.profile
    val bitmap = remember(bytes) { bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    Box(modifier = modifier.size(size)) {
        if (bitmap != null) {
            Image(
                bitmap.asImageBitmap(), null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().clip(CircleShape)
            )
        } else fallback()
        if (verified) {
            Box(Modifier.align(Alignment.BottomEnd)) { VerifiedBadge(size * 0.34f) }
        }
    }
}

/** My Info pictures: five places; tap one to add, make it the profile picture or delete it. */
@Composable
fun MyPicturesSection(uid: String) {
    val viewModel = LocalAppViewModel.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val live = rememberLive(uid) { viewModel.media.observePics(uid) }
    val pics: ProfilePics? = live.data
    var slot by remember { mutableIntStateOf(-1) }
    var menu by remember { mutableIntStateOf(-1) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val target = slot
        if (uri != null && target >= 0) {
            val makeProfile = pics?.pics?.all { it == null } != false
            scope.launch {
                val bytes = runCatching { withContext(Dispatchers.Default) { ProfilePictureProcessor.process(context, uri) } }
                bytes.onFailure { viewModel.showMessage(it.message ?: "Could not process the picture") }
                bytes.onSuccess {
                    viewModel.runAction("Picture saved") { me -> viewModel.media.savePic(me, target, it, makeProfile) }
                }
            }
        }
    }
    SectionCard {
        Text("My pictures (up to 5)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Tap a picture to make it your profile picture. The Verified badge is given by the Owner.",
            style = MaterialTheme.typography.bodySmall
        )
        Text("Who can see my pictures", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("me" to "Only me", "friends" to "Friends only", "public" to "Public").forEach { (key, label) ->
                FilterChip(
                    selected = (pics?.privacy ?: "public") == key,
                    onClick = {
                        viewModel.runAction("Saved: $label") { me -> viewModel.media.setPrivacy(me, key) }
                    },
                    label = { Text(label) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            for (index in 0 until CloudProfileMediaService.SLOTS) {
                val bytes = pics?.pics?.getOrNull(index)
                val bitmap = remember(bytes) { bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
                val isProfile = bitmap != null && pics?.profile?.contentEquals(bytes) == true
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .border(
                            if (isProfile) 3.dp else 1.dp,
                            if (isProfile) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            slot = index
                            if (bitmap == null) {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            } else menu = index
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (bitmap != null) {
                        Image(bitmap.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else Text("+", fontSize = 28.sp)
                }
            }
        }
    }
    if (menu >= 0) {
        val chosen = menu
        AlertDialog(
            onDismissRequest = { menu = -1 },
            title = { Text("Picture ${chosen + 1}") },
            text = { Text("Use it as your profile picture, replace it or delete it.") },
            confirmButton = {
                Button(onClick = {
                    menu = -1
                    viewModel.runAction("Profile picture changed") { me -> viewModel.media.setProfile(me, chosen) }
                }) { Text("Make profile picture") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        menu = -1
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text("Replace") }
                    TextButton(onClick = {
                        menu = -1
                        viewModel.runAction("Picture deleted") { me -> viewModel.media.removePic(me, chosen) }
                    }) { Text("Delete") }
                }
            }
        )
    }
}

/** Owner panel: applications for the Verified badge. Give or remove the badge by User ID too. */
@Composable
fun VerificationAdmin() {
    val viewModel = LocalAppViewModel.current
    val requests = rememberLive("verify") { viewModel.media.observeRequests() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Verification", style = MaterialTheme.typography.titleLarge)
        Text(
            "Read the application, take a live video call on WhatsApp if you like, then give the badge. " +
                "You can also open any profile and use its Verified switch.",
            style = MaterialTheme.typography.bodySmall
        )
        requests.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (requests.data?.isEmpty() == true) Text("No applications")
        requests.data.orEmpty().forEach { request ->
            SectionCard(accent = Color(0xFF1DA1F2)) {
                Text("Verification", style = MaterialTheme.typography.labelLarge)
                Text("${request.name} (${request.userId})", style = MaterialTheme.typography.titleMedium)
                Text(request.note)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        viewModel.runAction("${request.name} is verified") { viewModel.media.setVerified(request.uid, true) }
                    }) { Text("Give badge") }
                    OutlinedButton(onClick = {
                        viewModel.runAction("Application removed") { viewModel.media.dismissRequest(request.uid) }
                    }) { Text("Reject") }
                }
            }
        }
    }
}


/** The pictures of another person, as far as their privacy setting lets this person see them. */
@Composable
fun PicturesRow(uid: String) {
    val viewModel = LocalAppViewModel.current
    val live = rememberLive(uid) { viewModel.media.observePics(uid) }
    val pics = live.data?.pics.orEmpty().filterNotNull()
    var big by remember { mutableStateOf<ByteArray?>(null) }
    if (pics.isEmpty()) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    ) {
        pics.forEach { bytes ->
            val bitmap = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) } ?: return@forEach
            Image(
                bitmap.asImageBitmap(), null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).clickable { big = bytes }
            )
        }
    }
    big?.let { bytes ->
        val bitmap = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
        AlertDialog(
            onDismissRequest = { big = null },
            confirmButton = { TextButton(onClick = { big = null }) { Text("Close") } },
            text = {
                if (bitmap != null) Image(bitmap.asImageBitmap(), null, modifier = Modifier.fillMaxWidth())
            }
        )
    }
}

/** A small round picture with the person's ring: their own ring style, the VIP gold ring, or gold. */
@Composable
fun RingedPicture(uid: String, name: String, size: Dp, authority: Long = 0L) {
    val isVip = rememberIsVip(uid)
    val ring = com.example.data.remote.RingDirectory.rings.collectAsStateWithLifecycle().value[uid]
    val color = when {
        ring != null -> RingStyles.of(ring)?.main ?: VipGold
        else -> VipGold
    }
    Box(
        Modifier.size(size).clip(CircleShape)
            .border(2.5.dp, color, CircleShape)
            .animatedRing(ring)
            .vipShine(isVip && ring == null)
            .padding(3.dp)
    ) {
        ProfilePicture(uid, size - 6.dp) {
            com.example.ui.components.UserAvatar(name, null, size = size - 6.dp, authorityCoins = authority)
        }
    }
}
