package com.danbaokids.tv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.danbaokids.tv.R
import com.danbaokids.tv.data.AlbumArtStyle
import com.danbaokids.tv.ui.theme.DanbaoColors
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/**
 * 护眼星空暮夜背景：低眩光蓝紫渐变 + 柔和云朵 + 星星点缀
 */
@Composable
fun StarryNightBackground(
    modifier: Modifier = Modifier,
    deepNight: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (deepNight) {
                        listOf(DanbaoColors.BgDeepNight, Color(0xFF1F2B52))
                    } else {
                        listOf(DanbaoColors.BgTop, DanbaoColors.BgBottom)
                    }
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Soft ambient cloud silhouettes
            drawCircle(
                color = Color(0x12FFFFFF),
                radius = size.minDimension * 0.28f,
                center = Offset(size.width * 0.94f, size.height * 0.16f)
            )
            drawCircle(
                color = Color(0x0EFFFFFF),
                radius = size.minDimension * 0.24f,
                center = Offset(size.width * 0.96f, size.height * 0.88f)
            )
            drawCircle(
                color = Color(0x0CFFFFFF),
                radius = size.minDimension * 0.20f,
                center = Offset(size.width * 0.04f, size.height * 0.62f)
            )

            // Gentle twinkling stars
            val stars = listOf(
                Triple(0.09f, 0.22f, 4f),
                Triple(0.29f, 0.18f, 6f),
                Triple(0.66f, 0.12f, 4f),
                Triple(0.75f, 0.82f, 5.5f),
                Triple(0.86f, 0.34f, 3.5f),
                Triple(0.18f, 0.88f, 4f),
                Triple(0.52f, 0.90f, 3.5f),
                Triple(0.91f, 0.56f, 4.5f)
            )
            stars.forEachIndexed { idx, (fx, fy, r) ->
                val c = if (idx % 3 == 0) DanbaoColors.YellowFocus.copy(alpha = 0.55f)
                else Color.White.copy(alpha = 0.28f)
                drawStarFourPoint(Offset(size.width * fx, size.height * fy), r.dp.toPx(), c)
            }
        }
        content()
    }
}

private fun DrawScope.drawStarFourPoint(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = color)
}

/**
 * 「蛋宝儿歌」晴空亲子 Q 版品牌图标
 */
@Composable
fun DanbaoMascot(
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    @Suppress("UNUSED_PARAMETER") withGlasses: Boolean = false
) {
    Image(
        painter = painterResource(id = R.drawable.ic_brand_danbao),
        contentDescription = "蛋宝儿歌",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(2.dp, Color(0xFFFFFDF0), CircleShape)
    )
}

/**
 * 护眼休息页的精细 3D 绘本睡衣蛋宝插画
 */
@Composable
fun SleepingDanbaoIllustration(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.cover_danbao_lullaby),
        contentDescription = "小眼睛要休息啦",
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(36.dp))
    )
}

/**
 * 专辑/视频封面组件：
 * 使用稳定的缓存 Key 将百度网盘缩略图持久化到磁盘与内存缓存中，
 * 避免网盘签名 URL 变化导致的重复下载，再次打开秒出封面。
 */
@Composable
fun AlbumArtwork(
    coverUrl: String?,
    artStyle: AlbumArtStyle,
    modifier: Modifier = Modifier,
    cacheKey: String? = null
) {
    if (!coverUrl.isNullOrBlank()) {
        val context = LocalContext.current
        val stableKey = remember(coverUrl, cacheKey) {
            cacheKey?.takeIf { it.isNotBlank() }?.let { "cover_$it" } ?: normalizeCoverCacheKey(coverUrl)
        }
        val request = remember(coverUrl, stableKey) {
            ImageRequest.Builder(context)
                .data(coverUrl)
                .memoryCacheKey(stableKey)
                .diskCacheKey(stableKey)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .crossfade(160)
                .build()
        }
        SubcomposeAsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
            loading = { ProceduralAlbumCover(artStyle, Modifier.fillMaxSize()) },
            error = { ProceduralAlbumCover(artStyle, Modifier.fillMaxSize()) }
        )
    } else {
        ProceduralAlbumCover(artStyle, modifier)
    }
}

private fun normalizeCoverCacheKey(url: String): String {
    val base = url.substringBefore('?')
    val query = url.substringAfter('?', "")
    if (query.isBlank()) return base
    val stableParams = query.split('&')
        .filter { param ->
            val k = param.substringBefore('=').lowercase()
            k !in setOf("sign", "expires", "time", "rt", "ec", "access_token", "fin", "fid")
        }
        .sorted()
        .joinToString("&")
    return if (stableParams.isBlank()) base else "$base?$stableParams"
}

@Composable
fun ProceduralAlbumCover(
    style: AlbumArtStyle,
    modifier: Modifier = Modifier
) {
    val resId = when (style) {
        AlbumArtStyle.PEPPA_PIG -> R.drawable.cover_peppa
        AlbumArtStyle.BABYBUS, AlbumArtStyle.CLASSIC_SONGS, AlbumArtStyle.DINOSAUR -> R.drawable.cover_babybus
        AlbumArtStyle.PAW_PATROL -> R.drawable.cover_pawpatrol
        AlbumArtStyle.BEILEHU_CN, AlbumArtStyle.EARS_MUSIC -> R.drawable.cover_beilehu_cn
        AlbumArtStyle.BEILEHU_EN, AlbumArtStyle.ENGLISH_ABC -> R.drawable.cover_beilehu_en
        AlbumArtStyle.BEDTIME_BOOK, AlbumArtStyle.LULLABY_MOON -> R.drawable.cover_danbao_lullaby
    }
    Image(
        painter = painterResource(id = resId),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

/**
 * 原生 ZXing 二维码渲染（零网络图片依赖，供电视端百度网盘扫码授权使用）
 */
@Composable
fun QrCodeCanvas(
    content: String,
    modifier: Modifier = Modifier
) {
    val matrix = remember(content) {
        if (content.isBlank()) null
        else runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 45, 45, hints)
        }.getOrNull()
    }

    Canvas(modifier = modifier.background(Color.White)) {
        val bm = matrix ?: return@Canvas
        val cols = bm.width
        val rows = bm.height
        val cellW = size.width / cols
        val cellH = size.height / rows
        for (x in 0 until cols) {
            for (y in 0 until rows) {
                if (bm[x, y]) {
                    drawRect(
                        color = Color(0xFF1A223A),
                        topLeft = Offset(x * cellW, y * cellH),
                        size = Size(cellW + 0.6f, cellH + 0.6f)
                    )
                }
            }
        }
    }
}
