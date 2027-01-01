package cases.hard.h04

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// The emission is hidden in a lambda stored in a local val and invoked under withContext
fun case(): Flow<Int> = flow {
    val push: suspend (Int) -> Unit = { value ->
        emit(value) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
    withContext(Dispatchers.IO) { push(1) }
}
