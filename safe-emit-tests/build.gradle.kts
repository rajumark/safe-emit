plugins {
    kotlin("jvm")
    application
}
val kotlinVersion: String by project
val coroutinesVersion: String by project

val corpusClasspath: Configuration by configurations.creating { isTransitive = true }

dependencies {
    implementation("org.jetbrains.kotlin:kotlin-compiler-embeddable:$kotlinVersion")
    corpusClasspath("org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:$coroutinesVersion")
    corpusClasspath("org.jetbrains.kotlin:kotlin-stdlib:$kotlinVersion")
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { targetCompatibility = JavaVersion.VERSION_17; sourceCompatibility = JavaVersion.VERSION_17 }

application { mainClass.set("io.github.rajumark.kazoo.safeemit.tests.VerifyDiagnosticsKt") }

val pluginJar = project(":safe-emit-compiler-plugin").tasks.named<Jar>("jar")

/** Compiles every test file with the plugin and checks the diagnostics against the `// expect:` markers. */
val verifyDiagnostics by tasks.registering(JavaExec::class) {
    group = "verification"
    dependsOn(pluginJar)
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("io.github.rajumark.kazoo.safeemit.tests.VerifyDiagnosticsKt")
    val reportDir = layout.buildDirectory.dir("reports/safe-emit").get().asFile
    args = listOf(
        "--plugin", pluginJar.get().archiveFile.get().asFile.absolutePath,
        "--classpath", corpusClasspath.asPath,
        "--testData", file("testData").absolutePath,
        "--report", reportDir.absolutePath,
    ) + (providers.gradleProperty("filter").orNull?.let { listOf("--filter", it) } ?: emptyList()) +
        (providers.gradleProperty("strict").orNull?.let { listOf("--strict", it) } ?: emptyList())
    environment("SAFE_EMIT_DEBUG_", "1")
    providers.gradleProperty("debug").orNull?.let { environment("SAFE_EMIT_DEBUG", it) }
    providers.gradleProperty("ablate").orNull?.let { systemProperty("kazoo.safeemit.ablate", it) }
    isIgnoreExitValue = providers.gradleProperty("ignoreFailures").isPresent
}
tasks.named("check") { dependsOn(verifyDiagnostics) }

/** Runs Kazoo Safe Emit over a directory of cloned repositories: diagnostics for manual review, plus build-time overhead. */
val scanCorpus by tasks.registering(JavaExec::class) {
    group = "verification"
    dependsOn(pluginJar)
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("io.github.rajumark.kazoo.safeemit.tests.CorpusScanKt")
    maxHeapSize = "10g"
    jvmArgs("-Xss8m")
    providers.gradleProperty("ablate").orNull?.let { systemProperty("kazoo.safeemit.ablate", it) }
    args = listOf(
        "--plugin", pluginJar.get().archiveFile.get().asFile.absolutePath,
        "--classpath", corpusClasspath.asPath,
        "--corpus", providers.gradleProperty("corpus").getOrElse("/home/user/corpus"),
        "--report", layout.buildDirectory.dir("reports/corpus").get().asFile.absolutePath,
        "--runs", providers.gradleProperty("runs").getOrElse("3"),
    ) + (providers.gradleProperty("only").orNull?.let { listOf("--only", it) } ?: emptyList()) +
        (providers.gradleProperty("suffix").orNull?.let { listOf("--suffix", it) } ?: emptyList())
}

val verifySeverities by tasks.registering(JavaExec::class) {
    group = "verification"
    dependsOn(pluginJar)
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("io.github.rajumark.kazoo.safeemit.tests.SeverityChecksKt")
    args = listOf(
        "--plugin", pluginJar.get().archiveFile.get().asFile.absolutePath,
        "--classpath", corpusClasspath.asPath,
        "--testData", file("testData").absolutePath,
        "--report", layout.buildDirectory.dir("reports/safe-emit").get().asFile.absolutePath,
    )
}
tasks.named("check") { dependsOn(verifySeverities) }
