import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.chaquo.python")
}

// 内置引擎版本（与 yt-dlp-ejs 必须配套；发新版或用户点「更新解析引擎」时另算）
val ytDlpVersion = "2026.12.12"
val ytDlpEjsVersion = "0.9.0"

// 构建时用的 Python 3.13（只在打包时装 pip 依赖）：local.properties 的 chaquopy.buildPython → 环境变量 → Chaquopy 自己找
val buildPythonPath: String? = run {
    val local = rootProject.file("local.properties")
    val fromLocal = if (local.exists()) Properties().apply { local.inputStream().use { load(it) } }.getProperty("chaquopy.buildPython") else null
    (fromLocal ?: System.getenv("CHAQUOPY_BUILD_PYTHON"))?.trim()?.takeIf { it.isNotEmpty() }
}

android {
    namespace = "app.glimmer.downloader"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.glimmer.downloader"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.2.0"
        ndk {
            abiFilters += listOf("arm64-v8a")     // 只打 arm64，安装包小一半
        }
    }

    // 正式签名：密钥放在仓库根目录「签名密钥/」（不入库；丢了就没法给已装用户升级）
    val keyProps = rootProject.file("../签名密钥/keystore.properties")
    signingConfigs {
        if (keyProps.exists()) {
            create("release") {
                val p = Properties().apply { keyProps.inputStream().use { load(it) } }
                storeFile = File(keyProps.parentFile, p.getProperty("storeFile"))
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        release {
            // R8 混淆 + 资源压缩留到有真机回归后再开（Chaquopy 的 Python→Java 代理需要保持规则）
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    androidResources {
        generateLocaleConfig = true      // 让系统「应用语言」设置识别我们的多语言
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    lint {
        error += "StaticFieldLeak"
    }
}

chaquopy {
    defaultConfig {
        version = "3.13"
        buildPythonPath?.let { buildPython(it) }
        pip {
            install("yt-dlp==$ytDlpVersion")
            install("yt-dlp-ejs==$ytDlpEjsVersion")
        }
    }
    sourceSets {
        getByName("main") {
            srcDir("src/main/python")
        }
    }
}

dependencies {
    // BOM 2026.12.00（Compose 1.13.1）要求 compileSdk 37.1+，本机 SDK 是 android-37.0；
    // 先用 2026.09.00（Compose 1.12.1 / Material3 1.4.0，已验证可编译），等 SDK 升到 37.1 再升 BOM。
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.core:core-splashscreen:1.2.0")
    // 内置播放器（Apache-2.0）：ExoPlayer + MediaSession（后台/通知控制）+ PlayerView 画面
    implementation("androidx.media3:media3-exoplayer:1.11.2")
    implementation("androidx.media3:media3-session:1.11.2")
    implementation("androidx.media3:media3-ui:1.11.2")
    // 照片主题取色（Apache-2.0）
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
}
