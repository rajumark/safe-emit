---
title: Getting started
---
# Getting started

## Gradle (Kotlin/JVM, Android, Multiplatform)

Safe Emit `0.1.0` is published on Maven Central (`io.github.rajumark.kazoo:safe-emit`,
`io.github.rajumark.kazoo:safe-emit-gradle-plugin`, and the plugin marker
`io.github.rajumark.kazoo.safe-emit:io.github.rajumark.kazoo.safe-emit.gradle.plugin`). It isn't on the Gradle Plugin
Portal yet, so include `mavenCentral()` in `pluginManagement`:

```kotlin
// settings.gradle.kts
pluginManagement { repositories { mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { mavenCentral() } }
```

```kotlin
// build.gradle.kts
plugins {
    kotlin("jvm") version "2.5.0"            // or kotlin("multiplatform"), or the Android Kotlin plugin
    id("io.github.rajumark.kazoo.safe-emit") version "0.1.0"
}
```

That's all. With the default settings, code that would crash fails the build, and code that would silently lose
errors gets a warning.

### To build from source and use your local Maven repository instead

```bash
./gradlew :safe-emit-compiler-plugin:publishToMavenLocal :safe-emit-gradle-plugin:publishToMavenLocal
```

Add `mavenLocal()` ahead of `mavenCentral()` in both repository blocks in `settings.gradle.kts`:

```kotlin
// settings.gradle.kts of the project that uses it
pluginManagement { repositories { mavenLocal(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { mavenLocal(); mavenCentral() } }
```

## Command line (kotlinc)

```bash
kotlinc -Xplugin=safe-emit-0.1.0.jar \
  -P plugin:io.github.rajumark.kazoo.safe-emit:mode=default \
  src/
```

## Try it

`samples/consumer` in this repository is a small project with two bugs. Building it fails with:

```text
e: UserRepository.kt:18:39 Flow context preservation is violated: emit() runs inside 'withContext(Dispatchers.IO)',
   which changes the coroutine context. At run time this throws IllegalStateException("Flow invariant is violated").
   Move the emission out of the block, or use flowOn() to change the upstream context.
e: UserRepository.kt:26:9 Flow context preservation is violated: emit() runs inside 'withContext(Dispatchers.IO)', ...
```

The second one is inside a helper function. A lint rule that only looks at the `flow { }` block doesn't see it.

Next: [Rules](rules.md) · [Configuration](configuration.md)
