---
title: Limitations
---
# Known limits

Safe Emit aims to report real crashes without false alarms. These are the cases it can't see, or chooses not
to guess about.

## Bugs it can miss (false negatives)

- **Virtual calls:** a lambda passed to an interface or abstract method whose implementation switches context.
  There's no body to read at the call site. Strict mode warns (`unresolved-lambda`).
- **Lambdas stored in objects or fields:** `Task { emit(1) }` run later with `withContext(IO) { task.body() }`.
  Strict mode warns.
- **Function references:** `val send = this::emit` invoked inside `withContext`.
- **Library functions that switch context** without being listed. Add them with `contextSwitching`
  ([Configuration](configuration.md#teach-it-about-your-libraries)). Ktor 3.4+ `HttpStatement.execute { }` is the
  best-known example.
- **Catching helpers in other modules:** a function that wraps your lambda in `try/catch`, like a
  `runCatchingCancellable { emit(x) }` helper. Only `runCatching` is known today.
- **Environment causes:** tracing agents and frameworks that add their own context elements (reported for Datadog,
  OpenTelemetry, Micronaut tracing and Ktor's development mode). These aren't in the source code at all.

The `hard/` folder of the test suite has one case for each known miss, marked `known-miss`, plus the cases it was
built to catch.

## Choices that can look like false alarms

- A **narrow** `catch (SomeException)` that emits again is a warning, not an error: it only crashes if the collector
  throws that type.
- A `FlowCollector` **parameter** is treated as a flow's collector. If you pass a plain collector object that isn't a
  flow's, emitting into it inside `withContext` is legal. Suppress the finding or restructure.
- When the compiler can't resolve the code around an emission, the plugin stays silent rather than guess.
