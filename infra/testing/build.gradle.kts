plugins {
    alias(libs.plugins.androidLibrary)
}

android {
    namespace = "com.aritxonly.bdfun.infra.testing"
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
}

kotlin { jvmToolchain(21) }

dependencies {
    testImplementation(libs.junit)
}
