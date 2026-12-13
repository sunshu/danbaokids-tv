package com.danbaokids.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danbaokids.tv.data.EyeCareMode
import com.danbaokids.tv.ui.components.MathChallenge
import com.danbaokids.tv.ui.components.SleepingDanbaoIllustration
import com.danbaokids.tv.ui.components.StarryNightBackground
import com.danbaokids.tv.ui.theme.DanbaoColors
import com.danbaokids.tv.ui.theme.TvPillButton

@Composable
fun EyeRestScreen(
    eyeCareMode: EyeCareMode,
    parentLockEnabled: Boolean,
    onUnlock: () -> Unit
) {
    // 拦截返回键，防止孩子误按返回直接跳过护眼休息
    BackHandler(enabled = true) { /* 需家长解锁 */ }

    var challenge by remember { mutableStateOf(MathChallenge.generate()) }
    var wrongHint by remember { mutableStateOf(false) }
    val firstOptionFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { firstOptionFocus.requestFocus() }
    }

    val subMessage = when (eyeCareMode) {
        EyeCareMode.EPISODES_3 -> "蛋宝已经陪你看完 3 集动画啦，眺望远方歇一会儿吧"
        EyeCareMode.MIN_15 -> "蛋宝已经陪你看完 15 分钟啦，眺望远方歇一会儿吧"
        else -> "蛋宝已经陪你看完 30 分钟啦，眺望远方歇一会儿吧"
    }

    StarryNightBackground(deepNight = true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(36.dp)
        ) {
            // 中央温馨睡衣蛋宝 + 护眼提示
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SleepingDanbaoIllustration(
                    modifier = Modifier
                        .width(340.dp)
                        .height(250.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "小眼睛要休息啦~",
                    color = DanbaoColors.CreamWhite,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = subMessage,
                    color = DanbaoColors.MutedText,
                    fontSize = 18.sp
                )
            }

            // 右下角低存在感「家长解锁」卡片
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0x24FFFFFF))
                    .border(1.dp, DanbaoColors.GlassBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (parentLockEnabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = DanbaoColors.MutedText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (wrongHint) "不对哦，再算算 ${challenge.questionText}" else "家长解锁：请算一算 ${challenge.questionText}",
                            color = if (wrongHint) DanbaoColors.CoralOrange else DanbaoColors.MutedText,
                            fontSize = 14.sp
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        challenge.options.forEachIndexed { idx, opt ->
                            TvPillButton(
                                onClick = {
                                    if (opt == challenge.answer) {
                                        onUnlock()
                                    } else {
                                        wrongHint = true
                                        challenge = MathChallenge.generate()
                                    }
                                },
                                modifier = if (idx == 0) Modifier.width(74.dp).focusRequester(firstOptionFocus) else Modifier.width(74.dp),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) { focused ->
                                Text(
                                    text = opt.toString(),
                                    color = if (focused) DanbaoColors.YellowFocus else DanbaoColors.CreamWhite,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else {
                    TvPillButton(
                        onClick = onUnlock,
                        modifier = Modifier.focusRequester(firstOptionFocus),
                        active = true
                    ) {
                        Text(
                            text = "休息好了，继续观看",
                            color = DanbaoColors.YellowTextDark,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
