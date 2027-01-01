package cases.hard.h03

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// Passing the outer collector to collect() inside withContext (a hand-written emitAll)
fun case(): Flow<Int> = flow {
    withContext(Dispatchers.IO) {
        flowOf(1, 2).collect(this@flow) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
