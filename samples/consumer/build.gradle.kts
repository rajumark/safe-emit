plugins {
    kotlin("jvm") version "2.5.0"
    id("io.github.rajumark.kazoo.safe-emit") version "0.1.0"
}
dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
}
kazooSafeEmit {
    strict.set(false)
}
