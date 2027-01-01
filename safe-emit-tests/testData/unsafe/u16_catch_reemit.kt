package cases.unsafe.u16

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// A catch clause that emits again: crashes when a downstream collector throws
fun case(): Flow<Int> = flow {
    try {
        emit(1) // expect: FLOW_EMIT_AFTER_CAUGHT_EMISSION
    } catch (e: Exception) {
        emit(-1)
    }
}
