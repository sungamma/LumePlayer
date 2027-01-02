import org.gradle.api.artifacts.transform.InputArtifact
import org.gradle.api.artifacts.transform.TransformAction
import org.gradle.api.artifacts.transform.TransformOutputs
import org.gradle.api.artifacts.transform.TransformParameters
import org.gradle.api.attributes.Attribute
import org.gradle.api.file.FileSystemLocation
import org.gradle.api.provider.Provider
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

/**
 * 剥离 NextLib AAR 自带的精简版 FFmpeg 库（libavcodec 等五件套），
 * 让打包只剩 libmpv 的完整版 FFmpeg。原因：NextLib 精简版 libavutil 缺
 * av_hwframe_get_transfer_buffer 符号，mpv 的 libavfilter 加载失败 ->
 * MPVLib 类初始化失败 -> mpv 内核起不来（v0.1.2 真机实测）。
 * pickFirsts 选哪份不受依赖声明顺序控制（v0.1.5 实测仍选 NextLib 版），
 * 所以用 artifact transform 在源头把 NextLib 的那份去掉，确定性解决。
 * libmpv 完整版 FFmpeg 能满足 NextLib libmedia3ext 的全部符号需求。
 * 其余 AAR 原样透传。
 */
abstract class StripNextlibFfmpeg : TransformAction<TransformParameters.None> {
    @get:InputArtifact
    abstract val inputArtifact: Provider<FileSystemLocation>

    override fun transform(outputs: TransformOutputs) {
        val input = inputArtifact.get().asFile
        if (!input.name.startsWith("nextlib-media3ext")) {
            outputs.file(inputArtifact)
            return
        }
        val ffmpegLib = Regex(
            "jni/[^/]+/lib(avcodec|avformat|avutil|swresample|swscale)\\.so")
        val output = outputs.file(input.name)
        ZipFile(input).use { zip ->
            ZipOutputStream(output.outputStream().buffered()).use { zos ->
                for (entry in zip.entries()) {
                    if (ffmpegLib.matches(entry.name)) continue
                    zos.putNextEntry(ZipEntry(entry.name))
                    if (!entry.isDirectory) {
                        zip.getInputStream(entry).use { it.copyTo(zos) }
                    }
                    zos.closeEntry()
                }
            }
        }
    }
}

// 标记 AAR 是否已剥离 NextLib 精简 FFmpeg：原始 AAR 为 false，
// RuntimeClasspath 请求 true，Gradle 自动插入上面的 transform。
val strippedFfmpeg = Attribute.of("lumeStrippedFfmpeg", Boolean::class.javaObjectType)
val artifactType = Attribute.of("artifactType", String::class.java)

configurations.configureEach {
    if (name.endsWith("RuntimeClasspath")) {
        attributes.attribute(strippedFfmpeg, true)
    }
}

// 版本号可由 CI 注入（同步）：gradle -PlumeVersionName=0.9.1 -PlumeVersionCode=901
val lumeVersionName = (project.findProperty("lumeVersionName") as String?) ?: "0.9.1"
val lumeVersionCode = (project.findProperty("lumeVersionCode") as String?)?.toIntOrNull() ?: 901
// 正式签名可由 CI 环境变量注入（GitHub Secrets），未配置时 release 包用 debug 签名
val keystorePath = System.getenv("KEYSTORE_PATH")
// 同步服务默认地址可由 CI Secret 注入（SYNC_BASE_URL），仓库不写明文；
// 未注入时为空，用户仍可在设置里自己填写。
val syncBaseUrl = (System.getenv("SYNC_BASE_URL") ?: "")
    .replace("\\", "\\\\").replace("\"", "\\\"")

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
        buildConfigField("String", "DEFAULT_SYNC_BASE_URL", "\"$syncBaseUrl\"")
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
    buildFeatures { compose = true; buildConfig = true }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        jniLibs.useLegacyPackaging = true
        // libmpv 与 NextLib 都自带 FFmpeg 共享库（同名 libav*.so），
        // 两边 FFmpeg 主版本一致（libavcodec 63 / libavutil 61 等），
        // 打包时每种只保留一份，双内核共用同一套 FFmpeg。
        // 必须保留 libmpv 的完整版：NextLib 是精简版，其 libavutil 缺
        // av_hwframe_get_transfer_buffer 符号，mpv 的 libavfilter 加载时
        // UnsatisfiedLinkError -> MPVLib 类初始化失败（NoClassDefFoundError），
        // mpv 内核直接起不来（v0.1.2 真机实测）。pickFirsts 选哪份不受依赖
        // 声明顺序控制（v0.1.5 实测），靠文件顶部 StripNextlibFfmpeg
        // transform 先把 NextLib 的精简版剥掉，这里只剩 libmpv 一份。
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
    attributesSchema { attribute(strippedFfmpeg) }
    artifactTypes.maybeCreate("aar").attributes.attribute(strippedFfmpeg, false)
    registerTransform(StripNextlibFfmpeg::class) {
        from.attribute(strippedFfmpeg, false).attribute(artifactType, "aar")
        to.attribute(strippedFfmpeg, true).attribute(artifactType, "aar")
    }

    // Compose BOM 2026.09.00（ui 1.12.1）：Haze 2.1 液态玻璃
    // 折射基于 compose ui 1.12.2/kotlin-stdlib 2.4.21 构建，
    // Kotlin 插件同步升 2.4.21（根 build.gradle.kts）
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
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
    // 二维码生成（TV 扫码配置，Apache-2.0，见 LICENSES.md）
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    // 玻璃特效（Apache-2.0，见 LICENSES.md）：haze-blur 实时
    // 背景模糊（真玻璃）+ haze-glass 实验折射（液态玻璃），
    // 只给导航/弹窗大面积浮层，低性能/API<31 自动降级
    implementation("dev.chrisbanes.haze:haze:2.1.0")
    implementation("dev.chrisbanes.haze:haze-blur:2.1.0")
    implementation("dev.chrisbanes.haze:haze-glass:2.1.0")

    // DV 内核：Media3/ExoPlayer（版本与 DV Player 移植源码一致）
    val media3 = "1.12.0-rc02"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-extractor:$media3")
    implementation("androidx.media3:media3-common:$media3")
    implementation("androidx.media3:media3-datasource:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-session:$media3")
    // mpv 内核：libmpv AAR（GPL-3.0-or-later，见 LICENSES.md）
    // 其完整版 FFmpeg 是双内核共用的那套（NextLib 精简版已被 transform 剥离）
    implementation("io.github.midasvo:libmpv:1.5.1")

    // DV 内核 FFmpeg 音频解码（TrueHD/DTS/AC3/EAC3 等硬件不支持时软件解码，GPL-3.0，见 LICENSES.md）
    // 版本与 Media3 锁定：<media3版本>-<nextlib版本>，升级 Media3 时同步升级
    implementation("io.github.anilbeesetti:nextlib-media3ext:1.12.0-rc02-0.21.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // 单元测试用真实 org.json 实现
}
