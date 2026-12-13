package com.danbaokids.tv.data

import android.content.Context
import com.danbaokids.tv.BuildConfig
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class PrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("danbaokids_tv_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun loadSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null)
        val saved = if (raw != null) {
            runCatching { gson.fromJson(raw, AppSettings::class.java) }.getOrNull()
        } else {
            null
        }
        val base = saved ?: AppSettings()
        val resolvedRoot = when {
            base.baiduRootDir.isBlank() ||
                base.baiduRootDir == "/apps/蛋宝儿歌" -> BuildConfig.BAIDU_ROOT_DIR.ifBlank { "/蛋宝儿歌" }
            else -> base.baiduRootDir
        }
        return base.copy(
            baiduAppKey = base.baiduAppKey.ifBlank { BuildConfig.BAIDU_APP_KEY },
            baiduSecretKey = base.baiduSecretKey.ifBlank { BuildConfig.BAIDU_SECRET_KEY },
            baiduRootDir = resolvedRoot,
            githubUpdateRepo = base.githubUpdateRepo.ifBlank { BuildConfig.GITHUB_UPDATE_REPO }
        )
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit().putString(KEY_SETTINGS, gson.toJson(settings)).apply()
    }

    fun loadAuth(): BaiduAuthState {
        val raw = prefs.getString(KEY_AUTH, null) ?: return BaiduAuthState()
        return runCatching { gson.fromJson(raw, BaiduAuthState::class.java) }.getOrNull() ?: BaiduAuthState()
    }

    fun saveAuth(auth: BaiduAuthState) {
        prefs.edit().putString(KEY_AUTH, gson.toJson(auth)).apply()
    }

    fun clearAuth() {
        prefs.edit().remove(KEY_AUTH).apply()
    }

    fun loadRecents(): List<RecentItem> {
        val raw = prefs.getString(KEY_RECENTS, null) ?: return emptyList()
        val type = object : TypeToken<List<RecentItem>>() {}.type
        return runCatching { gson.fromJson<List<RecentItem>>(raw, type) }.getOrNull() ?: emptyList()
    }

    fun saveRecent(item: RecentItem): List<RecentItem> {
        val current = loadRecents().filterNot { it.mediaId == item.mediaId }.toMutableList()
        current.add(0, item)
        val trimmed = current.take(12)
        prefs.edit().putString(KEY_RECENTS, gson.toJson(trimmed)).apply()
        return trimmed
    }

    fun saveRecentsList(items: List<RecentItem>) {
        prefs.edit().putString(KEY_RECENTS, gson.toJson(items.take(12))).apply()
    }

    fun loadCachedAlbums(): List<Album> {
        val raw = prefs.getString(KEY_CACHED_ALBUMS, null) ?: return emptyList()
        val type = object : TypeToken<List<Album>>() {}.type
        return runCatching { gson.fromJson<List<Album>>(raw, type) }.getOrNull() ?: emptyList()
    }

    fun saveCachedAlbums(albums: List<Album>) {
        prefs.edit().putString(KEY_CACHED_ALBUMS, gson.toJson(albums)).apply()
    }

    fun clearCachedAlbums() {
        prefs.edit().remove(KEY_CACHED_ALBUMS).apply()
    }

    companion object {
        private const val KEY_SETTINGS = "settings_v1"
        private const val KEY_AUTH = "baidu_auth_v1"
        private const val KEY_RECENTS = "recents_v1"
        private const val KEY_CACHED_ALBUMS = "cached_albums_v1"
    }
}
