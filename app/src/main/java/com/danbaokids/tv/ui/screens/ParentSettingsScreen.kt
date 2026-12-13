package com.danbaokids.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.danbaokids.tv.BuildConfig
import com.danbaokids.tv.data.PlaybackAction
import com.danbaokids.tv.data.QualityPolicy
import com.danbaokids.tv.ui.AppUiState
import com.danbaokids.tv.ui.components.QrCodeCanvas
import com.danbaokids.tv.ui.theme.DanbaoColors
import com.danbaokids.tv.ui.theme.MeadowPastelBackground
import com.danbaokids.tv.ui.theme.TvPillButton

@Composable
fun SettingsScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onRefreshQr: () -> Unit,
    onSyncNow: () -> Unit,
    onUnbind: () -> Unit,
    onUpdateQuality: (QualityPolicy) -> Unit,
    onUpdatePlaybackAction: (PlaybackAction) -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onSaveBaiduConfig: (appKey: String, secretKey: String, rootDir: String, githubRepo: String) -> Unit
) {
    BackHandler { onBack() }

    var showConfigDialog by remember { mutableStateOf(false) }
    val syncBtnFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { syncBtnFocus.requestFocus() }
    }

    MeadowPastelBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compact = maxHeight < 460.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (compact) 24.dp else 40.dp, vertical = if (compact) 14.dp else 26.dp)
        ) {
            // 顶部栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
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
                    Spacer(Modifier.width(18.dp))
                    Text(
                        text = "设置",
                        color = DanbaoColors.TitleDark,
                        fontSize = if (compact) 24.sp else 30.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                TvPillButton(
                    onClick = { showConfigDialog = true },
                    active = true,
                    activeBg = Color.White,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = DanbaoColors.OrangeActive, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("目录与密钥", color = DanbaoColors.TitleDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(if (compact) 14.dp else 22.dp))

            // 双栏简洁设置卡
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                // 左栏：百度网盘同步
                Column(
                    modifier = Modifier
                        .weight(0.52f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White.copy(alpha = 0.92f))
                        .border(2.dp, Color.White, RoundedCornerShape(24.dp))
                        .padding(if (compact) 16.dp else 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = DanbaoColors.OrangeActive, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("百度网盘资源同步", color = DanbaoColors.TitleDark, fontSize = if (compact) 18.sp else 22.sp, fontWeight = FontWeight.ExtraBold)
                            val badge = if (state.auth.isBound) {
                                val vip = if (state.auth.vipType >= 2) "SVIP" else if (state.auth.vipType == 1) "VIP" else "普通"
                                "已绑定：${state.auth.userName} ($vip)"
                            } else {
                                "未绑定 · 请扫码授权"
                            }
                            Text(badge, color = Color(0xFF0F766E), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (state.auth.isBound) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(if (compact) 52.dp else 68.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = state.syncMessage ?: "网盘已连接，点下方按钮可刷新最新目录",
                                color = DanbaoColors.SubTextDark,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(if (compact) 136.dp else 172.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                                    .border(1.5.dp, Color(0xFFE2E8F0), RoundedCornerShape(16.dp))
                                    .padding(8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val session = state.deviceCodeSession
                                when {
                                    state.isLoadingQr -> CircularProgressIndicator(color = DanbaoColors.OrangeActive)
                                    session != null && session.qrcodeUrl.isNotBlank() -> {
                                        SubcomposeAsyncImage(
                                            model = session.qrcodeUrl,
                                            contentDescription = "扫码绑定百度网盘",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize(),
                                            loading = { CircularProgressIndicator(color = DanbaoColors.OrangeActive) },
                                            error = {
                                                QrCodeCanvas(
                                                    content = "${session.verificationUrl}?code=${session.userCode}",
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        )
                                    }
                                    session != null -> QrCodeCanvas("${session.verificationUrl}?code=${session.userCode}", Modifier.fillMaxSize())
                                    else -> Text("点击刷新二维码", color = DanbaoColors.SubTextDark, fontSize = 13.sp)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = state.syncMessage ?: state.qrStatusText.ifBlank { "手机【百度网盘】扫一扫完成验证" },
                                color = if (!state.syncMessage.isNullOrBlank()) Color(0xFFB91C1C) else DanbaoColors.SubTextDark,
                                fontSize = 13.sp,
                                fontWeight = if (!state.syncMessage.isNullOrBlank()) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "同步目录：${state.settings.baiduRootDir}/",
                            color = DanbaoColors.SubTextDark,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (state.auth.isBound) {
                                TvPillButton(
                                    onClick = onUnbind,
                                    active = true,
                                    activeBg = Color(0xFFFEE2E2)
                                ) {
                                    Text("解除绑定", color = Color(0xFFB91C1C), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                TvPillButton(
                                    onClick = onRefreshQr,
                                    active = true,
                                    activeBg = Color(0xFFE2E8F0)
                                ) {
                                    Text("刷新二维码", color = DanbaoColors.TitleDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            TvPillButton(
                                onClick = onSyncNow,
                                active = true,
                                activeBg = DanbaoColors.OrangeButton,
                                modifier = Modifier.focusRequester(syncBtnFocus)
                            ) {
                                Text(
                                    text = if (state.isSyncing) "同步中…" else "立即同步目录",
                                    color = DanbaoColors.TitleDark,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                // 右栏：播放设置与检查更新
                Column(
                    modifier = Modifier
                        .weight(0.48f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White.copy(alpha = 0.92f))
                        .border(2.dp, Color.White, RoundedCornerShape(24.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(if (compact) 14.dp else 22.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = DanbaoColors.OrangeActive, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("播放设置", color = DanbaoColors.TitleDark, fontSize = if (compact) 18.sp else 22.sp, fontWeight = FontWeight.ExtraBold)
                    }

                    SimpleSettingBlock("视频画质") {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            QualityPolicy.entries.forEach { policy ->
                                val active = state.settings.qualityPolicy == policy
                                TvPillButton(
                                    onClick = { onUpdateQuality(policy) },
                                    active = active,
                                    activeBg = DanbaoColors.OrangeActive,
                                    inactiveBg = Color(0xFFE2E8F0),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        text = policy.label,
                                        color = if (active) Color.White else DanbaoColors.TitleDark,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    SimpleSettingBlock("播完后动作") {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PlaybackAction.entries.forEach { act ->
                                val active = state.settings.playbackAction == act
                                TvPillButton(
                                    onClick = { onUpdatePlaybackAction(act) },
                                    active = active,
                                    activeBg = DanbaoColors.OrangeActive,
                                    inactiveBg = Color(0xFFE2E8F0),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        text = act.label,
                                        color = if (active) Color.White else DanbaoColors.TitleDark,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    SimpleSettingBlock("应用更新（当前 v${BuildConfig.VERSION_NAME}）") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = state.updateStatusText.ifBlank { "先检查百度网盘，再检查 GitHub" },
                                color = if (state.availableUpdate != null) Color(0xFF0F766E) else DanbaoColors.SubTextDark,
                                fontSize = 13.sp,
                                fontWeight = if (state.availableUpdate != null) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f).padding(end = 10.dp)
                            )
                            TvPillButton(
                                onClick = {
                                    if (state.availableUpdate != null) onOpenUpdateDialog() else onCheckUpdate()
                                },
                                active = true,
                                activeBg = if (state.availableUpdate != null) DanbaoColors.OrangeActive else Color.White,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.SystemUpdate,
                                        contentDescription = null,
                                        tint = if (state.availableUpdate != null) Color.White else DanbaoColors.OrangeActive,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            state.isCheckingUpdate -> "检查中…"
                                            state.availableUpdate != null -> "升级 v${state.availableUpdate.versionName}"
                                            else -> "检查更新"
                                        },
                                        color = if (state.availableUpdate != null) Color.White else DanbaoColors.TitleDark,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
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

    if (showConfigDialog) {
        BaiduConfigDialog(
            initialAppKey = state.settings.baiduAppKey,
            initialSecretKey = state.settings.baiduSecretKey,
            initialRootDir = state.settings.baiduRootDir,
            initialGithubRepo = state.settings.githubUpdateRepo,
            onDismiss = { showConfigDialog = false },
            onSave = { k, s, dir, gh ->
                onSaveBaiduConfig(k, s, dir, gh)
                showConfigDialog = false
            }
        )
    }
}

@Composable
fun AppUpdateDialog(
    state: AppUiState,
    onConfirmUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    val info = state.availableUpdate ?: return
    val sizeMb = if (info.sizeBytes > 0L) String.format("%.1f MB", info.sizeBytes / (1024.0 * 1024.0)) else ""

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(500.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color.White)
                .border(2.dp, DanbaoColors.OrangeActive.copy(alpha = 0.6f), RoundedCornerShape(26.dp))
                .padding(26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = DanbaoColors.OrangeActive,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "发现新版本 v${info.versionName}",
                        color = DanbaoColors.TitleDark,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(DanbaoColors.OrangeSoftBg)
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "来自 ${info.source.label}",
                        color = DanbaoColors.OrangeDarkBorder,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text(
                text = "当前 v${BuildConfig.VERSION_NAME}  →  最新 v${info.versionName}" + if (sizeMb.isNotBlank()) "  ·  $sizeMb" else "",
                color = DanbaoColors.SubTextDark,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFF8FAFC))
                    .padding(14.dp)
            ) {
                Text(
                    text = info.releaseNotes.ifBlank { "优化使用体验与稳定性，推荐升级。" },
                    color = DanbaoColors.TitleDark,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }

            if (state.isDownloadingUpdate || state.downloadDetailText.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (state.isDownloadingUpdate) {
                        LinearProgressIndicator(
                            progress = { state.downloadProgress },
                            color = DanbaoColors.OrangeActive,
                            trackColor = Color(0xFFE2E8F0),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }
                    Text(
                        text = state.downloadDetailText,
                        color = if (state.downloadDetailText.contains("失败")) Color(0xFFDC2626) else Color(0xFF0F766E),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
            ) {
                TvPillButton(
                    onClick = onDismiss,
                    active = true,
                    activeBg = Color(0xFFE2E8F0)
                ) {
                    Text(
                        text = if (state.isDownloadingUpdate) "取消下载" else "稍后再说",
                        color = DanbaoColors.TitleDark,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (!state.isDownloadingUpdate) {
                    TvPillButton(
                        onClick = onConfirmUpdate,
                        active = true,
                        activeBg = DanbaoColors.OrangeButton
                    ) {
                        Text(
                            text = if (!state.downloadedApkPath.isNullOrBlank()) "立即安装" else "立即更新",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleSettingBlock(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFF1F5F9))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, color = DanbaoColors.TitleDark, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun BaiduConfigDialog(
    initialAppKey: String,
    initialSecretKey: String,
    initialRootDir: String,
    initialGithubRepo: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var appKey by remember { mutableStateOf(initialAppKey) }
    var secretKey by remember { mutableStateOf(initialSecretKey) }
    var rootDir by remember { mutableStateOf(initialRootDir) }
    var githubRepo by remember { mutableStateOf(initialGithubRepo) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(540.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("目录、密钥与更新源配置", color = DanbaoColors.TitleDark, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)

            OutlinedTextField(
                value = rootDir,
                onValueChange = { rootDir = it },
                label = { Text("网盘同步根目录（如 /蛋宝儿歌）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = appKey,
                onValueChange = { appKey = it },
                label = { Text("百度开放平台 AppKey") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = secretKey,
                onValueChange = { secretKey = it },
                label = { Text("百度开放平台 SecretKey") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = githubRepo,
                onValueChange = { githubRepo = it },
                label = { Text("GitHub 备用更新仓库（如 owner/repo，选填）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
            ) {
                TvPillButton(onClick = onDismiss, active = true, activeBg = Color(0xFFE2E8F0)) {
                    Text("取消", color = DanbaoColors.TitleDark, fontWeight = FontWeight.Bold)
                }
                TvPillButton(onClick = { onSave(appKey, secretKey, rootDir, githubRepo) }, active = true, activeBg = DanbaoColors.OrangeButton) {
                    Text("保存", color = Color.White, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}
