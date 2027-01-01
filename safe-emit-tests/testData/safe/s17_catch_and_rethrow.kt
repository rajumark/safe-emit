package cases.safe.s17

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// Catching and rethrowing keeps exceptions transparent
fun case(): Flow<Int> = flow {
    try {
        emit(1)
    } catch (e: Throwable) {
        println("failed: " + e)
        throw e
    }
}
