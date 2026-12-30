plugins {
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidLibrary) apply false
    alias(libs.plugins.composeCompiler) apply false
}

val testLayeringRules by tasks.registering(Exec::class) {
    group = "verification"
    commandLine("python3", rootProject.file("tools/test_layering.py"))
}

val testModuleGraphRules by tasks.registering(Exec::class) {
    group = "verification"
    commandLine("python3", rootProject.file("tools/test_module_graph.py"))
}

val testArchitectureInvariants by tasks.registering(Exec::class) {
    group = "verification"
    commandLine("python3", rootProject.file("tools/test_architecture_invariants.py"))
}

val checkArchitectureInvariants by tasks.registering(Exec::class) {
    dependsOn(testArchitectureInvariants)
    group = "verification"
    commandLine("python3", rootProject.file("tools/check-architecture-invariants.py"))
}

val test16KbAlignmentRules by tasks.registering(Exec::class) {
    group = "verification"
    commandLine("python3", rootProject.file("tools/test_16kb_alignment.py"))
}

val verifyDebugApk16KbAlignment by tasks.registering(Exec::class) {
    group = "verification"
    commandLine(
        "python3",
        rootProject.file("tools/check-16kb-alignment.py"),
        file("app/build/outputs/apk/debug/app-debug.apk"),
    )
}

val verifyReleaseApk16KbAlignment by tasks.registering(Exec::class) {
    group = "verification"
    commandLine(
        "python3",
        rootProject.file("tools/check-16kb-alignment.py"),
        file("app/build/outputs/apk/release/app-release.apk"),
    )
}

abstract class ExportModuleGraphTask : DefaultTask() {
    @get:Input
    abstract val rows: ListProperty<String>

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    @TaskAction
    fun writeGraph() {
        val target = outputFile.get().asFile
        target.parentFile.mkdirs()
        target.writeText(rows.get().joinToString("\n", postfix = "\n"))
    }
}

val moduleGraphReport = layout.buildDirectory.file("reports/architecture/module-graph.tsv")
val exportModuleGraph by tasks.registering(ExportModuleGraphTask::class) {
    group = "verification"
    outputFile.set(moduleGraphReport)
}
gradle.projectsEvaluated {
    // 配置完成后一次性快照依赖图，避免在 Task execution 阶段持有 Gradle Project 引用（兼容 Configuration Cache）。
    val snapshot = allprojects.sortedBy { it.path }.flatMap { module ->
        listOf("project\t${module.path}") + module.configurations
            .filterNot { it.name.contains("test", ignoreCase = true) }
            .flatMap { configuration ->
                configuration.dependencies
                    .withType(org.gradle.api.artifacts.ProjectDependency::class.java)
                    .map { "edge\t${module.path}\t${configuration.name}\t${it.path}" }
            }.distinct().sorted()
    }
    exportModuleGraph.configure { rows.set(snapshot) }
}

val checkModuleGraph by tasks.registering(Exec::class) {
    dependsOn(exportModuleGraph, testModuleGraphRules)
    group = "verification"
    commandLine("python3", rootProject.file("tools/check-module-graph.py"), moduleGraphReport.get().asFile)
}

// 新模块接线前先检查边界，避免将平台实现带回核心层。
val checkLayering by tasks.registering(Exec::class) {
    dependsOn(testLayeringRules, checkModuleGraph, checkArchitectureInvariants, test16KbAlignmentRules, ":tools:kotlin-audit:checkKotlinSizes")
    group = "verification"
    commandLine("python3", rootProject.file("tools/check-layering.py"))
}
subprojects {
    tasks.matching { it.name == "check" }.configureEach {
        dependsOn(rootProject.tasks.named("checkLayering"))
    }
}
