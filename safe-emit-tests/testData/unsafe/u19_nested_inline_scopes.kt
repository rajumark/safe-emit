package cases.unsafe.u19

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// withContext far from the emit, with inline and scope functions in between
fun case(): Flow<Int> = flow {
    withContext(Dispatchers.IO) {
        repeat(2) { i ->
            run {
                emit(i) // expect: FLOW_EMIT_CONTEXT_VIOLATION
            }
        }
    }
}
