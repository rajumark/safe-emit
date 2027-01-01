package cases.unsafe.u17

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// Swallowing every Throwable around emit hides downstream failures and take()/first() aborts
fun case(): Flow<Int> = flow {
    for (i in 1..3) {
        try {
            emit(i) // expect: FLOW_EXCEPTION_TRANSPARENCY
        } catch (e: Throwable) {
            println("ignored: " + e)
        }
    }
}
