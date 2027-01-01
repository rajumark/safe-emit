package cases.unsafe.u09

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// An inline lambda (forEach) does not hide the outer withContext
fun case(): Flow<Int> = flow {
    withContext(Dispatchers.IO) {
        listOf(1, 2, 3).forEach { emit(it) } // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
