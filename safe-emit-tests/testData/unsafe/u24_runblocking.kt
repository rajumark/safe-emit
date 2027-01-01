package cases.unsafe.u24

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// runBlocking inside a flow starts a new coroutine (and blocks the thread)
fun case(): Flow<Int> = flow {
    runBlocking {
        emit(1) // expect: FLOW_EMIT_FROM_OTHER_COROUTINE
    }
}
