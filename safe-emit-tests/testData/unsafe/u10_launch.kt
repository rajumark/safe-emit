package cases.unsafe.u10

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() from a child coroutine started with launch
fun case(): Flow<Int> = flow {
    coroutineScope {
        launch {
            emit(1) // expect: FLOW_EMIT_FROM_OTHER_COROUTINE
        }
    }
}
