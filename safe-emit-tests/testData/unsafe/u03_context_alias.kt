package cases.unsafe.u03

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// The context is built and stored in a variable before being passed to withContext
val background = Dispatchers.IO + CoroutineName("loader")

fun case(): Flow<Int> = flow {
    val ctx = background
    withContext(ctx) {
        emit(1) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
