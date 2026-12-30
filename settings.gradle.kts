pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenLocal()
        google()
        mavenCentral()
        maven("https://maven.aliyun.com/repository/public")
    }
}

rootProject.name = "bdFun"
val adaptiveRevision = file("gradle/adaptive-teakui/revision").readText().trim()
val adaptiveSource = file(System.getenv("ADAPTIVE_TEAKUI_SOURCE") ?: ".local/AdaptiveTeakUI-$adaptiveRevision")
check(adaptiveSource.resolve("settings.gradle.kts").isFile) {
    "Run python3 tools/setup-adaptive-teakui.py from the bdFun checkout"
}
includeBuild(adaptiveSource) { name = "adaptive-teakui" }
include(":app")
include(":core:model")
include(":TeakUI")
include(":danmaku-engine")

// 与组件库共用同一份固定且应用补丁的 Miuix 快照。
val miuixSource = file(
    System.getenv("MIUIX_SOURCE")
        ?: gradle.startParameter.projectProperties["miuixSource"]
        ?: adaptiveSource.resolve(".local/miuix-bc1024d78a154f5167efff262ae5ed66264c481e")
            .path,
)
check(miuixSource.resolve("settings.gradle.kts").isFile) {
    "Run python3 tools/setup-miuix.py before building"
}
run {
    includeBuild(miuixSource) {
        dependencySubstitution {
            listOf(
                "miuix-core" to ":miuix-core",
                "miuix-material" to ":miuix-material",
                "miuix-squircle" to ":miuix-squircle",
                "miuix-ui" to ":miuix-ui",
                "miuix-blur" to ":miuix-blur",
                "miuix-preference" to ":miuix-preference",
                "miuix-icons" to ":miuix-icons",
                "miuix-glass" to ":miuix-glass",
                "miuix-glass-icons" to ":miuix-glass-icons",
                "miuix-nav" to ":miuix-nav",
                "miuix-window" to ":miuix-window",
            ).forEach { (artifact, projectPath) ->
                substitute(module("top.yukonga.miuix.kmp:$artifact"))
                    .using(project(projectPath))
                substitute(module("top.yukonga.miuix.kmp:${artifact}-android"))
                    .using(project(projectPath))
            }
        }
    }
}

include(":core:common")

include(":core:domain")

include(":core:application")

include(":core:navigation")

include(":infra:bili")

include(":infra:storage")

include(":infra:playback")

include(":infra:testing")

include(":feature:home")
include(":tools:kotlin-audit")

include(":feature:video")
