<p align="center"><img src="docs/assets/banner.png" alt="Safe Emit by Kazoo: catch Kotlin Flow crashes at compile time" width="100%"></p>

# Safe Emit <sub>by Kazoo</sub>

Website: [docs/index.html](docs/index.html) · Full documentation: [docs/guide.md](docs/guide.md).

A Kotlin K2 (FIR) compiler plugin that turns Kotlin Flow's two run-time invariants into compile-time diagnostics:

- **Context preservation.** `emit()` must run in the collector's coroutine context. Emitting inside `withContext(...)`,
  `Dispatchers.IO { }`, `launch`, `async`, `runBlocking` or `collectLatest` throws `IllegalStateException("Flow invariant is violated")`.
- **Exception transparency.** A flow must not catch an exception thrown by its downstream collector and keep emitting.
  Emitting from a `catch` or `finally` after a failed `emit()` throws `IllegalStateException("Flow exception transparency is violated")`;
  swallowing the exception silently loses downstream failures, cancellation and `take()`/`first()` aborts.

Built and tested with **Kotlin 2.5.0** and **kotlinx-coroutines 1.11.0**.

## Rules

| Rule id | Short name | Default | What it catches |
|---|---|---|---|
| `FLOW_EMIT_CONTEXT_VIOLATION` | `context` | error | emission inside a block that changes the coroutine context (directly, through helpers, collector parameters, stored lambdas, local functions, aliases) |
| `FLOW_EMIT_FROM_OTHER_COROUTINE` | `other-coroutine` | error | emission from `launch`, `async`, `runBlocking`, `collectLatest`, `mapLatest`, `channelFlow`, ... |
| `FLOW_EMIT_AFTER_CAUGHT_EMISSION` | `emit-after-catch` | error | a broad `catch` (`Exception`, `Throwable`, ...) or a `finally` that emits again after an `emit()` in the `try` |
| `FLOW_EXCEPTION_TRANSPARENCY` | `exception-transparency` | warning | `emit()` inside `try/catch (Throwable/Exception/...)` that doesn't rethrow, inside `runCatching { }` or `withTimeoutOrNull { }`, or in a `try` whose narrow `catch` emits again |
| `FLOW_EMIT_IN_UNRESOLVED_LAMBDA` | `unresolved-lambda` | off | emission in a non-inline lambda whose execution context Safe Emit can't prove (strict mode) |

`MutableSharedFlow` / `MutableStateFlow` emissions are never flagged: hot flows accept emissions from any context.

## Use it from Gradle

```kotlin
plugins {
    kotlin("jvm") version "2.5.0"          // or kotlin("multiplatform"), or the Android plugin
    id("io.github.rajumark.kazoo.safe-emit") version "0.1.0"
}

kazooSafeEmit {
    mode.set("default")                    // "lenient" (all warnings), "default", or "strict"
    severities.put("exception-transparency", "error")   // per-rule: error, warning, off
    severities.put("unresolved-lambda", "warning")
    // Teach Safe Emit about a library function that runs its lambda on another dispatcher
    // (Ktor 3.4+ runs HttpStatement.execute { } on the engine dispatcher):
    contextSwitching.add("io.ktor.client.statement.HttpStatement.execute")
}
```

Suppress one finding with `@Suppress("FLOW_EMIT_CONTEXT_VIOLATION")` on the declaration or file.

Plain `kotlinc`: `-Xplugin=safe-emit-compiler-plugin-0.1.0.jar -P plugin:io.github.rajumark.kazoo.safe-emit:mode=strict -P plugin:io.github.rajumark.kazoo.safe-emit:severity=context:warning`.

## Editor highlighting (IntelliJ IDEA / Android Studio, K2 mode)

Safe Emit reports ordinary FIR diagnostics, so in K2 mode the IDE shows them as you type (red underline for errors,
yellow for warnings) on the `emit` call itself, with the same message and quick "Suppress" action as built-in warnings.

1. Use K2 mode (the default in recent IntelliJ IDEA and Android Studio versions).
2. Apply the Gradle plugin as above and sync the project.
3. Let the IDE load non-bundled compiler plugins: Help → Find Action → "Registry…", then turn off
   `kotlin.k2.only.bundled.compiler.plugins.enabled`, and restart the IDE.
4. The IDE runs its own Kotlin compiler. It must be close to the Kotlin version Safe Emit was built for (2.5.x);
   if the IDE's Kotlin plugin is older or newer, the plugin may fail to load and the IDE logs the error. A release of
   Safe Emit per Kotlin version line solves this.

## Project layout

| Path | What |
|---|---|
| `safe-emit-compiler-plugin/` | the FIR plugin: registrar, library model, checker, interprocedural summaries, diagnostics |
| `safe-emit-gradle-plugin/` | `KotlinCompilerPluginSupportPlugin` that adds the compiler plugin and its options |
| `safe-emit-tests/testData/` | `unsafe/` (25 failing cases), `safe/` (25 legal cases), `hard/` (13 cases built to find missed bugs) |
| `safe-emit-tests/` | runners: `verifyDiagnostics`, `verifySeverities`, `scanCorpus` |
| `runtime-repro/` | compiles the same test files **without** the plugin and runs them, to record the real crash for each case |
| `baseline/` | a syntactic (lint-style) baseline for comparison |
| `samples/consumer/` | a Gradle project that applies the plugin through `plugins { id("io.github.rajumark.kazoo.safe-emit") }` |
| `mining/` | crash reports mined from GitHub issues and pull requests, and their classification |
| `results/` | the outputs used in the paper |

## Reproduce the results

```bash
gradle :safe-emit-tests:verifyDiagnostics                 # 63 cases, expected vs reported diagnostics
gradle :safe-emit-tests:verifyDiagnostics -Pstrict=true   # same cases in strict mode
gradle :safe-emit-tests:verifySeverities                  # modes, per-rule overrides, @Suppress
gradle :runtime-repro:run                                 # what each case does at run time without the plugin
python3 baseline/lexical_baseline.py safe-emit-tests/testData
gradle :safe-emit-compiler-plugin:publishToMavenLocal :safe-emit-gradle-plugin:publishToMavenLocal
(cd samples/consumer && gradle compileKotlin)             # fails with two Safe Emit errors, as intended
gradle :safe-emit-tests:scanCorpus -Pcorpus=/path/to/cloned/repos   # open-source evaluation
```

## License

Copyright 2027 Raju Shingadiya. Licensed under the [Apache License, Version 2.0](LICENSE).
