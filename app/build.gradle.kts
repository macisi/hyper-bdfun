import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

/** 构建时刻，写进 BuildConfig 用于核对设备上装的是哪一次构建。 */
val buildInstant = Date()
val buildStamp: String = SimpleDateFormat("MM-dd HH:mm").format(buildInstant)
val buildTime: String = SimpleDateFormat("yyyy年M月d日 HH:mm:ss XXX", Locale.ROOT).format(buildInstant)
val sourceRevision: String = runCatching {
    providers.exec {
        workingDir(rootProject.projectDir)
        commandLine("git", "rev-parse", "--short=8", "HEAD")
    }.standardOutput.asText.get().trim().let { revision ->
        val dirty = providers.exec {
            workingDir(rootProject.projectDir)
            commandLine("git", "status", "--porcelain", "--untracked-files=normal")
        }.standardOutput.asText.get().isNotBlank()
        if (dirty) "$revision-dirty" else revision
    }
}.getOrDefault("unknown")

/**
 * 允许命令行临时改包名，用来做实验（比如伪装成系统名单里的某个包）：
 *   gradlew :app:assembleDebug -Ppkg=com.miui.videoplayer
 * 不传就保持默认的 com.macisi.hyperbdfun。
 */
val pkgOverride: String? = (findProperty("pkg") as String?)?.takeIf { it.isNotBlank() }

// 正式签名从本机根目录的 keystore.properties 读取；该文件不进仓库。
// 没有配置时退回 debug 签名，方便本地调试，但正式发布必须配置 release 签名。
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

val releaseStoreFile = providers.environmentVariable("ANDROID_KEYSTORE_PATH").orNull

val releaseVersion = providers.gradleProperty("releaseVersion").orElse("2.9.0").get()
val versionMatch = Regex("(?:preview-(0|[1-9][0-9]?)\\.(0|[1-9][0-9]?)|(0|[1-9][0-9]{0,2})\\.(0|[1-9][0-9]?)\\.(0|[1-9][0-9]?))").matchEntire(releaseVersion)
    ?: error("版本号必须为 preview-y.z 或 x.y.z，y/z 为 0..99")
val versionParts = if (releaseVersion.startsWith("preview-")) listOf(0, versionMatch.groupValues[1].toInt(), versionMatch.groupValues[2].toInt())
    else versionMatch.groupValues.drop(3).map(String::toInt)
val releaseCode = versionParts[0] * 10000 + versionParts[1] * 100 + versionParts[2]

android {
    namespace = "com.aritxonly.bdfun"
    // Compose 1.13 / Miuix 0.9.5 的 AAR 要求至少编译到 API 37.1，主工程对齐上游的 37.2。
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = pkgOverride ?: "com.macisi.hyperbdfun"
        // HyperOS 4 + Android 17 纯血基线
        minSdk = 37
        ndk { abiFilters += listOf("arm64-v8a") }
        testInstrumentationRunner = "com.aritxonly.bdfun.PrivateChatLaunchRegression"
        targetSdk = 37
        versionCode = releaseCode
        versionName = releaseVersion
        // 每次配置都刷新，打进 BuildConfig 后可以直接在「设置 → 关于 → 版本」里核对装的是哪一版。
        buildConfigField("String", "BUILD_STAMP", "\"$buildStamp\"")
        buildConfigField("String", "BUILD_TIME", "\"$buildTime\"")
        buildConfigField("String", "SOURCE_REVISION", "\"$sourceRevision\"")
        buildConfigField("String", "REMOTE_SETTINGS_GITHUB_URL", groovy.json.JsonOutput.toJson(
            providers.gradleProperty("remoteSettingsGithubUrl")
                .orElse("https://raw.githubusercontent.com/macisi/hyper-bdfun/main/config/settings.json").get(),
        ))
        buildConfigField("String", "REMOTE_SETTINGS_GITEE_URL", groovy.json.JsonOutput.toJson(
            providers.gradleProperty("remoteSettingsGiteeUrl").orElse("").get(),
        ))
        vectorDrawables.useSupportLibrary = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        if (!releaseStoreFile.isNullOrBlank()) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = providers.environmentVariable("KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("KEY_PASSWORD").get()
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = false
                enableV4Signing = false
            }
        } else if (keystorePropsFile.isFile) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = false
                enableV4Signing = false
            }
        }
    }

    buildTypes {
        debug {
            // 与 release 分开安装，避免相互覆盖；临时改包名做实验时不加后缀
            if (pkgOverride == null) applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // 正式包使用 release keystore；没配置时退回 debug 签名仅用于本地调试。
            signingConfig = if (!releaseStoreFile.isNullOrBlank() || keystorePropsFile.isFile) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "META-INF/*.kotlin_module",
            )
        }
    }
}

kotlin {
    jvmToolchain(21)
}

composeCompiler {
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("gradle/compose-stability.conf"))
}

dependencies {
    implementation(project(":feature:home"))
    implementation(project(":feature:video"))
    implementation(project(":infra:storage"))
    implementation(project(":infra:playback"))
    implementation(project(":infra:bili"))
    implementation(project(":core:navigation"))
    implementation(project(":core:application"))
    implementation(project(":core:domain"))
    implementation(project(":core:common"))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(testFixtures(project(":core:common")))
    testImplementation(project(":infra:testing"))
    implementation(project(":core:model"))
    implementation(project(":TeakUI"))
    implementation(project(":ui-kit:teakui"))
    implementation(project(":danmaku-engine"))

    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.miuix.ui)
    implementation(libs.miuix.nav)
    implementation(libs.miuix.blur)
    implementation(libs.miuix.icons.symbol)

    implementation(libs.kyant.shapes)

    implementation(libs.androidx.browser)
    implementation(libs.androidx.activity.compose)
    implementation(files("libs/sharedview-kit-1.0.0.5.aar"))
    implementation(libs.androidx.window)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.coroutines.android)

    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.network.okhttp)
    implementation(libs.zoomimage.compose.coil3)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.ui)
    implementation(libs.zxing.core)
}

apply(from = rootProject.file("gradle/robolectric-tests.gradle.kts"))
