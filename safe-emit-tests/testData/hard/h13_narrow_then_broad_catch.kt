package cases.hard.h13

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// A narrow catch that rethrows comes first, then a broad catch that emits again.
// The broad clause still catches every other downstream exception, so this is the error, not the warning.
fun case(): Flow<Int> = flow {
    try {
        emit(1) // expect: FLOW_EMIT_AFTER_CAUGHT_EMISSION
    } catch (e: IOException) {
        throw e
    } catch (e: Exception) {
        emit(-1)
    }
}
