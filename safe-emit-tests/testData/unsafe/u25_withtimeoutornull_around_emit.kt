package cases.unsafe.u25

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// withTimeoutOrNull around emit: a timeout that fires while the collector works is swallowed, and the flow
// then emits again (the pattern behind a real crash in an Android TV app)
fun case(): Flow<Int> = flow {
    withTimeoutOrNull(50) {
        flowOf(1, 2, 3).collect { value ->
            emit(value) // expect: FLOW_EXCEPTION_TRANSPARENCY
        }
    }
    emit(-1)
}
