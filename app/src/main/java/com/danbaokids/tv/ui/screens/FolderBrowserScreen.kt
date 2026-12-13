package com.danbaokids.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danbaokids.tv.data.Album
import com.danbaokids.tv.data.FolderContent
import com.danbaokids.tv.ui.components.AlbumArtwork
import com.danbaokids.tv.ui.theme.DanbaoColors
import com.danbaokids.tv.ui.theme.KidWhiteFocusCard
import com.danbaokids.tv.ui.theme.MeadowPastelBackground
import com.danbaokids.tv.ui.theme.TvPillButton

@Composable
fun FolderBrowserScreen(
    content: FolderContent,
    isLoadingChild: Boolean,
    errorTip: String?,
    onOpenSubAlbum: (Album) -> Unit,
    onPlayDirectItems: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(content.folderPath) {
        runCatching { firstFocus.requestFocus() }
    }

    MeadowPastelBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compact = maxHeight < 460.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (compact) 22.dp else 32.dp, vertical = if (compact) 14.dp else 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvPillButton(
                    onClick = onBack,
                    active = true,
                    activeBg = Color.White,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = DanbaoColors.TitleDark, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("返回", color = DanbaoColors.TitleDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Text(
                    text = content.folderTitle,
                    color = DanbaoColors.TitleDark,
                    fontSize = if (compact) 22.sp else 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (errorTip != null) {
                Spacer(Modifier.height(6.dp))
                Text(text = errorTip, color = Color(0xFFB91C1C), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(14.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 20.dp),
                contentPadding = PaddingValues(4.dp)
            ) {
                if (content.mediaItems.isNotEmpty()) {
                    item(key = "play_all_direct") {
                        KidWhiteFocusCard(
                            onClick = onPlayDirectItems,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.38f)
                                .focusRequester(firstFocus)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text("播放全部", color = DanbaoColors.OrangeActive, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                                Spacer(Modifier.height(4.dp))
                                Text("${content.mediaItems.size} 集", color = DanbaoColors.SubTextDark, fontSize = 14.sp)
                            }
                        }
                    }
                }

                itemsIndexed(content.subAlbums, key = { _, a -> a.id }) { idx, sub ->
                    val mod = if (idx == 0 && content.mediaItems.isEmpty()) {
                        Modifier.fillMaxWidth().focusRequester(firstFocus)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    KidWhiteFocusCard(
                        onClick = { onOpenSubAlbum(sub) },
                        modifier = mod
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
                                    coverUrl = sub.coverUrl,
                                    artStyle = sub.artStyle,
                                    cacheKey = sub.id,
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
                                    text = sub.title,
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

        if (isLoadingChild) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x660F172A)),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White)
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = DanbaoColors.OrangeActive, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("正在读取选集…", color = DanbaoColors.TitleDark, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        }
    }
}
