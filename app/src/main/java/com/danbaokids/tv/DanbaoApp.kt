package com.danbaokids.tv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.danbaokids.tv.data.BaiduNetdiskApi
import com.danbaokids.tv.data.MediaRepository
import com.danbaokids.tv.data.PrefsStore
import okhttp3.OkHttpClient

class DanbaoApp : Application(), ImageLoaderFactory {

    lateinit var repository: MediaRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val prefs = PrefsStore(this)
        val api = BaiduNetdiskApi()
        repository = MediaRepository(prefs, api)
    }

    override fun newImageLoader(): ImageLoader {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", BaiduNetdiskApi.PAN_USER_AGENT)
                    .build()
                chain.proceed(req)
            }
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(client)
            // 忽略百度网盘缩略图响应里的 no-cache 头，持久缓存已加载过的视频封面
            .respectCacheHeaders(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("video_cover_cache"))
                    .maxSizeBytes(150L * 1024L * 1024L)
                    .build()
            }
            .crossfade(180)
            .build()
    }
}
