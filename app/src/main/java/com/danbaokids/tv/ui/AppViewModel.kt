package com.danbaokids.tv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.danbaokids.tv.BuildConfig
import com.danbaokids.tv.DanbaoApp
import com.danbaokids.tv.data.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

sealed class TvScreen {
    data object Home : TvScreen()
    data class FolderBrowser(val content: FolderContent) : TvScreen()
    data class VideoPlayer(val album: Album, val startIndex: Int, val resumePositionMs: Long = 0L) : TvScreen()
    data class AudioPlayer(val album: Album, val startIndex: Int) : TvScreen()
    data object Settings : TvScreen()
}

sealed class SidebarCategory(val key: String, val label: String) {
    data object Recents : SidebarCategory("recents", "最近播放")
    data class Series(val album: Album) : SidebarCategory("series_${album.id}", album.title)
    data object AudioSongs : SidebarCategory("audio_songs", "听儿歌")
}

data class AppUiState(
    val showSplash: Boolean = true,
    val splashStatus: String = "正在打开蛋宝儿歌…",
    val currentScreen: TvScreen = TvScreen.Home,
    val selectedCategoryKey: String = SidebarCategory.Recents.key,
    val albums: List<Album> = emptyList(),
    val folderCache: Map<String, FolderContent> = emptyMap(),
    val loadingCategoryPath: String? = null,
    val isDemoMode: Boolean = true,
    val isSyncing: Boolean = false,
    val isLoadingFolder: Boolean = false,
    val syncMessage: String? = null,
    val recents: List<RecentItem> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val auth: BaiduAuthState = BaiduAuthState(),
    val deviceCodeSession: DeviceCodeSession? = null,
    val qrStatusText: String = "",
    val isLoadingQr: Boolean = false,
    // 应用自动更新状态
    val isCheckingUpdate: Boolean = false,
    val updateStatusText: String = "",
    val availableUpdate: AppUpdateInfo? = null,
    val showUpdateDialog: Boolean = false,
    val isDownloadingUpdate: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadDetailText: String = "",
    val downloadedApkPath: String? = null
) {
    val videoAlbums: List<Album> get() = albums.filter { it.type == MediaType.VIDEO }
    val audioAlbums: List<Album> get() = albums.filter { it.type == MediaType.AUDIO }

    /**
     * 左侧竖排导航：最近播放置顶第 1 位，去掉「全部动画」，直接列出所有动画系列 + 听儿歌
     */
    val sidebarCategories: List<SidebarCategory>
        get() = buildList {
            add(SidebarCategory.Recents)
            videoAlbums.forEach { add(SidebarCategory.Series(it)) }
            if (audioAlbums.isNotEmpty()) add(SidebarCategory.AudioSongs)
        }

    val activeCategory: SidebarCategory
        get() = sidebarCategories.firstOrNull { it.key == selectedCategoryKey }
            ?: sidebarCategories.firstOrNull()
            ?: SidebarCategory.Recents
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val repo = (application as DanbaoApp).repository
    private val updater = AppUpdater(repo)
    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private val backStack = ArrayDeque<TvScreen>()
    private var qrPollJob: Job? = null
    private var focusFetchJob: Job? = null
    private var updateDownloadJob: Job? = null

    init {
        val settings = repo.prefs.loadSettings()
        val auth = repo.prefs.loadAuth()
        val (albums, isDemo) = repo.loadInitialAlbums()
        val recents = repo.prefs.loadRecents()
        val realRecents = if (isDemo) recents else recents.filter { it.fsId > 0L }

        // 有播放记录默认落在「最近播放」，无播放记录默认落在第一个动画系列
        val initialKey = if (realRecents.isNotEmpty()) {
            SidebarCategory.Recents.key
        } else {
            albums.firstOrNull { it.type == MediaType.VIDEO }?.let { "series_${it.id}" }
                ?: SidebarCategory.Recents.key
        }

        _uiState.value = AppUiState(
            showSplash = true,
            splashStatus = if (auth.isBound) "正在同步你的百度网盘动画…" else "正在准备蛋宝的动画小窝…",
            selectedCategoryKey = initialKey,
            albums = albums,
            isDemoMode = isDemo,
            recents = recents,
            settings = settings,
            auth = auth
        )

        viewModelScope.launch {
            val minSplash = launch { delay(1000L) }
            if (auth.isBound) {
                val refreshRecentsJob = launch {
                    val refreshed = repo.refreshRecentThumbs(_uiState.value.recents, _uiState.value.settings)
                    _uiState.update { it.copy(recents = refreshed) }
                }
                syncBaiduLibrarySuspend(silent = false)
                refreshRecentsJob.join()
            }
            minSplash.join()
            ensureActiveSeriesLoaded()
            _uiState.update { it.copy(showSplash = false) }
            // 启动后后台静默检查新版本（有新版本自动弹窗提示，无新版本静默不打扰）
            checkForUpdate(silent = true)
        }
    }

    private fun ensureActiveSeriesLoaded() {
        val active = _uiState.value.activeCategory
        if (active is SidebarCategory.Series) {
            val album = active.album
            if (album.remotePath.isNotBlank() && !_uiState.value.folderCache.containsKey(album.remotePath)) {
                prefetchSeriesFolder(album)
            }
        }
    }

    private fun pushScreen(next: TvScreen) {
        val current = _uiState.value.currentScreen
        if (current !is TvScreen.VideoPlayer && current !is TvScreen.AudioPlayer) {
            backStack.addLast(current)
        }
        _uiState.update { it.copy(currentScreen = next, syncMessage = null) }
    }

    fun navigateBack() {
        qrPollJob?.cancel()
        val prev = if (backStack.isNotEmpty()) backStack.removeLast() else TvScreen.Home
        _uiState.update { it.copy(currentScreen = prev, isLoadingFolder = false) }
    }

    /**
     * 左侧面板焦点移动或点击时自动切换右侧（TV 遥控器上下键无需按确认！）
     */
    fun selectSidebarCategory(category: SidebarCategory, fromFocus: Boolean = false) {
        if (_uiState.value.selectedCategoryKey == category.key) {
            // 若已选中但还未拉取，补拉一次
            if (category is SidebarCategory.Series &&
                category.album.remotePath.isNotBlank() &&
                !_uiState.value.folderCache.containsKey(category.album.remotePath) &&
                _uiState.value.loadingCategoryPath != category.album.remotePath
            ) {
                prefetchSeriesFolder(category.album)
            }
            return
        }

        _uiState.update { it.copy(selectedCategoryKey = category.key, syncMessage = null) }

        focusFetchJob?.cancel()
        if (category is SidebarCategory.Series) {
            val album = category.album
            if (album.remotePath.isNotBlank() && !_uiState.value.folderCache.containsKey(album.remotePath)) {
                focusFetchJob = viewModelScope.launch {
                    // 遥控器快速连按上下键时防抖 120ms，停下来立刻拉取，不浪费请求
                    if (fromFocus) delay(120L)
                    prefetchSeriesFolder(album)
                }
            }
        }
    }

    private fun prefetchSeriesFolder(album: Album) {
        viewModelScope.launch {
            _uiState.update { it.copy(loadingCategoryPath = album.remotePath) }
            val res = repo.loadFolderContent(
                folderTitle = album.title,
                folderPath = album.remotePath,
                mediaType = album.type,
                artStyle = album.artStyle,
                settings = _uiState.value.settings
            )
            res.onSuccess { content ->
                _uiState.update {
                    it.copy(
                        folderCache = it.folderCache + (album.remotePath to content),
                        loadingCategoryPath = if (it.loadingCategoryPath == album.remotePath) null else it.loadingCategoryPath
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        loadingCategoryPath = if (it.loadingCategoryPath == album.remotePath) null else it.loadingCategoryPath,
                        syncMessage = "读取「${album.title}」失败：${err.message}"
                    )
                }
            }
        }
    }

    fun playEpisodeFromFolder(content: FolderContent, index: Int) {
        if (content.mediaItems.isEmpty()) return
        val album = Album(
            id = "folder_${content.folderPath.hashCode()}",
            title = content.folderTitle,
            type = content.mediaType,
            artStyle = content.artStyle,
            remotePath = content.folderPath,
            items = content.mediaItems
        )
        launchPlayer(album, index, 0L)
    }

    fun openAlbum(album: Album, startIndex: Int = 0, resumeMs: Long = 0L) {
        if (!album.lazyLoadFolder || album.remotePath.isBlank()) {
            if (album.items.isEmpty()) return
            launchPlayer(album, startIndex, resumeMs)
            return
        }

        val cached = _uiState.value.folderCache[album.remotePath]
        if (cached != null) {
            handleLoadedFolder(album, cached, startIndex, resumeMs)
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFolder = true, syncMessage = null) }
            val res = repo.loadFolderContent(
                folderTitle = album.title,
                folderPath = album.remotePath,
                mediaType = album.type,
                artStyle = album.artStyle,
                settings = _uiState.value.settings
            )
            res.onSuccess { folder ->
                _uiState.update {
                    it.copy(
                        isLoadingFolder = false,
                        folderCache = it.folderCache + (album.remotePath to folder)
                    )
                }
                handleLoadedFolder(album, folder, startIndex, resumeMs)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingFolder = false,
                        syncMessage = "读取目录失败：${err.message}"
                    )
                }
            }
        }
    }

    private fun handleLoadedFolder(album: Album, folder: FolderContent, startIndex: Int, resumeMs: Long) {
        when {
            album.type == MediaType.AUDIO && folder.mediaItems.isNotEmpty() -> {
                val filled = album.copy(items = folder.mediaItems, lazyLoadFolder = false)
                launchPlayer(filled, startIndex, resumeMs)
            }
            folder.subAlbums.isNotEmpty() -> {
                pushScreen(TvScreen.FolderBrowser(folder))
            }
            folder.mediaItems.isNotEmpty() -> {
                val filled = album.copy(items = folder.mediaItems, lazyLoadFolder = false)
                launchPlayer(filled, startIndex, resumeMs)
            }
            else -> {
                _uiState.update { it.copy(syncMessage = "「${album.title}」里暂时没有可播放的音视频文件") }
            }
        }
    }

    fun playFolderDirectItems(folder: FolderContent) {
        playEpisodeFromFolder(folder, 0)
    }

    private fun launchPlayer(album: Album, startIndex: Int, resumeMs: Long) {
        if (album.items.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, album.items.lastIndex)
        val screen = when (album.type) {
            MediaType.VIDEO -> TvScreen.VideoPlayer(album, safeIdx, resumeMs)
            MediaType.AUDIO -> TvScreen.AudioPlayer(album, safeIdx)
        }
        pushScreen(screen)
    }

    fun openRecent(recent: RecentItem) {
        if (recent.fsId > 0L && recent.albumRemotePath.isNotBlank()) {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoadingFolder = true) }
                val res = repo.loadFolderContent(
                    folderTitle = recent.albumTitle,
                    folderPath = recent.albumRemotePath,
                    mediaType = recent.type,
                    artStyle = recent.artStyle,
                    settings = _uiState.value.settings
                )
                _uiState.update { it.copy(isLoadingFolder = false) }
                res.onSuccess { folder ->
                    if (folder.mediaItems.isNotEmpty()) {
                        val idx = folder.mediaItems.indexOfFirst { it.id == recent.mediaId }.coerceAtLeast(0)
                        val album = Album(
                            id = recent.albumId,
                            title = recent.albumTitle,
                            type = recent.type,
                            artStyle = recent.artStyle,
                            remotePath = recent.albumRemotePath,
                            items = folder.mediaItems
                        )
                        launchPlayer(album, idx, recent.positionMs)
                        return@launch
                    }
                }
                val single = MediaItem(
                    id = recent.mediaId,
                    fsId = recent.fsId,
                    title = recent.title,
                    albumId = recent.albumId,
                    albumTitle = recent.albumTitle,
                    type = recent.type,
                    remotePath = recent.remotePath,
                    thumbUrl = recent.thumbUrl,
                    durationMs = recent.durationMs,
                    artStyle = recent.artStyle
                )
                launchPlayer(
                    Album(recent.albumId, recent.albumTitle, recent.type, recent.thumbUrl, recent.artStyle, recent.albumRemotePath, items = listOf(single)),
                    0,
                    recent.positionMs
                )
            }
            return
        }

        val album = _uiState.value.albums.firstOrNull { it.id == recent.albumId }
            ?: _uiState.value.albums.firstOrNull { a -> a.items.any { it.id == recent.mediaId } }
            ?: return
        val idx = album.items.indexOfFirst { it.id == recent.mediaId }.coerceAtLeast(0)
        openAlbum(album, idx, recent.positionMs)
    }

    fun openSettings() {
        pushScreen(TvScreen.Settings)
        val state = _uiState.value
        if (!state.auth.isBound && state.settings.baiduAppKey.isNotBlank() && state.deviceCodeSession == null) {
            requestQrLogin()
        }
    }

    fun recordPlaybackProgress(item: MediaItem, positionMs: Long, durationMs: Long) {
        val parentPath = item.remotePath.substringBeforeLast('/', "")
        val updated = repo.prefs.saveRecent(
            RecentItem(
                mediaId = item.id,
                fsId = item.fsId,
                remotePath = item.remotePath,
                albumId = item.albumId,
                albumRemotePath = parentPath,
                title = item.title,
                albumTitle = item.albumTitle,
                type = item.type,
                thumbUrl = item.thumbUrl,
                artStyle = item.artStyle,
                positionMs = positionMs,
                durationMs = durationMs
            )
        )
        _uiState.update { it.copy(recents = updated) }
    }

    fun updateQualityPolicy(policy: QualityPolicy) {
        val updated = _uiState.value.settings.copy(qualityPolicy = policy)
        repo.prefs.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun updatePlaybackAction(action: PlaybackAction) {
        val updated = _uiState.value.settings.copy(playbackAction = action)
        repo.prefs.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun updateBaiduConfig(appKey: String, secretKey: String, rootDir: String, githubRepo: String = "") {
        val cleanRoot = rootDir.trim().ifBlank { "/蛋宝儿歌" }.let {
            if (it.startsWith("/")) it else "/$it"
        }
        val updated = _uiState.value.settings.copy(
            baiduAppKey = appKey.trim(),
            baiduSecretKey = secretKey.trim(),
            baiduRootDir = cleanRoot,
            githubUpdateRepo = githubRepo.trim()
        )
        repo.prefs.saveSettings(updated)
        _uiState.update { it.copy(settings = updated, folderCache = emptyMap(), syncMessage = "网盘参数已保存") }
        if (_uiState.value.auth.isBound) {
            syncBaiduLibrary(silent = false)
        } else if (updated.baiduAppKey.isNotBlank()) {
            requestQrLogin()
        }
    }

    fun checkForUpdate(silent: Boolean = false) {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdate = true,
                    updateStatusText = if (silent) it.updateStatusText else "正在检查新版本…"
                )
            }
            when (val res = updater.checkForUpdate(BuildConfig.VERSION_NAME, _uiState.value.settings)) {
                is UpdateCheckResult.Available -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = res.info,
                            updateStatusText = "发现新版本 v${res.info.versionName}（${res.info.source.label}）",
                            showUpdateDialog = true
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            updateStatusText = if (silent) it.updateStatusText else res.message
                        )
                    }
                }
                is UpdateCheckResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateStatusText = if (silent) it.updateStatusText else res.message
                        )
                    }
                }
            }
        }
    }

    fun openUpdateDialog() {
        if (_uiState.value.availableUpdate != null) {
            _uiState.update { it.copy(showUpdateDialog = true) }
        }
    }

    fun dismissUpdateDialog() {
        updateDownloadJob?.cancel()
        _uiState.update { it.copy(showUpdateDialog = false, isDownloadingUpdate = false) }
    }

    fun startOrInstallUpdate() {
        val state = _uiState.value
        val existingPath = state.downloadedApkPath
        if (!existingPath.isNullOrBlank()) {
            val file = File(existingPath)
            if (file.exists()) {
                updater.installApk(appContext, file).onFailure { err ->
                    _uiState.update { it.copy(downloadDetailText = "调起安装失败：${err.message}") }
                }
                return
            }
        }

        val info = state.availableUpdate ?: return
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloadingUpdate = true,
                    downloadProgress = 0f,
                    downloadDetailText = "正在从 ${info.source.label} 下载安装包…"
                )
            }
            val result = updater.downloadApk(
                context = appContext,
                info = info,
                settings = _uiState.value.settings
            ) { downloaded, total ->
                val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                val mb = String.format("%.1f", downloaded / (1024.0 * 1024.0))
                val totalMb = if (total > 0L) String.format("%.1f MB", total / (1024.0 * 1024.0)) else "…"
                _uiState.update {
                    it.copy(
                        downloadProgress = frac,
                        downloadDetailText = "已下载 $mb / $totalMb (${(frac * 100).toInt()}%)"
                    )
                }
            }
            result.onSuccess { apkFile ->
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        downloadProgress = 1f,
                        downloadedApkPath = apkFile.absolutePath,
                        downloadDetailText = "下载完成，正在调起系统安装器…"
                    )
                }
                updater.installApk(appContext, apkFile).onFailure { err ->
                    _uiState.update { it.copy(downloadDetailText = "调起安装失败：${err.message}") }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        downloadDetailText = "下载失败：${err.message}"
                    )
                }
            }
        }
    }

    fun requestQrLogin() {
        val settings = _uiState.value.settings
        if (settings.baiduAppKey.isBlank() || settings.baiduSecretKey.isBlank()) {
            _uiState.update {
                it.copy(
                    deviceCodeSession = null,
                    qrStatusText = "请先点击「目录与密钥」填入百度开放平台 AppKey / SecretKey"
                )
            }
            return
        }

        qrPollJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingQr = true, qrStatusText = "正在申请授权二维码…") }
            val result = repo.api.requestDeviceCode(settings.baiduAppKey)
            result.onSuccess { session ->
                _uiState.update {
                    it.copy(
                        isLoadingQr = false,
                        deviceCodeSession = session,
                        qrStatusText = "请使用手机【百度网盘】扫码授权（授权码：${session.userCode}）"
                    )
                }
                startPollingDeviceToken(session, settings.baiduAppKey, settings.baiduSecretKey)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingQr = false,
                        deviceCodeSession = null,
                        qrStatusText = "获取二维码失败：${err.message}"
                    )
                }
            }
        }
    }

    private fun startPollingDeviceToken(session: DeviceCodeSession, appKey: String, secretKey: String) {
        qrPollJob?.cancel()
        qrPollJob = viewModelScope.launch {
            val deadline = System.currentTimeMillis() + session.expiresInSec * 1000L
            while (isActive && System.currentTimeMillis() < deadline) {
                delay(session.intervalSec * 1000L)
                when (val poll = repo.api.pollDeviceToken(session.deviceCode, appKey, secretKey)) {
                    BaiduNetdiskApi.PollResult.Pending -> Unit
                    is BaiduNetdiskApi.PollResult.Authorized -> {
                        repo.prefs.saveAuth(poll.auth)
                        _uiState.update {
                            it.copy(
                                auth = poll.auth,
                                deviceCodeSession = null,
                                qrStatusText = "绑定成功！欢迎 ${poll.auth.userName}"
                            )
                        }
                        syncBaiduLibrary(silent = false)
                        return@launch
                    }
                    is BaiduNetdiskApi.PollResult.Failed -> {
                        _uiState.update { it.copy(qrStatusText = poll.message) }
                        return@launch
                    }
                }
            }
            _uiState.update { it.copy(qrStatusText = "二维码已过期，请点击「刷新二维码」") }
        }
    }

    fun unbindBaidu() {
        qrPollJob?.cancel()
        repo.prefs.clearAuth()
        repo.prefs.clearCachedAlbums()
        _uiState.update {
            it.copy(
                auth = BaiduAuthState(),
                albums = DemoCatalog.buildDemoAlbums(),
                folderCache = emptyMap(),
                isDemoMode = true,
                deviceCodeSession = null,
                syncMessage = "已解绑百度网盘",
                qrStatusText = ""
            )
        }
    }

    fun syncBaiduLibrary(silent: Boolean = false) {
        viewModelScope.launch {
            syncBaiduLibrarySuspend(silent)
            ensureActiveSeriesLoaded()
        }
    }

    private suspend fun syncBaiduLibrarySuspend(silent: Boolean) {
        val state = _uiState.value
        if (!state.auth.isBound) {
            if (!silent) {
                _uiState.update { it.copy(syncMessage = "尚未绑定百度网盘，请先扫码授权") }
            }
            return
        }
        _uiState.update { it.copy(isSyncing = true, syncMessage = if (silent) null else "正在同步百度网盘目录…") }
        val result = repo.syncFromBaidu(state.settings)
        result.onSuccess { synced ->
            if (synced.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncMessage = "目录 ${state.settings.baiduRootDir} 暂无音视频资源"
                    )
                }
            } else {
                val vAlbums = synced.count { it.type == MediaType.VIDEO }
                val aAlbums = synced.count { it.type == MediaType.AUDIO }
                _uiState.update { cur ->
                    val realRecents = cur.recents.filter { it.fsId > 0L }
                    val validCurrentKey = synced.any { "series_${it.id}" == cur.selectedCategoryKey } ||
                        cur.selectedCategoryKey == SidebarCategory.Recents.key ||
                        cur.selectedCategoryKey == SidebarCategory.AudioSongs.key
                    val nextKey = when {
                        validCurrentKey && !(cur.selectedCategoryKey == SidebarCategory.Recents.key && realRecents.isEmpty()) -> cur.selectedCategoryKey
                        realRecents.isNotEmpty() -> SidebarCategory.Recents.key
                        else -> synced.firstOrNull { it.type == MediaType.VIDEO }?.let { "series_${it.id}" }
                            ?: SidebarCategory.Recents.key
                    }
                    cur.copy(
                        isSyncing = false,
                        albums = synced,
                        folderCache = emptyMap(),
                        selectedCategoryKey = nextKey,
                        isDemoMode = false,
                        syncMessage = "已同步 ${state.settings.baiduRootDir}：${vAlbums} 个视频系列，${aAlbums} 个儿歌合集"
                    )
                }
            }
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    syncMessage = if (silent) null else "同步失败：${err.message}"
                )
            }
        }
    }

    suspend fun resolvePlayback(item: MediaItem): Result<ResolvedPlayback> =
        repo.resolvePlayback(item, _uiState.value.settings)
}
