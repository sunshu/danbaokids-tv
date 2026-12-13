import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) {
        f.inputStream().use { load(it) }
    }
}

fun configProp(key: String, defaultValue: String = ""): String {
    val raw = System.getenv(key)?.takeIf { it.isNotBlank() }
        ?: localProps.getProperty(key)?.takeIf { it.isNotBlank() }
        ?: defaultValue
    return raw.replace("\"", "\\\"")
}

val resolvedVersionName = configProp("APP_VERSION_NAME", "1.0.0").removePrefix("v").removePrefix("V")
val resolvedVersionCode = System.getenv("APP_VERSION_CODE")?.toIntOrNull()
    ?: run {
        val parts = resolvedVersionName.split('.').map { it.toIntOrNull() ?: 0 }
        val major = parts.getOrElse(0) { 1 }
        val minor = parts.getOrElse(1) { 0 }
        val patch = parts.getOrElse(2) { 0 }
        (major * 10000 + minor * 100 + patch).coerceAtLeast(1)
    }

val releaseStorePath = System.getenv("ANDROID_KEYSTORE_PATH")
val releaseStorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("ANDROID_KEY_ALIAS")
val releaseKeyPassword = System.getenv("ANDROID_KEY_PASSWORD")
val hasReleaseSigning = !releaseStorePath.isNullOrBlank() &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank() &&
    file(releaseStorePath).exists()

android {
    namespace = "com.danbaokids.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.danbaokids.tv"
        minSdk = 23
        targetSdk = 35
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName

        buildConfigField("String", "BAIDU_APP_KEY", "\"${configProp("BAIDU_APP_KEY")}\"")
        buildConfigField("String", "BAIDU_SECRET_KEY", "\"${configProp("BAIDU_SECRET_KEY")}\"")
        buildConfigField("String", "BAIDU_ROOT_DIR", "\"${configProp("BAIDU_ROOT_DIR", "/蛋宝儿歌")}\"")
        buildConfigField("String", "GITHUB_UPDATE_REPO", "\"${configProp("GITHUB_UPDATE_REPO", "sunshu/danbaokids-tv")}\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // 若 CI 已配置正式签名 Secrets 则使用正式签名，否则回退 debug 签名保证产出的 APK 可直接安装升级
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Media3 ExoPlayer (MP4/MKV/MP3/HLS + OkHttp custom User-Agent support)
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")

    // Networking & JSON
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")

    // Image loading with disk cache
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Native QR Code generation for Baidu Device Code TV Auth
    implementation("com.google.zxing:core:3.5.3")
}
