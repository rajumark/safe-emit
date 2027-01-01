package cases.hard.h14

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*

// Two helpers that call each other; only a() emits directly. The first, legal call to a() makes the analysis
// summarise a() -> b() -> a() while a() is still in progress; b()'s answer from that moment must not be kept.
fun case(): Flow<Int> = flow {
    a(0)
    withContext(Dispatchers.IO) {
        b(1) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}

suspend fun FlowCollector<Int>.a(n: Int) {
    if (n > 0) b(n - 1) else emit(n)
}

suspend fun FlowCollector<Int>.b(n: Int) {
    a(n)
}
