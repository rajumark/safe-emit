package cases.hard.h02

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// Dispatchers.IO { } is shorthand for withContext(Dispatchers.IO) { }
fun case(): Flow<Int> = flow {
    Dispatchers.IO {
        emit(1) // expect: FLOW_EMIT_CONTEXT_VIOLATION
    }
}
