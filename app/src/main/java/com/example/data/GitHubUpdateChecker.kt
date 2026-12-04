package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val releaseNotes: String,
    val publishedAt: String,
    val apkDownloadUrl: String
)

object GitHubUpdateChecker {
    private val client = OkHttpClient()

    suspend fun fetchLatestRelease(ownerRepo: String): Result<GitHubReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = ownerRepo.trim().removePrefix("https://github.com/").trim('/')
            require(cleaned.contains("/")) { "Enter GitHub repository as owner/repo" }
            val url = "https://api.github.com/repos/$cleaned/releases/latest"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("GitHub API returned HTTP ${resp.code}")
                }
                val body = resp.body?.string() ?: error("Empty GitHub response")
                val json = JSONObject(body)
                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "")
                            break
                        }
                    }
                }
                GitHubReleaseInfo(
                    tagName = json.optString("tag_name", ""),
                    releaseName = json.optString("name", ""),
                    releaseNotes = json.optString("body", ""),
                    publishedAt = json.optString("published_at", ""),
                    apkDownloadUrl = apkUrl
                )
            }
        }
    }
}
