package cases.unsafe.u14

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// Same rule inside the transform operator's FlowCollector
fun case(): Flow<Int> = flowOf(1, 2).transform { value ->
    withContext(Dispatchers.IO) {
        emit(value) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
