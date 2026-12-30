plugins {
    alias(libs.plugins.kotlinJvm)
    `java-test-fixtures`
}

kotlin { jvmToolchain(21) }

dependencies {
    testImplementation(libs.junit)
}
