package cases.safe.s21

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// Switching context in the downstream collect block is fine
suspend fun consume(): Int {
    var sum = 0
    flowOf(1, 2).collect { value -> withContext(Dispatchers.Default) { sum += value } }
    return sum
}

fun case(): Flow<Int> = flow { emit(consume()) }
