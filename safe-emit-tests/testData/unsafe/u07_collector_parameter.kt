package cases.unsafe.u07

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// The collector is passed as an ordinary parameter
suspend fun forward(target: FlowCollector<Int>, value: Int) {
    target.emit(value)
}

fun case(): Flow<Int> = flow {
    withContext(Dispatchers.IO) {
        forward(this@flow, 7) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
