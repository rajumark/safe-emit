package cases.unsafe.u22

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// Looks like a no-op, but withContext(currentCoroutineContext()) still trips SafeCollector at run time
fun case(): Flow<Int> = flow {
    withContext(currentCoroutineContext()) { emit(1) } // expect: FLOW_EMIT_CONTEXT_VIOLATION
}
