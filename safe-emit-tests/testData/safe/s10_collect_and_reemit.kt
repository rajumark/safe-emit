package cases.safe.s10

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// Collecting an upstream flow and re-emitting is the normal operator pattern
fun case(): Flow<Int> = flow {
    flowOf(1, 2).collect { value -> emit(value + 1) }
}
