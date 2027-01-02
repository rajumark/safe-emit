<p align="center"><img src="docs/assets/banner.png" alt="Safe Emit by Kazoo: catch Kotlin Flow crashes at compile time" width="100%"></p>

# Safe Emit <sub>by Kazoo</sub>

**A Kotlin K2 (FIR) compiler plugin that reports supported Kotlin Flow contract violations at compile time, before they fail at run time.**

[![License: Apache-2.0](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
![Kotlin 2.5.0](https://img.shields.io/badge/Kotlin-2.5.0-7f52ff.svg)
![K2 only](https://img.shields.io/badge/compiler-K2%20%2F%20FIR-555.svg)

[Website](https://rajumark.github.io/safe-emit/) · [Documentation](docs/guide.md) · [Rules](docs/rules.md) · [Limitations](docs/limitations.md)

---

## The problem

`kotlinx.coroutines` Flow has two contracts that the Kotlin compiler does not check:

- **Context preservation.** A `flow { }` emits in the coroutine context it is collected in. Emitting inside
  `withContext(...)`, or from a coroutine started with `launch`, breaks it.
- **Exception transparency.** A flow must not catch an exception thrown by its collector and keep emitting.

The library enforces both at run time, inside `SafeCollector`. Code that breaks them compiles, passes review, and
fails later with an `IllegalStateException`, often only on a rare path: a failed request whose `catch` emits an
error state, a screen that closes mid-stream, or a caller that uses `first()`.

Safe Emit moves these checks into the compiler. It runs in the K2 frontend with full type information, so it can
follow an emission through helper functions and lambdas to the collector it belongs to, which a syntax-based lint
rule cannot.

## Before and after

This is the sample project in [`samples/consumer`](samples/consumer/src/main/kotlin/demo/UserRepository.kt):

```kotlin
class UserRepository {
    // Switching to IO inside the flow builder.
    fun usersBuggy(): Flow<User> = flow {
        withContext(Dispatchers.IO) {
            queryDatabase().forEach { emit(it) }
        }
    }

    // The same bug hidden behind a helper.
    fun usersViaHelper(): Flow<User> = flow { emitFromDisk() }

    private suspend fun FlowCollector<User>.emitFromDisk() = withContext(Dispatchers.IO) {
        emit(User(2, "cached"))
    }
}
```

**Without Safe Emit** it compiles. Collecting the flow throws (recorded by [`runtime-repro`](runtime-repro) for the
same pattern, test case `u01`):

```text
java.lang.IllegalStateException: Flow invariant is violated:
    Flow was collected in [...], but emission happened in [...].
    Please refer to 'flow' documentation or use 'flowOn' instead
```

**With Safe Emit** the build fails with (actual output of `compileKotlin` in the sample):

```text
e: UserRepository.kt:18:39 Flow context preservation is violated: emit() runs inside 'withContext(Dispatchers.IO)',
   which changes the coroutine context. At run time this throws IllegalStateException("Flow invariant is violated").
   Move the emission out of the block, or use flowOn() to change the upstream context.
e: UserRepository.kt:26:9 Flow context preservation is violated: emit() runs inside 'withContext(Dispatchers.IO)',
   which changes the coroutine context. At run time this throws IllegalStateException("Flow invariant is violated").
   Move the emission out of the block, or use flowOn() to change the upstream context.
```

The second error is inside the helper; a rule that only looks inside the `flow { }` block does not see it.

**The fix** (also in the sample, and not reported):

```kotlin
fun users(): Flow<User> = flow {
    queryDatabase().forEach { emit(it) }
}.flowOn(Dispatchers.IO)
```

## How it works

Safe Emit registers a function-call checker through `FirAdditionalCheckersExtension`. It runs after resolution on
every call, in the compiler and in the IDE's K2 analysis.

1. **Find emissions.** A call is an emission when it is `emit`/`emitAll` on a `FlowCollector`, a call to one of your
   functions whose summary says it emits to a collector passed as its receiver or a parameter, or a call to a local
   function that captures a collector. `MutableSharedFlow`/`MutableStateFlow` are excluded.
2. **Find the collector's owner.** The collector is a lambda's receiver (`flow { }`, `transform { }`, ...), a
   parameter, or a local variable.
3. **Walk outward.** From the emission to the owner, every enclosing lambda is classified by the call it is passed to:
   *same coroutine* (`coroutineScope`, `withTimeout`, inline scope functions), *context switch* (`withContext`,
   `Dispatchers.IO { }`), *new coroutine* (`launch`, `async`, `collectLatest`, `channelFlow`, ...), or *unknown*.
   Receiver aliases such as `with(collector) { }` and `run { }` are followed.
4. **Summaries for your functions.** For a function of yours that takes the lambda, Safe Emit reads its body once to
   see how the parameter is used (called directly, passed to a classified call, or stored) and caches the result.
   The same kind of summary records whether a function emits to its receiver or parameter. Functions from binary
   dependencies are modelled by the built-in `kotlinx.coroutines` table, which you can extend.
5. **Check `try`/`catch`/`finally`** on the same path (see the rules below).
6. **Report** a `KtDiagnosticFactory` diagnostic on the `emit` call. Each rule has an error and a warning factory with
   the same id, so severity is configurable and `@Suppress("RULE_ID")` works as for built-in diagnostics.

**Protection against false alarms.** The library model treats legal patterns as legal: `flowOn`, `channelFlow`/
`callbackFlow` with `send`, a value computed in `withContext` and emitted outside it, inner flows collected inside
`withContext`, the `catch` operator, rethrowing catches, and hot flows. Where the compiler could not fully resolve a
lambda's receiver or the call it is passed to, Safe Emit stays silent, because error recovery can bind `emit` to the
wrong collector. 26 of the 65 test programs exist only to keep these cases quiet.

## Rules

| Rule id | Short name | Default | Strict | Catches |
|---|---|---|---|---|
| `FLOW_EMIT_CONTEXT_VIOLATION` | `context` | error | error | emission inside a block that changes the coroutine context |
| `FLOW_EMIT_FROM_OTHER_COROUTINE` | `other-coroutine` | error | error | emission from a coroutine other than the collector's |
| `FLOW_EMIT_AFTER_CAUGHT_EMISSION` | `emit-after-catch` | error | error | a broad `catch`, or a `finally`, that emits again after an `emit()` in the `try` |
| `FLOW_EXCEPTION_TRANSPARENCY` | `exception-transparency` | warning | error | `emit()` inside a catch that swallows, `runCatching`, `withTimeoutOrNull`, or a `try` whose narrow catch emits again |
| `FLOW_EMIT_IN_UNRESOLVED_LAMBDA` | `unresolved-lambda` | off | warning | emission in a non-inline lambda passed to a function Safe Emit can't see into |

Lenient mode makes every rule a warning and turns `unresolved-lambda` off. All messages below are the plugin's real
output, taken from a strict-mode compile of the examples.

<details open>
<summary><b><code>FLOW_EMIT_CONTEXT_VIOLATION</code></b> — emission inside a context switch</summary>

```kotlin
fun users(): Flow<User> = flow {
    withContext(Dispatchers.IO) {
        emit(loadUser())
    }
}
```

- **Why it's unsafe:** the collector runs in its own context; emitting from the `Dispatchers.IO` context breaks
  context preservation. Run time: `IllegalStateException: Flow invariant is violated: Flow was collected in [...], but emission happened in [...]`.
- **Diagnostic:** `Flow context preservation is violated: emit() runs inside 'withContext(Dispatchers.IO)', which changes the coroutine context. At run time this throws IllegalStateException("Flow invariant is violated"). Move the emission out of the block, or use flowOn() to change the upstream context.`
- **Safe alternative:** `flow { emit(loadUser()) }.flowOn(Dispatchers.IO)`, or compute the value in `withContext` and
  emit it outside.
- **Also caught:** `Dispatchers.IO { }`, `withContext(NonCancellable)`, `withContext(currentCoroutineContext())`
  (the library compares coroutines, not just dispatchers; confirmed at run time), helpers that emit, collector
  parameters, stored lambdas, local functions, aliases.
- **Limits:** see [Limitations](#known-limitations).
</details>

<details>
<summary><b><code>FLOW_EMIT_FROM_OTHER_COROUTINE</code></b> — emission from another coroutine</summary>

```kotlin
fun ticks(): Flow<Int> = flow {
    coroutineScope {
        launch { emit(1) }
    }
}
```

- **Why it's unsafe:** `flow { }` is sequential; only the collecting coroutine may emit. Run time:
  `IllegalStateException: Flow invariant is violated: Emission from another coroutine is detected.`
- **Diagnostic:** `Flow context preservation is violated: emit() runs in a coroutine started by 'launch', not in the collector's coroutine. At run time this throws IllegalStateException("Emission from another coroutine is detected"). Use channelFlow with send() for concurrent emissions, or transformLatest instead of collectLatest.`
- **Safe alternative:** `channelFlow { launch { send(1) } }`.
- **Also caught:** `async`, `runBlocking`, `collectLatest`, `mapLatest`/`transformLatest`/`flatMapLatest` blocks that
  emit to an *outer* collector, `produce`, `launchIn`, and lambdas that your own functions run inside `launch`.
</details>

<details>
<summary><b><code>FLOW_EMIT_AFTER_CAUGHT_EMISSION</code></b> — emitting again after a failed emit</summary>

```kotlin
fun load(): Flow<Result> = flow {
    try {
        emit(Result.Loading)
        emit(Result.Success(fetch()))
    } catch (e: Exception) {
        emit(Result.Error(e))
    }
}
```

- **Why it's unsafe:** when the collector throws, is cancelled, or stops early with `first()`, the `catch` runs and
  emits again. Run time: `IllegalStateException: Flow exception transparency is violated: Previous 'emit' call has thrown exception ..., but then emission attempt of value ... has been detected.`
- **Diagnostic** (on each `emit` in the `try`): `Flow exception transparency is violated: the 'catch (Exception)' clause of this try emits again. If a downstream collector throws, the later emission throws IllegalStateException("Flow exception transparency is violated"). Use the catch operator instead.`
- **Safe alternative:** `flow { emit(Result.Loading); emit(Result.Success(fetch())) }.catch { e -> emit(Result.Error(e)) }`.
- **Details:** broad types are `Throwable`, `Exception`, `RuntimeException`, `IllegalStateException` and
  `CancellationException`. All catch clauses are considered; a narrow clause that rethrows first does not protect a
  later broad clause. An emission in `finally` after an emitting `try` is also reported.
</details>

<details>
<summary><b><code>FLOW_EXCEPTION_TRANSPARENCY</code></b> — swallowing the collector's exceptions</summary>

```kotlin
fun values(): Flow<String> = flow {
    try {
        emit(fetch())
    } catch (e: Throwable) {
        println(e)
    }
}
```

- **Why it's unsafe:** the collector's exceptions, cancellation and `first()`/`take()` aborts are swallowed. At run time
  nothing is thrown here; the failure silently disappears (recorded as `SILENT` in `runtime-outcomes.md`). With
  `runCatching` or `withTimeoutOrNull` around `emit`, the next emission throws the transparency error.
- **Diagnostic:** `Flow exception transparency: emit() is wrapped in try { } catch (Throwable), which also catches exceptions thrown by downstream collectors (including cancellation and take()/first() aborts). Rethrow them, or use the catch operator.`
- **Safe alternative:** catch only around the work, not the emission:
  `val value = try { fetch() } catch (e: IOException) { return@flow }; emit(value)`.
- **Also reported:** a narrow catch that emits again (it crashes only if the collector throws that type).
- **Limits:** any `throw` in the catch counts as a rethrow, so `catch (e: Throwable) { if (e is CancellationException) throw e }`
  is not warned about, although it still swallows the collector's other exceptions.
</details>

<details>
<summary><b><code>FLOW_EMIT_IN_UNRESOLVED_LAMBDA</code></b> — strict mode only</summary>

```kotlin
interface Scheduler { fun runLater(block: suspend () -> Unit) }

fun later(scheduler: Scheduler): Flow<Int> = flow {
    scheduler.runLater { emit(1) }
}
```

- **Why:** Safe Emit can't see where `runLater` runs the lambda. If it runs it on another coroutine or dispatcher,
  the emission fails at run time.
- **Diagnostic:** `emit() runs inside a non-inline lambda passed to 'runLater'; Safe Emit cannot prove it runs in the collector's context.`
- **Safe alternative:** use `channelFlow`, or describe the function with `contextSwitching`, `newCoroutine` or
  `sameCoroutine` (see configuration).
</details>

The fixed version of every example above compiles with no Safe Emit report in strict mode. Full reference:
[docs/rules.md](docs/rules.md).

## Installation

Safe Emit `0.1.0` is published on Maven Central (`io.github.rajumark.kazoo:safe-emit`,
`io.github.rajumark.kazoo:safe-emit-gradle-plugin`, and the plugin marker
`io.github.rajumark.kazoo.safe-emit:io.github.rajumark.kazoo.safe-emit.gradle.plugin`). It is not yet on the Gradle
Plugin Portal, so add `mavenCentral()` to `pluginManagement` in `settings.gradle.kts`:

```kotlin
// settings.gradle.kts
pluginManagement { repositories { mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { mavenCentral() } }
```

```kotlin
// build.gradle.kts
plugins {
    kotlin("jvm") version "2.5.0"
    id("io.github.rajumark.kazoo.safe-emit") version "0.1.0"
}
```

Build as usual; violations fail `compileKotlin`.

To build and test from a local checkout instead:

```bash
git clone https://github.com/rajumark/safe-emit.git
cd safe-emit
./gradlew :safe-emit-compiler-plugin:publishToMavenLocal :safe-emit-gradle-plugin:publishToMavenLocal
```

Put `mavenLocal()` ahead of `mavenCentral()` in both repository blocks above (`pluginManagement` and
`dependencyResolutionManagement`) so Gradle resolves your local build. To try it on the sample project, run
`./gradlew -p samples/consumer compileKotlin` after publishing: it fails with the two errors shown above.

### Configuration

```kotlin
kazooSafeEmit {
    mode.set("default")                                   // "lenient", "default" or "strict"
    severities.put("exception-transparency", "error")     // per rule: error, warning, off
    contextSwitching.add("io.ktor.client.statement.HttpStatement.execute")  // library functions Safe Emit
    newCoroutine.add("com.example.launchOnWorker")                            // doesn't know yet
    sameCoroutine.add("com.example.inlineLike")
    enabled.set(true)
}
```

Suppress a single finding with `@Suppress("FLOW_EMIT_CONTEXT_VIOLATION")` on the declaration or file.

`kotlinc` without Gradle:

```bash
kotlinc -Xplugin=safe-emit-0.1.0.jar \
  -P plugin:io.github.rajumark.kazoo.safe-emit:mode=strict \
  -P plugin:io.github.rajumark.kazoo.safe-emit:severity=context:warning \
  src/
```

`kotlinc` hides warnings in a build that has errors; add `-Xreport-all-warnings` to see both. More:
[docs/configuration.md](docs/configuration.md).

## IntelliJ IDEA and Android Studio

The findings are ordinary FIR diagnostics, so in K2 mode the IDE underlines the `emit` call as you type, with the
full message and the standard *Suppress* action.

1. Use K2 mode.
2. Apply the Gradle plugin and sync.
3. Allow non-bundled compiler plugins: *Help → Find Action → Registry…*, turn off
   `kotlin.k2.only.bundled.compiler.plugins.enabled`, restart the IDE.
4. The IDE's bundled Kotlin must match the plugin's Kotlin version line (2.5.x). On a mismatch the IDE logs an error
   and shows no findings; the Gradle build still reports them.

IDE highlighting is documented from the K2 plugin model; it has not yet been tested in this repository's
evaluation. See [docs/ide.md](docs/ide.md).

## Compatibility

| | Status |
|---|---|
| Kotlin 2.5.0, K2 compiler | Built and tested (all test suites, sample, corpus) |
| Other Kotlin versions | Not tested. Compiler plugin APIs change between versions; expect a release per Kotlin version line |
| K1 (old frontend) | Not supported (`supportsK2` only) |
| Kotlin/JVM with Gradle | Tested with the sample project, Gradle 8.14 |
| Kotlin Multiplatform, Android | The Gradle plugin applies to any Kotlin compilation, but neither has been tested in a real build yet. The corpus evaluation compiled Android and KMP sources directly with the compiler |
| kotlinx-coroutines | Tested with 1.11.0 |
| JDK | Plugin bytecode targets Java 17; built with JDK 21 |

## Known limitations

Safe Emit does not report (and the test suite records each as a known miss):

- a lambda run through an **interface or abstract method** (strict mode warns);
- a lambda stored in an **object field** and run later (strict mode warns);
- an emission through a **bound reference** such as `this::emit`.

Also:

- Code that doesn't fully resolve is skipped, so findings on partially compiling code are a lower bound.
- Any `throw` inside a swallowing catch counts as a rethrow, so a catch that rethrows only cancellation is not
  warned about, although it still swallows the collector's other exceptions.
- A rethrow inside a helper function is not modelled; in the real-bug evaluation this caused three false alarms.
- An emission after a `try` whose broad catch swallowed an earlier failure is not reported.
- Library functions outside `kotlinx.coroutines` need configuration.

Details: [docs/limitations.md](docs/limitations.md).

## Testing and reproducibility

```bash
./gradlew :safe-emit-tests:verifyDiagnostics                 # 65 programs: expected vs reported diagnostics
./gradlew :safe-emit-tests:verifyDiagnostics -Pstrict=true   # the same in strict mode
./gradlew :safe-emit-tests:verifySeverities                  # modes, per-rule overrides, @Suppress (10 checks)
./gradlew :runtime-repro:run                                 # run every program WITHOUT the plugin
python3 baseline/lexical_baseline.py safe-emit-tests/testData    # lint-style baseline
./gradlew :safe-emit-tests:scanCorpus -Pcorpus=/path/to/cloned/repos   # open-source scan
```

Each test program marks its expected diagnostics in the source (`// expect: RULE_ID`, `// expect-strict:`,
`// known-miss:`). `runtime-repro` compiles the same files without the plugin and runs each one four ways: plain
collection, `first()`, a collector that throws, and a slow collector. Outputs are in [`results/`](results).

## Research and evaluation

All numbers come from files in [`results/`](results) and [`mining/`](mining).

**Test suite** (`results/summary.txt`, `results/runtime-outcomes.md`). 65 programs: 25 unsafe, 26 safe, 14 hard
(written to find misses). Run without the plugin, every unsafe and hard program fails (crash, or a swallowed
collector exception) and no safe program does.

| | Found | Missed | False alarms |
|---|---|---|---|
| Safe Emit (default mode) | 36 of 39 | 3 (documented known misses) | 0 |
| Lint-style baseline (`results/baseline.txt`) | 23 of 39 | 16 | 5 |

The baseline matches `emit` written lexically inside `withContext`/`launch`/`async`/`runBlocking`/`collectLatest`
braces or inside a `try` with a `catch`.

**Ablation** (`-Pablate=summaries|lambdas|exceptions` on `verifyDiagnostics`). Turning off interprocedural
summaries leaves 29 of 39 found, turning off aliases and stored or local lambdas leaves 33, turning off the
exception checks leaves 29, and turning off all three leaves 20. No setting raises a false alarm.

**Planted violations** ([`results/mutation/`](results/mutation)). A script rewrote each of 292 statement-level
`emit` calls in 21 of the corpus projects into a context switch, an emission from `runBlocking`, or an emitting
broad `catch`. Of the 750 rewrites that are real Flow emissions, Safe Emit reports 738 (98.4%) at the planted
line and reports nothing anywhere else.

**Real bug fixes** (`results/real-bugs.md`). Nine public pull requests that fix a Flow contract violation. The
failure was reproduced at run time for each. Safe Emit reports all nine before the fix. After the fix it is
silent on five (one of which has an incomplete fix), reports real remaining violations on three, and keeps three
false-alarm warnings on one.

**Open-source corpus** (`results/corpus-final.csv`, `results/corpus-findings-final.md`). 28 projects (DuckDuckGo,
Element X, Thunderbird, Now in Android, Ktor, Apollo Kotlin, ...), 2.2M non-blank lines of main source, 925 emission
sites, compiled against `kotlinx-coroutines` only. One finding, a real violation in the KaMPKit sample
(`catch (Exception)` that emits after an emission in the `try`). Compile time: 147.9 s without and 148.1 s with the
plugin in total; the checker itself took at most 60 ms per project. Earlier runs on the same corpus found false
alarms that were then fixed (`results/corpus-scan-before-fixes.csv`), so the final run is not an unseen test set.

**Crash reports** (`mining/classification.tsv`). A GitHub search for the library's error messages gave 66 issues
and pull requests after removing duplicates; the 51 about Flow are classified in the file: 25 exception transparency, 10 emission from another coroutine, 2 context switches in
user code, 4 inside a library call, 5 environment-specific, 5 unclear or questions. These are classified reports,
not reproductions.

**Evaluation limits.** The test programs were written by the author. The corpus compile leaves code without
resolved dependencies unanalysed. The report classification was done by one person.

## Architecture

```text
safe-emit-gradle-plugin/          KotlinCompilerPluginSupportPlugin: kazooSafeEmit { } → -P plugin options
safe-emit-compiler-plugin/
  Registrar.kt                    CommandLineProcessor, CompilerPluginRegistrar, options and modes
  CheckersExtension.kt            FirAdditionalCheckersExtension → function-call checker
  FlowModel.kt                    kotlinx.coroutines model: context-switching, new-coroutine, same-coroutine calls
  Analysis.kt                     emissions, collector origins, outward walk, try/catch checks, reporting
  Summaries.kt                    per-function summaries: emits-to-parameter, lambda usage (cached)
  Diagnostics.kt                  rule ids, error/warning factory pairs, messages
safe-emit-tests/                  verifyDiagnostics, verifySeverities, scanCorpus; testData/{unsafe,safe,hard}
runtime-repro/                    runs the test programs without the plugin
baseline/                         lint-style baseline
samples/consumer/                 Gradle project using the plugin
mining/, results/                 study data and evaluation outputs
docs/                             website and documentation (GitHub Pages)
```

## Contributing

Issues and pull requests are welcome. For a new case, add a program to `safe-emit-tests/testData/` with `// expect:`
markers, run `verifyDiagnostics`, and, for an unsafe case, confirm with `runtime-repro` that it really fails at run
time. Changes to the library model in `FlowModel.kt` should come with both an unsafe and a safe program.

## License

Copyright 2027 Raju Shingadiya. Licensed under the [Apache License, Version 2.0](LICENSE).

Safe Emit is an independent project and is not affiliated with or endorsed by JetBrains.
