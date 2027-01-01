plugins {
    kotlin("jvm") version "2.5.0" apply false
}
allprojects {
    group = "io.github.rajumark.kazoo"
    version = providers.gradleProperty("safeEmitVersion").get()
}
