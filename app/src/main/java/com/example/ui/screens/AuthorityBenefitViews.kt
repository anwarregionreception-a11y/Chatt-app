package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.domain.AuthorityBenefits
import com.example.ui.components.LevelPill

/** The benefits of a level, one line each. */
@Composable
fun BenefitList(level: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AuthorityBenefits.of(level).forEach { benefit ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("•", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                Text(benefit, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Opened from a user's profile: what their authority level gives. */
@Composable
fun BenefitsDialog(level: Int, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Authority Level $level benefits") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (level > 0) LevelPill(level)
                BenefitList(level)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
