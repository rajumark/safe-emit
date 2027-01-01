---
title: Rules
---
# Rules

Each rule has an id (used by `@Suppress` and the severity settings) and a short name.

| Id | Short name | Default |
|---|---|---|
| `FLOW_EMIT_CONTEXT_VIOLATION` | `context` | error |
| `FLOW_EMIT_FROM_OTHER_COROUTINE` | `other-coroutine` | error |
| `FLOW_EMIT_AFTER_CAUGHT_EMISSION` | `emit-after-catch` | error |
| `FLOW_EXCEPTION_TRANSPARENCY` | `exception-transparency` | warning |
| `FLOW_EMIT_IN_UNRESOLVED_LAMBDA` | `unresolved-lambda` | off (warning in strict mode) |

## FLOW_EMIT_CONTEXT_VIOLATION

`emit()` (or something that emits) runs inside a block that changes the coroutine context:
`withContext(...)`, `Dispatchers.IO { }`, or a function that runs your lambda inside one of them.

```kotlin
// Unsafe
fun load(): Flow<Data> = flow {
    withContext(Dispatchers.IO) { emit(fetch()) }
}

// Safe: switch context for the work, emit outside
fun load(): Flow<Data> = flow {
    val data = withContext(Dispatchers.IO) { fetch() }
    emit(data)
}

// Safe: change the upstream context with flowOn
fun load(): Flow<Data> = flow { emit(fetch()) }.flowOn(Dispatchers.IO)
```

Run-time error: `IllegalStateException: Flow invariant is violated: Flow was collected in [...], but emission happened in [...]`.

Also caught:

```kotlin
suspend fun FlowCollector<Int>.loadAndEmit() = withContext(Dispatchers.IO) { emit(1) }   // inside a helper
flow { withContext(Dispatchers.IO) { emitOne() } }       // a helper that emits, called inside withContext
flow { withContext(Dispatchers.IO) { forward(this@flow) } } // the collector passed as a parameter
flow { onIo { emit(1) } }   // suspend fun <T> onIo(block: suspend () -> T) = withContext(IO) { block() }
flow { val out = this; withContext(Dispatchers.IO) { out.emit(1) } }   // an alias
flow { suspend fun push(v: Int) = emit(v); withContext(Dispatchers.IO) { push(1) } } // a local function
```

One surprise: `withContext(currentCoroutineContext()) { emit(x) }` looks like a no-op but still fails at run time
(it takes an internal path that adds a context element). Only `withContext(EmptyCoroutineContext)` is allowed.

## FLOW_EMIT_FROM_OTHER_COROUTINE

`emit()` runs in a coroutine started inside the flow: `launch`, `async`, `runBlocking`, `collectLatest`,
`mapLatest`, `transformLatest`, `channelFlow`, `callbackFlow`, `produce`.

```kotlin
// Unsafe: collectLatest runs its block in a new coroutine
fun results(): Flow<Int> = flow {
    upstream.collectLatest { emit(it * 10) }
}

// Safe
fun results(): Flow<Int> = upstream.transformLatest { emit(it * 10) }

// Safe: concurrent producers belong in channelFlow
fun results(): Flow<Int> = channelFlow {
    launch { send(1) }
    launch { send(2) }
}
```

Run-time error: `IllegalStateException: Flow invariant is violated: Emission from another coroutine is detected.`

## FLOW_EMIT_AFTER_CAUGHT_EMISSION

A `catch (Exception)` (or `Throwable`, `CancellationException`, ...) or a `finally` emits again after an `emit()`
in the `try`. When the collector throws, is cancelled, or stops early with `first()` / `take()`, the second emission fails.
This holds even when a narrower `catch` (for example `catch (e: IOException) { throw e }`) comes first: every other
exception still reaches the broad clause. When a `try` has several catch clauses, the plugin reports the most serious one once.

```kotlin
// Unsafe
fun load(): Flow<Result> = flow {
    try {
        emit(Result.Success(fetch()))
    } catch (e: Exception) {
        emit(Result.Error(e))
    }
}

// Safe: catch only the work, emit outside the try
fun load(): Flow<Result> = flow {
    val result = try { Result.Success(fetch()) } catch (e: IOException) { Result.Error(e) }
    emit(result)
}

// Safe: the catch operator
fun load(): Flow<Result> = flow<Result> { emit(Result.Success(fetch())) }
    .catch { emit(Result.Error(it)) }
```

Run-time error: `IllegalStateException: Flow exception transparency is violated: Previous 'emit' call has thrown exception ...`.

## FLOW_EXCEPTION_TRANSPARENCY

`emit()` sits in a `try` whose broad `catch` neither emits nor rethrows, inside `runCatching { }` or
`withTimeoutOrNull { }`, or in a `try` whose narrow `catch (SomeException)` emits again. The first two swallow the collector's exceptions, cancellation,
and `first()` / `take()` aborts: nothing crashes, but failures vanish, and in a loop every later emission fails silently.

```kotlin
// Warning: a downstream failure is swallowed and the loop goes on
flow {
    while (true) {
        try { emit(read()) } catch (e: Throwable) { log(e) }
    }
}

// Fine: rethrow, or catch only what the work throws
flow {
    while (true) {
        val value = try { read() } catch (e: IOException) { continue }
        emit(value)
    }
}
```

`withTimeoutOrNull` is in this list because it catches its own timeout even when the timeout fires while the
collector is working. The flow then carries on and emits again, which fails:

```kotlin
// Warning, and a crash with a slow collector
flow {
    withTimeoutOrNull(30_000) { upstream.collect { emit(it) } }
    emit(Done)
}

// Fine: time out the work, not the collector
channelFlow {
    withTimeoutOrNull(30_000) { upstream.collect { send(it) } }
    send(Done)
}
```

## FLOW_EMIT_IN_UNRESOLVED_LAMBDA (strict mode)

`emit()` runs in a non-inline lambda passed to a library function whose behaviour Safe Emit doesn't know, so
it can't prove the context is kept. Off by default; a warning in strict mode. You can teach the plugin what such
functions do (see [Configuration](configuration.md#teach-it-about-your-libraries)).

## Never flagged

- `channelFlow { withContext(Dispatchers.IO) { send(x) } }` and `callbackFlow`: they're built for this.
- `MutableSharedFlow.emit` / `MutableStateFlow.emit` from any context: hot flows accept that.
- Inline lambdas (`forEach`, `let`, `run`, `Mutex.withLock`), `coroutineScope`, `supervisorScope`, `withTimeout`.
- `upstream.collect { emit(it) }` inside `flow { }`: the normal operator pattern.
- Emissions of an inner `flow { }` that is collected inside `withContext`.
