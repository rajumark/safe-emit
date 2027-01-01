package cases.unsafe.u02

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emitAll() inside withContext(Dispatchers.Default)
fun case(): Flow<Int> = flow {
    withContext(Dispatchers.Default) {
        emitAll(flowOf(1, 2)) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
