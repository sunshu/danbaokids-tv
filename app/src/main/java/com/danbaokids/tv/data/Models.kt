package com.danbaokids.tv.data

enum class MediaType {
    VIDEO,
    AUDIO
}

enum class AlbumArtStyle {
    PEPPA_PIG,
    BABYBUS,
    PAW_PATROL,
    BEILEHU_CN,
    BEILEHU_EN,
    CLASSIC_SONGS,
    ENGLISH_ABC,
    BEDTIME_BOOK,
    DINOSAUR,
    LULLABY_MOON,
    EARS_MUSIC
}

data class MediaItem(
    val id: String,
    val fsId: Long = 0L,
    val title: String,
    val albumId: String,
    val albumTitle: String,
    val type: MediaType,
    val remotePath: String = "",
    val thumbUrl: String? = null,
    val directUrl: String? = null,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val artStyle: AlbumArtStyle = AlbumArtStyle.CLASSIC_SONGS
)

data class Album(
    val id: String,
    val title: String,
    val type: MediaType,
    val coverUrl: String? = null,
    val artStyle: AlbumArtStyle = AlbumArtStyle.CLASSIC_SONGS,
    val remotePath: String = "",
    val subtitleOverride: String? = null,
    val lazyLoadFolder: Boolean = false,
    val items: List<MediaItem> = emptyList()
) {
    val countLabel: String
        get() = subtitleOverride ?: when {
            lazyLoadFolder && items.isEmpty() -> "点开浏览合集"
            type == MediaType.VIDEO -> "${items.size}集"
            else -> "${items.size}首"
        }
}

data class FolderContent(
    val folderTitle: String,
    val folderPath: String,
    val mediaType: MediaType,
    val artStyle: AlbumArtStyle,
    val subAlbums: List<Album>,
    val mediaItems: List<MediaItem>
)

data class RecentItem(
    val mediaId: String,
    val fsId: Long = 0L,
    val remotePath: String = "",
    val albumId: String,
    val albumRemotePath: String = "",
    val title: String,
    val albumTitle: String,
    val type: MediaType,
    val thumbUrl: String? = null,
    val artStyle: AlbumArtStyle = AlbumArtStyle.CLASSIC_SONGS,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0.35f
}

enum class EyeCareMode(val label: String, val minutes: Int, val maxEpisodes: Int) {
    OFF("关闭", 0, 0),
    MIN_15("15分钟", 15, 0),
    MIN_30("30分钟", 30, 0),
    EPISODES_3("3集后休息", 0, 3)
}

enum class QualityPolicy(val label: String) {
    ORIGINAL_DLINK("优先原画"),
    SMART_STREAMING("智能流畅")
}

enum class PlaybackAction(val label: String) {
    AUTO_NEXT("自动连播下一集"),
    REPEAT_ONE("单集循环")
}

enum class AudioPlayMode(val label: String) {
    LIST_LOOP("列表循环"),
    REPEAT_ONE("单曲循环"),
    SHUFFLE("随机播放");

    fun next(): AudioPlayMode = when (this) {
        LIST_LOOP -> REPEAT_ONE
        REPEAT_ONE -> SHUFFLE
        SHUFFLE -> LIST_LOOP
    }
}

data class AppSettings(
    val eyeCareMode: EyeCareMode = EyeCareMode.MIN_30,
    val qualityPolicy: QualityPolicy = QualityPolicy.ORIGINAL_DLINK,
    val playbackAction: PlaybackAction = PlaybackAction.AUTO_NEXT,
    val parentLockEnabled: Boolean = true,
    val baiduAppKey: String = "",
    val baiduSecretKey: String = "",
    val baiduRootDir: String = "/蛋宝儿歌",
    val githubUpdateRepo: String = ""
)

data class BaiduAuthState(
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAtMs: Long = 0L,
    val userName: String = "",
    val vipType: Int = 0
) {
    val isBound: Boolean
        get() = accessToken.isNotBlank() && refreshToken.isNotBlank()

    val isExpiredSoon: Boolean
        get() = System.currentTimeMillis() > (expiresAtMs - 5 * 60 * 1000L)
}

data class DeviceCodeSession(
    val deviceCode: String,
    val userCode: String,
    val verificationUrl: String,
    val qrcodeUrl: String,
    val expiresInSec: Int,
    val intervalSec: Int
)

data class ResolvedPlayback(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val qualityBadge: String = "原画"
)

enum class UpdateSource(val label: String) {
    BAIDU_NETDISK("百度网盘"),
    GITHUB("GitHub")
}

data class AppUpdateInfo(
    val versionName: String,
    val fileName: String,
    val downloadUrl: String = "",
    val sizeBytes: Long = 0L,
    val releaseNotes: String = "",
    val source: UpdateSource,
    val baiduFsId: Long = 0L
)
