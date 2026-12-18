package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment

private val questions = listOf(
    "What is the Millionaire app?" to
        "A community chat app where you make friends and chat. It also has groups, coins and authority levels.",
    "How do I create an account?" to
        "Tap Create Account and enter your name, a User ID of your choice and a password. Email is optional. The password needs at least 8 characters, 1 capital and 1 number.",
    "What is a User ID?" to
        "The identity you choose. Everyone can see it, people can search you with it and you can log in with it. Once created it cannot be changed.",
    "What if I forget my password?" to
        "With an email account, Forgot Password sends a reset link. Accounts without an email cannot reset the password.",
    "Who can see my information?" to
        "My Profile has switches to show or hide your mobile, email and coins. Name, User ID, country, authority and registration date are visible to everyone.",
    "How do I use more than one ID?" to
        "Menu → ID Switch → Add another ID. Then tap any saved ID.",
    "How do I create a group?" to
        "Tap New Group on the Group page. It costs 5 coins (10 with an emoji in the name; names are max 15 characters, no spaces, and must be unique). Anyone can join a public group; a private group approves requests (Authority Level 14 and above can enter directly).",
    "How does the Spin game work?" to
        "One spin every 24 hours. Prizes: 1 coin, 3 coins, 1 outline star, 3 outline stars, a free Crazy Knife token or try again later. One outline star adds 1 authority.",
    "How does Crazy Knife work?" to
        "Each game uses one token (0.50 coin, or free from the spin) and starts at level 1. Every passed level raises the amount you can collect. Collecting ends the game. If your knife hits another knife before you collect, the game and its coins are lost.",
    "Who are the Moderator, Cop and Mentor?" to
        "The app's staff, appointed only by the Owner. Menu → Support shows their duties, contacts and how to apply.",
    "How do I get notifications?" to
        "Allow notifications on your phone. The Owner's messages are also in (System) Official on the Chat page.",
    "How do I make a friend?" to
        "Tap the add button on the Chat page, search by full email or name and tap Add. You can chat after the other user accepts.",
    "Can I send links?" to
        "No. Website and app links are not allowed in chat.",
    "What is flooding?" to
        "Sending 4 or more messages within 2 seconds. The first time you get a warning; doing it again blocks your messages for 90 seconds.",
    "Where is my chat saved?" to
        "A message stays on the server until delivered, then it is saved on your phone. Old chats do not come back if you clear the app data or change phones.",
    "How is online status shown?" to
        "While open, the app saves your last-used time now and then. The app Owner can see this and the device ID.",
    "What are Coins and Authority?" to
        "Coins are the in-app currency. Your authority coins set your level (1 to 16). You get coins from Top-up, the spin or one ad per hour."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FaqScreen(onBack: () -> Unit) {
    var openQuestion by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("FAQ - Questions and Answers") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(questions, key = { it.first }) { (question, answer) ->
                val open = openQuestion == question
                val accent = accentFor(question)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glow(accent, if (open) 0.35f else 0.18f)
                        .clickable { openQuestion = if (open) null else question }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BlockBadge(if (open) "\uD83D\uDCA1" else "\u2753", accent, 40.dp)
                        Text(question, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    }
                    if (open) Text(answer, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
