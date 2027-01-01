package cases.hard.h09

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// A local suspend function captures the collector; it's called under withContext
fun case(): Flow<Int> = flow {
    suspend fun push(value: Int) = emit(value)
    withContext(Dispatchers.IO) {
        push(1) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
