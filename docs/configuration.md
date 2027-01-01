---
title: Configuration
---
# Configuration

```kotlin
kazooSafeEmit {
    mode.set("default")                                  // "lenient", "default" or "strict"
    severities.put("exception-transparency", "error")    // per rule: "error", "warning" or "off"
    contextSwitching.add("io.ktor.client.statement.HttpStatement.execute")
    enabled.set(true)
}
```

## Modes

| Rule | lenient | default | strict |
|---|---|---|---|
| `context` | warning | error | error |
| `other-coroutine` | warning | error | error |
| `emit-after-catch` | warning | error | error |
| `exception-transparency` | warning | warning | error |
| `unresolved-lambda` | off | off | warning |

Use **lenient** to add the plugin to a large codebase without breaking the build, **default** for everyday use, and
**strict** for libraries and new code.

## Per-rule severity

`severities.put(rule, level)` overrides the mode for one rule. The rule can be the short name (`context`) or the id
(`FLOW_EMIT_CONTEXT_VIOLATION`). The level is `error`, `warning` or `off`.

```kotlin
kazooSafeEmit {
    mode.set("strict")
    severities.put("unresolved-lambda", "error")   // fail on anything it can't prove
    severities.put("exception-transparency", "warning")
}
```

## Suppressing one finding

```kotlin
@Suppress("FLOW_EMIT_CONTEXT_VIOLATION")
fun legacy(): Flow<Int> = flow { ... }
```

`@file:Suppress(...)` works too. The IDE offers this as a quick fix.

## Teach it about your libraries

Safe Emit knows the kotlinx.coroutines functions. If a library runs your lambda somewhere else, list it:

```kotlin
kazooSafeEmit {
    // Ktor 3.4+ runs HttpStatement.execute { } on the engine dispatcher
    contextSwitching.add("io.ktor.client.statement.HttpStatement.execute")
    // A function that starts a coroutine for its lambda
    newCoroutine.add("com.example.util.fireAndForget")
    // A function that runs its lambda in place (silences unresolved-lambda for it)
    sameCoroutine.add("com.example.util.measured")
}
```

Functions in your own code don't need this: the plugin reads their bodies.

## Command-line options

| Option | Values |
|---|---|
| `mode` | `lenient`, `default`, `strict` |
| `severity` | `RULE:LEVEL`, repeatable |
| `contextSwitching`, `newCoroutine`, `sameCoroutine` | fully qualified function name, repeatable |
| `enabled` | `true`, `false` |
| `strict` | `true` is the same as `mode=strict` (kept for compatibility) |

Pass them as `-P plugin:io.github.rajumark.kazoo.safe-emit:<option>=<value>`.

## Seeing warnings next to errors

`kotlinc` stops printing warnings once a file has errors. To see every finding in one build, add
`-Xreport-all-warnings`:

```kotlin
kotlin {
    compilerOptions { freeCompilerArgs.add("-Xreport-all-warnings") }
}
```

Strict mode turns `exception-transparency` into an error too, so strict builds fail on code that only swallows a
collector's exception.
