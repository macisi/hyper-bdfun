plugins {
    alias(libs.plugins.kotlinJvm)
}

kotlin { jvmToolchain(21) }

dependencies {
    testImplementation(libs.junit)
    testImplementation(testFixtures(project(":core:common")))
    testImplementation(libs.coroutines.core)
    implementation(project(":core:model"))
    implementation(project(":core:common"))
}
