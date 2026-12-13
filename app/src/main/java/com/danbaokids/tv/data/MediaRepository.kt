package com.danbaokids.tv.data

class MediaRepository(
    val prefs: PrefsStore,
    val api: BaiduNetdiskApi
) {
    fun loadInitialAlbums(): Pair<List<Album>, Boolean> {
        val auth = prefs.loadAuth()
        if (auth.isBound) {
            val cached = prefs.loadCachedAlbums()
            return cached to false
        }
        return emptyList<Album>() to true
    }

    suspend fun ensureValidToken(settings: AppSettings): Result<BaiduAuthState> {
        val auth = prefs.loadAuth()
        if (!auth.isBound) return Result.failure(IllegalStateException("尚未绑定百度网盘"))
        if (!auth.isExpiredSoon) return Result.success(auth)

        val refreshed = api.refreshAccessToken(
            refreshToken = auth.refreshToken,
            appKey = settings.baiduAppKey,
            secretKey = settings.baiduSecretKey
        )
        return refreshed.onSuccess { prefs.saveAuth(it) }
    }

    suspend fun syncFromBaidu(settings: AppSettings): Result<List<Album>> {
        val auth = ensureValidToken(settings).getOrElse { return Result.failure(it) }
        return api.syncHomeAlbums(auth.accessToken, settings.baiduRootDir).onSuccess { albums ->
            if (albums.isNotEmpty()) {
                prefs.saveCachedAlbums(albums)
            }
        }
    }

    suspend fun loadFolderContent(
        folderTitle: String,
        folderPath: String,
        mediaType: MediaType,
        artStyle: AlbumArtStyle,
        settings: AppSettings
    ): Result<FolderContent> {
        val auth = ensureValidToken(settings).getOrElse { return Result.failure(it) }
        return api.loadFolderContent(auth.accessToken, folderTitle, folderPath, mediaType, artStyle)
    }

    suspend fun refreshRecentThumbs(recents: List<RecentItem>, settings: AppSettings): List<RecentItem> {
        val ids = recents.mapNotNull { if (it.fsId > 0L) it.fsId else null }
        if (ids.isEmpty()) return recents
        val auth = ensureValidToken(settings).getOrNull() ?: return recents
        val freshMap = api.fetchFreshThumbs(auth.accessToken, ids).getOrDefault(emptyMap())
        if (freshMap.isEmpty()) return recents
        val updated = recents.map { item ->
            val freshUrl = freshMap[item.fsId]
            if (!freshUrl.isNullOrBlank()) item.copy(thumbUrl = freshUrl) else item
        }
        prefs.saveRecentsList(updated)
        return updated
    }

    suspend fun resolvePlayback(item: MediaItem, settings: AppSettings): Result<ResolvedPlayback> {
        if (!item.directUrl.isNullOrBlank()) {
            return Result.success(
                ResolvedPlayback(
                    url = item.directUrl,
                    qualityBadge = if (item.type == MediaType.VIDEO) "演示 720P" else "演示音频"
                )
            )
        }
        val auth = ensureValidToken(settings).getOrElse { return Result.failure(it) }
        return api.resolvePlayback(auth.accessToken, item, settings.qualityPolicy)
    }
}
