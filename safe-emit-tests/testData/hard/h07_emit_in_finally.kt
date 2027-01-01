package cases.hard.h07

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// An emission in finally runs after a failed (or aborted) emit in the try block
fun case(): Flow<Int> = flow {
    try {
        emit(1)
    } finally {
        emit(0) // expect: FLOW_EMIT_AFTER_CAUGHT_EMISSION
    }
}
