---
title: How it works
---
# How it works

Safe Emit registers a `FirAdditionalCheckersExtension` with a function-call checker. It runs in the K2
frontend after resolution, so every call, receiver and lambda already has its resolved symbol and type.

## 1. Find emissions

A call is an emission when it is:

- `FlowCollector.emit` on a collector (excluding `MutableSharedFlow` / `MutableStateFlow`), or `emitAll`;
- a suspend function that is handed a collector (as receiver or argument) and emits to it, directly or through more
  helpers. Source functions are analysed and the result is cached; library functions are assumed to emit;
- a call to a local suspend function that emits to a collector from the enclosing scope.

For each emission it records where the collector comes from: the receiver of a lambda or function, a parameter, or
a variable.

## 2. Walk outward to the collector's owner

From the emission, the checker walks the enclosing elements up to the declaration that owns the collector. Every
lambda on the way is classified by the call it is passed to:

| Effect | Examples |
|---|---|
| same coroutine | inline lambdas, `coroutineScope`, `withTimeout`, `Flow.collect`, `withContext(EmptyCoroutineContext)` |
| context switch | `withContext(ctx)`, `Dispatchers.IO { }` |
| new coroutine | `launch`, `async`, `runBlocking`, `collectLatest`, `channelFlow` |
| unknown | a non-inline lambda passed to an unknown library function |

For a non-inline lambda passed to a function with source code, a second summary answers "in what context does this
function run its lambda parameter?". It follows the lambda through further calls, so a wrapper of a wrapper of
`withContext` is still found. A lambda stored in a local `val` is checked at each place it is invoked.

Receiver aliasing (`with(collector) { }`, `collector.run { }`, `runCatching { }` on an implicit receiver) continues
the walk with the same collector.

## 3. Check try / catch / finally on the way

When the walk passes through the `try` block of a `try`:

- a `catch` that emits to the same collector, or a `finally` after a `try` that emits, is an emission after a possible
  failure;
- a broad `catch` (`Throwable`, `Exception`, `RuntimeException`, `IllegalStateException`, `CancellationException`)
  that doesn't rethrow swallows downstream failures.

`runCatching { emit(x) }` counts as the second case.

## Cost

The checker only does work at emission sites and caches summaries per compilation. On 28 open-source projects
(about 2.2 million lines) the checker's own time was a few milliseconds to about 70 ms per project, well inside the
run-to-run noise of a full compile.
