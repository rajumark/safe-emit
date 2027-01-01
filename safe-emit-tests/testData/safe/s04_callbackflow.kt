package cases.safe.s04

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// callbackFlow with trySend from a callback
fun case(): Flow<Int> = callbackFlow {
    val callback = { v: Int -> trySend(v) }
    callback(1)
    close()
    awaitClose { }
}
