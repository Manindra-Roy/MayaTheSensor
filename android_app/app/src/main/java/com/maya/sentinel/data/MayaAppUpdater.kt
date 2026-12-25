package com.maya.sentinel.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.maya.sentinel.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class AppUpdateRelease(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val publishedAt: String,
    val apkFileName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val checksumAssetUrl: String?
)

enum class AppUpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    DOWNLOADING,
    VERIFYING,
    READY_TO_INSTALL,
    AWAITING_PERMISSION,
    ERROR
}

data class AppUpdateUiState(
    val status: AppUpdateStatus = AppUpdateStatus.IDLE,
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    val availableRelease: AppUpdateRelease? = null,
    val downloadProgress: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApkPath: String? = null,
    val sha256Verified: Boolean = false,
    val lastCheckedMs: Long = 0L,
    val autoCheckEnabled: Boolean = true,
    val showPromptDialog: Boolean = false,
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val pendingInstallRequestId: Long = 0L
)

class MayaAppUpdater(
    private val repoSlug: String = BuildConfig.GITHUB_REPO
) {
    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun releasesPageUrl(): String = "https://github.com/$repoSlug/releases"

    suspend fun checkForUpdate(currentVersion: String): Result<AppUpdateRelease?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("https://api.github.com/repos/$repoSlug/releases/latest")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "MAYA-Sentinel-Android/$currentVersion")
                    .header("Cache-Control", "no-cache")
                    .get()
                    .build()

                apiClient.newCall(req).execute().use { resp ->
                    when {
                        resp.code == 404 -> return@runCatching null
                        resp.code == 403 || resp.code == 429 -> {
                            error("GitHub API rate limit reached. Try again later.")
                        }
                        !resp.isSuccessful -> {
                            error("GitHub check failed (HTTP ${resp.code})")
                        }
                    }
                    val body = resp.body?.string() ?: error("Empty response from GitHub")
                    val release = parseLatestReleaseJson(body) ?: return@runCatching null
                    if (isNewerVersion(release.versionName, currentVersion)) release else null
                }
            }
        }

    suspend fun downloadApk(
        context: Context,
        release: AppUpdateRelease,
        onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit,
        onVerifying: () -> Unit
    ): Result<Pair<File, Boolean>> = withContext(Dispatchers.IO) {
        if (!isTrustedGitHubUrl(release.apkDownloadUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Untrusted update URL"))
        }

        val updatesDir = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }
        val safeName = release.apkFileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "maya-update.apk" }
        val finalFile = File(updatesDir, safeName)
        val partFile = File(updatesDir, "$safeName.part")

        runCatching {
            val expectedSha256 = release.checksumAssetUrl
                ?.takeIf { isTrustedGitHubUrl(it) }
                ?.let { url ->
                    runCatching { fetchChecksumsAndExtract(url, release.apkFileName) }.getOrNull()
                }

            val req = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "MAYA-Sentinel-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            if (partFile.exists()) partFile.delete()

            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var total = release.apkSizeBytes

            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Download failed (HTTP ${resp.code})")
                }
                val body = resp.body ?: error("Empty APK response")
                val contentLen = body.contentLength()
                if (contentLen > 0L) {
                    total = contentLen
                }

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var lastPct = -1
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            val pct = if (total > 0L) {
                                ((downloaded * 100L) / total).toInt().coerceIn(0, 99)
                            } else {
                                0
                            }
                            if (pct != lastPct || total <= 0L) {
                                lastPct = pct
                                onProgress(pct, downloaded, total)
                            }
                        }
                        output.flush()
                    }
                }
            }

            onVerifying()
            if (downloaded <= 0L || !partFile.exists() || partFile.length() <= 0L) {
                partFile.delete()
                error("Downloaded APK is empty")
            }

            val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
            if (expectedSha256 != null && !actualSha256.equals(expectedSha256, ignoreCase = true)) {
                partFile.delete()
                error("SHA-256 verification failed! Expected $expectedSha256")
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            onProgress(100, downloaded, downloaded)
            finalFile to (expectedSha256 != null)
        }.onFailure {
            if (partFile.exists()) partFile.delete()
        }
    }

    private fun fetchChecksumsAndExtract(checksumUrl: String, assetFileName: String): String? {
        val req = Request.Builder()
            .url(checksumUrl)
            .header("User-Agent", "MAYA-Sentinel-Android/${BuildConfig.VERSION_NAME}")
            .get()
            .build()
        return apiClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val text = resp.body?.string() ?: return@use null
            parseSha256ForAsset(text, assetFileName)
        }
    }

    fun getCachedApkFile(context: Context, release: AppUpdateRelease): File? {
        val updatesDir = File(context.cacheDir, UPDATES_DIR)
        val safeName = release.apkFileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "maya-update.apk" }
        val file = File(updatesDir, safeName)
        return file.takeIf { it.exists() && it.isFile && it.length() > 100_000L }
    }

    fun cleanupStaleApks(context: Context) {
        runCatching {
            val updatesDir = File(context.cacheDir, UPDATES_DIR)
            if (updatesDir.exists()) {
                updatesDir.listFiles()?.forEach { file ->
                    if (file.isFile) file.delete()
                }
            }
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun buildUnknownSourcesSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )

    fun buildInstallIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    companion object {
        private const val UPDATES_DIR = "updates"
        private val SHA256_LINE_REGEX = Regex("^\\s*([0-9a-fA-F]{64})\\s+\\*?(.+?)\\s*$")

        fun normalizeVersion(raw: String): String {
            return raw.trim().removePrefix("v").removePrefix("V").trim()
        }

        fun compareVersions(a: String, b: String): Int {
            val normA = normalizeVersion(a).substringBefore('+')
            val normB = normalizeVersion(b).substringBefore('+')

            val coreA = normA.substringBefore('-')
            val coreB = normB.substringBefore('-')
            val preA = normA.substringAfter('-', "")
            val preB = normB.substringAfter('-', "")

            val partsA = coreA.split('.').map { it.toIntOrNull() ?: 0 }
            val partsB = coreB.split('.').map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(partsA.size, partsB.size)

            for (i in 0 until maxLen) {
                val segA = partsA.getOrElse(i) { 0 }
                val segB = partsB.getOrElse(i) { 0 }
                if (segA != segB) return segA.compareTo(segB)
            }

            if (preA.isEmpty() && preB.isEmpty()) return 0
            if (preA.isEmpty()) return 1 // stable > prerelease
            if (preB.isEmpty()) return -1 // prerelease < stable

            val prePartsA = preA.split('.')
            val prePartsB = preB.split('.')
            val preMax = maxOf(prePartsA.size, prePartsB.size)
            for (i in 0 until preMax) {
                val pa = prePartsA.getOrNull(i) ?: return -1
                val pb = prePartsB.getOrNull(i) ?: return 1
                val na = pa.toIntOrNull()
                val nb = pb.toIntOrNull()
                val cmp = if (na != null && nb != null) na.compareTo(nb) else pa.compareTo(pb)
                if (cmp != 0) return cmp
            }
            return 0
        }

        fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
            return compareVersions(remoteVersion, currentVersion) > 0
        }

        fun isTrustedGitHubUrl(url: String): Boolean {
            if (url.isBlank()) return false
            val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            if (uri.userInfo != null) return false
            val host = uri.host?.lowercase(Locale.US) ?: return false
            return host == "github.com" ||
                host == "api.github.com" ||
                host.endsWith(".github.com") ||
                host.endsWith(".githubusercontent.com")
        }

        fun parseLatestReleaseJson(jsonStr: String): AppUpdateRelease? {
            val root = runCatching { JSONObject(jsonStr) }.getOrNull() ?: return null
            if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) {
                return null
            }

            val tagName = root.optString("tag_name", "").trim()
            if (tagName.isEmpty()) return null
            val versionName = normalizeVersion(tagName)
            if (versionName.isEmpty()) return null

            val assets = root.optJSONArray("assets") ?: return null
            var preferredApk: Triple<String, String, Long>? = null
            var fallbackApk: Triple<String, String, Long>? = null
            var checksumUrl: String? = null

            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "").trim()
                val url = asset.optString("browser_download_url", "").trim()
                val size = asset.optLong("size", 0L).coerceAtLeast(0L)
                if (name.isEmpty() || !isTrustedGitHubUrl(url)) continue

                if (name.equals("SHA256SUMS.txt", ignoreCase = true)) {
                    checksumUrl = url
                } else if (name.endsWith(".apk", ignoreCase = true)) {
                    if (name.contains("release", ignoreCase = true) && preferredApk == null) {
                        preferredApk = Triple(name, url, size)
                    } else if (fallbackApk == null) {
                        fallbackApk = Triple(name, url, size)
                    }
                }
            }

            val selectedApk = preferredApk ?: fallbackApk ?: return null
            val rawHtmlUrl = root.optString("html_url", "").trim()
            val safeHtmlUrl = if (isTrustedGitHubUrl(rawHtmlUrl)) rawHtmlUrl else ""

            return AppUpdateRelease(
                tagName = tagName,
                versionName = versionName,
                title = root.optString("name", tagName).ifBlank { tagName },
                releaseNotes = root.optString("body", "").trim(),
                htmlUrl = safeHtmlUrl,
                publishedAt = root.optString("published_at", "").trim(),
                apkFileName = selectedApk.first,
                apkDownloadUrl = selectedApk.second,
                apkSizeBytes = selectedApk.third,
                checksumAssetUrl = checksumUrl
            )
        }

        fun parseSha256ForAsset(checksumsContent: String, assetFileName: String): String? {
            if (checksumsContent.isBlank() || assetFileName.isBlank()) return null
            val cleaned = checksumsContent.removePrefix("\uFEFF")
            for (line in cleaned.lineSequence()) {
                val match = SHA256_LINE_REGEX.matchEntire(line) ?: continue
                val hash = match.groupValues[1].lowercase(Locale.US)
                val pathPart = match.groupValues[2].trim()
                val fileName = pathPart.substringAfterLast('/').substringAfterLast('\\')
                if (fileName == assetFileName) {
                    return hash
                }
            }
            return null
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            return when {
                mb >= 1.0 -> String.format(Locale.US, "%.2f MB", mb)
                kb >= 1.0 -> String.format(Locale.US, "%.1f KB", kb)
                else -> "$bytes B"
            }
        }
    }
}
