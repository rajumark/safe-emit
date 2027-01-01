package cases.hard.h12

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// A bound reference to emit, invoked under withContext: a known miss
fun case(): Flow<Int> = flow {
    val send: suspend (Int) -> Unit = this::emit
    withContext(Dispatchers.IO) {
        send(1) // known-miss: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
