package cases.unsafe.u13

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// A user function runs its lambda inside withContext; found through the function summary
suspend fun <T> onIo(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

fun case(): Flow<Int> = flow {
    onIo {
        emit(1) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
