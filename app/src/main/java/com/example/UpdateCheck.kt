package com.example

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** A newer GalaxyOra build that people who installed the APK by hand can download. */
data class AppUpdate(val code: Long, val name: String, val notes: String, val url: String)

/**
 * Looks for a newer version on GitHub Releases. Only for people who installed the APK from a file or
 * a link: when a store (Play, Galaxy Store, ...) installed the app, that store updates it, so nothing is shown.
 */
object UpdateCheck {
    private const val LATEST = "https://api.github.com/repos/anwarregionreception-a11y/Chatt-app/releases/latest"
    const val PAGE = "https://anwarregionreception-a11y.github.io/Chatt-app/"
    private val storeInstallers = setOf(
        "com.android.vending", "com.sec.android.app.samsungapps", "com.huawei.appmarket", "com.xiaomi.mipicks",
        "com.heytap.market", "com.oppo.market", "com.bbk.appstore", "com.vivo.appstore", "com.amazon.venezia",
        "cm.aptoide.pt", "com.transsion.palmstore"
    )

    private fun installedByStore(context: Context): Boolean = runCatching {
        val pm = context.packageManager
        val installer = if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(context.packageName).installingPackageName
        else @Suppress("DEPRECATION") pm.getInstallerPackageName(context.packageName)
        installer in storeInstallers
    }.getOrDefault(false)

    private fun myCode(context: Context): Long = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    }.getOrDefault(Long.MAX_VALUE)

    /** Null when the app is up to date, was installed by a store, or the check failed (no internet). */
    suspend fun find(context: Context): AppUpdate? = withContext(Dispatchers.IO) {
        runCatching {
            if (installedByStore(context)) return@runCatching null
            val connection = (URL(LATEST).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val code = json.getString("tag_name").removePrefix("build-").toLongOrNull() ?: return@runCatching null
            if (code <= myCode(context)) return@runCatching null
            val assets = json.getJSONArray("assets")
            var url = PAGE
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) { url = a.getString("browser_download_url"); break }
            }
            AppUpdate(code, json.optString("name"), json.optString("body").take(400), url)
        }.getOrNull()
    }
}
