package cases.unsafe.u06

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// The helper is innocent on its own; calling it inside withContext is the bug
suspend fun FlowCollector<Int>.emitOne() {
    emit(1)
}

fun case(): Flow<Int> = flow {
    withContext(Dispatchers.IO) {
        emitOne() // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
