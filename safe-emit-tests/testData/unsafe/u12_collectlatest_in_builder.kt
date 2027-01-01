package cases.unsafe.u12

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// collectLatest runs its block in a new coroutine: use transformLatest instead
fun case(): Flow<Int> = flow {
    flowOf(1, 2, 3).collectLatest { value ->
        emit(value * 10) // expect: FLOW_EMIT_FROM_OTHER_COROUTINE
    }
}
