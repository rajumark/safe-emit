package cases.safe.s22

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// with(this) and apply on the collector keep the same coroutine
fun case(): Flow<Int> = flow {
    with(this) { emit(1) }
    apply { emit(2) }
}
