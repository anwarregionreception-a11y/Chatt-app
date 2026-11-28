@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Pick one of the six free avatars: 1 to 3 boys, 4 to 6 girls. It shows on every group stage. */
@Composable
fun AvatarScreen(onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val myUid by viewModel.currentUserId.collectAsStateWithLifecycle()
    val me = myUid.orEmpty()
    var selected by remember(me) { mutableIntStateOf(viewModel.store.cachedAvatar(me)) }
    LaunchedEffect(me) { if (me.isNotEmpty()) selected = viewModel.store.loadAvatar(me) }

    ListPage(title = "Avatar", onBack = onBack) {
        item { Text("Apna avatar chunein. Group ke stage par aap isi shakal mein nazar aayenge.") }
        item { Text("Ladke", style = MaterialTheme.typography.titleSmall) }
        item { AvatarRow(listOf(1, 2, 3), selected) { pick(viewModel, me, it) { selected = it } } }
        item { Text("Ladkiyan", style = MaterialTheme.typography.titleSmall) }
        item { AvatarRow(listOf(4, 5, 6), selected) { pick(viewModel, me, it) { selected = it } } }
    }
}

private fun pick(viewModel: com.example.ui.RaabtaViewModel, me: String, number: Int, onDone: (Int) -> Unit) {
    if (me.isEmpty()) return
    viewModel.runAction("Avatar badal gaya") { uid ->
        viewModel.store.setAvatar(uid, number).onSuccess { onDone(number) }
    }
}

@Composable
private fun AvatarRow(numbers: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        numbers.forEach { number ->
            Card(
                modifier = Modifier.weight(1f).clickable { onPick(number) },
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    if (selected == number) 3.dp else 1.dp,
                    if (selected == number) Color(0xFFFFD76A) else MaterialTheme.colorScheme.outline
                )
            ) {
                Column(
                    modifier = Modifier.padding(8.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(id = AvatarRes.of(number)),
                        contentDescription = "Avatar $number",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(190.dp)
                    )
                    if (selected == number) Text("Chuna hua", color = Color(0xFFFFD76A))
                }
            }
        }
    }
}
