package cases.unsafe.u15

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// Same rule inside onStart
fun case(): Flow<Int> = flowOf(1).onStart {
    withContext(Dispatchers.Default) {
        emit(0) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
