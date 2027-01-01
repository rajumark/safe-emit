package cases.unsafe.u21

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// A user inline function hands its crossinline lambda to launch
inline fun CoroutineScope.inBackground(crossinline block: suspend () -> Unit) {
    launch { block() }
}

fun case(): Flow<Int> = flow {
    coroutineScope {
        inBackground {
            emit(1) // expect: FLOW_EMIT_FROM_OTHER_COROUTINE
        }
    }
}
