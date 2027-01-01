package cases.hard.h05

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// The collector lives in a class property
class Forwarder(private val downstream: FlowCollector<Int>) {
    suspend fun forward(value: Int) = withContext(Dispatchers.Default) {
        downstream.emit(value) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}

fun case(): Flow<Int> = flow { Forwarder(this).forward(1) }
