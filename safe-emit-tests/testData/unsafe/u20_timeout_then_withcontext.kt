package cases.unsafe.u20

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// withTimeout is fine on its own; the withContext inside it is not
fun case(): Flow<Int> = flow {
    withTimeout(5_000) {
        withContext(Dispatchers.Default) {
            emit(1) // expect: FLOW_EMIT_CONTEXT_VIOLATION
        }
    }
}
