package io.github.rajumark.kazoo.safeemit

import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name

/**
 * The library knowledge Kazoo Safe Emit relies on: which calls change the coroutine context, which start a new
 * coroutine, and which run their lambda in the caller's coroutine.
 */
object FlowModel {
    val FLOW_PACKAGE = FqName("kotlinx.coroutines.flow")
    val FLOW_COLLECTOR: ClassId = ClassId(FLOW_PACKAGE, Name.identifier("FlowCollector"))
    /** Hot flows accept emissions from any context: their emit() is not guarded by SafeCollector. */
    val MUTABLE_SHARED_FLOW: ClassId = ClassId(FLOW_PACKAGE, Name.identifier("MutableSharedFlow"))
    val EMIT: Name = Name.identifier("emit")
    val EMIT_ALL: CallableId = CallableId(FLOW_PACKAGE, Name.identifier("emitAll"))
    val INVOKE: Name = Name.identifier("invoke")

    /** Changes the coroutine context of its block. */
    val CONTEXT_SWITCHING = setOf(
        "kotlinx.coroutines.withContext",
        "kotlinx.coroutines.invoke", // Dispatchers.IO { ... } is withContext(Dispatchers.IO) { ... }
    )

    /** Runs its block in a different coroutine from the caller. */
    val NEW_COROUTINE = setOf(
        "kotlinx.coroutines.launch",
        "kotlinx.coroutines.async",
        "kotlinx.coroutines.runBlocking",
        "kotlinx.coroutines.runInterruptible",
        "kotlinx.coroutines.channels.produce",
        "kotlinx.coroutines.channels.actor",
        "kotlinx.coroutines.channels.broadcast",
        "kotlinx.coroutines.future.future",
        "kotlinx.coroutines.flow.collectLatest",
        "kotlinx.coroutines.flow.mapLatest",
        "kotlinx.coroutines.flow.transformLatest",
        "kotlinx.coroutines.flow.flatMapLatest",
        "kotlinx.coroutines.flow.channelFlow",
        "kotlinx.coroutines.flow.callbackFlow",
        "kotlinx.coroutines.flow.launchIn",
    )

    /** Runs its block in the caller's coroutine, with the same dispatcher (scope coroutines and collection). */
    val SAME_COROUTINE = setOf(
        "kotlinx.coroutines.coroutineScope",
        "kotlinx.coroutines.supervisorScope",
        "kotlinx.coroutines.withTimeout",
        "kotlinx.coroutines.withTimeoutOrNull",
        "kotlinx.coroutines.flow.Flow.collect",
        "kotlinx.coroutines.flow.collect",
        "kotlinx.coroutines.flow.collectIndexed",
        "kotlinx.coroutines.flow.FlowCollector.emit",
        "kotlinx.coroutines.selects.select",
        "kotlinx.coroutines.sync.withLock",
        "kotlinx.coroutines.sync.withPermit",
        "kotlinx.coroutines.yield",
    )

    /**
     * Functions that catch exceptions thrown by their block, including those that come from the collector through
     * emit(): runCatching catches everything; withTimeoutOrNull catches its own timeout even when it fires while
     * the collector is running, and the flow then keeps going.
     */
    val CATCHING_INLINE = setOf(
        "kotlin.runCatching",
        "kotlinx.coroutines.withTimeoutOrNull",
    )

    /**
     * Arguments of withContext that provably leave the context unchanged. Only EmptyCoroutineContext qualifies:
     * withContext(currentCoroutineContext()) / withContext(coroutineContext) look harmless but take the
     * undispatched path, which adds an internal context element, and SafeCollector rejects the emission.
     */
    val CURRENT_CONTEXT_EXPRESSIONS = setOf(
        "kotlin.coroutines.EmptyCoroutineContext",
    )

    /** Catch types that also catch what a downstream collector (or cancellation / take()) throws. */
    val BROAD_CATCH_TYPES = setOf(
        "kotlin.Throwable", "java.lang.Throwable",
        "kotlin.Exception", "java.lang.Exception",
        "kotlin.RuntimeException", "java.lang.RuntimeException",
        "kotlin.IllegalStateException", "java.lang.IllegalStateException",
        "kotlinx.coroutines.CancellationException",
        "kotlin.coroutines.cancellation.CancellationException",
        "java.util.concurrent.CancellationException",
    )
}
