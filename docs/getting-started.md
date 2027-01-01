---
title: Getting started
---
# Getting started

## Gradle (Kotlin/JVM, Android, Multiplatform)

```kotlin
// build.gradle.kts
plugins {
    kotlin("jvm") version "2.5.0"            // or kotlin("multiplatform"), or the Android Kotlin plugin
    id("io.github.rajumark.kazoo.safe-emit") version "0.1.0"
}
```

That's all. With the default settings, code that would crash fails the build, and code that would silently lose
errors gets a warning.

The plugin isn't on Maven Central or the Gradle Plugin Portal yet. Until it is, build it from this repository and
use it from your local Maven repository:

```bash
gradle :safe-emit-compiler-plugin:publishToMavenLocal :safe-emit-gradle-plugin:publishToMavenLocal
```

```kotlin
// settings.gradle.kts of the project that uses it
pluginManagement { repositories { mavenLocal(); gradlePluginPortal(); mavenCentral() } }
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
