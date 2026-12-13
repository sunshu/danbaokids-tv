package com.danbaokids.tv.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

sealed class UpdateCheckResult {
    data class Available(val info: AppUpdateInfo) : UpdateCheckResult()
    data class UpToDate(val message: String) : UpdateCheckResult()
    data class Failed(val message: String) : UpdateCheckResult()
}

/**
 * 双源应用更新器：
 * 1. 优先检查已绑定的百度网盘（`<根目录>/更新/`、`<根目录>/update/` 及根目录的 `.apk` 安装包）；
 * 2. 若网盘未绑定或无更高版本，再回退检查 GitHub Releases（并支持国内加速下载兜底）。
 */
class AppUpdater(private val repo: MediaRepository) {
    private val gson = Gson()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun checkForUpdate(
        currentVersionName: String,
        settings: AppSettings
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val checkedSources = mutableListOf<String>()
        var lastError: String? = null

        // 1. 优先检查百度网盘
        val tokenResult = repo.ensureValidToken(settings)
        if (tokenResult.isSuccess) {
            val accessToken = tokenResult.getOrThrow().accessToken
            checkedSources += "百度网盘"
            val baiduRes = checkBaiduNetdisk(accessToken, settings.baiduRootDir, currentVersionName)
            baiduRes.onSuccess { info ->
                if (info != null) return@withContext UpdateCheckResult.Available(info)
            }.onFailure { err ->
                lastError = "百度网盘检查失败：${err.message}"
            }
        }

        // 2. 回退检查 GitHub Releases
        val cleanRepo = normalizeGithubRepo(settings.githubUpdateRepo)
        if (cleanRepo.isNotBlank()) {
            checkedSources += "GitHub"
            val ghRes = checkGithubRelease(cleanRepo, currentVersionName)
            ghRes.onSuccess { info ->
                if (info != null) return@withContext UpdateCheckResult.Available(info)
            }.onFailure { err ->
                lastError = if (lastError != null) {
                    "$lastError；GitHub 检查失败：${err.message}"
                } else {
                    "GitHub 检查失败：${err.message}"
                }
            }
        }

        if (checkedSources.isEmpty()) {
            return@withContext UpdateCheckResult.Failed("尚未绑定百度网盘，且未配置 GitHub 仓库")
        }

        if (lastError != null && checkedSources.size == 1) {
            return@withContext UpdateCheckResult.Failed(lastError!!)
        }

        val hint = if (cleanRepo.isBlank()) {
            "当前已是最新版本 v$currentVersionName（已检查百度网盘）"
        } else {
            "当前已是最新版本 v$currentVersionName（已依次检查 ${checkedSources.joinToString("、")}）"
        }
        UpdateCheckResult.UpToDate(hint)
    }

    private suspend fun checkBaiduNetdisk(
        accessToken: String,
        rootDir: String,
        currentVersionName: String
    ): Result<AppUpdateInfo?> = runCatching {
        val cleanRoot = rootDir.trim().trimEnd('/').ifBlank { "/蛋宝儿歌" }
        val candidateDirs = listOf("$cleanRoot/更新", "$cleanRoot/update", cleanRoot)
        val apkEntries = mutableListOf<BaiduNetdiskApi.PanEntry>()

        for (dir in candidateDirs) {
            val entries = repo.api.listDirectoryAll(accessToken, dir, maxPages = 1).getOrDefault(emptyList())
            val apks = entries.filter { !it.isDir && it.serverFilename.endsWith(".apk", ignoreCase = true) }
            apkEntries += apks
            // 若专用更新目录里已有 APK，则直接以更新目录为准
            if (apks.isNotEmpty() && dir != cleanRoot) break
        }

        val best = apkEntries
            .mapNotNull { entry ->
                val ver = extractVersion(entry.serverFilename) ?: return@mapNotNull null
                entry to ver
            }
            .maxWithOrNull { a, b -> compareVersions(a.second, b.second) }
            ?: return@runCatching null

        val (entry, remoteVer) = best
        if (compareVersions(remoteVer, currentVersionName) <= 0) {
            return@runCatching null
        }

        AppUpdateInfo(
            versionName = remoteVer,
            fileName = entry.serverFilename,
            sizeBytes = entry.size,
            releaseNotes = "在百度网盘检测到新版本安装包（${entry.serverFilename}），国内直连高速下载。",
            source = UpdateSource.BAIDU_NETDISK,
            baiduFsId = entry.fsId
        )
    }

    private fun checkGithubRelease(
        ownerRepo: String,
        currentVersionName: String
    ): Result<AppUpdateInfo?> = runCatching {
        // 1. 优先尝试 GitHub REST API（含完整 Release Notes 与文件大小）
        val apiAttempt = runCatching { checkGithubViaApi(ownerRepo, currentVersionName) }
        if (apiAttempt.isSuccess) return@runCatching apiAttempt.getOrNull()

        // 2. API 遇到 403 限流或网络异常时，自动回退至网页 302 跳转 + expanded_assets 解析（无限流、国内直连可用）
        checkGithubViaWebFallback(ownerRepo, currentVersionName)
    }

    private fun checkGithubViaApi(
        ownerRepo: String,
        currentVersionName: String
    ): AppUpdateInfo? {
        val apiUrl = "https://api.github.com/repos/$ownerRepo/releases/latest"
        val req = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "DanbaoKids-TV")
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val text = resp.body?.string().orEmpty()
            val json = gson.fromJson(text, JsonObject::class.java)
            val tagName = json.get("tag_name")?.asString?.trim().orEmpty()
            val remoteVer = extractVersion(tagName) ?: return null
            if (compareVersions(remoteVer, currentVersionName) <= 0) {
                return null
            }

            val assets = json.getAsJsonArray("assets") ?: return null
            var apkName = ""
            var downloadUrl = ""
            var sizeBytes = 0L
            for (el in assets) {
                val obj = el.asJsonObject
                val name = obj.get("name")?.asString.orEmpty()
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkName = name
                    downloadUrl = obj.get("browser_download_url")?.asString.orEmpty()
                    sizeBytes = obj.get("size")?.asLong ?: 0L
                    break
                }
            }
            if (downloadUrl.isBlank()) return null

            val notes = json.get("body")?.asString?.trim().orEmpty()
                .ifBlank { "GitHub 发布新版本 v$remoteVer" }
            return AppUpdateInfo(
                versionName = remoteVer,
                fileName = apkName,
                downloadUrl = downloadUrl,
                sizeBytes = sizeBytes,
                releaseNotes = notes,
                source = UpdateSource.GITHUB
            )
        }
    }

    private fun checkGithubViaWebFallback(
        ownerRepo: String,
        currentVersionName: String
    ): AppUpdateInfo? {
        val noRedirectClient = httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        val latestReq = Request.Builder()
            .url("https://github.com/$ownerRepo/releases/latest")
            .header("User-Agent", "DanbaoKids-TV")
            .get()
            .build()

        val tagName = noRedirectClient.newCall(latestReq).execute().use { resp ->
            val loc = resp.header("Location").orEmpty()
            if (loc.contains("/releases/tag/")) {
                loc.substringAfter("/releases/tag/").substringBefore("?").trim()
            } else {
                ""
            }
        }
        if (tagName.isBlank()) return null

        val remoteVer = extractVersion(tagName) ?: return null
        if (compareVersions(remoteVer, currentVersionName) <= 0) return null

        // 解析该 tag 下的实际 .apk 下载路径
        val assetsReq = Request.Builder()
            .url("https://github.com/$ownerRepo/releases/expanded_assets/$tagName")
            .header("User-Agent", "DanbaoKids-TV")
            .get()
            .build()

        val apkPath = httpClient.newCall(assetsReq).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val html = resp.body?.string().orEmpty()
            Regex("href=\"([^\"]+\\.apk)\"", RegexOption.IGNORE_CASE).find(html)?.groupValues?.getOrNull(1).orEmpty()
        }
        if (apkPath.isBlank()) return null

        val fullUrl = if (apkPath.startsWith("http")) apkPath else "https://github.com$apkPath"
        val fileName = fullUrl.substringAfterLast('/')
        return AppUpdateInfo(
            versionName = remoteVer,
            fileName = fileName,
            downloadUrl = fullUrl,
            releaseNotes = "检测到 GitHub 新版本 v$remoteVer，支持国内加速下载升级。",
            source = UpdateSource.GITHUB
        )
    }

    suspend fun downloadApk(
        context: Context,
        info: AppUpdateInfo,
        settings: AppSettings,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // 清理旧的缓存 APK，释放电视存储空间
            updateDir.listFiles()?.forEach { it.delete() }
            val targetFile = File(updateDir, "danbao-update-${info.versionName}.apk")

            val urlsToTry: List<Pair<String, String?>> = when (info.source) {
                UpdateSource.BAIDU_NETDISK -> {
                    val auth = repo.ensureValidToken(settings).getOrThrow()
                    val freshUrl = repo.api.resolveFileDownloadUrl(auth.accessToken, info.baiduFsId).getOrThrow()
                    listOf(freshUrl to BaiduNetdiskApi.PAN_USER_AGENT)
                }
                UpdateSource.GITHUB -> {
                    listOf(
                        "https://ghfast.top/${info.downloadUrl}" to "DanbaoKids-TV",
                        "https://gh-proxy.com/${info.downloadUrl}" to "DanbaoKids-TV",
                        info.downloadUrl to "DanbaoKids-TV"
                    )
                }
            }

            var lastErr: Throwable? = null
            for ((url, ua) in urlsToTry) {
                val attempt = runCatching {
                    streamDownloadToFile(url, ua, targetFile, info.sizeBytes, onProgress)
                }
                if (attempt.isSuccess) return@runCatching targetFile
                lastErr = attempt.exceptionOrNull()
                targetFile.delete()
            }
            throw (lastErr ?: IllegalStateException("安装包下载失败"))
        }
    }

    private fun streamDownloadToFile(
        url: String,
        userAgent: String?,
        targetFile: File,
        expectedSize: Long,
        onProgress: (Long, Long) -> Unit
    ) {
        val reqBuilder = Request.Builder().url(url).get()
        if (!userAgent.isNullOrBlank()) {
            reqBuilder.header("User-Agent", userAgent)
        }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) error("下载失败 (HTTP ${resp.code})")
            val body = resp.body ?: error("空响应体")
            val total = body.contentLength().takeIf { it > 0L } ?: expectedSize
            var downloaded = 0L
            var lastReportMs = 0L

            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buf = ByteArray(32 * 1024)
                    var firstRead = true
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        if (firstRead) {
                            firstRead = false
                            // 校验 APK/ZIP 文件头 (PK)，避免把错误 HTML 页当作 APK 安装
                            if (read < 2 || buf[0] != 0x50.toByte() || buf[1] != 0x4B.toByte()) {
                                error("下载内容不是有效的 APK 安装包")
                            }
                        }
                        output.write(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportMs >= 120L || (total > 0L && downloaded >= total)) {
                            lastReportMs = now
                            onProgress(downloaded, total)
                        }
                    }
                    output.flush()
                }
            }
            if (downloaded < 100_000L) {
                error("安装包体积异常（${downloaded} 字节）")
            }
            onProgress(downloaded, total.coerceAtLeast(downloaded))
        }
    }

    fun installApk(context: Context, apkFile: File): Result<Unit> = runCatching {
        // Android 8.0+ 若尚未授予「安装未知应用」权限，引导打开系统授权开关
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(permIntent) }
            error("请先在系统设置中开启「允许安装未知应用」，返回后再点一次「立即安装」")
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    companion object {
        fun normalizeGithubRepo(raw: String): String {
            val s = raw.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .removeSuffix(".git")
                .trim('/')
            val parts = s.split('/').filter { it.isNotBlank() }
            return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else ""
        }

        fun extractVersion(text: String): String? {
            val match = Regex("[vV]?(\\d+\\.\\d+(?:\\.\\d+)?)").find(text) ?: return null
            return match.groupValues[1]
        }

        fun compareVersions(v1: String, v2: String): Int {
            val p1 = v1.trimStart('v', 'V').split('.').map { it.toIntOrNull() ?: 0 }
            val p2 = v2.trimStart('v', 'V').split('.').map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(p1.size, p2.size)
            for (i in 0 until maxLen) {
                val a = p1.getOrElse(i) { 0 }
                val b = p2.getOrElse(i) { 0 }
                if (a != b) return a.compareTo(b)
            }
            return 0
        }
    }
}
