package cases.unsafe.u11

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() from async
fun case(): Flow<Int> = flow {
    coroutineScope {
        async { emit(1) }.await() // expect: FLOW_EMIT_FROM_OTHER_COROUTINE
    }
}
