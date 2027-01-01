---
title: Overview
---
# Safe Emit

Safe Emit is a Kotlin K2 compiler plugin. It finds Kotlin Flow code that compiles fine but crashes at run time,
and reports it while you build, or as you type in the IDE.

```kotlin
fun users(): Flow<User> = flow {
    withContext(Dispatchers.IO) {
        emit(loadUser())   // error: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
```

Without the plugin this compiles and then throws at run time:

```text
java.lang.IllegalStateException: Flow invariant is violated:
    Flow was collected in [...], but emission happened in [DispatchedCoroutine{Active}, Dispatchers.IO].
    Please refer to 'flow' documentation or use 'flowOn' instead
```

## What it checks

Kotlin Flow has two rules that the compiler doesn't enforce:

1. **Context preservation:** a flow emits in the coroutine context it is collected in.
2. **Exception transparency:** a flow doesn't catch what its collector throws and keep emitting.

Breaking either rule throws `IllegalStateException` at run time, often only on a rare path (a failed request, a
cancelled screen, a `first()` call). Safe Emit checks both at compile time, including the cases a plain lint
rule misses: helpers that emit, collectors passed as parameters, lambdas that other functions run on another
dispatcher, local functions, and aliases.

## Pages

- [Getting started](getting-started.md): add the Gradle plugin
- [Rules](rules.md): every diagnostic, with the unsafe code, the fix and the run-time error
- [Configuration](configuration.md): lenient / default / strict modes, per-rule severity, `@Suppress`, teaching it about your libraries
- [IDE highlighting](ide.md): see the diagnostics as you type in IntelliJ IDEA and Android Studio (K2 mode)
- [How it works](how-it-works.md): the analysis in the K2 frontend (FIR)
- [Known limits](limitations.md): what it can miss, and why

## Status

Version 0.1.0, built for Kotlin 2.5.0 and kotlinx-coroutines 1.11.0. Part of the Kazoo family of Kotlin safety plugins.
