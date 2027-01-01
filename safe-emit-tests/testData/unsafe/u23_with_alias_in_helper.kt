package cases.unsafe.u23

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// with(target) rebinds the implicit receiver to the same collector
suspend fun emitVia(target: FlowCollector<Int>) = with(target) {
    withContext(Dispatchers.IO) {
        emit(1) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}

fun case(): Flow<Int> = flow { emitVia(this) }
