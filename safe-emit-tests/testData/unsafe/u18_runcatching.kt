package cases.unsafe.u18

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// runCatching around emit is the same swallow in disguise
fun case(): Flow<Int> = flow {
    runCatching { emit(1) } // expect: FLOW_EXCEPTION_TRANSPARENCY
    emit(2)
}
