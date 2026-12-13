package com.danbaokids.tv.ui.screens

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.danbaokids.tv.data.*
import com.danbaokids.tv.ui.components.AlbumArtwork
import com.danbaokids.tv.ui.theme.DanbaoColors
import com.danbaokids.tv.ui.theme.KidWhiteFocusCard
import com.danbaokids.tv.ui.theme.MeadowPastelBackground
import com.danbaokids.tv.ui.theme.TvPillButton
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

/**
 * 丝滑动画全屏 + 原生 TV 遥控器操作 + 紧凑 3 图选集栏的视频播放页：
 * - 单一持久化 PlayerView：分屏 ↔ 全屏全程 380ms 平滑缩放过渡，零黑屏、零声音中断
 * - 起播/切集后 1 秒无操作自动丝滑展开为纯全屏
 * - TV 遥控器习惯：OK 暂停/继续、左右快退/快进 10 秒、下键/菜单呼出选集并聚焦当前集、上键显隐进度条、返回直接退出
 * - 手机触控：画面左右滑动快进/快退、双击暂停、进度条点击/拖拽
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    album: Album,
    startIndex: Int,
    resumePositionMs: Long,
    playbackAction: PlaybackAction,
    onTogglePlaybackAction: (PlaybackAction) -> Unit,
    resolvePlayback: suspend (MediaItem) -> Result<ResolvedPlayback>,
    onProgress: (MediaItem, Long, Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var currentIndex by remember(album.id) { mutableIntStateOf(startIndex.coerceIn(0, album.items.lastIndex)) }
    val currentItem = album.items[currentIndex]

    var isFullscreen by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(resumePositionMs) }
    var durationMs by remember { mutableLongStateOf(currentItem.durationMs.coerceAtLeast(1L)) }
    var qualityBadge by remember { mutableStateOf("加载中") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var retryCounter by remember { mutableIntStateOf(0) }

    var showControls by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var splitTimeoutSec by remember { mutableIntStateOf(1) }
    var autoFullscreenCountdown by remember { mutableIntStateOf(0) }

    var isSwipingSeek by remember { mutableStateOf(false) }
    var swipeStartPosMs by remember { mutableLongStateOf(0L) }
    var swipeTargetPosMs by remember { mutableLongStateOf(0L) }
    var seekBubbleText by remember { mutableStateOf<String?>(null) }
    var seekBubbleTick by remember { mutableIntStateOf(0) }

    val episodeListState = rememberLazyListState()
    val currentEpisodeFocus = remember { FocusRequester() }
    val fullscreenFocus = remember { FocusRequester() }

    val exoPlayer = remember {
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
        val dataSourceFactory = OkHttpDataSource.Factory(okHttp)
            .setUserAgent(BaiduNetdiskApi.PAN_USER_AGENT)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply { playWhenReady = true }
    }

    fun seekByDelta(deltaMs: Long) {
        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, durationMs)
        exoPlayer.seekTo(target)
        positionMs = target
        val sec = deltaMs / 1000L
        seekBubbleText = if (sec >= 0) "快进 +${sec}秒" else "快退 ${sec}秒"
        seekBubbleTick++
        showControls = true
        interactionTick++
    }

    LaunchedEffect(seekBubbleTick, isSwipingSeek) {
        if (!isSwipingSeek && seekBubbleText != null) {
            delay(1200L)
            seekBubbleText = null
        }
    }

    LaunchedEffect(currentIndex) {
        splitTimeoutSec = 1
        interactionTick++
        if (album.items.size > 1) {
            runCatching { episodeListState.animateScrollToItem((currentIndex - 1).coerceAtLeast(0)) }
        }
    }

    LaunchedEffect(isFullscreen) {
        if (isFullscreen) {
            autoFullscreenCountdown = 0
            runCatching { fullscreenFocus.requestFocus() }
        } else if (album.items.size > 1) {
            runCatching {
                episodeListState.animateScrollToItem((currentIndex - 1).coerceAtLeast(0))
                delay(120L)
                currentEpisodeFocus.requestFocus()
            }
        }
    }

    // 1 秒无操作自动丝滑全屏（主动按↓键打开选集时给 4 秒选片时间，操作自动续时）
    LaunchedEffect(isFullscreen, isPlaying, interactionTick, isSwipingSeek, errorMessage) {
        if (!isFullscreen && isPlaying && !isSwipingSeek && errorMessage == null) {
            var left = splitTimeoutSec.coerceAtLeast(1)
            autoFullscreenCountdown = left
            while (left > 0) {
                delay(1000L)
                left--
                autoFullscreenCountdown = left
            }
            isFullscreen = true
            showControls = false
        } else {
            autoFullscreenCountdown = 0
        }
    }

    LaunchedEffect(showControls, interactionTick, isPlaying, isSwipingSeek, isFullscreen) {
        if (showControls && isPlaying && !isSwipingSeek && errorMessage == null) {
            delay(if (isFullscreen) 3000L else 4200L)
            showControls = false
        }
    }

    DisposableEffect(exoPlayer, currentIndex, playbackAction) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    errorMessage = null
                    val d = exoPlayer.duration
                    if (d > 0) durationMs = d
                } else if (playbackState == Player.STATE_ENDED) {
                    if (playbackAction == PlaybackAction.REPEAT_ONE) {
                        exoPlayer.seekTo(0L)
                        exoPlayer.play()
                    } else if (currentIndex < album.items.lastIndex) {
                        currentIndex += 1
                    } else {
                        currentIndex = 0
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                errorMessage = "视频播放遇到问题：${error.errorCodeName}"
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    DisposableEffect(Unit) {
        onDispose {
            onProgress(currentItem, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(durationMs))
            exoPlayer.release()
        }
    }

    LaunchedEffect(currentItem.id, retryCounter) {
        isBuffering = true
        errorMessage = null
        val resolved = resolvePlayback(currentItem)
        resolved.onSuccess { play ->
            qualityBadge = play.qualityBadge
            exoPlayer.setMediaItem(ExoMediaItem.fromUri(play.url))
            exoPlayer.prepare()
            if (currentIndex == startIndex && resumePositionMs > 3000L && retryCounter == 0) {
                exoPlayer.seekTo(resumePositionMs)
            }
            exoPlayer.play()
        }.onFailure { err ->
            isBuffering = false
            errorMessage = err.message ?: "无法解析视频地址"
        }
    }

    LaunchedEffect(exoPlayer, currentItem.id) {
        var tick = 0
        while (true) {
            delay(400L)
            if (!isSwipingSeek) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            val d = exoPlayer.duration
            if (d > 0) durationMs = d
            tick++
            if (tick % 12 == 0 && positionMs > 1000L) {
                onProgress(currentItem, positionMs, durationMs)
            }
        }
    }

    BackHandler {
        onProgress(currentItem, exoPlayer.currentPosition, durationMs)
        onBack()
    }

    // 丝滑全屏过渡动画参数（380ms 缓动，单一 PlayerView 绝不重建闪烁）
    val animSpec = tween<Dp>(durationMillis = 380, easing = FastOutSlowInEasing)
    val floatSpec = tween<Float>(durationMillis = 380, easing = FastOutSlowInEasing)

    MeadowPastelBackground(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { ev ->
                if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    val code = ev.nativeKeyEvent.keyCode
                    when (code) {
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            showControls = true
                            interactionTick++
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_CHANNEL_UP -> {
                            if (album.items.size > 1) {
                                onProgress(currentItem, positionMs, durationMs)
                                currentIndex = (currentIndex + 1) % album.items.size
                            }
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                            if (album.items.size > 1) {
                                onProgress(currentItem, positionMs, durationMs)
                                currentIndex = if (currentIndex == 0) album.items.lastIndex else currentIndex - 1
                            }
                            return@onPreviewKeyEvent true
                        }
                    }

                    if (isFullscreen) {
                        when (code) {
                            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                showControls = true
                                interactionTick++
                                return@onPreviewKeyEvent true
                            }
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                seekByDelta(-10_000L)
                                return@onPreviewKeyEvent true
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                seekByDelta(10_000L)
                                return@onPreviewKeyEvent true
                            }
                            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MENU -> {
                                splitTimeoutSec = 4
                                isFullscreen = false
                                showControls = true
                                interactionTick++
                                return@onPreviewKeyEvent true
                            }
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                showControls = !showControls
                                interactionTick++
                                return@onPreviewKeyEvent true
                            }
                        }
                    } else {
                        splitTimeoutSec = 4
                        interactionTick++
                    }
                }
                false
            }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val compact = maxHeight < 460.dp
            val hasEpisodes = album.items.size > 1

            val outerPadH by animateDpAsState(if (isFullscreen) 0.dp else if (compact) 14.dp else 26.dp, animSpec, label = "padH")
            val outerPadV by animateDpAsState(if (isFullscreen) 0.dp else if (compact) 8.dp else 16.dp, animSpec, label = "padV")
            val topBarHeight by animateDpAsState(if (isFullscreen) 0.dp else if (compact) 42.dp else 54.dp, animSpec, label = "topH")
            val splitGap by animateDpAsState(if (isFullscreen || !hasEpisodes) 0.dp else if (compact) 12.dp else 18.dp, animSpec, label = "gap")
            val rightPanelWidth by animateDpAsState(
                targetValue = if (isFullscreen || !hasEpisodes) 0.dp else maxWidth * if (compact) 0.215f else 0.225f,
                animationSpec = animSpec,
                label = "rightW"
            )
            val chromeAlpha by animateFloatAsState(if (isFullscreen) 0f else 1f, floatSpec, label = "chromeAlpha")
            val blackBackdropAlpha by animateFloatAsState(if (isFullscreen) 1f else 0f, floatSpec, label = "blackBg")
            val videoCorner by animateDpAsState(if (isFullscreen) 0.dp else if (compact) 16.dp else 22.dp, animSpec, label = "corner")
            val videoBorder by animateDpAsState(if (isFullscreen) 0.dp else 3.5.dp, animSpec, label = "border")

            // 全屏时平滑淡入纯黑护眼影院底色
            if (blackBackdropAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = blackBackdropAlpha))
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = outerPadH, vertical = outerPadV)
            ) {
                // 顶部栏（全屏时平滑收起高度并淡出）
                if (topBarHeight > 1.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(topBarHeight)
                            .alpha(chromeAlpha)
                            .padding(bottom = if (compact) 6.dp else 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            TvPillButton(
                                onClick = {
                                    onProgress(currentItem, exoPlayer.currentPosition, durationMs)
                                    onBack()
                                },
                                active = true,
                                activeBg = DanbaoColors.OrangeActive,
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "返回",
                                    tint = Color.White,
                                    modifier = Modifier.size(if (compact) 22.dp else 26.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = currentItem.title,
                                color = DanbaoColors.WarmOrangeTitle,
                                fontSize = if (compact) 17.sp else 23.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.85f))
                                    .border(1.dp, DanbaoColors.SidebarDivider, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 11.dp, vertical = 4.dp)
                            ) {
                                Text(qualityBadge, color = DanbaoColors.SubTextDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            TvPillButton(
                                onClick = {
                                    isFullscreen = true
                                    showControls = false
                                },
                                active = true,
                                activeBg = DanbaoColors.GrassGreen,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Fullscreen, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    val fsLabel = if (autoFullscreenCountdown > 0) "全屏 (${autoFullscreenCountdown}s)" else "全屏"
                                    Text(fsLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // 主体区：单一持久化视频容器 + 平滑滑出的右侧紧凑选集栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(splitGap)
                ) {
                    val videoShape = RoundedCornerShape(videoCorner)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(videoShape)
                            .then(
                                if (videoBorder > 0.2.dp) Modifier.border(videoBorder, DanbaoColors.WarmYellowFrame, videoShape) else Modifier
                            )
                            .background(Color.Black)
                            .focusRequester(fullscreenFocus)
                            .focusable(enabled = isFullscreen)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = {
                                        showControls = !showControls
                                        interactionTick++
                                    },
                                    onDoubleTap = {
                                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                        showControls = true
                                        interactionTick++
                                    }
                                )
                            }
                            .pointerInput(durationMs) {
                                var totalDragPx = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        totalDragPx = 0f
                                        swipeStartPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                        swipeTargetPosMs = swipeStartPosMs
                                        isSwipingSeek = true
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        totalDragPx += dragAmount
                                        val widthPx = size.width.coerceAtLeast(1)
                                        val spanMs = durationMs.coerceIn(30_000L, 120_000L)
                                        val deltaMs = ((totalDragPx / widthPx) * spanMs).roundToLong()
                                        val target = (swipeStartPosMs + deltaMs).coerceIn(0L, durationMs)
                                        swipeTargetPosMs = target
                                        positionMs = target
                                        val sec = (target - swipeStartPosMs) / 1000L
                                        seekBubbleText = if (sec >= 0) "快进 +${sec}秒" else "快退 ${sec}秒"
                                    },
                                    onDragEnd = {
                                        exoPlayer.seekTo(swipeTargetPosMs)
                                        isSwipingSeek = false
                                        seekBubbleTick++
                                        showControls = true
                                        interactionTick++
                                    },
                                    onDragCancel = {
                                        isSwipingSeek = false
                                        seekBubbleText = null
                                    }
                                )
                            }
                    ) {
                        // 唯一持久化 PlayerView（全屏动画期间绝不闪烁重启）
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = exoPlayer
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    keepScreenOn = true
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // 快进/快退中央预览气泡
                        val bubble = seekBubbleText
                        if (bubble != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0xCC1B2438))
                                    .padding(horizontal = 24.dp, vertical = 12.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(bubble, color = DanbaoColors.YellowFocus, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "${formatDuration(positionMs)} / ${formatDuration(durationMs)}",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // 缓冲中
                        if (isBuffering && errorMessage == null && bubble == null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0xBB161F3B))
                                    .padding(horizontal = 22.dp, vertical = 14.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(color = DanbaoColors.YellowFocus, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text("正在缓冲动画…", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        // 全屏模式顶部条
                        androidx.compose.animation.AnimatedVisibility(
                            visible = isFullscreen && showControls && errorMessage == null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.align(Alignment.TopCenter)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                                    .padding(horizontal = 22.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(DanbaoColors.OrangeActive)
                                            .clickable {
                                                onProgress(currentItem, exoPlayer.currentPosition, durationMs)
                                                onBack()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "返回", tint = Color.White, modifier = Modifier.size(24.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = "${album.title} · ${currentItem.title}",
                                        color = Color.White,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (hasEpisodes) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(DanbaoColors.GrassGreen)
                                                .clickable {
                                                    splitTimeoutSec = 4
                                                    isFullscreen = false
                                                    showControls = true
                                                    interactionTick++
                                                }
                                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                        ) {
                                            Text("选集（按↓键）", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0x88000000))
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(qualityBadge, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // 底部极简儿童播控条
                        androidx.compose.animation.AnimatedVisibility(
                            visible = (showControls || isSwipingSeek) && errorMessage == null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC0D1B2A))))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                KidRoundControlButton(
                                    icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    bgColor = DanbaoColors.GrassGreen,
                                    size = 40.dp,
                                    onClick = {
                                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                        interactionTick++
                                    }
                                )

                                InteractiveKidProgressBar(
                                    progress = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                                    onSeekFraction = { frac ->
                                        val target = (durationMs * frac).roundToLong().coerceIn(0L, durationMs)
                                        positionMs = target
                                        exoPlayer.seekTo(target)
                                        interactionTick++
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(26.dp)
                                )

                                Text(
                                    text = "${formatDuration(positionMs)}/${formatDuration(durationMs)}",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                KidRoundControlButton(
                                    icon = if (playbackAction == PlaybackAction.REPEAT_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                    bgColor = DanbaoColors.GrassGreen,
                                    size = 36.dp,
                                    onClick = {
                                        val next = if (playbackAction == PlaybackAction.AUTO_NEXT) {
                                            PlaybackAction.REPEAT_ONE
                                        } else {
                                            PlaybackAction.AUTO_NEXT
                                        }
                                        onTogglePlaybackAction(next)
                                        interactionTick++
                                    }
                                )

                                KidRoundControlButton(
                                    icon = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                    bgColor = DanbaoColors.OrangeActive,
                                    size = 36.dp,
                                    onClick = {
                                        if (isFullscreen) {
                                            splitTimeoutSec = 4
                                            isFullscreen = false
                                        } else {
                                            isFullscreen = true
                                        }
                                        interactionTick++
                                    }
                                )
                            }
                        }

                        // 错误提示弹窗
                        if (errorMessage != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xCC111827)),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color.White)
                                        .padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(errorMessage!!, color = DanbaoColors.TitleDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(14.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        TvPillButton(onClick = { retryCounter++ }, active = true, activeBg = DanbaoColors.OrangeActive) {
                                            Text("重试播放", color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                        TvPillButton(onClick = onBack, active = true, activeBg = Color(0xFFE2E8F0)) {
                                            Text("返回", color = DanbaoColors.TitleDark, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 右侧紧凑选集栏（全屏时平滑收缩宽度至 0 并淡出；分屏时同屏清爽展示 3 集！）
                    if (rightPanelWidth > 2.dp && hasEpisodes) {
                        Column(
                            modifier = Modifier
                                .width(rightPanelWidth)
                                .fillMaxHeight()
                                .alpha(chromeAlpha)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 5.dp, start = 2.dp, end = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = album.title,
                                    color = DanbaoColors.TitleDark,
                                    fontSize = if (compact) 12.sp else 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${currentIndex + 1}/${album.items.size}",
                                    color = DanbaoColors.SubTextDark,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            LazyColumn(
                                state = episodeListState,
                                verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp),
                                contentPadding = PaddingValues(2.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(album.items, key = { _, ep -> ep.id }) { idx, ep ->
                                    val isCurrent = idx == currentIndex
                                    KidWhiteFocusCard(
                                        onClick = {
                                            onProgress(currentItem, positionMs, durationMs)
                                            currentIndex = idx
                                            splitTimeoutSec = 1
                                            interactionTick++
                                        },
                                        activeGreen = isCurrent,
                                        shape = RoundedCornerShape(12.dp),
                                        focusedScale = 1.04f,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (isCurrent) Modifier.focusRequester(currentEpisodeFocus) else Modifier)
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(16f / 9f)
                                                    .padding(2.dp)
                                                    .clip(RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp))
                                            ) {
                                                AlbumArtwork(
                                                    coverUrl = ep.thumbUrl ?: album.coverUrl,
                                                    artStyle = ep.artStyle,
                                                    cacheKey = ep.id,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(if (isCurrent) DanbaoColors.GrassGreen else Color.White)
                                                    .padding(horizontal = 5.dp, vertical = if (compact) 3.dp else 5.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = ep.title,
                                                    color = if (isCurrent) Color.White else DanbaoColors.TitleDark,
                                                    fontSize = if (compact) 10.sp else 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KidRoundControlButton(
    icon: ImageVector,
    bgColor: Color,
    size: Dp,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Box(
        modifier = Modifier
            .size(size)
            .scale(if (focused) 1.14f else 1f)
            .clip(CircleShape)
            .background(bgColor)
            .border(if (focused) 3.dp else 2.dp, if (focused) DanbaoColors.YellowFocus else Color.White, CircleShape)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .focusable(interactionSource = interactionSource),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.6f)
        )
    }
}

@Composable
private fun InteractiveKidProgressBar(
    progress: Float,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeekFraction(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeekFraction(frac)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val barH = 8.dp.toPx()
            val cy = size.height / 2f
            val filledW = (size.width * progress).coerceIn(0f, size.width)

            drawRoundRect(
                color = Color(0x55FFFFFF),
                topLeft = Offset(0f, cy - barH / 2f),
                size = Size(size.width, barH),
                cornerRadius = CornerRadius(barH / 2f)
            )
            drawRoundRect(
                color = DanbaoColors.GrassGreen,
                topLeft = Offset(0f, cy - barH / 2f),
                size = Size(filledW, barH),
                cornerRadius = CornerRadius(barH / 2f)
            )
            val knobR = 9.dp.toPx()
            val kx = filledW.coerceIn(knobR, size.width - knobR)
            drawCircle(Color.White, radius = knobR + 2.dp.toPx(), center = Offset(kx, cy))
            drawCircle(DanbaoColors.OrangeActive, radius = knobR, center = Offset(kx, cy))
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%02d:%02d".format(min, sec)
}
