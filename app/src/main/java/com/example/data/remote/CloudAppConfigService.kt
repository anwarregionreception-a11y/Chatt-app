package com.example.data.remote

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** The Games the Owner can switch off: key and title. */
object GameSwitch {
    val GAMES = listOf(
        "spin" to "Spin Game", "knife" to "Crazy Knife", "lottery" to "Lottery",
        "vaults" to "Aqua Vault", "cannon" to "Cannon", "shop" to "Game Shop", "daily" to "Daily Check-in", "ttt" to "Tic-Tac-Toe",
        "claw" to "Claw Machine", "hoop" to "Basketball"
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
    val newcomerSeconds: Long = 30L,
    /** Size of the avatars on a group stage (50 to 250 percent; the costume follows). */
    val avatarPercent: Long = 100L,
    /** Height of the stage (50 to 200 percent) and its width (50 to 100 percent of the chat width). */
    val stageHeightPercent: Long = 100L,
    val stageWidthPercent: Long = 100L,
    /** The costume on its own (50 to 200 percent), and the crown's width and height (30 to 300 percent). */
    val costumePercent: Long = 100L,
    val crownWidthPercent: Long = 100L,
    val crownHeightPercent: Long = 100L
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
            newcomerSeconds = d.getLong("newcomerSeconds") ?: 30L,
            avatarPercent = d.getLong("avatarPercent") ?: 100L,
            stageHeightPercent = d.getLong("stageHeightPercent") ?: 100L,
            stageWidthPercent = d.getLong("stageWidthPercent") ?: 100L,
            costumePercent = d.getLong("costumePercent") ?: 100L,
            crownWidthPercent = d.getLong("crownWidthPercent") ?: 100L,
            crownHeightPercent = d.getLong("crownHeightPercent") ?: 100L
        )
    }

    private val wordsDoc = FirebaseFirestore.getInstance().collection("appConfig").document("words")

    fun observeWords(): Flow<Live<List<String>>> = wordsDoc.live { d ->
        (d.get("list") as? List<*>).orEmpty().filterIsInstance<String>()
    }

    suspend fun saveWords(words: List<String>): Result<Unit> = cloudCall {
        val clean = words.map { it.trim().lowercase() }.filter { it.length in 2..30 }.distinct().take(300)
        withTimeout(CLOUD_TIMEOUT_MS) { wordsDoc.set(mapOf("list" to clean)).await(); Unit }
    }

    suspend fun save(config: AppConfig): Result<Unit> = cloudCall {
        require(config.newcomerSeconds in 0L..600L) { "Waiting time: 0 to 600 seconds" }
        require(config.avatarPercent in 50L..250L) { "Avatar size: 50 to 250 percent" }
        require(config.stageHeightPercent in 50L..200L) { "Stage height: 50 to 200 percent" }
        require(config.stageWidthPercent in 50L..100L) { "Stage width: 50 to 100 percent" }
        require(config.costumePercent in 50L..200L) { "Costume size: 50 to 200 percent" }
        require(config.crownWidthPercent in 30L..300L) { "Crown width: 30 to 300 percent" }
        require(config.crownHeightPercent in 30L..300L) { "Crown height: 30 to 300 percent" }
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
                    "newcomerSeconds" to config.newcomerSeconds,
                    "avatarPercent" to config.avatarPercent,
                    "stageHeightPercent" to config.stageHeightPercent,
                    "stageWidthPercent" to config.stageWidthPercent,
                    "costumePercent" to config.costumePercent,
                    "crownWidthPercent" to config.crownWidthPercent,
                    "crownHeightPercent" to config.crownHeightPercent
                )
            ).await()
            Unit
        }
    }
}

/** Words the Owner blocks in chat. They are starred out before a message is sent. */
object WordFilter {
    @Volatile var words: List<String> = emptyList()

    fun clean(text: String): String {
        var out = text
        words.forEach { word ->
            if (word.length >= 2) {
                out = Regex(Regex.escape(word), RegexOption.IGNORE_CASE).replace(out) { "*".repeat(it.value.length) }
            }
        }
        return out
    }
}

/** The number at the end of the version name (1.0.57 -> 57); 0 when there is none. */
fun buildNumberOf(versionName: String?): Long = versionName?.substringAfterLast('.')?.toLongOrNull() ?: 0L
