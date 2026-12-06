package com.example.data

import android.os.Build
import com.example.BuildConfig
import com.example.model.AppVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GitHubReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long = 0L
)

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val releaseNotes: String,
    val publishedAt: String,
    val apkDownloadUrl: String,
    val assets: List<GitHubReleaseAsset> = emptyList()
)

data class EffectiveAppUpdate(
    val versionName: String,
    val versionCode: Long,
    val minSupportedVersionCode: Long,
    val mandatory: Boolean,
    val releaseDate: String,
    val description: String,
    val changelog: String,
    val apkDownloadUrl: String,
    val fromGitHubFallback: Boolean,
    val assets: List<GitHubReleaseAsset> = emptyList()
)

object GitHubUpdateChecker {
    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val userAgent: String
        get() = "OmShiva-Android/${BuildConfig.VERSION_NAME}"

    fun cleanRepoSlug(ownerRepo: String): String {
        return ownerRepo.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
            .removeSuffix(".git")
    }

    fun releasesPageUrl(ownerRepo: String): String {
        val cleaned = cleanRepoSlug(ownerRepo)
        return "https://github.com/$cleaned/releases"
    }

    fun latestDownloadFallbackUrl(ownerRepo: String): String {
        val cleaned = cleanRepoSlug(ownerRepo)
        return "https://github.com/$cleaned/releases/latest/download/OmShiva.apk"
    }

    fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split(".")
            .mapNotNull { part -> part.filter { it.isDigit() }.toIntOrNull() }
    }

    fun compareVersions(left: String, right: String): Int {
        val a = parseVersionParts(left)
        val b = parseVersionParts(right)
        if (a.isEmpty() && b.isEmpty()) return 0
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    fun isVersionNewer(remoteVersionOrTag: String, currentVersionName: String): Boolean {
        val remoteParts = parseVersionParts(remoteVersionOrTag)
        if (remoteParts.isEmpty()) return false
        return compareVersions(remoteVersionOrTag, currentVersionName) > 0
    }

    fun suggestVersionCode(
        remoteTag: String,
        currentCode: Long,
        latestPublishedCode: Long?
    ): Long {
        val baseNext = maxOf(currentCode, latestPublishedCode ?: 0L) + 1L
        val parts = parseVersionParts(remoteTag)
        val inferred = when {
            parts.size >= 3 && parts[0] == 1 && parts[1] == 0 -> parts[2].toLong()
            parts.isNotEmpty() -> parts.last().toLong()
            else -> 0L
        }
        return maxOf(baseNext, inferred)
    }

    fun suggestNextVersionName(currentVersionName: String): String {
        val parts = parseVersionParts(currentVersionName)
        if (parts.isEmpty()) return "1.0.1"
        val mutable = parts.toMutableList()
        mutable[mutable.lastIndex] = mutable.last() + 1
        return mutable.joinToString(".")
    }

    fun isFirestoreVersionNewer(
        version: AppVersion,
        currentVersionCode: Long,
        currentVersionName: String
    ): Boolean {
        if (!version.apkDownloadUrl.trim().startsWith("https://")) return false
        if (version.versionCode <= currentVersionCode) return false
        val remoteParts = parseVersionParts(version.versionName)
        val localParts = parseVersionParts(currentVersionName)
        if (remoteParts.isNotEmpty() && localParts.isNotEmpty()) {
            return compareVersions(version.versionName, currentVersionName) > 0
        }
        return true
    }

    fun pickPreferredApkAsset(assets: List<GitHubReleaseAsset>): GitHubReleaseAsset? {
        val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) && it.downloadUrl.startsWith("https://") }
        if (apkAssets.isEmpty()) return null
        val supportedAbis = runCatching { Build.SUPPORTED_ABIS.toList() }.getOrDefault(emptyList())
        for (abi in supportedAbis) {
            val matched = apkAssets.firstOrNull { it.name.contains(abi, ignoreCase = true) }
            if (matched != null) return matched
        }
        return apkAssets.firstOrNull { it.name.equals("ShivaSangha.apk", ignoreCase = true) }
            ?: apkAssets.firstOrNull { it.name.equals("OmShiva.apk", ignoreCase = true) }
            ?: apkAssets.firstOrNull { it.name.contains("universal", ignoreCase = true) }
            ?: apkAssets.first()
    }

    fun resolveEffectiveUpdate(
        firestoreVersions: List<AppVersion>,
        ghRelease: GitHubReleaseInfo?,
        currentVersionCode: Long,
        currentVersionName: String
    ): EffectiveAppUpdate? {
        val fsLatest = firestoreVersions
            .filter { isFirestoreVersionNewer(it, currentVersionCode, currentVersionName) }
            .maxByOrNull { it.versionCode }

        val ghValid = ghRelease != null &&
            isVersionNewer(ghRelease.tagName, currentVersionName) &&
            ghRelease.apkDownloadUrl.trim().startsWith("https://")

        val ghAssets = ghRelease?.assets.orEmpty()
        val fsUpdate = fsLatest?.let { v ->
            EffectiveAppUpdate(
                versionName = v.versionName.ifBlank { "v${v.versionCode}" },
                versionCode = v.versionCode,
                minSupportedVersionCode = v.minSupportedVersionCode,
                mandatory = v.mandatory,
                releaseDate = v.releaseDate,
                description = v.description,
                changelog = v.changelog,
                apkDownloadUrl = v.apkDownloadUrl.trim(),
                fromGitHubFallback = false,
                assets = if (ghRelease != null && compareVersions(ghRelease.tagName, v.versionName) >= 0) ghAssets else emptyList()
            )
        }

        val ghUpdate = if (ghValid && ghRelease != null) {
            val cleanedTag = ghRelease.tagName.trim().removePrefix("v").removePrefix("V")
            val preferredApk = pickPreferredApkAsset(ghAssets)?.downloadUrl ?: ghRelease.apkDownloadUrl.trim()
            EffectiveAppUpdate(
                versionName = cleanedTag.ifBlank { ghRelease.tagName },
                versionCode = suggestVersionCode(ghRelease.tagName, currentVersionCode, fsLatest?.versionCode),
                minSupportedVersionCode = 1L,
                mandatory = false,
                releaseDate = ghRelease.publishedAt.take(10).ifBlank { "GitHub Release" },
                description = ghRelease.releaseName.ifBlank { "New Shiva Sangha GitHub Release" },
                changelog = ghRelease.releaseNotes.ifBlank { "Bug fixes and improvements" },
                apkDownloadUrl = preferredApk,
                fromGitHubFallback = true,
                assets = ghAssets
            )
        } else null

        return when {
            fsUpdate != null && ghUpdate != null -> {
                if (compareVersions(ghUpdate.versionName, fsUpdate.versionName) > 0) ghUpdate else fsUpdate
            }
            fsUpdate != null -> fsUpdate
            else -> ghUpdate
        }
    }

    suspend fun fetchLatestRelease(ownerRepo: String): Result<GitHubReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = cleanRepoSlug(ownerRepo)
            require(cleaned.contains("/") && cleaned.split("/").size == 2) {
                "Enter GitHub repository as owner/repo"
            }

            val apiLatest = tryRestApiLatest(cleaned)
            if (apiLatest != null) return@runCatching apiLatest

            val webLatest = tryWebAndAtomFallback(cleaned)
            if (webLatest != null) return@runCatching webLatest

            error("Unable to fetch GitHub release for $cleaned. Ensure the repository is public and has at least one published release.")
        }
    }

    suspend fun fetchRecentReleases(ownerRepo: String, limit: Int = 8): Result<List<GitHubReleaseInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = cleanRepoSlug(ownerRepo)
            require(cleaned.contains("/") && cleaned.split("/").size == 2) {
                "Enter GitHub repository as owner/repo"
            }
            val url = "https://api.github.com/repos/$cleaned/releases?per_page=${limit.coerceIn(1, 20)}"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", userAgent)
                .build()
            val list = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val body = resp.body?.string()?.trim().orEmpty()
                    if (!body.startsWith("[")) return@use emptyList()
                    val arr = JSONArray(body)
                    buildList {
                        for (i in 0 until arr.length()) {
                            val parsed = parseReleaseJson(cleaned, arr.getJSONObject(i))
                            if (parsed.tagName.isNotBlank()) add(parsed)
                        }
                    }
                }
            }.getOrDefault(emptyList())
            if (list.isNotEmpty()) return@runCatching list
            val fallback = tryWebAndAtomFallback(cleaned)
            if (fallback != null) listOf(fallback) else emptyList()
        }
    }

    private fun tryRestApiLatest(cleanedRepo: String): GitHubReleaseInfo? {
        val urls = listOf(
            "https://api.github.com/repos/$cleanedRepo/releases/latest",
            "https://api.github.com/repos/$cleanedRepo/releases?per_page=1"
        )
        for (url in urls) {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", userAgent)
                .build()
            val parsed = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string()?.trim().orEmpty()
                    if (body.isBlank()) return@use null
                    val json = if (body.startsWith("[")) {
                        val arr = JSONArray(body)
                        if (arr.length() == 0) return@use null
                        arr.getJSONObject(0)
                    } else {
                        JSONObject(body)
                    }
                    parseReleaseJson(cleanedRepo, json)
                }
            }.getOrNull()
            if (parsed != null && parsed.tagName.isNotBlank()) {
                return parsed
            }
        }
        return null
    }

    private fun parseReleaseJson(cleanedRepo: String, json: JSONObject): GitHubReleaseInfo {
        val tag = json.optString("tag_name", "")
        val assetsArr = json.optJSONArray("assets")
        val assetList = mutableListOf<GitHubReleaseAsset>()
        if (assetsArr != null) {
            for (i in 0 until assetsArr.length()) {
                val asset = assetsArr.getJSONObject(i)
                val name = asset.optString("name", "")
                val downloadUrl = asset.optString("browser_download_url", "")
                val size = asset.optLong("size", 0L)
                if (name.isNotBlank() && downloadUrl.isNotBlank()) {
                    assetList.add(GitHubReleaseAsset(name = name, downloadUrl = downloadUrl, sizeBytes = size))
                }
            }
        }
        var apkUrl = pickPreferredApkAsset(assetList)?.downloadUrl.orEmpty()
        if (apkUrl.isBlank() && tag.isNotBlank()) {
            apkUrl = probeDirectApkUrl(cleanedRepo, tag) ?: "https://github.com/$cleanedRepo/releases/tag/$tag"
        }
        return GitHubReleaseInfo(
            tagName = tag,
            releaseName = json.optString("name", "").ifBlank { "Shiva Sangha $tag" },
            releaseNotes = json.optString("body", ""),
            publishedAt = json.optString("published_at", ""),
            apkDownloadUrl = apkUrl,
            assets = assetList
        )
    }

    private fun tryWebAndAtomFallback(cleanedRepo: String): GitHubReleaseInfo? {
        var tag = ""
        var releaseHtml = ""

        val latestReq = Request.Builder()
            .url("https://github.com/$cleanedRepo/releases/latest")
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml")
            .build()

        runCatching {
            client.newCall(latestReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val finalUrl = resp.request.url.toString()
                    tag = Regex("""/releases/tag/([^/?#]+)""").find(finalUrl)?.groupValues?.getOrNull(1).orEmpty()
                    releaseHtml = resp.body?.string().orEmpty()
                    if (tag.isBlank() && releaseHtml.isNotBlank()) {
                        tag = Regex("""/$cleanedRepo/releases/tag/([^"/?#<]+)""")
                            .find(releaseHtml)?.groupValues?.getOrNull(1).orEmpty()
                    }
                }
            }
        }

        val atomInfo = fetchAtomLatestEntry(cleanedRepo)
        if (tag.isBlank() && atomInfo != null) {
            tag = atomInfo.tagName
        }
        if (tag.isBlank()) return null

        val extractedAssets = extractAssetsFromHtml(cleanedRepo, releaseHtml).toMutableList()
        if (extractedAssets.isEmpty()) {
            val assetsReq = Request.Builder()
                .url("https://github.com/$cleanedRepo/releases/expanded_assets/$tag")
                .header("User-Agent", userAgent)
                .header("Accept", "text/html")
                .build()
            val assetsHtml = runCatching {
                client.newCall(assetsReq).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            }.getOrDefault("")
            extractedAssets.addAll(extractAssetsFromHtml(cleanedRepo, assetsHtml))
        }

        var apkUrl = pickPreferredApkAsset(extractedAssets)?.downloadUrl.orEmpty()
        if (apkUrl.isBlank()) {
            apkUrl = probeDirectApkUrl(cleanedRepo, tag) ?: "https://github.com/$cleanedRepo/releases/tag/$tag"
        }

        return GitHubReleaseInfo(
            tagName = tag,
            releaseName = atomInfo?.releaseName?.ifBlank { "Shiva Sangha $tag" } ?: "Shiva Sangha $tag",
            releaseNotes = atomInfo?.releaseNotes.orEmpty(),
            publishedAt = atomInfo?.publishedAt.orEmpty(),
            apkDownloadUrl = apkUrl,
            assets = extractedAssets.distinctBy { it.downloadUrl }
        )
    }

    private fun extractAssetsFromHtml(cleanedRepo: String, html: String): List<GitHubReleaseAsset> {
        if (html.isBlank()) return emptyList()
        val hrefRegex = Regex(
            """href=["'](https://github\.com)?(/$cleanedRepo/releases/download/[^"']+?\.(?:apk|omp|json))["']""",
            RegexOption.IGNORE_CASE
        )
        return hrefRegex.findAll(html).mapNotNull { match ->
            val relative = match.groupValues.getOrNull(2).orEmpty()
            if (!relative.startsWith("/")) return@mapNotNull null
            val fullUrl = "https://github.com$relative"
            val name = relative.substringAfterLast("/").substringBefore("?")
            GitHubReleaseAsset(name = name, downloadUrl = fullUrl)
        }.toList()
    }

    private fun probeDirectApkUrl(cleanedRepo: String, tag: String): String? {
        val candidates = listOf(
            "https://github.com/$cleanedRepo/releases/download/$tag/OmShiva.apk",
            "https://github.com/$cleanedRepo/releases/latest/download/OmShiva.apk"
        )
        for (candidate in candidates) {
            val ok = runCatching {
                val headReq = Request.Builder()
                    .url(candidate)
                    .head()
                    .header("User-Agent", userAgent)
                    .build()
                client.newCall(headReq).execute().use { it.isSuccessful }
            }.getOrDefault(false)
            if (ok) return candidate
        }
        return null
    }

    private fun fetchAtomLatestEntry(cleanedRepo: String): GitHubReleaseInfo? {
        val req = Request.Builder()
            .url("https://github.com/$cleanedRepo/releases.atom")
            .header("User-Agent", userAgent)
            .header("Accept", "application/atom+xml,application/xml,text/xml")
            .build()
        val xml = runCatching {
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")
        if (xml.isBlank()) return null

        val entry = Regex("""<entry>([\s\S]*?)</entry>""").find(xml)?.groupValues?.getOrNull(1) ?: return null
        val idText = extractXmlTag(entry, "id")
        val tag = idText.substringAfterLast("/").trim()
        val title = decodeXmlEntities(extractXmlTag(entry, "title")).trim()
        val updated = extractXmlTag(entry, "updated").trim()
        val rawContent = extractXmlTag(entry, "content")
        val plainNotes = decodeXmlEntities(rawContent)
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (tag.isBlank()) return null
        return GitHubReleaseInfo(
            tagName = tag,
            releaseName = title,
            releaseNotes = plainNotes,
            publishedAt = updated,
            apkDownloadUrl = ""
        )
    }

    private fun extractXmlTag(xml: String, tag: String): String {
        val regex = Regex("""<$tag(?:\s[^>]*)?>([\s\S]*?)</$tag>""", RegexOption.IGNORE_CASE)
        return regex.find(xml)?.groupValues?.getOrNull(1).orEmpty()
    }

    private fun decodeXmlEntities(raw: String): String {
        return raw
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
    }
}
