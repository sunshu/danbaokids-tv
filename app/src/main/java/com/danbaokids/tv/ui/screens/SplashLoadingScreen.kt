package com.danbaokids.tv.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danbaokids.tv.ui.components.DanbaoMascot
import com.danbaokids.tv.ui.theme.DanbaoColors

/**
 * 参考儿歌点点设计的清新暖奶白开屏 Loading 页：
 * 飘动彩色音符 + 轻快弹跳的戴耳机蛋宝 + 多彩圆润「蛋宝儿歌」标题 + 加载状态
 */
@Composable
fun SplashLoadingScreen(statusText: String) {
    val infinite = rememberInfiniteTransition(label = "splashAnim")
    val bounceY by infinite.animateFloat(
        initialValue = 0f,
        targetValue = -10f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mascotBounce"
    )
    val noteFloat by infinite.animateFloat(
        initialValue = 0f,
        targetValue = -16f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "noteFloat"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DanbaoColors.CreamBgTop),
        contentAlignment = Alignment.Center
    ) {
        // 左侧飘动的彩色音符装饰
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.44f
            val notes = listOf(
                Triple(cx - 170.dp.toPx(), cy - 68.dp.toPx() + noteFloat, Color(0xFFFFD166)),
                Triple(cx - 125.dp.toPx(), cy - 28.dp.toPx() - noteFloat * 0.7f, Color(0xFF9BE564)),
                Triple(cx - 150.dp.toPx(), cy + 12.dp.toPx() + noteFloat * 0.5f, Color(0xFF6EC6FF)),
                Triple(cx - 102.dp.toPx(), cy + 22.dp.toPx() - noteFloat * 0.6f, Color(0xFFFF8FAB)),
                Triple(cx + 135.dp.toPx(), cy - 42.dp.toPx() + noteFloat * 0.8f, Color(0xFFFFA94D)),
                Triple(cx + 165.dp.toPx(), cy + 6.dp.toPx() - noteFloat * 0.5f, Color(0xFF74C0FC))
            )
            notes.forEach { (nx, ny, c) ->
                drawCircle(color = c.copy(alpha = 0.85f), radius = 8.dp.toPx(), center = Offset(nx, ny))
                drawLine(
                    color = c.copy(alpha = 0.85f),
                    start = Offset(nx + 6.dp.toPx(), ny),
                    end = Offset(nx + 6.dp.toPx(), ny - 22.dp.toPx()),
                    strokeWidth = 3.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = c.copy(alpha = 0.85f),
                    start = Offset(nx + 6.dp.toPx(), ny - 22.dp.toPx()),
                    end = Offset(nx + 17.dp.toPx(), ny - 16.dp.toPx()),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(modifier = Modifier.offset(y = bounceY.dp)) {
                DanbaoMascot(size = 112.dp)
            }

            Spacer(Modifier.height(14.dp))

            // 活泼多彩大标题「蛋宝儿歌」
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("蛋", color = Color(0xFFFFA726), fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
                Text("宝", color = Color(0xFFFF7043), fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
                Text("儿", color = Color(0xFF7ED321), fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
                Text("歌", color = Color(0xFFFFCA28), fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
            }

            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFFFFF3D6))
                    .padding(horizontal = 20.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    color = DanbaoColors.OrangeActive,
                    strokeWidth = 2.8.dp,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = statusText,
                    color = DanbaoColors.SubTextDark,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
