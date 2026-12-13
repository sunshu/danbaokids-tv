package com.danbaokids.tv.ui.screens

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.danbaokids.tv.data.*
import com.danbaokids.tv.ui.components.AlbumArtwork
import com.danbaokids.tv.ui.components.DanbaoMascot
import com.danbaokids.tv.ui.components.StarryNightBackground
import com.danbaokids.tv.ui.theme.DanbaoColors
import com.danbaokids.tv.ui.theme.TvFocusCard
import com.danbaokids.tv.ui.theme.TvPillButton
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlin.random.Random

@OptIn(UnstableApi::class)
@Composable
fun AudioPlayerScreen(
    album: Album,
    startIndex: Int,
    resolvePlayback: suspend (MediaItem) -> Result<ResolvedPlayback>,
    onProgress: (MediaItem, Long, Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var currentIndex by remember(album.id) { mutableIntStateOf(startIndex.coerceIn(0, album.items.lastIndex)) }
    val currentTrack = album.items[currentIndex]

    var playMode by remember { mutableStateOf(AudioPlayMode.LIST_LOOP) }
    var isDimEyeCare by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(currentTrack.durationMs.coerceAtLeast(1L)) }
    var statusTip by remember { mutableStateOf<String?>(null) }

    val playBtnFocus = remember { FocusRequester() }

    val exoPlayer = remember {
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
        val factory = OkHttpDataSource.Factory(okHttp)
            .setUserAgent(BaiduNetdiskApi.PAN_USER_AGENT)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(factory))
            .build()
            .apply { playWhenReady = true }
    }

    fun pickNextIndex(): Int = when (playMode) {
        AudioPlayMode.REPEAT_ONE -> currentIndex
        AudioPlayMode.SHUFFLE -> if (album.items.size <= 1) 0 else {
            val candidates = album.items.indices.filter { it != currentIndex }
            candidates[Random.nextInt(candidates.size)]
        }
        AudioPlayMode.LIST_LOOP -> (currentIndex + 1) % album.items.size
    }

    LaunchedEffect(Unit) {
        runCatching { playBtnFocus.requestFocus() }
    }

    DisposableEffect(exoPlayer, currentIndex, playMode) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    statusTip = null
                    val d = exoPlayer.duration
                    if (d > 0) durationMs = d
                } else if (state == Player.STATE_ENDED) {
                    val next = pickNextIndex()
                    if (next == currentIndex) {
                        exoPlayer.seekTo(0L)
                        exoPlayer.play()
                    } else {
                        currentIndex = next
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                statusTip = "音频加载失败：${error.errorCodeName}"
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    DisposableEffect(Unit) {
        onDispose {
            onProgress(currentTrack, exoPlayer.currentPosition, durationMs)
            exoPlayer.release()
        }
    }

    LaunchedEffect(currentTrack.id) {
        statusTip = "正在加载儿歌…"
        val res = resolvePlayback(currentTrack)
        res.onSuccess { play ->
            exoPlayer.setMediaItem(ExoMediaItem.fromUri(play.url))
            exoPlayer.prepare()
            exoPlayer.play()
        }.onFailure { err ->
            statusTip = err.message ?: "无法获取儿歌地址"
        }
    }

    LaunchedEffect(exoPlayer, currentTrack.id) {
        var tick = 0
        while (true) {
            delay(500L)
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val d = exoPlayer.duration
            if (d > 0) durationMs = d
            tick++
            if (tick % 12 == 0 && positionMs > 1000L) {
                onProgress(currentTrack, positionMs, durationMs)
            }
        }
    }

    BackHandler {
        if (isDimEyeCare) {
            isDimEyeCare = false
        } else {
            onProgress(currentTrack, exoPlayer.currentPosition, durationMs)
            onBack()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { ev ->
                if (isDimEyeCare && ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    isDimEyeCare = false
                    return@onPreviewKeyEvent true
                }
                false
            }
    ) {
        val compact = maxHeight < 460.dp

        StarryNightBackground {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (compact) 22.dp else 42.dp, vertical = if (compact) 14.dp else 26.dp)
            ) {
                // 顶部栏
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DanbaoMascot(size = if (compact) 36.dp else 44.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "蛋宝儿歌",
                            color = DanbaoColors.YellowFocus,
                            fontSize = if (compact) 18.sp else 22.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.width(14.dp))
                        TvPillButton(
                            onClick = onBack,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = DanbaoColors.CreamWhite, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("返回", color = DanbaoColors.CreamWhite, fontSize = 14.sp)
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "${album.title} (${currentIndex + 1}/${album.items.size})",
                            color = DanbaoColors.CreamWhite,
                            fontSize = if (compact) 18.sp else 24.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.height(if (compact) 10.dp else 22.dp))

                // 中央双栏：左黑胶唱片封面 + 右磨砂歌单
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 22.dp else 38.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 左栏 (44%)
                    Column(
                        modifier = Modifier.weight(0.44f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val coverBoxW = if (compact) 186.dp else 276.dp
                        val coverBoxH = if (compact) 144.dp else 224.dp
                        val vinylSize = if (compact) 126.dp else 196.dp
                        val artSize = if (compact) 140.dp else 216.dp

                        Box(
                            modifier = Modifier
                                .width(coverBoxW)
                                .height(coverBoxH),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .size(vinylSize)
                                    .align(Alignment.CenterEnd)
                            ) {
                                drawCircle(Color(0xFF141824))
                                drawCircle(Color(0xFF282F44), radius = size.minDimension * 0.44f)
                                drawCircle(Color(0xFF141824), radius = size.minDimension * 0.36f)
                                drawCircle(Color(0xFF232A3E), radius = size.minDimension * 0.28f)
                                drawCircle(DanbaoColors.YellowFocus.copy(alpha = 0.7f), radius = size.minDimension * 0.10f)
                            }
                            Box(
                                modifier = Modifier
                                    .size(artSize)
                                    .clip(RoundedCornerShape(if (compact) 18.dp else 24.dp))
                                    .border(3.dp, DanbaoColors.YellowFocus.copy(alpha = 0.85f), RoundedCornerShape(if (compact) 18.dp else 24.dp))
                            ) {
                                AlbumArtwork(
                                    coverUrl = currentTrack.thumbUrl ?: album.coverUrl,
                                    artStyle = currentTrack.artStyle,
                                    cacheKey = if (!currentTrack.thumbUrl.isNullOrBlank()) currentTrack.id else album.id,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
                        Text(
                            text = currentTrack.title,
                            color = DanbaoColors.CreamWhite,
                            fontSize = if (compact) 20.sp else 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = statusTip ?: "${album.title} · ${formatDuration(positionMs)} / ${formatDuration(durationMs)}",
                            color = DanbaoColors.MutedText,
                            fontSize = if (compact) 13.sp else 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
                        AudioProgressBar(
                            progress = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(14.dp)
                        )
                    }

                    // 右栏 (56%): 磨砂大字歌单
                    Box(
                        modifier = Modifier
                            .weight(0.56f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(22.dp))
                            .background(DanbaoColors.GlassSurface)
                            .border(1.2.dp, DanbaoColors.GlassBorder, RoundedCornerShape(22.dp))
                            .padding(if (compact) 12.dp else 18.dp)
                    ) {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(album.items, key = { _, t -> t.id }) { idx, track ->
                                val active = idx == currentIndex
                                TvFocusCard(
                                    onClick = { currentIndex = idx },
                                    shape = RoundedCornerShape(14.dp),
                                    focusedScale = 1.02f,
                                    selected = active,
                                    containerColor = if (active) DanbaoColors.YellowFocus else Color(0x1EFFFFFF),
                                    focusedContainerColor = if (active) DanbaoColors.YellowFocus else Color(0x34FFFFFF),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(if (compact) 46.dp else 60.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = track.title,
                                            color = if (active) DanbaoColors.YellowTextDark else DanbaoColors.CreamWhite,
                                            fontSize = if (compact) 15.sp else 19.sp,
                                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (active) {
                                            Icon(
                                                imageVector = Icons.Rounded.GraphicEq,
                                                contentDescription = null,
                                                tint = DanbaoColors.YellowTextDark,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(if (compact) 10.dp else 18.dp))

                // 底部播控按钮栏
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 16.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val pillPad = if (compact) PaddingValues(horizontal = 14.dp, vertical = 8.dp) else PaddingValues(horizontal = 20.dp, vertical = 11.dp)
                    val btnFont = if (compact) 13.sp else 16.sp

                    TvPillButton(onClick = { playMode = playMode.next() }, contentPadding = pillPad) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val icon = when (playMode) {
                                AudioPlayMode.LIST_LOOP -> Icons.Rounded.Repeat
                                AudioPlayMode.REPEAT_ONE -> Icons.Rounded.RepeatOne
                                AudioPlayMode.SHUFFLE -> Icons.Rounded.Shuffle
                            }
                            Icon(icon, contentDescription = null, tint = DanbaoColors.CreamWhite, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(playMode.label, color = DanbaoColors.CreamWhite, fontSize = btnFont)
                        }
                    }

                    TvPillButton(
                        onClick = {
                            currentIndex = if (currentIndex == 0) album.items.lastIndex else currentIndex - 1
                        },
                        contentPadding = pillPad
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = null, tint = DanbaoColors.CreamWhite, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("上一首", color = DanbaoColors.CreamWhite, fontSize = btnFont)
                        }
                    }

                    TvPillButton(
                        onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                        active = true,
                        modifier = Modifier.focusRequester(playBtnFocus),
                        contentPadding = if (compact) PaddingValues(horizontal = 20.dp, vertical = 9.dp) else PaddingValues(horizontal = 28.dp, vertical = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = DanbaoColors.YellowTextDark,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (isPlaying) "暂停播放" else "继续播放",
                                color = DanbaoColors.YellowTextDark,
                                fontSize = if (compact) 15.sp else 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    TvPillButton(onClick = { currentIndex = pickNextIndex() }, contentPadding = pillPad) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = DanbaoColors.CreamWhite, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("下一首", color = DanbaoColors.CreamWhite, fontSize = btnFont)
                        }
                    }

                    TvPillButton(
                        onClick = { isDimEyeCare = true },
                        inactiveBg = Color(0x383F5296),
                        contentPadding = pillPad
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = DanbaoColors.YellowFocus, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("护眼暗屏", color = DanbaoColors.CreamWhite, fontSize = btnFont, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 一键「护眼暗屏」纯黑微光睡前屏保
        AnimatedVisibility(
            visible = isDimEyeCare,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF04060D))
                    .clickable { isDimEyeCare = false },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = DanbaoColors.YellowFocus.copy(alpha = 0.28f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "正在轻声播放：${currentTrack.title}",
                        color = Color(0x44FFFFFF),
                        fontSize = 20.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "护眼暗屏模式 · 按遥控器任意键唤醒画面",
                        color = Color(0x28FFFFFF),
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioProgressBar(progress: Float, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val barH = 7.dp.toPx()
        val cy = size.height / 2f
        val filledW = (size.width * progress).coerceIn(0f, size.width)
        drawRoundRect(
            color = Color(0x38FFFFFF),
            topLeft = Offset(0f, cy - barH / 2f),
            size = Size(size.width, barH),
            cornerRadius = CornerRadius(barH / 2f)
        )
        drawRoundRect(
            color = DanbaoColors.YellowFocus,
            topLeft = Offset(0f, cy - barH / 2f),
            size = Size(filledW, barH),
            cornerRadius = CornerRadius(barH / 2f)
        )
        drawCircle(
            color = DanbaoColors.YellowFocus,
            radius = 8.dp.toPx(),
            center = Offset(filledW.coerceIn(8.dp.toPx(), size.width - 8.dp.toPx()), cy)
        )
    }
}
