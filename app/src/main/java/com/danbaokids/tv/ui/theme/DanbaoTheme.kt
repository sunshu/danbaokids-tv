package com.danbaokids.tv.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object DanbaoColors {
    // 儿歌点点 / 宝宝巴士 暖奶白 + 嫩绿草坡治愈配色
    val CreamBgTop = Color(0xFFFFFEF8)
    val CreamBgBottom = Color(0xFFFFF8E6)
    val MeadowBack = Color(0xFFC8F4D2)
    val MeadowFront = Color(0xFFA7EBB8)
    val SidebarBg = Color(0xFFFDF8EB)
    val SidebarDivider = Color(0xFFEDE2C8)

    // 亮橙 / 亮草绿 焦点与按钮主色
    val OrangeActive = Color(0xFFFF8F1F)
    val OrangeButton = Color(0xFFFFA524)
    val OrangeSoftBg = Color(0xFFFFF1DB)
    val OrangeDarkBorder = Color(0xFFE06600)
    val GrassGreen = Color(0xFF7ED321)
    val GrassGreenDark = Color(0xFF5CA812)
    val WarmYellowFrame = Color(0xFFFFD54F)

    val TitleDark = Color(0xFF3E352B)
    val SubTextDark = Color(0xFF7D7265)
    val WarmOrangeTitle = Color(0xFFE08A2E)

    // 兼容播放器/听儿歌暗色组件
    val BgTop = Color(0xFF182140)
    val BgBottom = Color(0xFF283562)
    val BgDeepNight = Color(0xFF121A34)
    val YellowFocus = Color(0xFFFFD15C)
    val YellowTextDark = Color(0xFF233046)
    val MintGreen = Color(0xFF5ED6B0)
    val CoralOrange = Color(0xFFFF8A65)
    val SkyBlue = Color(0xFF64B5F6)
    val CreamWhite = Color(0xFFFFFDF7)
    val MutedText = Color(0xFFB7C4E6)
    val GlassSurface = Color(0x18FFFFFF)
    val GlassSurfaceFocused = Color(0x28FFFFFF)
    val GlassBorder = Color(0x2BFFFFFF)
    val CardFooterBg = Color(0xFF2B3863)
    val OsdDarkBg = Color(0xCC161F3B)
}

private val DanbaoColorScheme = lightColorScheme(
    primary = DanbaoColors.OrangeActive,
    onPrimary = Color.White,
    secondary = DanbaoColors.GrassGreen,
    onSecondary = Color.White,
    background = DanbaoColors.CreamBgTop,
    onBackground = DanbaoColors.TitleDark,
    surface = Color.White,
    onSurface = DanbaoColors.TitleDark
)

@Composable
fun DanbaoTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DanbaoColorScheme,
        content = content
    )
}

/**
 * 暖奶白 + 底部嫩绿波浪小山坡 + 淡雅云朵背景（参考儿歌点点 / 宝宝巴士）
 */
@Composable
fun MeadowPastelBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(DanbaoColors.CreamBgTop, DanbaoColors.CreamBgBottom)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 顶部柔和暖黄白云
            val cloud = Color(0x55FFF2C9)
            drawCircle(cloud, radius = h * 0.14f, center = Offset(w * 0.28f, h * 0.08f))
            drawCircle(cloud, radius = h * 0.10f, center = Offset(w * 0.36f, h * 0.10f))
            drawCircle(cloud, radius = h * 0.16f, center = Offset(w * 0.80f, h * 0.07f))

            // 远景柔和浅绿小山丘
            val backHill = Path().apply {
                moveTo(0f, h * 0.72f)
                quadraticTo(w * 0.25f, h * 0.58f, w * 0.55f, h * 0.72f)
                quadraticTo(w * 0.82f, h * 0.84f, w, h * 0.66f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(backHill, color = DanbaoColors.MeadowBack.copy(alpha = 0.72f))

            // 前景嫩绿小山坡
            val frontHill = Path().apply {
                moveTo(0f, h * 0.80f)
                quadraticTo(w * 0.30f, h * 0.70f, w * 0.62f, h * 0.82f)
                quadraticTo(w * 0.84f, h * 0.90f, w, h * 0.76f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(frontHill, color = DanbaoColors.MeadowFront.copy(alpha = 0.75f))
        }
        content()
    }
}

/**
 * 亮色儿童白框大卡片（右侧 3 列网格 & 右侧选集栏专用）
 */
@Composable
fun KidWhiteFocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    focusedScale: Float = 1.05f,
    activeGreen: Boolean = false,
    content: @Composable BoxScope.(isFocused: Boolean) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) focusedScale else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "kidCardScale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (activeGreen) DanbaoColors.GrassGreen else Color.White,
        label = "kidCardBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> DanbaoColors.OrangeActive
            activeGreen -> DanbaoColors.GrassGreen
            else -> Color(0xFFEAE3D2)
        },
        label = "kidCardBorder"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = if (isFocused) 14.dp else 5.dp,
                shape = shape,
                ambientColor = if (isFocused) DanbaoColors.OrangeActive else Color(0x22000000),
                spotColor = if (isFocused) DanbaoColors.OrangeActive else Color(0x22000000)
            )
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused) 3.5.dp else if (activeGreen) 3.dp else 1.5.dp,
                color = borderColor,
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .focusable(interactionSource = interactionSource),
        contentAlignment = Alignment.Center
    ) {
        content(isFocused)
    }
}

/**
 * 暗色/通用焦点卡片（听儿歌歌单使用）
 */
@Composable
fun TvFocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    focusedScale: Float = 1.06f,
    containerColor: Color = DanbaoColors.GlassSurface,
    focusedContainerColor: Color = DanbaoColors.GlassSurfaceFocused,
    borderWidth: Dp = 3.dp,
    selected: Boolean = false,
    content: @Composable BoxScope.(isFocused: Boolean) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) focusedScale else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "tvCardScale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) focusedContainerColor else containerColor,
        label = "tvCardBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> DanbaoColors.YellowFocus
            selected -> DanbaoColors.YellowFocus.copy(alpha = 0.55f)
            else -> DanbaoColors.GlassBorder
        },
        label = "tvCardBorder"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = if (isFocused) 14.dp else 4.dp,
                shape = shape,
                ambientColor = if (isFocused) DanbaoColors.YellowFocus else Color.Black,
                spotColor = if (isFocused) DanbaoColors.YellowFocus else Color.Black
            )
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused) borderWidth else 1.2.dp,
                color = borderColor,
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .focusable(interactionSource = interactionSource),
        contentAlignment = Alignment.Center
    ) {
        content(isFocused)
    }
}

@Composable
fun TvPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    activeBg: Color = DanbaoColors.OrangeButton,
    inactiveBg: Color = DanbaoColors.GlassSurface,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    content: @Composable BoxScope.(isFocused: Boolean) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 450f),
        label = "tvPillScale"
    )
    val shape = RoundedCornerShape(999.dp)
    val bg = when {
        active -> activeBg
        isFocused -> Color(0x38FFFFFF)
        else -> inactiveBg
    }
    val border = when {
        isFocused -> BorderStroke(2.5.dp, DanbaoColors.OrangeDarkBorder)
        active -> BorderStroke(1.5.dp, activeBg)
        else -> BorderStroke(1.dp, DanbaoColors.GlassBorder)
    }

    Surface(
        modifier = modifier
            .scale(scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .focusable(interactionSource = interactionSource),
        shape = shape,
        color = bg,
        border = border,
        shadowElevation = if (isFocused) 10.dp else 2.dp
    ) {
        Box(
            modifier = Modifier.padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            content(isFocused)
        }
    }
}
