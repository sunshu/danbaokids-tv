# 蛋宝儿歌 (DanbaoKids TV)

专为客厅智能电视与安卓平板/手机打造的**无广告儿童动画与儿歌播放器**，直连个人百度网盘资源，使用 Kotlin + Jetpack Compose + AndroidX Media3 (ExoPlayer) 构建。

## 核心特性
- **直连个人百度网盘**：支持百度开放平台 OAuth 2.0 设备码扫码登录，Token 自动刷新，SVIP 原画直链高速播放。
- **TV 遥控器友好交互**：左侧竖排分类栏聚焦即自动刷新右侧 3 列 16:9 大封面网格，无需反复按确认键；「最近播放」置顶并自动批量刷新最新缩略图。
- **儿童分屏播放 + 1 秒自动全屏**：左大画框视频 + 右侧常驻竖排选集（当前集草绿高亮），起播 1 秒无操作平滑动画展开为纯全屏；支持 TV 方向键快进/退、下键呼出选集，以及手机端左右滑动手势快进/快退。
- **智能目录整理**：自动展平多季嵌套与套娃同名目录、自然数字排序集数、清理文件名中的网址与分辨率水印、支持上千首儿歌分页加载。
- **听儿歌 + 护眼暗屏**：支持列表循环 / 单曲循环 / 随机播放，以及一键暗屏睡前听歌模式。
- **双源应用内更新**：优先检测百度网盘 `<根目录>/更新/` 下的新版 APK，回退检测 GitHub Releases。

## 本地配置与编译

1. 复制 `local.properties.example` 为 `local.properties`（已被 `.gitignore` 忽略，不会被提交）：
   ```properties
   sdk.dir=<你的 Android SDK 路径>
   BAIDU_APP_KEY=<百度网盘开放平台 AppKey>
   BAIDU_SECRET_KEY=<百度网盘开放平台 SecretKey>
   BAIDU_ROOT_DIR=/蛋宝儿歌
   GITHUB_UPDATE_REPO=sunshu/danbaokids-tv
   ```
2. 使用 Android Studio 打开本项目，或命令行执行：
   ```bash
   ./gradlew assembleDebug
   ```
   输出路径：`app/build/outputs/apk/debug/app-debug.apk`

## GitHub Actions CI/CD 自动构建与发版

项目内置 [.github/workflows/android-ci-cd.yml](.github/workflows/android-ci-cd.yml)：

1. **在仓库 `Settings -> Secrets and variables -> Actions` 配置 Secrets**（不要写入代码）：
   - `BAIDU_APP_KEY`：百度网盘开放平台 AppKey
   - `BAIDU_SECRET_KEY`：百度网盘开放平台 SecretKey
   - `BAIDU_ROOT_DIR`（可选，默认 `/蛋宝儿歌`）
   - 若需正式签名，可再配置 `ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`（未配置时自动使用兼容签名打包）。
2. **持续集成（CI）**：每次推送到 `main` 或提 PR 时自动编译 APK 并上传至 Actions Artifacts。
3. **自动发版（CD）**：推送版本标签即可自动构建并发布到 GitHub Releases，电视端 App 内「检查更新」自动识别升级：
   ```bash
   git tag v1.0.1
   git push origin v1.0.1
   ```
   也可在 GitHub 的 `Actions -> Android TV CI/CD -> Run workflow` 填入版本号手动发版。
