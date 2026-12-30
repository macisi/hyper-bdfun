plugins {
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.composeCompiler)
}
android {
    namespace = "com.aritxonly.bdfun.feature.video"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"
    defaultConfig { minSdk = 37 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures { compose = true }
}
kotlin { jvmToolchain(21) }
composeCompiler {
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("gradle/compose-stability.conf"))
}
dependencies {
    api(project(":core:model"))
    api(project(":core:domain"))
    api(project(":core:common"))
    api(project(":core:application"))
    api(project(":TeakUI"))
    api(project(":ui-kit:teakui"))
    api(libs.coroutines.core)
    // 半屏播放器的空心「返回首页」图标只存在于 Miuix 玻璃图标集（HomeOutline）。
    implementation(libs.miuix.glass.icons)
    implementation(libs.coil.compose)
    implementation(libs.coroutines.android)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.junit)
    testImplementation(testFixtures(project(":core:common")))
    testImplementation(project(":infra:testing"))
}
