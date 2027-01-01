package cases.unsafe.u08

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// Two levels of helpers between the withContext and the emit
suspend fun FlowCollector<String>.level2(s: String) = emit(s)
suspend fun FlowCollector<String>.level1(s: String) = level2(s.uppercase())

fun case(): Flow<String> = flow {
    withContext(Dispatchers.Default) {
        level1("x") // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
