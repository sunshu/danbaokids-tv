package com.danbaokids.tv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.danbaokids.tv.ui.AppViewModel
import com.danbaokids.tv.ui.TvScreen
import com.danbaokids.tv.ui.screens.AppUpdateDialog
import com.danbaokids.tv.ui.screens.AudioPlayerScreen
import com.danbaokids.tv.ui.screens.FolderBrowserScreen
import com.danbaokids.tv.ui.screens.HomeScreen
import com.danbaokids.tv.ui.screens.SettingsScreen
import com.danbaokids.tv.ui.screens.SplashLoadingScreen
import com.danbaokids.tv.ui.screens.VideoPlayerScreen
import com.danbaokids.tv.ui.theme.DanbaoTvTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            DanbaoTvTheme {
                val vm: AppViewModel = viewModel()
                val state by vm.uiState.collectAsState()

                Box(modifier = Modifier.fillMaxSize()) {
                    when (val screen = state.currentScreen) {
                        TvScreen.Home -> HomeScreen(
                            state = state,
                            onSelectCategory = vm::selectSidebarCategory,
                            onOpenAlbum = { album -> vm.openAlbum(album) },
                            onPlayEpisode = vm::playEpisodeFromFolder,
                            onOpenRecent = vm::openRecent,
                            onOpenSettings = vm::openSettings
                        )

                        is TvScreen.FolderBrowser -> FolderBrowserScreen(
                            content = screen.content,
                            isLoadingChild = state.isLoadingFolder,
                            errorTip = state.syncMessage,
                            onOpenSubAlbum = { sub -> vm.openAlbum(sub) },
                            onPlayDirectItems = { vm.playFolderDirectItems(screen.content) },
                            onBack = vm::navigateBack
                        )

                        is TvScreen.VideoPlayer -> VideoPlayerScreen(
                            album = screen.album,
                            startIndex = screen.startIndex,
                            resumePositionMs = screen.resumePositionMs,
                            playbackAction = state.settings.playbackAction,
                            onTogglePlaybackAction = vm::updatePlaybackAction,
                            resolvePlayback = vm::resolvePlayback,
                            onProgress = vm::recordPlaybackProgress,
                            onBack = vm::navigateBack
                        )

                        is TvScreen.AudioPlayer -> AudioPlayerScreen(
                            album = screen.album,
                            startIndex = screen.startIndex,
                            resolvePlayback = vm::resolvePlayback,
                            onProgress = vm::recordPlaybackProgress,
                            onBack = vm::navigateBack
                        )

                        TvScreen.Settings -> SettingsScreen(
                            state = state,
                            onBack = vm::navigateBack,
                            onRefreshQr = vm::requestQrLogin,
                            onSyncNow = { vm.syncBaiduLibrary(silent = false) },
                            onUnbind = vm::unbindBaidu,
                            onUpdateQuality = vm::updateQualityPolicy,
                            onUpdatePlaybackAction = vm::updatePlaybackAction,
                            onCheckUpdate = { vm.checkForUpdate(silent = false) },
                            onOpenUpdateDialog = vm::openUpdateDialog,
                            onSaveBaiduConfig = vm::updateBaiduConfig
                        )
                    }

                    if (state.showUpdateDialog && state.availableUpdate != null) {
                        AppUpdateDialog(
                            state = state,
                            onConfirmUpdate = vm::startOrInstallUpdate,
                            onDismiss = vm::dismissUpdateDialog
                        )
                    }

                    // 暖奶白开屏 Loading 页（平滑淡出进入首页）
                    AnimatedVisibility(
                        visible = state.showSplash,
                        exit = fadeOut()
                    ) {
                        SplashLoadingScreen(statusText = state.splashStatus)
                    }
                }
            }
        }
    }
}
