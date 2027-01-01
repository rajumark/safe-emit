package cases.safe.s16

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// try/finally without catch keeps exceptions transparent
fun case(): Flow<Int> = flow {
    try { emit(1) } finally { println("cleanup") }
}
