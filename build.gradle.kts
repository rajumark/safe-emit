plugins {
    kotlin("jvm") version "2.5.0" apply false
}
allprojects {
    group = "io.github.rajumark.kazoo"
    version = providers.gradleProperty("safeEmitVersion").get()
}

// License and project metadata for every Maven publication
subprojects {
    plugins.withId("maven-publish") {
        extensions.configure<PublishingExtension> {
            publications.withType<MavenPublication>().configureEach {
                pom {
                    name.set("Safe Emit")
                    description.set("K2 compiler plugin that catches Kotlin Flow context and exception-transparency crashes at compile time")
                    url.set("https://github.com/rajumark/safe-emit")
                    licenses {
                        license {
                            name.set("The Apache License, Version 2.0")
                            url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                        }
                    }
                    developers { developer { id.set("rajumark"); name.set("Raju Shingadiya") } }
                    scm { url.set("https://github.com/rajumark/safe-emit") }
                }
            }
        }
    }
}
