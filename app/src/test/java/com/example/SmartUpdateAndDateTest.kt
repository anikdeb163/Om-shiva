package com.example

import com.example.data.BinaryDeltaPatcher
import com.example.data.CoreOrgRepository
import com.example.data.DeltaPatchCandidate
import com.example.data.GitHubReleaseInfo
import com.example.data.GitHubUpdateChecker
import com.example.model.AppVersion
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SmartUpdateAndDateTest {

    @Test
    fun deltaPatch_roundTripAndSizeSavings() {
        val dir = Files.createTempDirectory("omp1_test").toFile()
        try {
            val baseFile = File(dir, "base_v3.bin")
            val targetFile = File(dir, "target_v6.bin")
            val patchFile = File(dir, "delta_v3_to_v6.omp")
            val rebuiltFile = File(dir, "rebuilt_v6.bin")

            val baseData = ByteArray(128 * 1024) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }
            val targetData = baseData.copyOf()
            // Modify a 2 KB slice in the middle to simulate small code/resource delta
            for (i in 40_000 until 42_048) {
                targetData[i] = ((i xor 0x5A) and 0xFF).toByte()
            }

            baseFile.writeBytes(baseData)
            targetFile.writeBytes(targetData)

            BinaryDeltaPatcher.createPatchForTest(
                baseFile = baseFile,
                targetFile = targetFile,
                patchOutFile = patchFile,
                fromVersionCode = 3,
                toVersionCode = 6
            )

            assertTrue("Patch file should exist", patchFile.exists())
            assertTrue(
                "Delta patch (${patchFile.length()}) should be much smaller than target (${targetFile.length()})",
                patchFile.length() < targetFile.length() / 4
            )

            val applyResult = BinaryDeltaPatcher.applyPatch(baseFile, patchFile, rebuiltFile)
            assertTrue("Patch application must succeed", applyResult.isSuccess)
            assertArrayEquals(targetData, rebuiltFile.readBytes())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun deltaPatch_rejectsTamperedBaseFile() {
        val dir = Files.createTempDirectory("omp1_tamper").toFile()
        try {
            val baseFile = File(dir, "base.bin")
            val tamperedBase = File(dir, "tampered.bin")
            val targetFile = File(dir, "target.bin")
            val patchFile = File(dir, "patch.omp")
            val outFile = File(dir, "out.bin")

            val baseData = ByteArray(24 * 1024) { (it % 251).toByte() }
            val targetData = baseData.copyOf().also { it[500] = (it[500].toInt() xor 0xFF).toByte() }
            val wrongBase = baseData.copyOf().also { it[10] = (it[10].toInt() xor 0x0F).toByte() }

            baseFile.writeBytes(baseData)
            targetFile.writeBytes(targetData)
            tamperedBase.writeBytes(wrongBase)

            BinaryDeltaPatcher.createPatchForTest(baseFile, targetFile, patchFile, 4, 5)
            val result = BinaryDeltaPatcher.applyPatch(tamperedBase, patchFile, outFile)
            assertTrue("Tampered base must fail SHA-256 verification", result.isFailure)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun findPatchChain_handlesDirectAndSkippedMultiHopVersions() {
        val chainedCandidates = listOf(
            DeltaPatchCandidate(fromVersionCode = 3, toVersionCode = 4, fromSha256 = "sha3", toSha256 = "sha4", patchUrl = "https://example.com/3_4.omp", sizeBytes = 300_000),
            DeltaPatchCandidate(fromVersionCode = 4, toVersionCode = 5, fromSha256 = "sha4", toSha256 = "sha5", patchUrl = "https://example.com/4_5.omp", sizeBytes = 320_000),
            DeltaPatchCandidate(fromVersionCode = 5, toVersionCode = 6, fromSha256 = "sha5", toSha256 = "sha6", patchUrl = "https://example.com/5_6.omp", sizeBytes = 280_000)
        )

        val multiHop = BinaryDeltaPatcher.findPatchChain(
            installedVersionCode = 3,
            installedBaseSha256 = "sha3",
            targetVersionCode = 6,
            candidates = chainedCandidates
        )
        assertEquals(listOf(3L to 4L, 4L to 5L, 5L to 6L), multiHop.map { it.fromVersionCode to it.toVersionCode })

        val withDirect = chainedCandidates + DeltaPatchCandidate(
            fromVersionCode = 3,
            toVersionCode = 6,
            fromSha256 = "sha3",
            toSha256 = "sha6",
            patchUrl = "https://example.com/3_6.omp",
            sizeBytes = 650_000
        )
        val directChain = BinaryDeltaPatcher.findPatchChain(
            installedVersionCode = 3,
            installedBaseSha256 = "sha3",
            targetVersionCode = 6,
            candidates = withDirect
        )
        assertEquals(1, directChain.size)
        assertEquals(3L, directChain.first().fromVersionCode)
        assertEquals(6L, directChain.first().toVersionCode)

        val alreadyUpToDate = BinaryDeltaPatcher.findPatchChain(6, "sha6", 6, withDirect)
        assertTrue(alreadyUpToDate.isEmpty())
    }

    @Test
    fun resolveEffectiveUpdate_preventsSameVersionMandatoryLoop() {
        val accidentalMandatorySameVersion = AppVersion(
            id = "v_8",
            versionName = "1.0.6",
            versionCode = 8L,
            minSupportedVersionCode = 1L,
            mandatory = true,
            releaseDate = "2026-12-05",
            apkDownloadUrl = "https://github.com/anikdeb163/Om-shiva/releases/latest/download/OmShiva.apk"
        )
        val sameReleaseOnGitHub = GitHubReleaseInfo(
            tagName = "v1.0.6",
            releaseName = "Om Shiva v1.0.6",
            releaseNotes = "Release",
            publishedAt = "2026-12-05T10:00:00Z",
            apkDownloadUrl = "https://github.com/anikdeb163/Om-shiva/releases/latest/download/OmShiva.apk"
        )

        // Installed 1.0.6 (Code 6) or 1.0.7 (Code 7) must NOT trigger update to v1.0.6 again
        assertNull(
            GitHubUpdateChecker.resolveEffectiveUpdate(
                firestoreVersions = listOf(accidentalMandatorySameVersion),
                ghRelease = sameReleaseOnGitHub,
                currentVersionCode = 6L,
                currentVersionName = "1.0.6"
            )
        )
        assertNull(
            GitHubUpdateChecker.resolveEffectiveUpdate(
                firestoreVersions = listOf(accidentalMandatorySameVersion),
                ghRelease = sameReleaseOnGitHub,
                currentVersionCode = 7L,
                currentVersionName = "1.0.7"
            )
        )

        // Genuinely newer version 1.0.8 must still trigger properly
        val newerUpdate = GitHubUpdateChecker.resolveEffectiveUpdate(
            firestoreVersions = listOf(
                accidentalMandatorySameVersion.copy(id = "v_9", versionName = "1.0.8", versionCode = 9L, mandatory = false)
            ),
            ghRelease = sameReleaseOnGitHub,
            currentVersionCode = 7L,
            currentVersionName = "1.0.7"
        )
        assertNotNull(newerUpdate)
        assertEquals("1.0.8", newerUpdate?.versionName)
        assertEquals("1.0.7", GitHubUpdateChecker.suggestNextVersionName("1.0.6"))
    }

    @Test
    fun extractBirthMonthDay_parsesBengaliAndEnglishFormats() {
        assertEquals("12-05", CoreOrgRepository.extractBirthMonthDay("1998-12-05"))
        assertEquals("12-05", CoreOrgRepository.extractBirthMonthDay("05-12-1998"))
        assertEquals("03-19", CoreOrgRepository.extractBirthMonthDay("19/03/2001"))
        assertEquals("12-05", CoreOrgRepository.extractBirthMonthDay("০৫-১২-১৯৯৮"))
        assertEquals("12-05", CoreOrgRepository.extractBirthMonthDay("05 Dec 1996"))
        assertEquals("", CoreOrgRepository.extractBirthMonthDay("not-a-date"))
        assertEquals("", CoreOrgRepository.extractBirthMonthDay(""))
    }
}
