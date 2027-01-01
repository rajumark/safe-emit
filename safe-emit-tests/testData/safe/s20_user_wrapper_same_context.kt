package cases.safe.s20

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// A user function that runs its lambda in place: proven safe by its summary
suspend fun measured(block: suspend () -> Unit) {
    val start = System.nanoTime()
    block()
    println("took " + (System.nanoTime() - start))
}

fun case(): Flow<Int> = flow {
    measured { emit(1) }
}
