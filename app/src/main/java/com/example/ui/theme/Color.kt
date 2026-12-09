package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

// GalaxyOra Premium Cosmic Glass: midnight navy, electric purple, royal blue, soft gold
internal val GalaxyBlue = Color(0xFF278CFF)
internal val OrigMatteBlack = Color(0xFF070B20)
internal val OrigRoyalGold = Color(0xFF813FFF)
internal val OrigChampagneGold = Color(0xFFFFC857)
internal val OrigPureWhite = Color(0xFFF5F5FF)
internal val OrigBlackSurface = Color(0xFF101936)
internal val OrigBlackRaised = Color(0xFF18234A)
internal val OrigDeepGold = Color(0xFF2A1B63)
internal val OrigBorderGold = Color(0xFF5B3FB5)
internal val OrigSoftWhite = Color(0xFFA8AEC5)
internal val OrigChatSentBubble = Color(0xFF4A2B9E)
internal val OrigBlockNavy = Color(0xFF1A2150)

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
