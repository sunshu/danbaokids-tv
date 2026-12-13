package com.danbaokids.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danbaokids.tv.data.Album
import com.danbaokids.tv.data.FolderContent
import com.danbaokids.tv.data.MediaItem
import com.danbaokids.tv.data.RecentItem
import com.danbaokids.tv.ui.AppUiState
import com.danbaokids.tv.ui.SidebarCategory
import com.danbaokids.tv.ui.components.AlbumArtwork
import com.danbaokids.tv.ui.components.DanbaoMascot
import com.danbaokids.tv.ui.theme.DanbaoColors
import com.danbaokids.tv.ui.theme.KidWhiteFocusCard
import com.danbaokids.tv.ui.theme.MeadowPastelBackground
import com.danbaokids.tv.ui.theme.TvPillButton

/**
 * 暖奶白嫩绿童话风首页：
 * - 左侧分类栏（最近播放置顶第 1 位，去掉「全部动画」，TV 遥控器聚焦即自动切换右侧，无需按确认！）
 * - 右侧顶部极简「蛋宝儿歌」+ 橙色「设置」按钮 + 3 列大封面网格
 */
@Composable
fun HomeScreen(
    state: AppUiState,
    onSelectCategory: (SidebarCategory, Boolean) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onPlayEpisode: (FolderContent, Int) -> Unit,
    onOpenRecent: (RecentItem) -> Unit,
    onOpenSettings: () -> Unit
) {
    val activeCategoryFocus = remember { FocusRequester() }
    LaunchedEffect(state.showSplash) {
        if (!state.showSplash) {
            runCatching { activeCategoryFocus.requestFocus() }
        }
    }

    MeadowPastelBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val compact = maxHeight < 460.dp
            val sidebarWidth = if (compact) 128.dp else 172.dp

            Row(modifier = Modifier.fillMaxSize()) {
                // 1. 左侧竖排分类栏（聚焦即自动切右侧）
                Column(
                    modifier = Modifier
                        .width(sidebarWidth)
                        .fillMaxHeight()
                        .background(DanbaoColors.SidebarBg.copy(alpha = 0.94f))
                        .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 12.dp else 18.dp)
                ) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 9.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(state.sidebarCategories, key = { _, c -> c.key }) { _, cat ->
                            val isSelected = cat.key == state.activeCategory.key
                            SidebarNavItem(
                                label = cat.label,
                                selected = isSelected,
                                compact = compact,
                                onFocused = { onSelectCategory(cat, true) },
                                onClick = { onSelectCategory(cat, false) },
                                modifier = if (isSelected) Modifier.focusRequester(activeCategoryFocus) else Modifier
                            )
                        }
                    }
                }

                // 柔和竖分隔线
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(DanbaoColors.SidebarDivider)
                )

                // 2. 右侧主内容区
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(
                            start = if (compact) 18.dp else 28.dp,
                            end = if (compact) 18.dp else 28.dp,
                            top = if (compact) 12.dp else 18.dp,
                            bottom = if (compact) 10.dp else 16.dp
                        )
                ) {
                    // 顶部栏：蛋宝儿歌 + 简洁橙色「设置」
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DanbaoMascot(size = if (compact) 40.dp else 50.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "蛋宝儿歌",
                                        color = DanbaoColors.WarmOrangeTitle,
                                        fontSize = if (compact) 22.sp else 28.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(DanbaoColors.GrassGreen.copy(alpha = 0.18f))
                                            .padding(horizontal = 10.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = state.activeCategory.label,
                                            color = DanbaoColors.GrassGreenDark,
                                            fontSize = if (compact) 12.sp else 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (state.isSyncing) {
                                    Text(
                                        text = "正在同步百度网盘最新资源…",
                                        color = DanbaoColors.SubTextDark,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        TvPillButton(
                            onClick = onOpenSettings,
                            active = true,
                            activeBg = DanbaoColors.OrangeButton,
                            contentPadding = PaddingValues(
                                horizontal = if (compact) 20.dp else 28.dp,
                                vertical = if (compact) 8.dp else 11.dp
                            )
                        ) {
                            Text(
                                text = "设置",
                                color = Color.White,
                                fontSize = if (compact) 15.sp else 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Spacer(Modifier.height(if (compact) 10.dp else 16.dp))

                    // 右侧 3 列大卡片网格
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (val cat = state.activeCategory) {
                            SidebarCategory.Recents -> {
                                val list = if (state.isDemoMode) state.recents else state.recents.filter { it.fsId > 0L }
                                if (list.isEmpty()) {
                                    EmptyGridHint("还没有播放记录，按左侧选个动画开始看吧~")
                                } else {
                                    RecentGrid(
                                        recents = list,
                                        compact = compact,
                                        onOpenRecent = onOpenRecent
                                    )
                                }
                            }

                            is SidebarCategory.Series -> {
                                val cached = state.folderCache[cat.album.remotePath]
                                val isLoadingThis = state.loadingCategoryPath == cat.album.remotePath
                                when {
                                    isLoadingThis && cached == null -> LoadingGridPlaceholder("正在加载「${cat.album.title}」…")
                                    cached != null && cached.subAlbums.isNotEmpty() -> {
                                        AlbumGrid(
                                            albums = cached.subAlbums,
                                            compact = compact,
                                            onOpenAlbum = onOpenAlbum
                                        )
                                    }
                                    cached != null && cached.mediaItems.isNotEmpty() -> {
                                        EpisodeGrid(
                                            content = cached,
                                            compact = compact,
                                            onPlayEpisode = { idx -> onPlayEpisode(cached, idx) }
                                        )
                                    }
                                    cat.album.items.isNotEmpty() -> {
                                        val synthetic = FolderContent(
                                            folderTitle = cat.album.title,
                                            folderPath = cat.album.remotePath,
                                            mediaType = cat.album.type,
                                            artStyle = cat.album.artStyle,
                                            subAlbums = emptyList(),
                                            mediaItems = cat.album.items
                                        )
                                        EpisodeGrid(
                                            content = synthetic,
                                            compact = compact,
                                            onPlayEpisode = { idx -> onPlayEpisode(synthetic, idx) }
                                        )
                                    }
                                    else -> LoadingGridPlaceholder("正在读取「${cat.album.title}」…")
                                }
                            }

                            SidebarCategory.AudioSongs -> {
                                AlbumGrid(
                                    albums = state.audioAlbums,
                                    compact = compact,
                                    onOpenAlbum = onOpenAlbum
                                )
                            }
                        }
                    }
                }
            }

            if (state.isLoadingFolder) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x55201A10)),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White)
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = DanbaoColors.OrangeActive,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text("正在打开动画…", color = DanbaoColors.TitleDark, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    label: String,
    selected: Boolean,
    compact: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val highlight = selected || isFocused
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(if (highlight) 6.dp else 0.dp, shape)
            .clip(shape)
            .background(
                when {
                    isFocused -> DanbaoColors.OrangeActive
                    selected -> DanbaoColors.GrassGreen
                    else -> Color.Transparent
                }
            )
            .border(
                width = if (isFocused) 2.5.dp else 0.dp,
                color = if (isFocused) Color.White else Color.Transparent,
                shape = shape
            )
            .onFocusChanged { focusState ->
                if (focusState.isFocused) {
                    onFocused()
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .focusable(interactionSource = interactionSource)
            .padding(horizontal = 10.dp, vertical = if (compact) 9.dp else 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (highlight) Color.White else DanbaoColors.TitleDark,
            fontSize = if (compact) 14.sp else 18.sp,
            fontWeight = if (highlight) FontWeight.ExtraBold else FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AlbumGrid(
    albums: List<Album>,
    compact: Boolean,
    onOpenAlbum: (Album) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 16.dp),
        contentPadding = PaddingValues(4.dp)
    ) {
        itemsIndexed(albums, key = { _, a -> a.id }) { _, album ->
            KidWhiteFocusCard(
                onClick = { onOpenAlbum(album) },
                modifier = Modifier.fillMaxWidth()
            ) { focused ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .padding(3.dp)
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    ) {
                        AlbumArtwork(
                            coverUrl = album.coverUrl,
                            artStyle = album.artStyle,
                            cacheKey = album.id,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(5.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xA6261E14))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = album.countLabel,
                                color = Color.White,
                                fontSize = if (compact) 10.sp else 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (focused) Color(0xFFFFF4E0) else Color.White)
                            .padding(horizontal = 8.dp, vertical = if (compact) 5.dp else 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = album.title,
                            color = if (focused) DanbaoColors.OrangeDarkBorder else DanbaoColors.TitleDark,
                            fontSize = if (compact) 13.sp else 16.sp,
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

@Composable
private fun EpisodeGrid(
    content: FolderContent,
    compact: Boolean,
    onPlayEpisode: (Int) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 16.dp),
        contentPadding = PaddingValues(4.dp)
    ) {
        itemsIndexed(content.mediaItems, key = { _, ep -> ep.id }) { idx, ep: MediaItem ->
            KidWhiteFocusCard(
                onClick = { onPlayEpisode(idx) },
                modifier = Modifier.fillMaxWidth()
            ) { focused ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .padding(3.dp)
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    ) {
                        AlbumArtwork(
                            coverUrl = ep.thumbUrl,
                            artStyle = ep.artStyle,
                            cacheKey = ep.id,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (focused) Color(0xFFFFF4E0) else Color.White)
                            .padding(horizontal = 8.dp, vertical = if (compact) 5.dp else 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ep.title,
                            color = if (focused) DanbaoColors.OrangeDarkBorder else DanbaoColors.TitleDark,
                            fontSize = if (compact) 12.sp else 15.sp,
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

@Composable
private fun RecentGrid(
    recents: List<RecentItem>,
    compact: Boolean,
    onOpenRecent: (RecentItem) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 16.dp),
        contentPadding = PaddingValues(4.dp)
    ) {
        itemsIndexed(recents, key = { _, r -> r.mediaId }) { _, item ->
            val cleanTitle = remember(item.title) {
                item.title
                    .replace(Regex("\\b(2160[Pp]|1080[Pp]|720[Pp]|4[Kk]|HEVC|HDR|SDR|H265|H264)\\b", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("\\s{2,}"), " ")
                    .trim(' ', '-', '_')
                    .ifBlank { item.title }
            }
            KidWhiteFocusCard(
                onClick = { onOpenRecent(item) },
                modifier = Modifier.fillMaxWidth()
            ) { focused ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .padding(3.dp)
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    ) {
                        AlbumArtwork(
                            coverUrl = item.thumbUrl,
                            artStyle = item.artStyle,
                            cacheKey = item.mediaId,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(4.dp)
                                .background(Color(0x66000000))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(item.progressFraction)
                                    .fillMaxHeight()
                                    .background(DanbaoColors.GrassGreen)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (focused) Color(0xFFFFF4E0) else Color.White)
                            .padding(horizontal = 8.dp, vertical = if (compact) 5.dp else 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cleanTitle,
                            color = if (focused) DanbaoColors.OrangeDarkBorder else DanbaoColors.TitleDark,
                            fontSize = if (compact) 12.sp else 15.sp,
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

@Composable
private fun LoadingGridPlaceholder(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.94f))
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                color = DanbaoColors.OrangeActive,
                strokeWidth = 3.dp,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(text, color = DanbaoColors.TitleDark, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun EmptyGridHint(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            color = DanbaoColors.SubTextDark,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
