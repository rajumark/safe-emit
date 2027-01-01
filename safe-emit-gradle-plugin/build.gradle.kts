import com.vanniktech.maven.publish.GradlePublishPlugin
import org.gradle.plugin.compatibility.compatibility

plugins {
    kotlin("jvm")
    `java-gradle-plugin`
    id("com.gradle.plugin-publish")
    id("com.vanniktech.maven.publish")
}
val kotlinVersion: String by project
dependencies {
    compileOnly("org.jetbrains.kotlin:kotlin-gradle-plugin-api:$kotlinVersion")
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { targetCompatibility = JavaVersion.VERSION_17; sourceCompatibility = JavaVersion.VERSION_17 }
// Gradle Plugin Portal (publishPlugins). Reads GRADLE_PUBLISH_KEY and GRADLE_PUBLISH_SECRET from the environment.
gradlePlugin {
    website.set("https://rajumark.github.io/safe-emit/")
    vcsUrl.set("https://github.com/rajumark/safe-emit")
    plugins {
        create("kazooSafeEmit") {
            id = "io.github.rajumark.kazoo.safe-emit"
            implementationClass = "io.github.rajumark.kazoo.safeemit.gradle.KazooSafeEmitGradlePlugin"
            displayName = "Kazoo Safe Emit"
            description = "Compile-time checks for Kotlin Flow context preservation and exception transparency"
            tags.set(listOf("kotlin", "flow", "coroutines", "compiler-plugin", "static-analysis"))
            compatibility {
                features {
                    configurationCache = true
                }
            }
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

// Also on Maven Central as io.github.rajumark.kazoo:safe-emit-gradle-plugin, with the plugin marker,
// so builds that only use mavenCentral() for plugins can resolve it too.
mavenPublishing {
    configure(GradlePublishPlugin())
    coordinates("io.github.rajumark.kazoo", "safe-emit-gradle-plugin", project.version.toString())
    pom {
        name.set("Safe Emit Gradle Plugin")
        description.set("Gradle plugin io.github.rajumark.kazoo.safe-emit: applies the Safe Emit K2 compiler plugin to Kotlin compilations")
    }
}
