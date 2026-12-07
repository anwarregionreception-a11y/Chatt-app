package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppThemeData

/**
 * Owner panel: make themes (five colours and a name), see them, and switch one on for every user.
 * The whole app (backgrounds, cards, buttons, text, bars) follows the theme that is on.
 */
@Composable
fun ThemesAdmin() {
    val viewModel = LocalAppViewModel.current
    val themes = rememberLive("themesAdmin") { viewModel.themes.observeThemes() }
    val active = rememberLive("themeActive") { viewModel.themes.observeActive() }.data.orEmpty()
    var editingId by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var background by remember { mutableStateOf("#090B1F") }
    var primary by remember { mutableStateOf("#713BFF") }
    var secondary by remember { mutableStateOf("#00E5FF") }
    var accent by remember { mutableStateOf("#FF4FCB") }
    var text by remember { mutableStateOf("#F5F5FF") }

    fun fill(theme: AppThemeData, id: String?) {
        editingId = id; editing = true
        name = theme.name; background = theme.background; primary = theme.primary
        secondary = theme.secondary; accent = theme.accent; text = theme.text
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Themes", style = MaterialTheme.typography.titleLarge)
        Text(
            "Turn a theme on and every user gets it in the whole app within seconds. " +
                if (active.isBlank()) "Now: the original Black & Gold look." else "A theme is on now.",
            style = MaterialTheme.typography.bodySmall
        )
        if (active.isNotBlank()) {
            OutlinedButton(
                onClick = { viewModel.runAction("Original look is back") { viewModel.themes.activate("") } },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Back to the original Black & Gold look") }
        }
        Button(onClick = { fill(AppThemeData.Aurora, null) }, modifier = Modifier.fillMaxWidth()) {
            Text("+ New theme (starts as Aurora Galaxy)")
        }

        if (editing) {
            SectionCard {
                Text(if (editingId == null) "New theme" else "Edit theme", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(name, { name = it.take(30) }, label = { Text("Theme name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ColorField("Background", background) { background = it }
                ColorField("Primary (buttons, highlights)", primary) { primary = it }
                ColorField("Secondary", secondary) { secondary = it }
                ColorField("Accent", accent) { accent = it }
                ColorField("Text", text) { text = it }
                ThemePreview(AppThemeData("", name, background, primary, secondary, accent, text))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val theme = AppThemeData("", name, background, primary, secondary, accent, text)
                        val id = editingId
                        viewModel.runAction("Theme saved") { viewModel.themes.save(id, theme).onSuccess { editing = false } }
                    }) { Text("Save") }
                    OutlinedButton(onClick = { editing = false }) { Text("Cancel") }
                }
            }
        }

        liveStatusColumn(themes.error)
        themes.data.orEmpty().forEach { theme ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(theme.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (theme.id == active) Text("ON", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                }
                ThemePreview(theme)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (theme.id != active) {
                        Button(onClick = {
                            viewModel.runAction("${theme.name} is on for everybody") { viewModel.themes.activate(theme.id) }
                        }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Turn on") }
                    }
                    OutlinedButton(onClick = { fill(theme, theme.id) }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Edit") }
                    OutlinedButton(onClick = {
                        viewModel.runAction("Theme removed") { viewModel.themes.delete(theme.id) }
                    }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Delete") }
                }
            }
        }
        if (themes.data?.isEmpty() == true) Text("No themes yet. Press + New theme.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun liveStatusColumn(error: String?) {
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}

@Composable
private fun ColorField(label: String, value: String, onChange: (String) -> Unit) {
    val parsed = AppThemeData.parse(value)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(("#" + it.removePrefix("#").filter { c -> c.isLetterOrDigit() }.take(6)).uppercase()) },
            label = { Text(label) },
            isError = parsed == null,
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(parsed ?: Color.Transparent)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        )
    }
}

/** A small picture of how the theme looks. */
@Composable
private fun ThemePreview(theme: AppThemeData) {
    val bg = AppThemeData.parse(theme.background) ?: return
    val primary = AppThemeData.parse(theme.primary) ?: return
    val secondary = AppThemeData.parse(theme.secondary) ?: return
    val accent = AppThemeData.parse(theme.accent) ?: return
    val text = AppThemeData.parse(theme.text) ?: return
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(theme.name.ifBlank { "Theme" }, color = text, style = MaterialTheme.typography.titleSmall)
            Text("Chat message", color = text.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
        }
        listOf(primary, secondary, accent).forEach {
            Box(Modifier.size(28.dp).clip(CircleShape).background(it))
        }
    }
}
