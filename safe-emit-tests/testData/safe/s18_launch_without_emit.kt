package cases.safe.s18

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// Background work in a child coroutine, emission in the collector's coroutine
fun case(): Flow<Int> = flow {
    coroutineScope {
        val job = launch { delay(1) }
        job.join()
        emit(1)
    }
}
