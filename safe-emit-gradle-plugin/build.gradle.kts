plugins {
    kotlin("jvm")
    `java-gradle-plugin`
    `maven-publish`
}
val kotlinVersion: String by project
dependencies {
    compileOnly("org.jetbrains.kotlin:kotlin-gradle-plugin-api:$kotlinVersion")
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { targetCompatibility = JavaVersion.VERSION_17; sourceCompatibility = JavaVersion.VERSION_17 }
gradlePlugin {
    plugins {
        create("kazooSafeEmit") {
            id = "io.github.rajumark.kazoo.safe-emit"
            implementationClass = "io.github.rajumark.kazoo.safeemit.gradle.KazooSafeEmitGradlePlugin"
            displayName = "Kazoo Safe Emit"
            description = "Compile-time checks for Kotlin Flow context preservation and exception transparency"
        }
    }
}
val generateVersion by tasks.registering {
    val out = layout.buildDirectory.dir("generated/version")
    val v = project.version.toString()
    outputs.dir(out)
    doLast {
        val f = out.get().file("io/github/rajumark/kazoo/safeemit/gradle/Version.kt").asFile
        f.parentFile.mkdirs()
        f.writeText("package io.github.rajumark.kazoo.safeemit.gradle\n\ninternal const val SAFE_EMIT_VERSION = \"$v\"\n")
    }
}
sourceSets["main"].kotlin.srcDir(generateVersion)
