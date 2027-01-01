plugins {
    kotlin("jvm")
    `maven-publish`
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
publishing {
    publications { create<MavenPublication>("maven") { from(components["java"]); artifactId = "safe-emit" } }
}
