package com.example.ui.theme

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

/** A theme the Owner made: five colours (as #RRGGBB) and a name. All other colours are worked out from them. */
data class AppThemeData(
    val id: String,
    val name: String,
    val background: String,
    val primary: String,
    val secondary: String,
    val accent: String,
    val text: String
) {
    companion object {
        /** The Aurora Galaxy look. */
        val Aurora = AppThemeData("", "Aurora Galaxy", "#090B1F", "#713BFF", "#00E5FF", "#FF4FCB", "#F5F5FF")

        fun parse(hex: String): Color? {
            val clean = hex.trim().removePrefix("#")
            if (clean.length != 6) return null
            val value = clean.toLongOrNull(16) ?: return null
            return Color(0xFF000000L or value)
        }
    }

    fun isValid(): Boolean = listOf(background, primary, secondary, accent, text).all { parse(it) != null }
}

/** The colours the whole app uses. [theme] is null for the original black and gold look. */
object AppPalette {
    var theme by mutableStateOf<AppThemeData?>(null)

    private fun color(hex: (AppThemeData) -> String): Color? = theme?.let { AppThemeData.parse(hex(it)) }

    val background: Color? get() = color { it.background }
    val primary: Color? get() = color { it.primary }
    val secondary: Color? get() = color { it.secondary }
    val accent: Color? get() = color { it.accent }
    val text: Color? get() = color { it.text }

    private fun mix(from: Color, to: Color, amount: Float) = lerp(from, to, amount)

    /** The Material colour scheme of the active theme, or null for the original look. */
    fun scheme(): ColorScheme? {
        val bg = background ?: return null
        val primary = primary ?: return null
        val secondary = secondary ?: return null
        val accent = accent ?: return null
        val text = text ?: return null
        fun on(c: Color) = if (c.luminance() > 0.5f) Color(0xFF0A0A14) else Color.White
        return darkColorScheme(
            primary = primary, onPrimary = on(primary),
            primaryContainer = mix(bg, primary, 0.30f), onPrimaryContainer = text,
            inversePrimary = mix(bg, primary, 0.6f),
            secondary = secondary, onSecondary = on(secondary),
            secondaryContainer = mix(bg, secondary, 0.25f), onSecondaryContainer = text,
            tertiary = accent, onTertiary = on(accent),
            tertiaryContainer = mix(bg, accent, 0.28f), onTertiaryContainer = text,
            background = bg, onBackground = text,
            surface = bg, onSurface = text,
            surfaceVariant = mix(bg, text, 0.10f), onSurfaceVariant = mix(bg, text, 0.78f),
            surfaceTint = primary,
            inverseSurface = text, inverseOnSurface = bg,
            surfaceDim = bg, surfaceBright = mix(bg, text, 0.16f),
            surfaceContainerLowest = bg,
            surfaceContainerLow = mix(bg, text, 0.04f),
            surfaceContainer = mix(bg, text, 0.07f),
            surfaceContainerHigh = mix(bg, text, 0.10f),
            surfaceContainerHighest = mix(bg, primary, 0.18f),
            outline = mix(bg, primary, 0.55f), outlineVariant = mix(bg, primary, 0.28f),
            error = Color(0xFFFF6B8A), onError = Color(0xFF0A0A14),
            errorContainer = Color(0xFF5C1630), onErrorContainer = Color(0xFFFFD9E0),
            scrim = Color.Black
        )
    }
}

/** Follows the theme the Owner switched on (themeState/active) for every user, and keeps the last one on the phone. */
object ThemeController {
    private var started = false
    private const val PREFS = "app_theme"

    fun loadCached(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("colors", null) ?: return
        val parts = saved.split("|")
        if (parts.size == 6) AppPalette.theme = AppThemeData("", parts[0], parts[1], parts[2], parts[3], parts[4], parts[5])
            .takeIf { it.isValid() }
    }

    private fun cache(context: Context, theme: AppThemeData?) {
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (theme == null) editor.remove("colors")
        else editor.putString("colors", listOf(theme.name, theme.background, theme.primary, theme.secondary, theme.accent, theme.text).joinToString("|"))
        editor.apply()
    }

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        val db = FirebaseFirestore.getInstance()
        var inner: ListenerRegistration? = null
        db.collection("themeState").document("active").addSnapshotListener { active, error ->
            if (error != null || active == null) return@addSnapshotListener // offline: keep what is shown
            inner?.remove()
            val id = active.getString("themeId").orEmpty()
            if (id.isBlank()) {
                AppPalette.theme = null
                cache(app, null)
            } else {
                inner = db.collection("themes").document(id).addSnapshotListener { doc, err ->
                    if (err != null || doc == null) return@addSnapshotListener
                    val theme = doc.toTheme()
                    if (theme != null && theme.isValid()) {
                        AppPalette.theme = theme
                        cache(app, theme)
                    } else {
                        AppPalette.theme = null
                        cache(app, null)
                    }
                }
            }
        }
    }
}

fun com.google.firebase.firestore.DocumentSnapshot.toTheme(): AppThemeData? {
    val name = getString("name") ?: return null
    return AppThemeData(
        id, name,
        getString("background").orEmpty(), getString("primary").orEmpty(), getString("secondary").orEmpty(),
        getString("accent").orEmpty(), getString("text").orEmpty()
    )
}
