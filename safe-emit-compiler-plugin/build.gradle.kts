import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinJvm

plugins {
    kotlin("jvm")
    id("com.vanniktech.maven.publish")
}
val kotlinVersion: String by project
dependencies {
    compileOnly("org.jetbrains.kotlin:kotlin-compiler-embeddable:$kotlinVersion")
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.addAll("-Xcontext-parameters", "-opt-in=org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi")
    }
}
java { targetCompatibility = JavaVersion.VERSION_17; sourceCompatibility = JavaVersion.VERSION_17 }

// io.github.rajumark.kazoo:safe-emit on Maven Central. The Gradle plugin adds this artifact to kotlinc.
mavenPublishing {
    configure(KotlinJvm(javadocJar = JavadocJar.Empty(), sourcesJar = true))
    coordinates("io.github.rajumark.kazoo", "safe-emit", project.version.toString())
    pom {
        name.set("Safe Emit")
        description.set("K2 compiler plugin that catches Kotlin Flow context and exception-transparency crashes at compile time")
    }
}
