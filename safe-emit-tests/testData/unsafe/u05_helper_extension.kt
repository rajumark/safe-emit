package cases.unsafe.u05

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// The violation is inside a helper extension on FlowCollector
suspend fun FlowCollector<Int>.loadAndEmit() {
    withContext(Dispatchers.IO) {
        emit(42) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}

fun case(): Flow<Int> = flow { loadAndEmit() }
