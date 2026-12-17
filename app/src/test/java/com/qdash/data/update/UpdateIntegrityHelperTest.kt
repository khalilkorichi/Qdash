package com.qdash.data.update

import com.qdash.domain.model.UpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UpdateIntegrityHelperTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val validHashA = "ddb1315cae47f78bd4340876bfb983fd0a377d9eb9927202cbc6bc54f18cb797"
    private val validHashB = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"

    @Test
    fun normalizeSha256_handlesPrefixUppercaseAndBackticks() {
        assertEquals(validHashA, UpdateIntegrityHelper.normalizeSha256("sha256:${validHashA.uppercase()}"))
        assertEquals(validHashA, UpdateIntegrityHelper.normalizeSha256("  `$validHashA`  "))
        assertNull(UpdateIntegrityHelper.normalizeSha256("not-a-hash"))
        assertNull(UpdateIntegrityHelper.normalizeSha256(""))
        assertNull(UpdateIntegrityHelper.normalizeSha256(null))
    }

    @Test
    fun extractSha256FromRelease_prefersNativeAssetDigestAndHandlesMarkdownBody() {
        // 1. Prefers GitHub's native asset digest over body text
        val fromDigest = UpdateIntegrityHelper.extractSha256FromRelease(
            assetDigest = "sha256:$validHashA",
            releaseBody = "SHA-256: $validHashB"
        )
        assertEquals(validHashA, fromDigest)

        // 2. Handles plain release notes body
        val fromPlain = UpdateIntegrityHelper.extractSha256FromRelease(
            assetDigest = null,
            releaseBody = "Release notes\nSHA-256: $validHashA\nsha256 = $validHashA"
        )
        assertEquals(validHashA, fromPlain)

        // 3. Handles Markdown-formatted bold/backtick body
        val fromMarkdown = UpdateIntegrityHelper.extractSha256FromRelease(
            assetDigest = null,
            releaseBody = "- **SHA-256**: `${validHashB.uppercase()}`"
        )
        assertEquals(validHashB, fromMarkdown)

        // 4. Returns null if missing
        assertNull(UpdateIntegrityHelper.extractSha256FromRelease(null, "No hash here"))
    }

    @Test
    fun tempPartFileName_isolatesDifferentVersionsAndCleansStaleFiles() {
        val partA = UpdateIntegrityHelper.tempPartFileName(validHashA, "1.0.0.120")
        val partB = UpdateIntegrityHelper.tempPartFileName(validHashB, "1.0.0.121")
        assertNotEquals(partA, partB)
        assertTrue(partA.endsWith(".part"))

        val cacheDir = tempFolder.newFolder("cache")
        val legacyFile = File(cacheDir, "Qdash-update-temp.apk").apply { writeText("old-apk") }
        val stalePart = File(cacheDir, partA).apply { writeText("old-part") }
        val activePart = File(cacheDir, partB).apply { writeText("new-part") }
        val unrelated = File(cacheDir, "other.tmp").apply { writeText("keep") }

        UpdateIntegrityHelper.cleanupStaleTempFiles(cacheDir, keepFileName = partB)

        assertFalse(legacyFile.exists())
        assertFalse(stalePart.exists())
        assertTrue(activePart.exists())
        assertTrue(unrelated.exists())
    }

    @Test
    fun computeFileSha256_computesExactDigest() {
        val file = tempFolder.newFile("sample.bin")
        file.writeBytes("qdash-update-test".toByteArray(Charsets.UTF_8))
        val digest = UpdateIntegrityHelper.computeFileSha256(file)
        assertEquals(64, digest?.length)
        assertEquals(digest, UpdateIntegrityHelper.computeFileSha256(file))
    }

    @Test
    fun urlAndVersionHelpers_workReliably() {
        assertEquals(
            "https://github.com/khalilkorichi/Qdash/releases/download/v1.0.0.121/app-release.apk",
            UpdateIntegrityHelper.buildFallbackReleaseApkUrl("v1.0.0.121")
        )
        assertEquals(
            "https://example.com/app.apk?v=121&_cb=999",
            UpdateIntegrityHelper.appendCacheBuster("https://example.com/app.apk?v=121", 999L)
        )
        assertEquals(
            "https://example.com/app.apk?_cb=999",
            UpdateIntegrityHelper.appendCacheBuster("https://example.com/app.apk", 999L)
        )
        assertEquals(121, UpdateIntegrityHelper.extractVersionCodeFallback("v1.0.0.121"))
        assertTrue(UpdateIntegrityHelper.isVersionNewer("1.0.0.120", "1.0.0.121"))
        assertFalse(UpdateIntegrityHelper.isVersionNewer("1.0.0.121", "1.0.0.121"))
        assertFalse(UpdateIntegrityHelper.isVersionNewer("1.0.0.121", "1.0.0.120"))
    }

    @Test
    fun isUpdateNewer_handlesVersionCodeIdentityAndEpochFallback() {
        assertTrue(UpdateIntegrityHelper.isUpdateNewer(123, "1.0.0.123", 224L, 124, "1.0.0.124", 225L))
        assertTrue(UpdateIntegrityHelper.isUpdateNewer(124, "1.0.0.124", 225L, 124, "1.0.0.124", 226L))
        assertFalse(UpdateIntegrityHelper.isUpdateNewer(124, "1.0.0.124", 225L, 124, "1.0.0.124", 225L))
        assertFalse(UpdateIntegrityHelper.isUpdateNewer(125, "1.0.0.125", 226L, 124, "1.0.0.124", 225L))
        // Epoch-millisecond identity from GitHub Releases fallback must never falsely trigger same-version update
        assertFalse(UpdateIntegrityHelper.isUpdateNewer(125, "1.0.0.125", 226L, 125, "1.0.0.125", 1_797_470_347_000L))
        assertTrue(UpdateIntegrityHelper.isUpdateNewer(124, "1.0.0.124", 225L, 125, "1.0.0.125", 1_797_470_347_000L))
        assertFalse(
            UpdateIntegrityHelper.isUpdateNewer(
                124, "1.0.0.124", 225L, 124, "1.0.0.124", 226L, allowSameVersionIdentity = false
            )
        )
        assertTrue(UpdateIntegrityHelper.isUpdateNewer(125, "1.0.0.125", 226L, 126, "1.0.0.126", 227L))
        assertFalse(UpdateIntegrityHelper.isUpdateNewer(126, "1.0.0.126", 227L, 126, "1.0.0.126", 227L))
        assertFalse(UpdateIntegrityHelper.isUpdateNewer(126, "1.0.0.126", 227L, 126, "1.0.0.126", 1_797_480_000_000L))
    }

    @Test
    fun repositoryCachePolicy_preventsDowngradeAndRetainsOnApiFailureOrGraceWindow() {
        val v125 = UpdateInfo(true, 125, "1.0.0.125", 226L, "https://example.com/125.apk", 100L, validHashA, false, "125")
        val v126Fallback = UpdateInfo(true, 126, "1.0.0.126", 1_797_480_000_000L, "https://example.com/126-gh.apk", 100L, validHashB, false, "raw")
        val v126Manifest = UpdateInfo(true, 126, "1.0.0.126", 227L, "https://example.com/126.apk", 100L, validHashB, false, "arabic")

        assertEquals(v126Manifest, UpdateRepositoryImpl.pickPreferredUpdate(v125, v126Manifest))
        assertEquals(v126Manifest, UpdateRepositoryImpl.pickPreferredUpdate(v126Manifest, v125))
        assertEquals(v126Manifest, UpdateRepositoryImpl.pickPreferredUpdate(v126Manifest, v126Fallback))
        assertEquals(v126Manifest, UpdateRepositoryImpl.pickPreferredUpdate(v126Fallback, v126Manifest))

        assertTrue(UpdateRepositoryImpl.shouldRetainCachedOnNoUpdate(v126Manifest, cachedAgeMs = 99_999_999L, releaseConfirmedNoUpdate = false))
        assertTrue(UpdateRepositoryImpl.shouldRetainCachedOnNoUpdate(v126Manifest, cachedAgeMs = 60_000L, releaseConfirmedNoUpdate = true))
        assertFalse(UpdateRepositoryImpl.shouldRetainCachedOnNoUpdate(v126Manifest, cachedAgeMs = UpdateRepositoryImpl.CDN_PROPAGATION_GRACE_MS, releaseConfirmedNoUpdate = true))
        assertFalse(UpdateRepositoryImpl.shouldRetainCachedOnNoUpdate(null, cachedAgeMs = 1_000L, releaseConfirmedNoUpdate = false))
    }
}
