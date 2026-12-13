package com.danbaokids.tv.data

/**
 * 首次安装且尚未绑定百度网盘时展示的内置演示专辑，
 * 方便立刻在电视上体验「蛋宝儿歌」完整交互与播放效果。
 */
object DemoCatalog {

    private const val SAMPLE_VIDEO_1 = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4"
    private const val SAMPLE_VIDEO_2 = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4"
    private const val SAMPLE_VIDEO_3 = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"
    private const val SAMPLE_AUDIO_1 = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3"
    private const val SAMPLE_AUDIO_2 = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3"
    private const val SAMPLE_AUDIO_3 = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-3.mp3"

    fun buildDemoAlbums(): List<Album> = listOf(
        Album(
            id = "demo_classic",
            title = "经典儿歌",
            type = MediaType.VIDEO,
            artStyle = AlbumArtStyle.CLASSIC_SONGS,
            items = listOf(
                demoVideo("v1", "01 两只老虎", "demo_classic", "经典儿歌", SAMPLE_VIDEO_1, 155_000L, AlbumArtStyle.CLASSIC_SONGS),
                demoVideo("v2", "02 小星星", "demo_classic", "经典儿歌", SAMPLE_VIDEO_2, 138_000L, AlbumArtStyle.CLASSIC_SONGS),
                demoVideo("v3", "03 拔萝卜", "demo_classic", "经典儿歌", SAMPLE_VIDEO_3, 146_000L, AlbumArtStyle.CLASSIC_SONGS),
                demoVideo("v4", "04 世上只有妈妈好", "demo_classic", "经典儿歌", SAMPLE_VIDEO_1, 162_000L, AlbumArtStyle.CLASSIC_SONGS),
                demoVideo("v5", "05 数鸭子", "demo_classic", "经典儿歌", SAMPLE_VIDEO_2, 129_000L, AlbumArtStyle.CLASSIC_SONGS)
            )
        ),
        Album(
            id = "demo_english",
            title = "英语启蒙",
            type = MediaType.VIDEO,
            artStyle = AlbumArtStyle.ENGLISH_ABC,
            items = listOf(
                demoVideo("v6", "01 ABC 字母歌", "demo_english", "英语启蒙", SAMPLE_VIDEO_2, 120_000L, AlbumArtStyle.ENGLISH_ABC),
                demoVideo("v7", "02 Twinkle Little Star", "demo_english", "英语启蒙", SAMPLE_VIDEO_1, 145_000L, AlbumArtStyle.ENGLISH_ABC),
                demoVideo("v8", "03 Head Shoulders Knees", "demo_english", "英语启蒙", SAMPLE_VIDEO_3, 134_000L, AlbumArtStyle.ENGLISH_ABC)
            )
        ),
        Album(
            id = "demo_bedtime",
            title = "睡前绘本",
            type = MediaType.VIDEO,
            artStyle = AlbumArtStyle.BEDTIME_BOOK,
            items = listOf(
                demoVideo("v9", "01 月亮的味道", "demo_bedtime", "睡前绘本", SAMPLE_VIDEO_3, 180_000L, AlbumArtStyle.BEDTIME_BOOK),
                demoVideo("v10", "02 猜猜我有多爱你", "demo_bedtime", "睡前绘本", SAMPLE_VIDEO_1, 195_000L, AlbumArtStyle.BEDTIME_BOOK),
                demoVideo("v11", "03 晚安小兔子", "demo_bedtime", "睡前绘本", SAMPLE_VIDEO_2, 168_000L, AlbumArtStyle.BEDTIME_BOOK)
            )
        ),
        Album(
            id = "demo_dino",
            title = "恐龙动画",
            type = MediaType.VIDEO,
            artStyle = AlbumArtStyle.DINOSAUR,
            items = listOf(
                demoVideo("v12", "01 霸王龙刷牙歌", "demo_dino", "恐龙动画", SAMPLE_VIDEO_1, 142_000L, AlbumArtStyle.DINOSAUR),
                demoVideo("v13", "02 三角龙去郊游", "demo_dino", "恐龙动画", SAMPLE_VIDEO_2, 158_000L, AlbumArtStyle.DINOSAUR),
                demoVideo("v14", "03 恐龙晚安舞", "demo_dino", "恐龙动画", SAMPLE_VIDEO_3, 136_000L, AlbumArtStyle.DINOSAUR)
            )
        ),
        Album(
            id = "demo_lullaby",
            title = "睡前摇篮曲",
            type = MediaType.AUDIO,
            artStyle = AlbumArtStyle.LULLABY_MOON,
            items = listOf(
                demoAudio("a1", "01 小星星", "demo_lullaby", "睡前摇篮曲", SAMPLE_AUDIO_1, 165_000L, AlbumArtStyle.LULLABY_MOON),
                demoAudio("a2", "02 摇篮曲", "demo_lullaby", "睡前摇篮曲", SAMPLE_AUDIO_2, 190_000L, AlbumArtStyle.LULLABY_MOON),
                demoAudio("a3", "03 小兔子乖乖", "demo_lullaby", "睡前摇篮曲", SAMPLE_AUDIO_3, 152_000L, AlbumArtStyle.LULLABY_MOON),
                demoAudio("a4", "04 两只老虎", "demo_lullaby", "睡前摇篮曲", SAMPLE_AUDIO_1, 144_000L, AlbumArtStyle.LULLABY_MOON),
                demoAudio("a5", "05 数鸭子", "demo_lullaby", "睡前摇篮曲", SAMPLE_AUDIO_2, 138_000L, AlbumArtStyle.LULLABY_MOON)
            )
        ),
        Album(
            id = "demo_ears",
            title = "宝宝磨耳朵",
            type = MediaType.AUDIO,
            artStyle = AlbumArtStyle.EARS_MUSIC,
            items = listOf(
                demoAudio("a6", "01 虫儿飞", "demo_ears", "宝宝磨耳朵", SAMPLE_AUDIO_2, 174_000L, AlbumArtStyle.EARS_MUSIC),
                demoAudio("a7", "02 蜗牛与黄鹂鸟", "demo_ears", "宝宝磨耳朵", SAMPLE_AUDIO_3, 148_000L, AlbumArtStyle.EARS_MUSIC),
                demoAudio("a8", "03 小毛驴", "demo_ears", "宝宝磨耳朵", SAMPLE_AUDIO_1, 135_000L, AlbumArtStyle.EARS_MUSIC)
            )
        )
    )

    private fun demoVideo(
        id: String,
        title: String,
        albumId: String,
        albumTitle: String,
        url: String,
        durationMs: Long,
        style: AlbumArtStyle
    ) = MediaItem(
        id = id,
        title = title,
        albumId = albumId,
        albumTitle = albumTitle,
        type = MediaType.VIDEO,
        directUrl = url,
        durationMs = durationMs,
        artStyle = style
    )

    private fun demoAudio(
        id: String,
        title: String,
        albumId: String,
        albumTitle: String,
        url: String,
        durationMs: Long,
        style: AlbumArtStyle
    ) = MediaItem(
        id = id,
        title = title,
        albumId = albumId,
        albumTitle = albumTitle,
        type = MediaType.AUDIO,
        directUrl = url,
        durationMs = durationMs,
        artStyle = style
    )
}
