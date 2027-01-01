plugins {
    kotlin("jvm")
    application
}
val coroutinesVersion: String by project
dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:$coroutinesVersion")
}
// The exact same test files, compiled WITHOUT Kazoo Safe Emit, so we can watch them crash at run time.
sourceSets["main"].kotlin.srcDir("../safe-emit-tests/testData")
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { targetCompatibility = JavaVersion.VERSION_17; sourceCompatibility = JavaVersion.VERSION_17 }
application { mainClass.set("io.github.rajumark.kazoo.safeemit.repro.RuntimeReproKt") }
tasks.named<JavaExec>("run") {
    args = listOf(file("../safe-emit-tests/testData").absolutePath, layout.buildDirectory.dir("reports").get().asFile.absolutePath)
}
