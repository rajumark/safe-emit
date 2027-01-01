package cases.safe.s13

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// A FlowCollector helper that never emits can be called from anywhere
suspend fun FlowCollector<Int>.log(message: String) { println(message) }

fun case(): Flow<Int> = flow {
    withContext(Dispatchers.IO) { log("loading") }
    emit(1)
}
