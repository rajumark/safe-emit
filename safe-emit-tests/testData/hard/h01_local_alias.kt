package cases.hard.h01

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// The collector is copied into a local val before the context switch
fun case(): Flow<Int> = flow {
    val out = this
    withContext(Dispatchers.IO) {
        out.emit(1) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
