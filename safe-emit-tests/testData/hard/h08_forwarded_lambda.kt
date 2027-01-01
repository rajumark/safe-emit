package cases.hard.h08

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// The lambda goes through two user functions before reaching withContext
suspend fun outer(block: suspend () -> Unit) = inner(block)
suspend fun inner(block: suspend () -> Unit) = withContext(Dispatchers.IO) { block() }

fun case(): Flow<Int> = flow {
    outer {
        emit(1) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
