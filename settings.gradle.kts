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
include(":app")
include(":core:model")
include(":TeakUI")
include(":danmaku-engine")
include(":ui-kit:adapter")
include(":ui-kit:components")
include(":ui-kit:theme-hyper")
include(":ui-kit:teakui")

// 使用本仓库固定且应用补丁的 Miuix 快照。
val miuixSource = file(
    System.getenv("MIUIX_SOURCE")
        ?: gradle.startParameter.projectProperties["miuixSource"]
        ?: file(".local/miuix-14a5fe7c8f897f65f3041bc3348b19a1b7fc89cd").path,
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
                "miuix-icons-symbol" to ":miuix-icons-symbol",
                "miuix-glass" to ":miuix-glass",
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
