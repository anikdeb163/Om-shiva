package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.ArrayDeque
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class DeltaPatchCandidate(
    val fromVersionCode: Long,
    val toVersionCode: Long,
    val fromSha256: String = "",
    val toSha256: String = "",
    val patchUrl: String,
    val sizeBytes: Long = 0L
)

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Preparing(val label: String) : UpdateDownloadState
    data class Downloading(
        val label: String,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val isDeltaPatch: Boolean
    ) : UpdateDownloadState
    data class Patching(
        val step: Int,
        val totalSteps: Int,
        val label: String
    ) : UpdateDownloadState
    data class ReadyToInstall(
        val apkFile: File,
        val downloadedBytes: Long,
        val savedBytes: Long,
        val usedDelta: Boolean,
        val requiresUnknownSourcesPermission: Boolean = false
    ) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

/**
 * Compact Om Shiva Binary Delta Patch Engine ("OMP1").
 *
 * File format:
 * - Magic: 4 bytes ("OMP1")
 * - fromVersionCode: 4 bytes big-endian Int
 * - toVersionCode: 4 bytes big-endian Int
 * - baseSha256: 32 bytes
 * - targetSha256: 32 bytes
 * - GZIP stream of ops:
 *   - 0x01 + offset:Long(8B) + length:Int(4B) -> copy [offset, offset+length) from base file
 *   - 0x02 + length:Int(4B) + raw bytes[length] -> write literal bytes
 *   - 0x00 -> EOF
 */
object BinaryDeltaPatcher {
    private val MAGIC = byteArrayOf('O'.code.toByte(), 'M'.code.toByte(), 'P'.code.toByte(), '1'.code.toByte())
    private const val OP_EOF = 0
    private const val OP_COPY = 1
    private const val OP_INSERT = 2

    fun sha256Bytes(file: File): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        FileInputStream(file).use { fis ->
            while (true) {
                val read = fis.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest()
    }

    fun sha256Hex(file: File): String =
        sha256Bytes(file).joinToString("") { "%02x".format(it) }

    fun createPatchForTest(
        baseFile: File,
        targetFile: File,
        patchOutFile: File,
        fromVersionCode: Int,
        toVersionCode: Int,
        chunkSize: Int = 4096
    ) {
        val baseBytes = baseFile.readBytes()
        val targetBytes = targetFile.readBytes()
        val baseSha = MessageDigest.getInstance("SHA-256").digest(baseBytes)
        val targetSha = MessageDigest.getInstance("SHA-256").digest(targetBytes)

        val chunkIndex = HashMap<Int, MutableList<Int>>()
        var pos = 0
        while (pos + chunkSize <= baseBytes.size) {
            val h = sliceHash(baseBytes, pos, chunkSize)
            chunkIndex.getOrPut(h) { mutableListOf() }.add(pos)
            pos += chunkSize
        }

        DataOutputStream(BufferedOutputStream(FileOutputStream(patchOutFile))).use { headerOut ->
            headerOut.write(MAGIC)
            headerOut.writeInt(fromVersionCode)
            headerOut.writeInt(toVersionCode)
            headerOut.write(baseSha)
            headerOut.write(targetSha)
            headerOut.flush()

            val gzOut = GZIPOutputStream(headerOut)
            val opsOut = DataOutputStream(BufferedOutputStream(gzOut))
            var tIdx = 0
            val literalBuf = java.io.ByteArrayOutputStream()

            fun flushLiteral() {
                if (literalBuf.size() > 0) {
                    val lit = literalBuf.toByteArray()
                    opsOut.writeByte(OP_INSERT)
                    opsOut.writeInt(lit.size)
                    opsOut.write(lit)
                    literalBuf.reset()
                }
            }

            while (tIdx < targetBytes.size) {
                var matchedBaseOffset = -1
                var matchedLen = 0
                if (tIdx + chunkSize <= targetBytes.size) {
                    val h = sliceHash(targetBytes, tIdx, chunkSize)
                    val candidates = chunkIndex[h]
                    if (candidates != null) {
                        for (bOff in candidates) {
                            if (bytesMatch(baseBytes, bOff, targetBytes, tIdx, chunkSize)) {
                                var ext = chunkSize
                                while (bOff + ext < baseBytes.size &&
                                    tIdx + ext < targetBytes.size &&
                                    baseBytes[bOff + ext] == targetBytes[tIdx + ext]
                                ) {
                                    ext++
                                }
                                if (ext > matchedLen) {
                                    matchedLen = ext
                                    matchedBaseOffset = bOff
                                }
                            }
                        }
                    }
                }
                if (matchedLen >= chunkSize && matchedBaseOffset >= 0) {
                    flushLiteral()
                    opsOut.writeByte(OP_COPY)
                    opsOut.writeLong(matchedBaseOffset.toLong())
                    opsOut.writeInt(matchedLen)
                    tIdx += matchedLen
                } else {
                    literalBuf.write(targetBytes[tIdx].toInt())
                    tIdx++
                }
            }
            flushLiteral()
            opsOut.writeByte(OP_EOF)
            opsOut.flush()
            gzOut.finish()
            opsOut.close()
        }
    }

    private fun sliceHash(data: ByteArray, offset: Int, len: Int): Int {
        var h = 1
        for (i in 0 until len) {
            h = 31 * h + data[offset + i].toInt()
        }
        return h
    }

    private fun bytesMatch(a: ByteArray, aOff: Int, b: ByteArray, bOff: Int, len: Int): Boolean {
        for (i in 0 until len) {
            if (a[aOff + i] != b[bOff + i]) return false
        }
        return true
    }

    fun applyPatch(baseFile: File, patchFile: File, outTargetFile: File): Result<Unit> = runCatching {
        require(baseFile.exists()) { "Base APK file not found" }
        require(patchFile.exists()) { "Delta patch file not found" }

        DataInputStream(BufferedInputStream(FileInputStream(patchFile))).use { dis ->
            val magic = ByteArray(4)
            dis.readFully(magic)
            require(magic.contentEquals(MAGIC)) { "Invalid OMP1 delta patch header" }
            dis.readInt() // fromVersionCode
            dis.readInt() // toVersionCode
            val expectedBaseSha = ByteArray(32)
            dis.readFully(expectedBaseSha)
            val expectedTargetSha = ByteArray(32)
            dis.readFully(expectedTargetSha)

            val actualBaseSha = sha256Bytes(baseFile)
            require(actualBaseSha.contentEquals(expectedBaseSha)) {
                "Base APK checksum does not match delta patch"
            }

            val raf = RandomAccessFile(baseFile, "r")
            val copyBuf = ByteArray(64 * 1024)
            try {
                BufferedOutputStream(FileOutputStream(outTargetFile)).use { out ->
                    DataInputStream(BufferedInputStream(GZIPInputStream(dis))).use { opsIn ->
                        while (true) {
                            val op = opsIn.read()
                            if (op == -1 || op == OP_EOF) break
                            when (op) {
                                OP_COPY -> {
                                    val offset = opsIn.readLong()
                                    val len = opsIn.readInt()
                                    require(offset >= 0 && len >= 0) { "Corrupt COPY instruction" }
                                    raf.seek(offset)
                                    var remaining = len
                                    while (remaining > 0) {
                                        val toRead = minOf(remaining, copyBuf.size)
                                        val r = raf.read(copyBuf, 0, toRead)
                                        require(r > 0) { "Unexpected EOF reading base APK" }
                                        out.write(copyBuf, 0, r)
                                        remaining -= r
                                    }
                                }
                                OP_INSERT -> {
                                    val len = opsIn.readInt()
                                    require(len >= 0 && len <= 128 * 1024 * 1024) { "Corrupt INSERT length" }
                                    var remaining = len
                                    while (remaining > 0) {
                                        val toRead = minOf(remaining, copyBuf.size)
                                        opsIn.readFully(copyBuf, 0, toRead)
                                        out.write(copyBuf, 0, toRead)
                                        remaining -= toRead
                                    }
                                }
                                else -> error("Unknown patch op code: $op")
                            }
                        }
                    }
                    out.flush()
                }
            } finally {
                raf.close()
            }

            val actualTargetSha = sha256Bytes(outTargetFile)
            require(actualTargetSha.contentEquals(expectedTargetSha)) {
                "Patched APK integrity check failed (SHA-256 mismatch)"
            }
        }
    }

    /**
     * Finds the minimal-download-byte chain of delta patches from [installedVersionCode] (and optional
     * [installedBaseSha256]) to [targetVersionCode]. Handles skipped versions automatically either via
     * a direct cumulative patch (e.g. v3 -> v6) or chaining intermediate patches (v3 -> v4 -> v5 -> v6).
     */
    fun findPatchChain(
        installedVersionCode: Long,
        installedBaseSha256: String,
        targetVersionCode: Long,
        candidates: List<DeltaPatchCandidate>
    ): List<DeltaPatchCandidate> {
        if (installedVersionCode >= targetVersionCode || candidates.isEmpty()) return emptyList()

        // 1. Direct match by SHA-256 or versionCode to target
        val direct = candidates.firstOrNull { c ->
            c.toVersionCode == targetVersionCode &&
                (
                    (installedBaseSha256.isNotBlank() && c.fromSha256.equals(installedBaseSha256, ignoreCase = true)) ||
                        c.fromVersionCode == installedVersionCode
                    )
        }
        if (direct != null) return listOf(direct)

        // 2. Shortest / lowest-byte BFS path across intermediate versions
        val byFrom = candidates.groupBy { it.fromVersionCode }
        val queue = ArrayDeque<List<DeltaPatchCandidate>>()
        val visited = HashSet<Long>()

        val initialEdges = byFrom[installedVersionCode].orEmpty()
            .filter { edge ->
                edge.fromSha256.isBlank() ||
                    installedBaseSha256.isBlank() ||
                    edge.fromSha256.equals(installedBaseSha256, ignoreCase = true)
            }
            .sortedBy { it.sizeBytes }

        for (edge in initialEdges) {
            queue.add(listOf(edge))
        }
        visited.add(installedVersionCode)

        var bestChain: List<DeltaPatchCandidate> = emptyList()
        var bestTotalBytes = Long.MAX_VALUE

        while (queue.isNotEmpty()) {
            val path = queue.removeFirst()
            val last = path.last()
            if (last.toVersionCode == targetVersionCode) {
                val totalSize = path.sumOf { if (it.sizeBytes > 0L) it.sizeBytes else 1L }
                if (bestChain.isEmpty() || totalSize < bestTotalBytes) {
                    bestChain = path
                    bestTotalBytes = totalSize
                }
                continue
            }
            if (path.size >= 5) continue // keep multi-hop practical (<5 hops)
            if (last.toVersionCode in visited) continue
            visited.add(last.toVersionCode)

            val nextEdges = byFrom[last.toVersionCode].orEmpty().sortedBy { it.sizeBytes }
            for (next in nextEdges) {
                if (next.toVersionCode > last.toVersionCode &&
                    (last.toSha256.isBlank() || next.fromSha256.isBlank() || last.toSha256.equals(next.fromSha256, ignoreCase = true))
                ) {
                    queue.add(path + next)
                }
            }
        }
        return bestChain
    }
}

object SmartApkUpdater {
    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val deltaNameRegex = Regex("""delta_v?(\d+)_to_v?(\d+)\.omp""", RegexOption.IGNORE_CASE)

    fun formatBytesMb(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 0.1) String.format("%.2f MB", mb) else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
    }

    suspend fun downloadAndPrepareUpdate(
        context: Context,
        ownerRepo: String,
        effectiveUpdate: EffectiveAppUpdate,
        currentVersionCode: Long,
        onState: (UpdateDownloadState) -> Unit
    ): UpdateDownloadState = withContext(Dispatchers.IO) {
        try {
            val updatesDir = File(context.cacheDir, "updates").apply {
                if (exists()) {
                    listFiles()?.forEach { old ->
                        if (old.isFile && System.currentTimeMillis() - old.lastModified() > 24L * 3600L * 1000L) {
                            old.delete()
                        }
                    }
                } else {
                    mkdirs()
                }
            }

            onState(UpdateDownloadState.Preparing("সর্বশেষ রিলিজ ও ডেল্টা প্যাচ খোঁজা হচ্ছে..."))
            val currentApkFile = File(context.applicationInfo.sourceDir)
            val baseShaHex = runCatching { BinaryDeltaPatcher.sha256Hex(currentApkFile) }.getOrDefault("")

            // Gather manifest / .omp candidates across current & recent releases to support skipped versions
            val recentReleases = GitHubUpdateChecker.fetchRecentReleases(ownerRepo, limit = 8).getOrDefault(emptyList())
            val allAssets = (effectiveUpdate.assets + recentReleases.flatMap { it.assets }).distinctBy { it.downloadUrl }

            val candidates = mutableListOf<DeltaPatchCandidate>()
            // 1. Parse update-manifest.json if attached to latest release
            val manifestAsset = allAssets.firstOrNull { it.name.equals("update-manifest.json", ignoreCase = true) }
            if (manifestAsset != null) {
                parseManifestPatches(manifestAsset.downloadUrl, allAssets, candidates)
            }
            // 2. Parse delta_vX_to_vY.omp assets directly
            for (asset in allAssets) {
                val match = deltaNameRegex.find(asset.name) ?: continue
                val fromVer = match.groupValues[1].toLongOrNull() ?: continue
                val toVer = match.groupValues[2].toLongOrNull() ?: continue
                if (candidates.none { it.fromVersionCode == fromVer && it.toVersionCode == toVer }) {
                    candidates.add(
                        DeltaPatchCandidate(
                            fromVersionCode = fromVer,
                            toVersionCode = toVer,
                            patchUrl = asset.downloadUrl,
                            sizeBytes = asset.sizeBytes
                        )
                    )
                }
            }

            val patchChain = BinaryDeltaPatcher.findPatchChain(
                installedVersionCode = currentVersionCode,
                installedBaseSha256 = baseShaHex,
                targetVersionCode = effectiveUpdate.versionCode,
                candidates = candidates
            )

            val finalApkFile = File(updatesDir, "OmShiva-v${effectiveUpdate.versionName}.apk")
            if (patchChain.isNotEmpty()) {
                val deltaAttempt = tryApplyPatchChain(
                    updatesDir = updatesDir,
                    initialBaseApk = currentApkFile,
                    finalApkFile = finalApkFile,
                    chain = patchChain,
                    fullApkSizeEstimate = currentApkFile.length(),
                    onState = onState
                )
                if (deltaAttempt != null) {
                    val needsPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        !context.packageManager.canRequestPackageInstalls()
                    val ready = deltaAttempt.copy(requiresUnknownSourcesPermission = needsPerm)
                    onState(ready)
                    return@withContext ready
                }
            }

            // Fallback: Download smallest ABI-matched or universal APK cleanly
            val fallbackUrl = GitHubUpdateChecker.pickPreferredApkAsset(allAssets)?.downloadUrl
                ?: effectiveUpdate.apkDownloadUrl
            require(fallbackUrl.startsWith("https://")) { "বৈধ APK ডাউনলোড লিংক পাওয়া যায়নি।" }

            val downloaded = downloadFileWithProgress(
                url = fallbackUrl,
                destFile = finalApkFile,
                label = "আপডেট প্যাকেজ (v${effectiveUpdate.versionName}) ডাউনলোড হচ্ছে...",
                isDelta = false,
                onState = onState
            )
            val needsPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            val ready = UpdateDownloadState.ReadyToInstall(
                apkFile = finalApkFile,
                downloadedBytes = downloaded,
                savedBytes = 0L,
                usedDelta = false,
                requiresUnknownSourcesPermission = needsPerm
            )
            onState(ready)
            ready
        } catch (e: Exception) {
            val err = UpdateDownloadState.Error(e.localizedMessage ?: "আপডেট ডাউনলোড ব্যর্থ হয়েছে")
            onState(err)
            err
        }
    }

    private fun parseManifestPatches(
        manifestUrl: String,
        knownAssets: List<GitHubReleaseAsset>,
        out: MutableList<DeltaPatchCandidate>
    ) {
        val raw = runCatching {
            val req = Request.Builder().url(manifestUrl).build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")
        if (raw.isBlank()) return
        runCatching {
            val obj = JSONObject(raw)
            val patches = obj.optJSONArray("patches") ?: return
            for (i in 0 until patches.length()) {
                val p = patches.getJSONObject(i)
                val fromVer = p.optLong("fromVersionCode", 0L)
                val toVer = p.optLong("toVersionCode", 0L)
                val patchFileName = p.optString("file", "")
                val explicitUrl = p.optString("url", "")
                val resolvedUrl = explicitUrl.ifBlank {
                    knownAssets.firstOrNull { it.name.equals(patchFileName, ignoreCase = true) }?.downloadUrl.orEmpty()
                }
                if (fromVer > 0L && toVer > fromVer && resolvedUrl.startsWith("https://")) {
                    out.add(
                        DeltaPatchCandidate(
                            fromVersionCode = fromVer,
                            toVersionCode = toVer,
                            fromSha256 = p.optString("fromSha256", ""),
                            toSha256 = p.optString("toSha256", ""),
                            patchUrl = resolvedUrl,
                            sizeBytes = p.optLong("sizeBytes", 0L)
                        )
                    )
                }
            }
        }
    }

    private fun tryApplyPatchChain(
        updatesDir: File,
        initialBaseApk: File,
        finalApkFile: File,
        chain: List<DeltaPatchCandidate>,
        fullApkSizeEstimate: Long,
        onState: (UpdateDownloadState) -> Unit
    ): UpdateDownloadState.ReadyToInstall? {
        var workingBase = initialBaseApk
        var totalDownloaded = 0L
        val tempFiles = mutableListOf<File>()
        try {
            chain.forEachIndexed { idx, edge ->
                val stepNum = idx + 1
                val patchFile = File(updatesDir, "patch_${edge.fromVersionCode}_to_${edge.toVersionCode}.omp")
                tempFiles.add(patchFile)
                totalDownloaded += downloadFileWithProgress(
                    url = edge.patchUrl,
                    destFile = patchFile,
                    label = "মিনিমাল ডেল্টা প্যাচ ($stepNum/${chain.size}) ডাউনলোড হচ্ছে...",
                    isDelta = true,
                    onState = onState
                )
                onState(UpdateDownloadState.Patching(stepNum, chain.size, "ডেল্টা প্যাচ প্রয়োগ হচ্ছে (v${edge.fromVersionCode} → v${edge.toVersionCode})..."))
                val stepTarget = if (idx == chain.lastIndex) finalApkFile else File(updatesDir, "step_${edge.toVersionCode}.apk")
                if (idx != chain.lastIndex) tempFiles.add(stepTarget)
                val applyRes = BinaryDeltaPatcher.applyPatch(workingBase, patchFile, stepTarget)
                if (applyRes.isFailure) return null
                workingBase = stepTarget
            }
            val saved = (fullApkSizeEstimate - totalDownloaded).coerceAtLeast(0L)
            return UpdateDownloadState.ReadyToInstall(
                apkFile = finalApkFile,
                downloadedBytes = totalDownloaded,
                savedBytes = saved,
                usedDelta = true
            )
        } catch (_: Exception) {
            return null
        } finally {
            tempFiles.forEach { if (it.absolutePath != finalApkFile.absolutePath) it.delete() }
        }
    }

    private fun downloadFileWithProgress(
        url: String,
        destFile: File,
        label: String,
        isDelta: Boolean,
        onState: (UpdateDownloadState) -> Unit
    ): Long {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            require(resp.isSuccessful) { "HTTP ${resp.code} while downloading update" }
            val body = resp.body ?: error("Empty download body")
            val total = body.contentLength()
            val buf = ByteArray(32 * 1024)
            var downloaded = 0L
            var lastEmit = 0L
            body.byteStream().use { input ->
                BufferedOutputStream(FileOutputStream(destFile)).use { output ->
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 120L || (total > 0 && downloaded >= total)) {
                            lastEmit = now
                            onState(UpdateDownloadState.Downloading(label, downloaded, total, isDelta))
                        }
                    }
                    output.flush()
                }
            }
            return downloaded
        }
    }

    fun installDownloadedApk(context: Context, apkFile: File): Result<Unit> = runCatching {
        require(apkFile.exists()) { "ডাউনলোড করা APK ফাইলটি পাওয়া যায়নি।" }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            error("অনুগ্রহ করে 'Allow from this source' চালু করে আবার 'ইনস্টল করুন' চাপুন।")
        }
        val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }
}
