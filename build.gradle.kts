import com.vanniktech.maven.publish.MavenPublishBaseExtension

plugins {
    kotlin("jvm") version "2.5.0" apply false
    id("com.vanniktech.maven.publish") version "0.37.0" apply false
    id("com.gradle.plugin-publish") version "2.2.1" apply false
}
allprojects {
    group = "io.github.rajumark.kazoo"
    version = providers.gradleProperty("safeEmitVersion").get()
}

// Maven Central: coordinates, POM metadata and signing for every published module.
// Credentials come only from ORG_GRADLE_PROJECT_* environment variables (GitHub secrets), never from this repository.
// See docs/publishing.md.
subprojects {
    plugins.withId("com.vanniktech.maven.publish") {
        extensions.configure<MavenPublishBaseExtension> {
            publishToMavenCentral(automaticRelease = providers.gradleProperty("autoRelease").map { it.toBoolean() }.getOrElse(true))
            // Signing is needed for Maven Central; publishToMavenLocal works without a key.
            if (providers.gradleProperty("signingInMemoryKey").isPresent || providers.gradleProperty("signing.keyId").isPresent) {
                signAllPublications()
            }
            pom {
                inceptionYear.set("2027")
                url.set("https://github.com/rajumark/safe-emit")
                licenses {
                    license {
                        name.set("The Apache License, Version 2.0")
                        url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                        distribution.set("repo")
                    }
                }
                developers {
                    developer {
                        id.set("rajumark")
                        name.set("Raju Shingadiya")
                        url.set("https://github.com/rajumark")
                    }
                }
                scm {
                    url.set("https://github.com/rajumark/safe-emit")
                    connection.set("scm:git:git://github.com/rajumark/safe-emit.git")
                    developerConnection.set("scm:git:ssh://git@github.com/rajumark/safe-emit.git")
                }
                issueManagement {
                    system.set("GitHub")
                    url.set("https://github.com/rajumark/safe-emit/issues")
                }
            }
        }
    }
}
