package cases.hard.h11

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// The emitting lambda is stored in an object and run later on another dispatcher: a known miss
class Task(val body: suspend () -> Unit)

fun case(): Flow<Int> = flow {
    val task = Task {
        emit(1) // known-miss: FLOW_EMIT_CONTEXT_VIOLATION // expect-strict: FLOW_EMIT_IN_UNRESOLVED_LAMBDA
    }
    withContext(Dispatchers.IO) { task.body() }
}
