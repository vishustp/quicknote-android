package com.example.quicknote.update

import com.example.quicknote.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class AppUpdateInfo(
    val versionName: String,
    val releaseUrl: String,
    val apkUrl: String?,
    val notes: String
)

interface AppUpdateChecker {
    suspend fun checkForUpdate(): AppUpdateInfo?
}

@Singleton
class GitHubAppUpdateChecker @Inject constructor() : AppUpdateChecker {

    override suspend fun checkForUpdate(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "QuickNote-Android")
            }

            if (connection.responseCode !in 200..299) return@withContext null

            val body = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8))
                .use { it.readText() }

            parseReleaseJson(body, BuildConfig.VERSION_NAME)
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        const val LATEST_RELEASE_API =
            "https://api.github.com/repos/vishustp/quicknote-android/releases/latest"

        fun isNewerVersion(currentVersion: String, latestTag: String): Boolean {
            val current = parseVersionParts(currentVersion)
            val latest = parseVersionParts(latestTag)
            if (current.isEmpty() || latest.isEmpty()) return false
            val maxLen = maxOf(current.size, latest.size)
            for (i in 0 until maxLen) {
                val c = current.getOrElse(i) { 0 }
                val l = latest.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }
            return false
        }

        private fun parseVersionParts(raw: String): List<Int> {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            if (cleaned.isEmpty()) return emptyList()
            return cleaned.split(".")
                .mapNotNull { segment -> segment.takeWhile { it.isDigit() }.toIntOrNull() }
        }

        fun parseReleaseJson(jsonBody: String, currentVersion: String): AppUpdateInfo? {
            return runCatching {
                val root = JSONObject(jsonBody)
                val tag = root.optString("tag_name", "").trim()
                if (!isNewerVersion(currentVersion, tag)) return@runCatching null

                val releaseUrl = root.optString("html_url", "").trim()
                val notes = root.optString("body", "").trim()
                val assets = root.optJSONArray("assets")
                var apkUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "").ifBlank { null }
                            break
                        }
                    }
                }

                AppUpdateInfo(
                    versionName = tag.removePrefix("v").removePrefix("V"),
                    releaseUrl = releaseUrl,
                    apkUrl = apkUrl,
                    notes = notes
                )
            }.getOrNull()
        }
    }
}
