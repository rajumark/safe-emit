package cases.safe.s15

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// Mutex.withLock is inline and keeps the context
val mutex = Mutex()

fun case(): Flow<Int> = flow {
    mutex.withLock { emit(1) }
}
