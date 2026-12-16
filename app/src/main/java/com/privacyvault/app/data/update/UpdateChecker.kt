package com.privacyvault.app.data.update

import com.privacyvault.app.logic.VersionUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val tag: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String?,
    val newer: Boolean
)

/** One GET request to the public GitHub releases API. Nothing about the user or the vault is ever sent. */
object UpdateChecker {
    const val REPO = "mayanksoni27/HidexApp"
    const val REPO_URL = "https://github.com/$REPO"
    const val RELEASES_URL = "$REPO_URL/releases/latest"

    suspend fun check(currentVersion: String): UpdateInfo = withContext(Dispatchers.IO) {
        val conn = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "Hidex-Android")
            val code = conn.responseCode
            if (code == 404) throw IOException("No release has been published on GitHub yet")
            if (code != 200) throw IOException("GitHub answered with HTTP $code")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.getString("tag_name")
            var apk: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                        apk = a.optString("browser_download_url")
                        break
                    }
                }
            }
            UpdateInfo(
                tag = tag,
                notes = json.optString("body", ""),
                pageUrl = json.optString("html_url", RELEASES_URL),
                apkUrl = apk,
                newer = VersionUtil.isNewer(tag, currentVersion)
            )
        } finally {
            conn.disconnect()
        }
    }
}
