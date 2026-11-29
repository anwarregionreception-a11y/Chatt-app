@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.AvatarState
import com.example.data.remote.DAY_MS
import kotlinx.coroutines.delay

private val AvatarGold = Color(0xFFFFD76A)

/**
 * The first avatar is free for life and can be chosen only once. Any other avatar or costume is
 * bought in the Shop for a few days; when it ends the free avatar is back.
 */
@Composable
fun AvatarScreen(onBack: () -> Unit, onOpenShop: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val me = myUid.orEmpty()
    val live = rememberLive(me) { viewModel.wardrobe.observeAvatar(me) }
    val state = live.data ?: AvatarState()
    var pending by remember { mutableStateOf<Int?>(null) }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }
    val wearing = state.costumeKey.isNotBlank() && state.costumeUntil > now

    ListPage(title = "Avatar", onBack = onBack) {
        if (live.error != null) item { Text(live.error, color = MaterialTheme.colorScheme.error) }
        if (live.data == null && live.error == null) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }
        if (live.data != null && state.base == 0) {
            item {
                Text("Apna pehla avatar chunein. Yeh free hai aur hamesha aap ka rahega, lekin sirf ek hi dafa chun sakte hain.")
            }
            item { Text("Ladke", style = MaterialTheme.typography.titleSmall) }
            item { ChoiceRow(listOf(1, 2, 3)) { pending = it } }
            item { Text("Ladkiyan", style = MaterialTheme.typography.titleSmall) }
            item { ChoiceRow(listOf(4, 5, 6)) { pending = it } }
        } else if (live.data != null) {
            item {
                SectionCard {
                    Text("Aap ka free avatar", style = MaterialTheme.typography.titleSmall)
                    AvatarPicture("b${state.base}", Modifier.fillMaxWidth().height(220.dp))
                    Text("Yeh hamesha aap ke paas rahega.", style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                SectionCard {
                    Text("Abhi stage par", style = MaterialTheme.typography.titleSmall)
                    if (wearing) {
                        AvatarPicture(state.costumeKey, Modifier.fillMaxWidth().height(220.dp))
                        val left = ((state.costumeUntil - now + DAY_MS - 1L) / DAY_MS).coerceAtLeast(0L)
                        Text("Costume lagi hui hai • $left din baqi")
                        OutlinedButton(onClick = {
                            viewModel.runAction("Free avatar wapas aa gaya") {
                                viewModel.wardrobe.backToFreeAvatar(me)
                            }
                        }) { Text("Free avatar par wapas") }
                    } else {
                        Text("Free avatar")
                    }
                }
            }
            item {
                Button(onClick = onOpenShop, modifier = Modifier.fillMaxWidth()) {
                    Text("Shop mein Costume dekhein")
                }
            }
        }
    }

    pending?.let { number ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Yeh avatar pakka karein?") },
            text = { Text("Free avatar sirf ek dafa milta hai. Baad mein badalne ke liye costume khareedna parega.") },
            confirmButton = {
                Button(onClick = {
                    pending = null
                    viewModel.runAction("Avatar chun liya") { viewModel.wardrobe.chooseFreeAvatar(me, number) }
                }) { Text("Haan, pakka") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ChoiceRow(numbers: List<Int>, onPick: (Int) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        numbers.forEach { number ->
            Card(
                modifier = Modifier.weight(1f).clickable { onPick(number) },
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, AvatarGold)
            ) {
                Column(
                    modifier = Modifier.padding(8.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AvatarPicture("b$number", Modifier.fillMaxWidth().height(190.dp))
                }
            }
        }
    }
}
