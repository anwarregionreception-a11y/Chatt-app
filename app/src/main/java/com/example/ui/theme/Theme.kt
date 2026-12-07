package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// The app always uses the black and gold look, whatever the phone's theme is.
private val BlackGoldColorScheme = darkColorScheme(
    primary = OrigRoyalGold,
    onPrimary = OrigMatteBlack,
    primaryContainer = OrigDeepGold,
    onPrimaryContainer = OrigChampagneGold,
    inversePrimary = OrigBorderGold,
    secondary = OrigChampagneGold,
    onSecondary = OrigMatteBlack,
    secondaryContainer = OrigDeepGold,
    onSecondaryContainer = OrigChampagneGold,
    tertiary = OrigChampagneGold,
    onTertiary = OrigMatteBlack,
    tertiaryContainer = OrigDeepGold,
    onTertiaryContainer = OrigChampagneGold,
    background = OrigMatteBlack,
    onBackground = OrigPureWhite,
    surface = OrigMatteBlack,
    onSurface = OrigPureWhite,
    surfaceVariant = OrigBlackRaised,
    onSurfaceVariant = OrigSoftWhite,
    surfaceTint = OrigRoyalGold,
    inverseSurface = OrigPureWhite,
    inverseOnSurface = OrigMatteBlack,
    surfaceDim = OrigMatteBlack,
    surfaceBright = Color(0xFF2A2A2A),
    surfaceContainerLowest = OrigMatteBlack,
    surfaceContainerLow = Color(0xFF0F0F0F),
    surfaceContainer = OrigBlackSurface,
    surfaceContainerHigh = Color(0xFF171717),
    surfaceContainerHighest = OrigBlockNavy,
    outline = OrigBorderGold,
    outlineVariant = OrigDeepGold,
    error = Color(0xFFF87171),
    onError = OrigMatteBlack,
    errorContainer = Color(0xFF5C1616),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color(0xFF000000)
)

val RaabtaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun RaabtaTheme(content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // The theme the Owner switched on for everybody (the last one is kept on the phone)
    remember { ThemeController.loadCached(context); 0 }
    LaunchedEffect(Unit) { ThemeController.start(context) }
    MaterialTheme(
        colorScheme = AppPalette.scheme() ?: BlackGoldColorScheme,
        typography = AppTypography,
        shapes = RaabtaShapes,
        content = content
    )
}
