package com.danbaokids.tv.data

import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class BaiduNetdiskApi {
    private val gson = Gson()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun requestDeviceCode(appKey: String): Result<DeviceCodeSession> = withContext(Dispatchers.IO) {
        runCatching {
            require(appKey.isNotBlank()) { "请先配置百度网盘 AppKey" }
            val url = "https://openapi.baidu.com/oauth/2.0/device/code".toHttpUrl().newBuilder()
                .addQueryParameter("response_type", "device_code")
                .addQueryParameter("client_id", appKey.trim())
                .addQueryParameter("scope", "basic,netdisk")
                .build()

            val body = executeJson(url.toString())
            checkOAuthError(body)

            DeviceCodeSession(
                deviceCode = body.get("device_code")?.asString ?: error("未返回 device_code"),
                userCode = body.get("user_code")?.asString ?: "",
                verificationUrl = body.get("verification_url")?.asString ?: "https://openapi.baidu.com/device",
                qrcodeUrl = body.get("qrcode_url")?.asString ?: "",
                expiresInSec = body.get("expires_in")?.asInt ?: 300,
                intervalSec = (body.get("interval")?.asInt ?: 5).coerceAtLeast(3)
            )
        }
    }

    sealed class PollResult {
        data object Pending : PollResult()
        data class Authorized(val auth: BaiduAuthState) : PollResult()
        data class Failed(val message: String) : PollResult()
    }

    suspend fun pollDeviceToken(
        deviceCode: String,
        appKey: String,
        secretKey: String
    ): PollResult = withContext(Dispatchers.IO) {
        try {
            val url = "https://openapi.baidu.com/oauth/2.0/token".toHttpUrl().newBuilder()
                .addQueryParameter("grant_type", "device_token")
                .addQueryParameter("code", deviceCode)
                .addQueryParameter("client_id", appKey.trim())
                .addQueryParameter("client_secret", secretKey.trim())
                .build()

            val body = executeJson(url.toString())
            val err = body.get("error")?.asString
            if (err != null) {
                return@withContext when (err) {
                    "authorization_pending", "slow_down" -> PollResult.Pending
                    "expired_token" -> PollResult.Failed("二维码已过期，请刷新重试")
                    else -> PollResult.Failed(body.get("error_description")?.asString ?: "授权失败: $err")
                }
            }

            val accessToken = body.get("access_token")?.asString ?: return@withContext PollResult.Failed("未获取到 access_token")
            val refreshToken = body.get("refresh_token")?.asString ?: ""
            val expiresIn = body.get("expires_in")?.asLong ?: (30L * 24 * 3600)
            val userInfo = runCatching { fetchUserInfo(accessToken) }.getOrNull()

            PollResult.Authorized(
                BaiduAuthState(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
                    userName = userInfo?.first ?: "百度网盘用户",
                    vipType = userInfo?.second ?: 0
                )
            )
        } catch (e: Exception) {
            PollResult.Failed(e.message ?: "网络请求异常")
        }
    }

    suspend fun refreshAccessToken(
        refreshToken: String,
        appKey: String,
        secretKey: String
    ): Result<BaiduAuthState> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://openapi.baidu.com/oauth/2.0/token".toHttpUrl().newBuilder()
                .addQueryParameter("grant_type", "refresh_token")
                .addQueryParameter("refresh_token", refreshToken)
                .addQueryParameter("client_id", appKey.trim())
                .addQueryParameter("client_secret", secretKey.trim())
                .build()

            val body = executeJson(url.toString())
            checkOAuthError(body)

            val newAccess = body.get("access_token")?.asString ?: error("刷新令牌失败")
            val newRefresh = body.get("refresh_token")?.asString ?: refreshToken
            val expiresIn = body.get("expires_in")?.asLong ?: (30L * 24 * 3600)
            val userInfo = runCatching { fetchUserInfo(newAccess) }.getOrNull()

            BaiduAuthState(
                accessToken = newAccess,
                refreshToken = newRefresh,
                expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
                userName = userInfo?.first ?: "百度网盘用户",
                vipType = userInfo?.second ?: 0
            )
        }
    }

    private fun fetchUserInfo(accessToken: String): Pair<String, Int> {
        val url = "https://pan.baidu.com/rest/2.0/xpan/nas".toHttpUrl().newBuilder()
            .addQueryParameter("method", "uinfo")
            .addQueryParameter("access_token", accessToken)
            .build()
        val body = executeJson(url.toString())
        val name = body.get("baidu_name")?.asString?.ifBlank { body.get("netdisk_name")?.asString } ?: "百度网盘用户"
        val vip = body.get("vip_type")?.asInt ?: 0
        return name to vip
    }

    data class PanEntry(
        val fsId: Long,
        val path: String,
        val serverFilename: String,
        val isDir: Boolean,
        val size: Long,
        val thumbUrl: String?
    )

    /**
     * 分页读取完整目录（支持 1244 首贝乐虎儿歌等超大文件夹），并按自然数字顺序排列。
     */
    suspend fun listDirectoryAll(
        accessToken: String,
        dirPath: String,
        maxPages: Int = 5
    ): Result<List<PanEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = if (dirPath.startsWith("/")) dirPath.trimEnd('/').ifBlank { "/" } else "/$dirPath"
            val all = mutableListOf<PanEntry>()
            val pageSize = 1000
            var start = 0

            for (page in 0 until maxPages) {
                val url = "https://pan.baidu.com/rest/2.0/xpan/file".toHttpUrl().newBuilder()
                    .addQueryParameter("method", "list")
                    .addQueryParameter("dir", normalized)
                    .addQueryParameter("order", "name")
                    .addQueryParameter("start", start.toString())
                    .addQueryParameter("limit", pageSize.toString())
                    .addQueryParameter("web", "1")
                    .addQueryParameter("access_token", accessToken)
                    .build()

                val body = executeJson(url.toString())
                val errno = body.get("errno")?.asInt ?: -1
                if (errno != 0) {
                    if (errno == -9) return@runCatching emptyList()
                    error("网盘目录读取失败 (errno=$errno)")
                }

                val list = body.getAsJsonArray("list") ?: break
                if (list.size() == 0) break

                list.forEach { el ->
                    val obj = el.asJsonObject
                    val thumbs = obj.getAsJsonObject("thumbs")
                    val thumb = thumbs?.get("url3")?.asString
                        ?: thumbs?.get("url2")?.asString
                        ?: thumbs?.get("url1")?.asString
                    val path = obj.get("path")?.asString ?: return@forEach
                    all += PanEntry(
                        fsId = obj.get("fs_id")?.asLong ?: 0L,
                        path = path,
                        serverFilename = obj.get("server_filename")?.asString ?: "",
                        isDir = (obj.get("isdir")?.asInt ?: 0) == 1,
                        size = obj.get("size")?.asLong ?: 0L,
                        thumbUrl = thumb
                    )
                }

                if (list.size() < pageSize) break
                start += list.size()
            }

            all.sortedWith { a, b ->
                if (a.isDir != b.isDir) {
                    if (a.isDir) -1 else 1
                } else {
                    naturalCompare(a.serverFilename, b.serverFilename)
                }
            }
        }
    }

    /**
     * 快速构建首页专辑卡片（秒开）：
     * - 支持标准 `/视频` + `/儿歌` 目录结构
     * - 自动适配混合目录，智能筛选儿童动画/儿歌文件夹，自动过滤无关资料
     */
    suspend fun syncHomeAlbums(accessToken: String, rootDir: String): Result<List<Album>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRoot = rootDir.trim().trimEnd('/').ifBlank { "/蛋宝儿歌" }
            val rootEntries = listDirectoryAll(accessToken, cleanRoot, maxPages = 1).getOrThrow()
            if (rootEntries.isEmpty()) return@runCatching emptyList()

            val albums = mutableListOf<Album>()
            val videoStyles = listOf(
                AlbumArtStyle.CLASSIC_SONGS,
                AlbumArtStyle.DINOSAUR,
                AlbumArtStyle.ENGLISH_ABC,
                AlbumArtStyle.BEDTIME_BOOK
            )
            val audioStyles = listOf(
                AlbumArtStyle.LULLABY_MOON,
                AlbumArtStyle.EARS_MUSIC
            )

            // 1. 若存在「视频」「儿歌/音频」标准分类目录，直接展开一层
            val videoDir = rootEntries.firstOrNull {
                it.isDir && it.serverFilename.lowercase() in setOf("视频", "动画", "video", "videos")
            }
            val audioDir = rootEntries.firstOrNull {
                it.isDir && it.serverFilename.lowercase() in setOf("儿歌", "音频", "音乐", "audio", "music")
            }

            if (videoDir != null) {
                val sub = listDirectoryAll(accessToken, videoDir.path, maxPages = 1).getOrDefault(emptyList())
                val videoSubAlbums = coroutineScope {
                    sub.filter { it.isDir }.mapIndexed { idx, dir ->
                        async {
                            val probe = listDirectoryAll(accessToken, dir.path, maxPages = 1).getOrDefault(emptyList())
                            val subDirs = probe.filter { it.isDir }
                            val directVideos = probe.filter { !it.isDir && isVideoFile(it.serverFilename) }
                            val style = pickArtStyle(dir.serverFilename, videoStyles[idx % videoStyles.size])
                            val title = cleanDisplayTitle(dir.serverFilename)
                            val cover = findFolderCover(probe)
                                ?: directVideos.firstNotNullOfOrNull { it.thumbUrl }
                                ?: subDirs.firstOrNull()?.let { fetchFolderPreviewThumb(accessToken, it.path) }
                            val subtitle = when {
                                subDirs.isNotEmpty() -> "${subDirs.size}个分辑"
                                directVideos.isNotEmpty() -> "${directVideos.size}集"
                                else -> "点开选集观看"
                            }
                            Album(
                                id = "dir_v_${dir.fsId}",
                                title = title,
                                type = MediaType.VIDEO,
                                coverUrl = cover,
                                artStyle = style,
                                remotePath = dir.path,
                                subtitleOverride = subtitle,
                                lazyLoadFolder = true,
                                items = if (subDirs.isEmpty()) buildMediaItems(probe, "dir_v_${dir.fsId}", title, MediaType.VIDEO, style) else emptyList()
                            )
                        }
                    }.awaitAll()
                }
                albums += videoSubAlbums
                val directVideos = buildMediaItems(sub, "cat_v_${videoDir.fsId}", "精选动画", MediaType.VIDEO, AlbumArtStyle.CLASSIC_SONGS)
                if (directVideos.isNotEmpty()) {
                    albums += Album(
                        id = "cat_v_${videoDir.fsId}",
                        title = "精选动画",
                        type = MediaType.VIDEO,
                        coverUrl = directVideos.firstNotNullOfOrNull { it.thumbUrl },
                        artStyle = AlbumArtStyle.CLASSIC_SONGS,
                        remotePath = videoDir.path,
                        items = directVideos
                    )
                }
            }

            if (audioDir != null) {
                val sub = listDirectoryAll(accessToken, audioDir.path, maxPages = 1).getOrDefault(emptyList())
                val audioSubAlbums = coroutineScope {
                    sub.filter { it.isDir }.mapIndexed { idx, dir ->
                        async {
                            val probe = listDirectoryAll(accessToken, dir.path, maxPages = 1).getOrDefault(emptyList())
                            val style = pickArtStyle(dir.serverFilename, audioStyles[idx % audioStyles.size])
                            val title = cleanDisplayTitle(dir.serverFilename)
                            val items = buildMediaItems(probe, "dir_a_${dir.fsId}", title, MediaType.AUDIO, style)
                            Album(
                                id = "dir_a_${dir.fsId}",
                                title = title,
                                type = MediaType.AUDIO,
                                coverUrl = findFolderCover(probe),
                                artStyle = style,
                                remotePath = dir.path,
                                subtitleOverride = if (items.isNotEmpty()) "${items.size}首" else "点开畅听儿歌",
                                lazyLoadFolder = true,
                                items = items
                            )
                        }
                    }.awaitAll()
                }
                albums += audioSubAlbums
                val directAudios = buildMediaItems(sub, "cat_a_${audioDir.fsId}", "精选儿歌", MediaType.AUDIO, AlbumArtStyle.LULLABY_MOON)
                if (directAudios.isNotEmpty()) {
                    albums += Album(
                        id = "cat_a_${audioDir.fsId}",
                        title = "精选儿歌",
                        type = MediaType.AUDIO,
                        coverUrl = directAudios.firstNotNullOfOrNull { it.thumbUrl },
                        artStyle = AlbumArtStyle.LULLABY_MOON,
                        remotePath = audioDir.path,
                        items = directAudios
                    )
                }
            }

            // 2. 并行探测根目录下的所有文件夹（保留全部新增文件夹，仅排除明确成人/工作资料目录与更新安装包目录）
            val otherDirs = rootEntries.filter {
                it.isDir &&
                    it.path != videoDir?.path &&
                    it.path != audioDir?.path &&
                    !isUpdateFolder(it.serverFilename)
            }
            val hasAdultMix = otherDirs.any { isAdultOrWorkFolder(it.serverFilename) }
            val candidateDirs = if (hasAdultMix) {
                otherDirs.filterNot { isAdultOrWorkFolder(it.serverFilename) }
            } else {
                otherDirs
            }

            val probedAlbums = coroutineScope {
                candidateDirs.mapIndexed { idx, dir ->
                    async {
                        val probe = listDirectoryAll(accessToken, dir.path, maxPages = 1).getOrDefault(emptyList())
                        val directAudios = probe.filter { !it.isDir && isAudioFile(it.serverFilename) }
                        val directVideos = probe.filter { !it.isDir && isVideoFile(it.serverFilename) }
                        val subDirs = probe.filter { it.isDir }

                        // 自动跳过仅含 .rar 压缩包或说明文档的空目录（如未解压的 094.萌鸡小学堂）
                        if (subDirs.isEmpty() && directVideos.isEmpty() && directAudios.isEmpty()) {
                            return@async emptyList<Album>()
                        }

                        val looksLikeAudio = directAudios.size > directVideos.size ||
                            (directVideos.isEmpty() && subDirs.isEmpty() && dir.serverFilename.contains("儿歌") && !dir.serverFilename.contains("视频"))

                        if (looksLikeAudio) {
                            val list = mutableListOf<Album>()
                            val style = pickArtStyle(dir.serverFilename, audioStyles[idx % audioStyles.size])
                            val title = cleanDisplayTitle(dir.serverFilename)
                            list += Album(
                                id = "dir_a_${dir.fsId}",
                                title = title,
                                type = MediaType.AUDIO,
                                coverUrl = findFolderCover(probe),
                                artStyle = style,
                                remotePath = dir.path,
                                subtitleOverride = if (directAudios.size >= 1000) "1000+首" else "${directAudios.size}首",
                                lazyLoadFolder = true,
                                items = emptyList()
                            )
                            subDirs.forEachIndexed { sIdx, subDir ->
                                val subStyle = pickArtStyle(subDir.serverFilename, audioStyles[(idx + sIdx + 1) % audioStyles.size])
                                list += Album(
                                    id = "dir_a_${subDir.fsId}",
                                    title = cleanDisplayTitle(subDir.serverFilename),
                                    type = MediaType.AUDIO,
                                    artStyle = subStyle,
                                    remotePath = subDir.path,
                                    subtitleOverride = "英文儿歌合集",
                                    lazyLoadFolder = true
                                )
                            }
                            list
                        } else {
                            val style = pickArtStyle(dir.serverFilename, videoStyles[idx % videoStyles.size])
                            val title = cleanDisplayTitle(dir.serverFilename)
                            val firstSubForThumb = subDirs.firstOrNull { !it.serverFilename.contains("英文") && !isSeasonRangeWrapper(it.serverFilename) }
                                ?: subDirs.firstOrNull()
                            val cover = findFolderCover(probe)
                                ?: directVideos.firstNotNullOfOrNull { it.thumbUrl }
                                ?: firstSubForThumb?.let { fetchFolderPreviewThumb(accessToken, it.path) }
                            val subtitle = when {
                                title.contains("小猪佩奇") && subDirs.size >= 12 -> "第1~12季 + 英文版"
                                title.contains("汪汪队") && subDirs.isNotEmpty() -> "第1~${subDirs.size}季 4K"
                                title.contains("萌鸡小队") && subDirs.isNotEmpty() -> "第1~${subDirs.size}季 超清"
                                title.contains("巴塔木") && directVideos.isNotEmpty() -> "${directVideos.size}集 英文动画"
                                title.contains("动画故事") && directVideos.isNotEmpty() -> "${directVideos.size}集 绘本故事"
                                subDirs.isNotEmpty() -> "${subDirs.size}个分辑"
                                directVideos.isNotEmpty() -> "${directVideos.size}集"
                                else -> "点开观看"
                            }
                            listOf(
                                Album(
                                    id = "dir_v_${dir.fsId}",
                                    title = title,
                                    type = MediaType.VIDEO,
                                    coverUrl = cover,
                                    artStyle = style,
                                    remotePath = dir.path,
                                    subtitleOverride = subtitle,
                                    lazyLoadFolder = true,
                                    items = if (subDirs.isEmpty()) buildMediaItems(probe, "dir_v_${dir.fsId}", title, MediaType.VIDEO, style) else emptyList()
                                )
                            )
                        }
                    }
                }.awaitAll().flatten()
            }
            albums += probedAlbums

            // 3. 根目录直放的儿童单集电影（如 汪汪队立大功之勇敢大营救.mp4）
            val rootVideoFiles = rootEntries.filter {
                !it.isDir && isVideoFile(it.serverFilename) && (!hasAdultMix || !isAdultOrWorkFolder(it.serverFilename))
            }
            if (rootVideoFiles.isNotEmpty()) {
                val movieStyle = pickArtStyle(rootVideoFiles.first().serverFilename, AlbumArtStyle.PAW_PATROL)
                val items = buildMediaItems(rootVideoFiles, "root_movies", "精选动画电影", MediaType.VIDEO, movieStyle)
                albums += Album(
                    id = "root_movies",
                    title = if (items.size == 1) items.first().title else "精选动画电影",
                    type = MediaType.VIDEO,
                    coverUrl = items.firstNotNullOfOrNull { it.thumbUrl },
                    artStyle = movieStyle,
                    remotePath = cleanRoot,
                    subtitleOverride = if (items.size == 1) "动画大电影" else "${items.size}部",
                    lazyLoadFolder = false,
                    items = items
                )
            }

            val rootAudioFiles = rootEntries.filter { !it.isDir && isAudioFile(it.serverFilename) }
            if (rootAudioFiles.isNotEmpty()) {
                val items = buildMediaItems(rootAudioFiles, "root_songs", "精选单曲儿歌", MediaType.AUDIO, AlbumArtStyle.LULLABY_MOON)
                albums += Album(
                    id = "root_songs",
                    title = "精选单曲儿歌",
                    type = MediaType.AUDIO,
                    artStyle = AlbumArtStyle.LULLABY_MOON,
                    remotePath = cleanRoot,
                    items = items
                )
            }

            // 首页卡片按「热门动画剧集 -> 儿歌动画 -> 绘本故事 -> 儿歌音频」自然归类排序
            albums.sortedWith(
                compareBy<Album> { if (it.type == MediaType.VIDEO) 0 else 1 }
                    .thenBy { homeAlbumPriority(it.title) }
                    .thenComparator { a, b -> naturalCompare(a.title, b.title) }
            )
        }
    }

    private fun homeAlbumPriority(title: String): Int = when {
        title.contains("佩奇") -> 1
        title.contains("汪汪队") -> 2
        title.contains("JOJO", ignoreCase = true) -> 3
        title.contains("宝宝巴士") -> 4
        title.contains("超级飞侠") -> 5
        title.contains("萌鸡") -> 6
        title.contains("查理") -> 7
        title.contains("巴塔木") -> 8
        title.contains("动画故事") || title.contains("故事") -> 9
        title.contains("儿歌舞蹈") -> 10
        title.contains("手指舞") -> 11
        title.contains("小手") -> 12
        title.contains("古诗词") -> 13
        title.contains("三字经") -> 14
        title.contains("贝乐虎") && !title.contains("英文") -> 1
        title.contains("英文") -> 2
        else -> 50
    }

    /**
     * 按需懒加载任意深度的子目录：
     * - 自动展平区间嵌套目录（如 `S01-S06` 内的 `小Z一P奇1~6`），直接按顺序呈现「第1季 ~ 第12季」
     * - 自动把英文合集排在中文正季之后
     * - 并行快速拉取每个分辑的首集视频缩略图作为卡片封面
     */
    suspend fun loadFolderContent(
        accessToken: String,
        folderTitle: String,
        folderPath: String,
        mediaType: MediaType,
        artStyle: AlbumArtStyle
    ): Result<FolderContent> = withContext(Dispatchers.IO) {
        runCatching {
            // 自动穿透套娃同名子目录（例如 汪汪队 第1季 4K 套了 3 层同名文件夹），最多穿透 4 层
            var effectivePath = folderPath
            var entries = listDirectoryAll(accessToken, effectivePath, maxPages = 5).getOrThrow()
            repeat(4) {
                val dirsOnly = entries.filter { it.isDir }
                val mediaOnly = entries.filter { !it.isDir && (isVideoFile(it.serverFilename) || isAudioFile(it.serverFilename)) }
                if (dirsOnly.size == 1 && mediaOnly.isEmpty()) {
                    effectivePath = dirsOnly.first().path
                    entries = listDirectoryAll(accessToken, effectivePath, maxPages = 5).getOrThrow()
                } else {
                    return@repeat
                }
            }
            val styleCycle = if (mediaType == MediaType.VIDEO) {
                listOf(AlbumArtStyle.CLASSIC_SONGS, AlbumArtStyle.ENGLISH_ABC, AlbumArtStyle.BEDTIME_BOOK, AlbumArtStyle.DINOSAUR)
            } else {
                listOf(AlbumArtStyle.LULLABY_MOON, AlbumArtStyle.EARS_MUSIC)
            }

            // 1. 收集并智能展平区间包装文件夹（例如 S01-S06 -> 第1季..第6季）
            data class RawSubFolder(
                val entry: PanEntry,
                val displayTitle: String,
                val sortGroup: Int,   // 0 = 正季(1..N), 1 = 普通文件夹, 2 = 英文版合集
                val seasonNumber: Int,
                val subtitleHint: String?
            )

            val rawDirs = mutableListOf<RawSubFolder>()
            val isInsideEnglishParent = folderTitle.contains("英文") || folderPath.contains("英文")

            for (dir in entries.filter { it.isDir }) {
                val name = dir.serverFilename.trim()
                val isEnglishDir = name.contains("英文") || name.contains("英语")

                if (isSeasonRangeWrapper(name) && !isEnglishDir) {
                    // 展平如 S01-S06 里的子季文件夹
                    val nested = listDirectoryAll(accessToken, dir.path, maxPages = 1).getOrDefault(emptyList())
                    val nestedDirs = nested.filter { it.isDir }
                    if (nestedDirs.isNotEmpty()) {
                        nestedDirs.forEach { child ->
                            val sNum = extractSeasonNumber(child.serverFilename)
                            val title = if (sNum != null) "第${sNum}季" else cleanDisplayTitle(child.serverFilename)
                            rawDirs += RawSubFolder(
                                entry = child,
                                displayTitle = title,
                                sortGroup = if (sNum != null) 0 else 1,
                                seasonNumber = sNum ?: Int.MAX_VALUE,
                                subtitleHint = "点开观看"
                            )
                        }
                        continue
                    }
                }

                if (isEnglishDir && isSeasonRangeWrapper(name)) {
                    rawDirs += RawSubFolder(
                        entry = dir,
                        displayTitle = "英文版（第1~4季）",
                        sortGroup = 2,
                        seasonNumber = 999,
                        subtitleHint = "英文原声合集"
                    )
                    continue
                }

                val sNum = extractSeasonNumber(name)
                if (sNum != null) {
                    val label = if (isInsideEnglishParent || isEnglishDir) "英文版 第${sNum}季" else "第${sNum}季"
                    val epHint = Regex("(\\d+)集").find(name)?.let { "${it.groupValues[1]}集" }
                    rawDirs += RawSubFolder(
                        entry = dir,
                        displayTitle = label,
                        sortGroup = if (isEnglishDir && !isInsideEnglishParent) 2 else 0,
                        seasonNumber = sNum,
                        subtitleHint = epHint ?: "点开观看"
                    )
                } else {
                    val epHint = Regex("[-_\\s]?(\\d+)集$").find(name)?.let { "${it.groupValues[1]}集" }
                    rawDirs += RawSubFolder(
                        entry = dir,
                        displayTitle = cleanDisplayTitle(name),
                        sortGroup = if (isEnglishDir) 2 else 1,
                        seasonNumber = Int.MAX_VALUE,
                        subtitleHint = epHint ?: if (mediaType == MediaType.VIDEO) "点开选集" else "点开听歌"
                    )
                }
            }

            // 2. 按「第1季..第12季 -> 普通分辑 -> 英文版」精准排序
            val sortedDirs = rawDirs.sortedWith(
                compareBy<RawSubFolder> { it.sortGroup }
                    .thenBy { it.seasonNumber }
                    .thenComparator { a, b -> naturalCompare(a.displayTitle, b.displayTitle) }
            )

            // 3. 并行拉取各分辑的首集缩略图封面（限制并发且单次 limit=2 极快）
            val subAlbums = coroutineScope {
                sortedDirs.mapIndexed { idx, item ->
                    async {
                        val thumb = if (mediaType == MediaType.VIDEO && sortedDirs.size <= 30) {
                            fetchFolderPreviewThumb(accessToken, item.entry.path)
                        } else {
                            null
                        }
                        Album(
                            id = "sub_${item.entry.fsId}",
                            title = item.displayTitle,
                            type = mediaType,
                            coverUrl = thumb,
                            artStyle = pickVideoStyle(item.displayTitle, styleCycle[idx % styleCycle.size]),
                            remotePath = item.entry.path,
                            subtitleOverride = item.subtitleHint,
                            lazyLoadFolder = true
                        )
                    }
                }.awaitAll()
            }

            val mediaItems = buildMediaItems(entries, "folder_${effectivePath.hashCode()}", folderTitle, mediaType, artStyle)

            FolderContent(
                folderTitle = folderTitle,
                folderPath = effectivePath,
                mediaType = mediaType,
                artStyle = artStyle,
                subAlbums = subAlbums,
                mediaItems = mediaItems
            )
        }
    }

    private fun fetchFolderPreviewThumb(accessToken: String, dirPath: String): String? {
        return runCatching {
            var currentPath = if (dirPath.startsWith("/")) dirPath.trimEnd('/') else "/$dirPath"
            repeat(4) {
                val url = "https://pan.baidu.com/rest/2.0/xpan/file".toHttpUrl().newBuilder()
                    .addQueryParameter("method", "list")
                    .addQueryParameter("dir", currentPath)
                    .addQueryParameter("order", "name")
                    .addQueryParameter("limit", "4")
                    .addQueryParameter("web", "1")
                    .addQueryParameter("access_token", accessToken)
                    .build()
                val body = executeJson(url.toString())
                if ((body.get("errno")?.asInt ?: -1) != 0) return@runCatching null
                val list = body.getAsJsonArray("list") ?: return@runCatching null
                var singleSubDir: String? = null
                var subDirCount = 0
                for (el in list) {
                    val obj = el.asJsonObject
                    val isDir = (obj.get("isdir")?.asInt ?: 0) == 1
                    val fname = obj.get("server_filename")?.asString.orEmpty()
                    if (isDir) {
                        subDirCount++
                        singleSubDir = obj.get("path")?.asString
                    } else if (isVideoFile(fname)) {
                        val thumbs = obj.getAsJsonObject("thumbs")
                        val u = thumbs?.get("url3")?.asString ?: thumbs?.get("url2")?.asString
                        if (!u.isNullOrBlank()) return@runCatching u
                    }
                }
                if (subDirCount == 1 && !singleSubDir.isNullOrBlank()) {
                    currentPath = singleSubDir
                } else {
                    return@runCatching null
                }
            }
            null
        }.getOrNull()
    }

    private fun isSeasonRangeWrapper(name: String): Boolean {
        return Regex("[Ss]\\d{1,2}\\s*[-~～]\\s*[Ss]?\\d{1,2}").containsMatchIn(name)
    }

    private fun extractSeasonNumber(name: String): Int? {
        val clean = name.trim()
        // 匹配 S07 / s11
        Regex("^[Ss]0*(\\d{1,2})$").find(clean)?.let {
            return it.groupValues[1].toIntOrNull()
        }
        // 匹配 第1季 / 第12季 / 第1季52集...
        Regex("第\\s*0*(\\d{1,2})\\s*季").find(clean)?.let {
            return it.groupValues[1].toIntOrNull()
        }
        // 匹配中文数字：第一季 ~ 第十二季
        Regex("第([一二三四五六七八九十两]{1,3})季").find(clean)?.let {
            return parseChineseNumber(it.groupValues[1])
        }
        // 匹配谐音防屏蔽目录名：如 小Z一P奇1 ~ 小Z一P奇6
        Regex("小[Zz猪].*[Pp佩].*奇\\s*0*(\\d{1,2})$").find(clean)?.let {
            return it.groupValues[1].toIntOrNull()
        }
        return null
    }

    private fun parseChineseNumber(cn: String): Int? {
        val map = mapOf(
            "一" to 1, "二" to 2, "两" to 2, "三" to 3, "四" to 4,
            "五" to 5, "六" to 6, "七" to 7, "八" to 8, "九" to 9
        )
        return when {
            cn == "十" -> 10
            cn.startsWith("十") -> 10 + (map[cn.drop(1)] ?: 0)
            cn.endsWith("十") -> (map[cn.dropLast(1)] ?: return null) * 10
            cn.contains("十") -> {
                val parts = cn.split("十")
                val tens = map[parts[0]] ?: return null
                val ones = map[parts.getOrNull(1).orEmpty()] ?: 0
                tens * 10 + ones
            }
            else -> map[cn]
        }
    }

    private fun buildMediaItems(
        entries: List<PanEntry>,
        albumId: String,
        albumTitle: String,
        type: MediaType,
        style: AlbumArtStyle
    ): List<MediaItem> {
        return entries
            .filter { !it.isDir && if (type == MediaType.VIDEO) isVideoFile(it.serverFilename) else isAudioFile(it.serverFilename) }
            .sortedWith { a, b -> naturalCompare(a.serverFilename, b.serverFilename) }
            .map { entry ->
                MediaItem(
                    id = "pan_${entry.fsId}",
                    fsId = entry.fsId,
                    title = cleanMediaTitle(entry.serverFilename.substringBeforeLast('.')),
                    albumId = albumId,
                    albumTitle = albumTitle,
                    type = type,
                    remotePath = entry.path,
                    thumbUrl = entry.thumbUrl,
                    sizeBytes = entry.size,
                    artStyle = style
                )
            }
    }

    private fun cleanMediaTitle(raw: String): String {
        var s = raw
            // 去掉方括号/书名号内的网址、公众号、分辨率、编码水印
            .replace(Regex("\\.?\\[[^\\]]*(关注|公众号|微信|免费|资源|合集|剧集|www\\.|\\.com|\\.net|\\.cn|\\.org|1080p|720p|2160p|4k|x264|x265|h264|h265|hevc|国语|超清|高清)[^\\]]*]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\.?【[^】]*(关注|公众号|微信|免费|资源|合集|剧集|www\\.|\\.com|\\.net|\\.cn|\\.org|1080p|720p|2160p|4k|x264|x265|h264|h265|hevc|国语|超清|高清)[^】]*】", RegexOption.IGNORE_CASE), "")
            // 去掉拼音+年份（如 .Chao.Ji.Bao.Bei.2019.）
            .replace(Regex("\\.(?:[A-Z][a-z]+\\.){2,}\\d{4}\\.?"), " ")
            // 去掉末尾或中间常见编码/分辨率字样（如 2160P HEVC、-国语1080P、_超清、4K）
            .replace(Regex("\\b(2160[Pp]|1080[Pp]|720[Pp]|4[Kk]|HEVC|HDR|SDR|H265|H264|x265|x264|60fps)\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[-_\\s]*(国语|粤语|双语|中英)?\\s*(1080[Pp]|720[Pp]|2160[Pp]|4[Kk]|超清|高清|蓝光|BD)+$", RegexOption.IGNORE_CASE), "")
            // 去掉贝乐虎超长合唱前缀（如 贝乐虎&棒棒糖同学&麻花同学-好喜欢你呀 -> 好喜欢你呀）
            .replace(Regex("^贝乐虎[^-—]{0,45}[-—]\\s*"), "")
            // 下划线转空格，连续点号转空格
            .replace('_', ' ')
            .replace(Regex("\\.{2,}"), " ")
            .replace(Regex("\\s{2,}"), " ")
            .trim(' ', '.', '-', '_')

        // 若清理完仅剩 E001 这种编号，补上更友好的中文集数
        Regex("^[Ee]0*(\\d+)$").matchEntire(s)?.let {
            s = "第${it.groupValues[1]}集"
        }
        return s.ifBlank { raw }
    }

    private fun findFolderCover(entries: List<PanEntry>): String? {
        val coverEntry = entries.firstOrNull {
            !it.isDir && it.serverFilename.lowercase() in setOf("cover.jpg", "cover.jpeg", "cover.png", "cover.webp", "封面.jpg", "封面.png")
        }
        return coverEntry?.thumbUrl
    }

    private fun cleanDisplayTitle(raw: String): String {
        return raw
            .replace("赠：", "")
            .replace("（对应宝宝巴士2000首）", "")
            // 去掉开头编号（如 076. / 01- / 4. / 28首 ）
            .replace(Regex("^\\d+[.\\-_、\\s]+"), "")
            .replace(Regex("^\\d+首\\s*"), "")
            // 去掉广告网址方括号
            .replace(Regex("\\.?\\[[^\\]]*(www\\.|\\.com|\\.net|\\.cn|关注|公众号|1080p|720p|4k)[^\\]]*]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\.?【[^】]*(www\\.|\\.com|\\.net|\\.cn|关注|公众号|1080p|720p|4k)[^】]*】", RegexOption.IGNORE_CASE), "")
            // 去掉拼音+年份与末尾集数/画质标签
            .replace(Regex("\\.(?:[A-Z][a-z]+\\.){2,}\\d{4}$"), "")
            .replace(Regex("[-_\\s]*\\d+集$"), "")
            .replace(Regex("\\s*第\\d+季(国语|双语)?(1080[Pp]|720[Pp]|4[Kk]|超清|高清)*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*(国语|双语)?(1080[Pp]|720[Pp]|4[Kk]|超清|高清)+$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\d{3,4}首$"), "")
            .replace('_', ' ')
            .replace(Regex("\\s{2,}"), " ")
            .trim(' ', '.', '-', '_')
            .ifBlank { raw }
    }

    private fun pickArtStyle(name: String, fallback: AlbumArtStyle): AlbumArtStyle = when {
        name.contains("佩奇") || name.contains("小Z", ignoreCase = true) -> AlbumArtStyle.PEPPA_PIG
        name.contains("宝宝巴士") || name.contains("巴士") -> AlbumArtStyle.BABYBUS
        name.contains("汪汪队") -> AlbumArtStyle.PAW_PATROL
        name.contains("英文") || name.contains("英语") || name.contains("ABC", ignoreCase = true) -> AlbumArtStyle.BEILEHU_EN
        name.contains("贝乐虎") -> AlbumArtStyle.BEILEHU_CN
        name.contains("睡前") || name.contains("摇篮") || name.contains("绘本") -> AlbumArtStyle.LULLABY_MOON
        else -> fallback
    }

    private fun pickVideoStyle(name: String, fallback: AlbumArtStyle): AlbumArtStyle = pickArtStyle(name, fallback)

    private fun isKidsFolder(name: String): Boolean {
        val keywords = listOf(
            "儿歌", "宝宝", "贝乐虎", "佩奇", "小猪", "汪汪队", "巴士", "绘本",
            "动画", "启蒙", "童话", "恐龙", "故事", "睡前", "摇篮", "巧虎",
            "超级飞侠", "熊出没", "喜羊羊", "海底小纵队", "英文", "英语", "音乐剧"
        )
        return keywords.any { name.contains(it, ignoreCase = true) }
    }

    private fun isAdultOrWorkFolder(name: String): Boolean {
        val adultKeys = listOf("甄嬛", "琅琊榜", "医师", "内科", "中医", "超声", "ppt", "人卫", "长征", "特工", "特务")
        return adultKeys.any { name.contains(it, ignoreCase = true) }
    }

    private fun isUpdateFolder(name: String): Boolean {
        val lower = name.trim().lowercase()
        return lower in setOf("更新", "应用更新", "update", "updates", "apk", "安装包")
    }

    private fun isVideoFile(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in VIDEO_EXTS

    private fun isAudioFile(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in AUDIO_EXTS

    /**
     * 批量刷新一组 fs_id 的最新有效缩略图链接（解决百度缩略图 8 小时签名过期导致最近播放无预览图的问题）
     */
    suspend fun fetchFreshThumbs(
        accessToken: String,
        fsIds: List<Long>
    ): Result<Map<Long, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val validIds = fsIds.filter { it > 0L }.distinct()
            if (validIds.isEmpty()) return@runCatching emptyMap()
            val fsidsParam = validIds.joinToString(prefix = "[", postfix = "]")
            val url = "https://pan.baidu.com/rest/2.0/xpan/multimedia".toHttpUrl().newBuilder()
                .addQueryParameter("method", "filemetas")
                .addQueryParameter("fsids", fsidsParam)
                .addQueryParameter("thumb", "1")
                .addQueryParameter("access_token", accessToken)
                .build()

            val body = executeJson(url.toString())
            if ((body.get("errno")?.asInt ?: -1) != 0) return@runCatching emptyMap()
            val list = body.getAsJsonArray("list") ?: return@runCatching emptyMap()
            val map = mutableMapOf<Long, String>()
            for (el in list) {
                val obj = el.asJsonObject
                val id = obj.get("fs_id")?.asLong ?: continue
                val thumbs = obj.getAsJsonObject("thumbs")
                val u = thumbs?.get("url3")?.asString
                    ?: thumbs?.get("url2")?.asString
                    ?: thumbs?.get("url1")?.asString
                if (!u.isNullOrBlank()) {
                    map[id] = u
                }
            }
            map
        }
    }

    suspend fun resolvePlayback(
        accessToken: String,
        item: MediaItem,
        qualityPolicy: QualityPolicy
    ): Result<ResolvedPlayback> = withContext(Dispatchers.IO) {
        runCatching {
            val headers = mapOf("User-Agent" to PAN_USER_AGENT)
            if (item.type == MediaType.VIDEO && qualityPolicy == QualityPolicy.SMART_STREAMING && item.remotePath.isNotBlank()) {
                val encodedPath = URLEncoder.encode(item.remotePath, "UTF-8")
                val m3u8Url = "https://pan.baidu.com/rest/2.0/xpan/file?method=streaming&path=$encodedPath&type=M3U8_AUTO_720&access_token=$accessToken"
                return@runCatching ResolvedPlayback(
                    url = m3u8Url,
                    headers = headers,
                    qualityBadge = "智能 720P"
                )
            }

            val url = "https://pan.baidu.com/rest/2.0/xpan/multimedia".toHttpUrl().newBuilder()
                .addQueryParameter("method", "filemetas")
                .addQueryParameter("fsids", "[${item.fsId}]")
                .addQueryParameter("dlink", "1")
                .addQueryParameter("thumb", "1")
                .addQueryParameter("access_token", accessToken)
                .build()

            val body = executeJson(url.toString())
            val errno = body.get("errno")?.asInt ?: -1
            if (errno != 0) error("获取播放地址失败 (errno=$errno)")

            val list = body.getAsJsonArray("list")
            val first = list?.firstOrNull()?.asJsonObject ?: error("文件不存在或已被移除")
            val dlink = first.get("dlink")?.asString ?: error("未返回 dlink 播放地址")
            val connector = if (dlink.contains("?")) "&" else "?"

            ResolvedPlayback(
                url = "$dlink${connector}access_token=$accessToken",
                headers = headers,
                qualityBadge = if (item.type == MediaType.VIDEO) "SVIP 原画" else "高品音质"
            )
        }
    }

    suspend fun resolveFileDownloadUrl(accessToken: String, fsId: Long): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://pan.baidu.com/rest/2.0/xpan/multimedia".toHttpUrl().newBuilder()
                .addQueryParameter("method", "filemetas")
                .addQueryParameter("fsids", "[$fsId]")
                .addQueryParameter("dlink", "1")
                .addQueryParameter("access_token", accessToken)
                .build()
            val body = executeJson(url.toString())
            val errno = body.get("errno")?.asInt ?: -1
            if (errno != 0) error("获取安装包下载地址失败 (errno=$errno)")
            val first = body.getAsJsonArray("list")?.firstOrNull()?.asJsonObject
                ?: error("网盘安装包不存在或已被移除")
            val dlink = first.get("dlink")?.asString ?: error("未返回安装包下载地址")
            val connector = if (dlink.contains("?")) "&" else "?"
            "$dlink${connector}access_token=$accessToken"
        }
    }

    private fun executeJson(url: String): JsonObject {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", PAN_USER_AGENT)
            .get()
            .build()
        okHttpClient.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (text.isBlank()) error("接口返回空响应 (HTTP ${resp.code})")
            return gson.fromJson(text, JsonObject::class.java)
        }
    }

    private fun checkOAuthError(body: JsonObject) {
        val err = body.get("error")?.asString ?: return
        val desc = body.get("error_description")?.asString ?: err
        error("百度授权异常: $desc")
    }

    companion object {
        const val PAN_USER_AGENT = "pan.baidu.com"
        private val VIDEO_EXTS = setOf("mp4", "mkv", "mov", "m4v", "webm", "ts", "flv", "avi", "3gp", "mpg", "mpeg", "wmv")
        private val AUDIO_EXTS = setOf("mp3", "m4a", "wav", "flac", "aac", "ogg", "wma", "opus")

        /**
         * 自然数字排序：保证「第2集」排在「第10集」之前，「S07」排在「S10」之前。
         */
        fun naturalCompare(a: String, b: String): Int {
            var i = 0
            var j = 0
            while (i < a.length && j < b.length) {
                val ca = a[i]
                val cb = b[j]
                if (ca.isDigit() && cb.isDigit()) {
                    var numA = 0L
                    while (i < a.length && a[i].isDigit()) {
                        numA = numA * 10 + (a[i] - '0')
                        i++
                    }
                    var numB = 0L
                    while (j < b.length && b[j].isDigit()) {
                        numB = numB * 10 + (b[j] - '0')
                        j++
                    }
                    if (numA != numB) return numA.compareTo(numB)
                } else {
                    val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                    if (cmp != 0) return cmp
                    i++
                    j++
                }
            }
            return a.length.compareTo(b.length)
        }
    }
}
