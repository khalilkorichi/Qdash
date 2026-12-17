package com.qdash.data.update

import java.io.File
import java.security.MessageDigest

/**
 * Result of verifying a downloaded APK file before installation.
 */
sealed class ApkVerificationResult {
    object Valid : ApkVerificationResult()
    object MalformedExpectedHash : ApkVerificationResult()
    object MissingOrEmpty : ApkVerificationResult()
    object InvalidApkArchive : ApkVerificationResult()
    data class WrongPackageName(val actualPackage: String?) : ApkVerificationResult()
    data class HashMismatch(val expected: String, val actual: String) : ApkVerificationResult()

    val isValid: Boolean get() = this is Valid

    fun toArabicMessage(): String = when (this) {
        is Valid -> "تم التحقق من سلامة الملف بنجاح."
        is MalformedExpectedHash -> "البصمة الرقمية (SHA-256) المعلنة للتحديث غير صالحة."
        is MissingOrEmpty -> "ملف التحديث مفقود أو فارغ."
        is InvalidApkArchive -> "ملف التحديث المحمّل غير مكتمل أو تالف (حزمة APK غير صالحة)."
        is WrongPackageName -> "ملف التحديث لا يطابق حزمة تطبيق قداشّ."
        is HashMismatch -> "فشل التحقق من بصمة الأمان SHA-256 (تضارب في سلامة الملف)."
    }
}

/**
 * Pure, deterministic helpers for update integrity, SHA-256 parsing,
 * per-hash temp file naming, version comparison, and CDN fallback URLs.
 */
object UpdateIntegrityHelper {

    private val strictSha256Regex = Regex("^[a-f0-9]{64}$")
    // Tolerates both plain ("SHA-256: <hex>") and Markdown-formatted ("**SHA-256**: `<hex>`") release notes
    private val flexibleReleaseShaRegex = Regex(
        pattern = "(?i)sha-?256[*_`\\s]*[:=][*_`\\s]*([a-f0-9]{64})"
    )

    fun normalizeSha256(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw
            .trim()
            .removePrefix("sha256:")
            .removePrefix("SHA256:")
            .trim(' ', '`', '*', '"', '\'')
            .lowercase()
        return cleaned.takeIf { strictSha256Regex.matches(it) }
    }

    /**
     * Resolves SHA-256 from a GitHub Release, preferring GitHub's native cryptographic
     * asset digest and falling back to resilient release body parsing.
     */
    fun extractSha256FromRelease(assetDigest: String?, releaseBody: String?): String? {
        normalizeSha256(assetDigest)?.let { return it }
        if (releaseBody.isNullOrBlank()) return null
        return releaseBody
            .lineSequence()
            .mapNotNull { line -> flexibleReleaseShaRegex.find(line)?.groupValues?.getOrNull(1) }
            .mapNotNull { normalizeSha256(it) }
            .firstOrNull()
    }

    fun computeFileSha256(file: File): String? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(16 * 1024)
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    digest.update(buffer, 0, bytesRead)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    /**
     * Scopes partial download files strictly by expected SHA-256 prefix so stale
     * temp files from older versions can NEVER be resumed/appended onto a new APK.
     */
    fun tempPartFileName(expectedSha256: String, versionName: String): String {
        val norm = normalizeSha256(expectedSha256)
        val suffix = norm?.take(12) ?: versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return "Qdash-update-$suffix.part"
    }

    fun cleanupStaleTempFiles(cacheDir: File, keepFileName: String? = null) {
        val legacyFile = File(cacheDir, "Qdash-update-temp.apk")
        if (legacyFile.exists() && legacyFile.name != keepFileName) {
            legacyFile.delete()
        }
        cacheDir.listFiles { f ->
            f.isFile &&
                f.name.startsWith("Qdash-update-") &&
                (f.name.endsWith(".part") || f.name.endsWith(".apk")) &&
                f.name != keepFileName
        }?.forEach { it.delete() }
    }

    fun buildFallbackReleaseApkUrl(versionName: String): String {
        val clean = versionName.removePrefix("v").trim()
        return "https://github.com/khalilkorichi/Qdash/releases/download/v$clean/app-release.apk"
    }

    fun appendCacheBuster(url: String, timestamp: Long = System.currentTimeMillis()): String {
        val sep = if (url.contains("?")) "&" else "?"
        return "$url${sep}_cb=$timestamp"
    }

    fun extractVersionCodeFallback(versionName: String): Int {
        val lastNum = versionName
            .removePrefix("v")
            .trim()
            .split(".")
            .lastOrNull()
            ?.toIntOrNull()
        return lastNum?.takeIf { it > 0 } ?: 1
    }

    fun isVersionNewer(local: String, remote: String): Boolean {
        val localParts = local.removePrefix("v").trim().split(".").map { it.toIntOrNull() ?: 0 }
        val remoteParts = remote.removePrefix("v").trim().split(".").map { it.toIntOrNull() ?: 0 }
        val maxLength = maxOf(localParts.size, remoteParts.size)
        for (i in 0 until maxLength) {
            val localVal = localParts.getOrElse(i) { 0 }
            val remoteVal = remoteParts.getOrElse(i) { 0 }
            if (remoteVal > localVal) return true
            if (localVal > remoteVal) return false
        }
        return false
    }

    /**
     * Checks whether a remote release is newer than the currently installed build.
     * Same-version comparison by [remoteIdentity] only accepts sequential manifest identities
     * (< 1e9) so epoch-millisecond timestamps from the GitHub Releases fallback never trigger
     * false updates once the matching version is already installed.
     */
    fun isUpdateNewer(
        localVersionCode: Int,
        localVersionName: String,
        localIdentity: Long,
        remoteVersionCode: Int,
        remoteVersionName: String,
        remoteIdentity: Long,
        allowSameVersionIdentity: Boolean = true
    ): Boolean {
        if (remoteVersionCode > localVersionCode) return true
        if (isVersionNewer(localVersionName, remoteVersionName)) return true
        if (!allowSameVersionIdentity) return false
        val sameVersion = remoteVersionName.removePrefix("v").trim() ==
            localVersionName.removePrefix("v").trim()
        return sameVersion &&
            remoteIdentity in 1L..999_999_999L &&
            remoteIdentity > localIdentity
    }
}
