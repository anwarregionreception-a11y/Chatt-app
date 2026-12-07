package com.example.data.remote

import com.example.ui.theme.AppThemeData
import com.example.ui.theme.toTheme
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** Themes the Owner made (themes/{id}) and which one is on for every user (themeState/active). */
class CloudThemeService(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private val themes = db.collection("themes")
    private val active = db.collection("themeState").document("active")

    fun observeThemes(): Flow<Live<List<AppThemeData>>> =
        themes.live { s -> s.documents.mapNotNull { it.toTheme() }.sortedBy { it.name.lowercase() } }

    fun observeActive(): Flow<Live<String>> = active.live { it.getString("themeId").orEmpty() }

    suspend fun save(id: String?, theme: AppThemeData): Result<Unit> = cloudCall {
        require(theme.name.isNotBlank()) { "Enter the theme name" }
        require(theme.isValid()) { "Every colour must look like #RRGGBB" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            val ref = if (id == null) themes.document() else themes.document(id)
            ref.set(
                mapOf(
                    "name" to theme.name.trim().take(30),
                    "background" to theme.background.trim().uppercase(), "primary" to theme.primary.trim().uppercase(),
                    "secondary" to theme.secondary.trim().uppercase(), "accent" to theme.accent.trim().uppercase(),
                    "text" to theme.text.trim().uppercase()
                )
            ).await()
            Unit
        }
    }

    /** Turns a theme on for every user. A blank id goes back to the original black and gold look. */
    suspend fun activate(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) { active.set(mapOf("themeId" to id)).await(); Unit }
    }

    suspend fun delete(id: String): Result<Unit> = cloudCall {
        withTimeout(CLOUD_TIMEOUT_MS) {
            if (active.get().await().getString("themeId") == id) active.set(mapOf("themeId" to "")).await()
            themes.document(id).delete().await()
            Unit
        }
    }
}
