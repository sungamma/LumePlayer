plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 版本号可由 CI 注入：gradle -PlumeVersionName=0.2.0 -PlumeVersionCode=200
val lumeVersionName = (project.findProperty("lumeVersionName") as String?) ?: "0.1.5"
val lumeVersionCode = (project.findProperty("lumeVersionCode") as String?)?.toIntOrNull() ?: 105
// 正式签名可由 CI 环境变量注入（GitHub Secrets），未配置时 release 包用 debug 签名
val keystorePath = System.getenv("KEYSTORE_PATH")

android {
    namespace = "app.lumeplayer"
    compileSdk = 37

    defaultConfig {
        // 独立包名，与其他客户端共存、互不覆盖
        applicationId = "app.lumeplayer"
        minSdk = 26
        targetSdk = 35
        versionCode = lumeVersionCode
        versionName = lumeVersionName
    }

    signingConfigs {
        create("release") {
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName(if (keystorePath != null) "release" else "debug")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        jniLibs.useLegacyPackaging = true
        // libmpv 与 NextLib 都自带 FFmpeg 共享库（同名 libav*.so），
        // 两边 FFmpeg 主版本一致（libavcodec 63 / libavutil 61 等），
        // 打包时每种只保留一份，双内核共用同一套 FFmpeg。
        // 必须保留 libmpv 的完整版：NextLib 是精简版，其 libavutil 缺
        // av_hwframe_get_transfer_buffer 符号，mpv 的 libavfilter 加载时
        // UnsatisfiedLinkError -> MPVLib 类初始化失败（NoClassDefFoundError），
        // mpv 内核直接起不来（v0.1.2 真机实测）。pickFirsts 按依赖声明顺序
        // 取先到者，所以下面 libmpv 依赖必须声明在 nextlib 之前，勿调换。
        // libmpv 完整版 FFmpeg 能满足 NextLib libmedia3ext 的全部符号需求。
        jniLibs.pickFirsts += setOf(
            "lib/*/libavcodec.so",
            "lib/*/libavformat.so",
            "lib/*/libavutil.so",
            "lib/*/libswresample.so",
            "lib/*/libswscale.so",
        )
    }
    // 主流手机与电视盒子多为 arm64；armeabi-v7a 兼容老盒子
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // DV 内核：Media3/ExoPlayer（版本与 DV Player 移植源码一致）
    val media3 = "1.12.0-rc02"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-extractor:$media3")
    implementation("androidx.media3:media3-common:$media3")
    implementation("androidx.media3:media3-datasource:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    // mpv 内核：libmpv AAR（GPL-3.0-or-later，见 LICENSES.md）
    // 必须声明在 nextlib 之前：jniLibs.pickFirsts 按声明顺序保留先到者的
    // FFmpeg 库，要保留 libmpv 完整版（原因见上方 packaging 注释），勿调换。
    implementation("io.github.midasvo:libmpv:1.5.1")

    // DV 内核 FFmpeg 音频解码（TrueHD/DTS/AC3/EAC3 等硬件不支持时软件解码，GPL-3.0，见 LICENSES.md）
    // 版本与 Media3 锁定：<media3版本>-<nextlib版本>，升级 Media3 时同步升级
    implementation("io.github.anilbeesetti:nextlib-media3ext:1.12.0-rc02-0.21.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // 单元测试用真实 org.json 实现
}
