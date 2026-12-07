package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

// The original black and gold look
internal val OrigMatteBlack = Color(0xFF080808)
internal val OrigRoyalGold = Color(0xFFD4AF37)
internal val OrigChampagneGold = Color(0xFFFFD76A)
internal val OrigPureWhite = Color(0xFFFFFFFF)
internal val OrigBlackSurface = Color(0xFF121212)
internal val OrigBlackRaised = Color(0xFF1C1C1C)
internal val OrigDeepGold = Color(0xFF3A2F0E)
internal val OrigBorderGold = Color(0xFF7A6522)
internal val OrigSoftWhite = Color(0xFFCFC8B4)
internal val OrigChatSentBubble = Color(0xFF46390F)
internal val OrigBlockNavy = Color(0xFF1B1B2B)

// These follow the theme the Owner switched on: when none is on, they are the colours above
val MatteBlack: Color get() = AppPalette.background ?: OrigMatteBlack
val RoyalGold: Color get() = AppPalette.primary ?: OrigRoyalGold
val ChampagneGold: Color get() = AppPalette.secondary ?: OrigChampagneGold
val PureWhite: Color get() = AppPalette.text ?: OrigPureWhite

// Darker shades of the same palette, for cards, bubbles and borders
val BlackSurface: Color get() = AppPalette.background?.let { lerp(it, AppPalette.text ?: it, 0.07f) } ?: OrigBlackSurface
val BlackRaised: Color get() = AppPalette.background?.let { lerp(it, AppPalette.text ?: it, 0.11f) } ?: OrigBlackRaised
val DeepGold: Color get() = AppPalette.background?.let { lerp(it, AppPalette.primary ?: it, 0.30f) } ?: OrigDeepGold
val BorderGold: Color get() = AppPalette.background?.let { lerp(it, AppPalette.primary ?: it, 0.55f) } ?: OrigBorderGold
val SoftWhite: Color get() = AppPalette.background?.let { lerp(it, AppPalette.text ?: it, 0.80f) } ?: OrigSoftWhite
val ChatSentBubble: Color get() = AppPalette.background?.let { lerp(it, AppPalette.primary ?: it, 0.45f) } ?: OrigChatSentBubble
val BlockNavy: Color get() = AppPalette.background?.let { lerp(it, AppPalette.primary ?: it, 0.18f) } ?: OrigBlockNavy
