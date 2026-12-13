package com.danbaokids.tv.ui.components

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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.danbaokids.tv.ui.theme.DanbaoColors
import com.danbaokids.tv.ui.theme.TvPillButton
import kotlin.random.Random

data class MathChallenge(
    val a: Int,
    val b: Int,
    val answer: Int,
    val options: List<Int>
) {
    val questionText: String get() = "$a + $b = ?"

    companion object {
        fun generate(): MathChallenge {
            val a = Random.nextInt(4, 14)
            val b = Random.nextInt(3, 12)
            val ans = a + b
            val wrong1 = (ans + listOf(-3, -2, 2, 3).random()).coerceAtLeast(1)
            val wrong2 = (ans + listOf(-4, -1, 1, 4).filter { ans + it != wrong1 && ans + it > 0 }.random())
            return MathChallenge(a, b, ans, listOf(ans, wrong1, wrong2).shuffled())
        }
    }
}

@Composable
fun ParentMathGateDialog(
    title: String = "家长锁验证",
    subtitle: String = "请算一算下面这道题以进入家长中心",
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    var challenge by remember { mutableStateOf(MathChallenge.generate()) }
    var errorHint by remember { mutableStateOf<String?>(null) }
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(520.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xF01C264A))
                .border(2.dp, DanbaoColors.YellowFocus.copy(alpha = 0.65f), RoundedCornerShape(28.dp))
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = DanbaoColors.YellowFocus,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = title,
                    color = DanbaoColors.CreamWhite,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = subtitle,
                color = DanbaoColors.MutedText,
                fontSize = 16.sp
            )

            Spacer(Modifier.height(22.dp))
            Text(
                text = challenge.questionText,
                color = DanbaoColors.YellowFocus,
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold
            )

            if (errorHint != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = errorHint!!,
                    color = DanbaoColors.CoralOrange,
                    fontSize = 15.sp
                )
            }

            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                challenge.options.forEachIndexed { index, opt ->
                    TvPillButton(
                        onClick = {
                            if (opt == challenge.answer) {
                                onSuccess()
                            } else {
                                errorHint = "答案不对哦，再算一次吧~"
                                challenge = MathChallenge.generate()
                            }
                        },
                        modifier = if (index == 0) Modifier.width(116.dp).focusRequester(firstFocus) else Modifier.width(116.dp),
                        contentPadding = PaddingValues(vertical = 14.dp)
                    ) { isFocused ->
                        Text(
                            text = opt.toString(),
                            color = if (isFocused) DanbaoColors.YellowFocus else DanbaoColors.CreamWhite,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            TvPillButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Text("取消返回", color = DanbaoColors.MutedText, fontSize = 15.sp)
            }
        }
    }
}
