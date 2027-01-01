package cases.safe.s08

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException
import kotlin.coroutines.EmptyCoroutineContext

// withContext(EmptyCoroutineContext) returns the very same context: the emission is legal
fun case(): Flow<Int> = flow {
    withContext(EmptyCoroutineContext) { emit(1) }
}
