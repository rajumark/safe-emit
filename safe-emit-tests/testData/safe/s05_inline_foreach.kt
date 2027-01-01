package cases.safe.s05

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// Inline lambdas run in the collector's coroutine
fun case(): Flow<Int> = flow {
    listOf(1, 2, 3).forEach { emit(it) }
    (1..2).map { it * 2 }.forEach { emit(it) }
}
