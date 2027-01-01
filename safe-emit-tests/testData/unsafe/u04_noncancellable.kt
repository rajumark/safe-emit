package cases.unsafe.u04

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// NonCancellable replaces the Job element: still a context change
fun case(): Flow<Int> = flow {
    withContext(NonCancellable) {
        emit(1) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
