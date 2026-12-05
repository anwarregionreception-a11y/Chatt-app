package com.example.data.remote

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** The Games the Owner can switch off: key and title. */
object GameSwitch {
    val GAMES = listOf(
        "spin" to "Spin Game", "knife" to "Crazy Knife", "lottery" to "Lottery",
        "vaults" to "Aqua Vault", "cannon" to "Cannon", "shop" to "Game Shop"
    )
}

/** What the Owner controls from the panel without a new APK. */
data class AppConfig(
    val maintenance: Boolean = false,
    val maintenanceText: String = "",
    val minBuild: Long = 0L,
    val updateText: String = "",
    val updateUrl: String = "",
    val banner: String = "",
    val closedGames: Set<String> = emptySet(),
    val gameNotice: String = "",
    val cannonWelcome: String = "",
    val newcomerSeconds: Long = 30L
)

class CloudAppConfigService {
    private val doc = FirebaseFirestore.getInstance().collection("appConfig").document("main")

    fun observe(): Flow<Live<AppConfig>> = doc.live { d ->
        AppConfig(
            maintenance = d.getBoolean("maintenance") == true,
            maintenanceText = d.getString("maintenanceText").orEmpty(),
            minBuild = d.getLong("minBuild") ?: 0L,
            updateText = d.getString("updateText").orEmpty(),
            updateUrl = d.getString("updateUrl").orEmpty(),
            banner = d.getString("banner").orEmpty(),
            closedGames = (d.get("closedGames") as? List<*>).orEmpty().filterIsInstance<String>().toSet(),
            gameNotice = d.getString("gameNotice").orEmpty(),
            cannonWelcome = d.getString("cannonWelcome").orEmpty(),
            newcomerSeconds = d.getLong("newcomerSeconds") ?: 30L
        )
    }

    suspend fun save(config: AppConfig): Result<Unit> = cloudCall {
        require(config.newcomerSeconds in 0L..600L) { "Waiting time: 0 to 600 seconds" }
        withTimeout(CLOUD_TIMEOUT_MS) {
            doc.set(
                mapOf(
                    "maintenance" to config.maintenance,
                    "maintenanceText" to config.maintenanceText.trim().take(300),
                    "minBuild" to config.minBuild,
                    "updateText" to config.updateText.trim().take(300),
                    "updateUrl" to config.updateUrl.trim().take(300),
                    "banner" to config.banner.trim().take(200),
                    "closedGames" to config.closedGames.toList(),
                    "gameNotice" to config.gameNotice.trim().take(200),
                    "cannonWelcome" to config.cannonWelcome.trim().take(500),
                    "newcomerSeconds" to config.newcomerSeconds
                )
            ).await()
            Unit
        }
    }
}

/** The number at the end of the version name (1.0.57 -> 57); 0 when there is none. */
fun buildNumberOf(versionName: String?): Long = versionName?.substringAfterLast('.')?.toLongOrNull() ?: 0L
