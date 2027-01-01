package cases.hard.h06

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// Re-emitting from a narrow catch breaks transparency when downstream throws that type (a warning: it needs that exception type)
fun case(): Flow<Int> = flow {
    try {
        emit(1) // expect: FLOW_EXCEPTION_TRANSPARENCY
    } catch (e: IllegalArgumentException) {
        emit(-1)
    }
}
