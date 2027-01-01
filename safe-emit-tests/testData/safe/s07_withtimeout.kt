package cases.safe.s07

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// withTimeout keeps the same context
fun case(): Flow<Int> = flow {
    withTimeout(5_000) { emit(1) }
    withTimeoutOrNull(5_000) { emit(2) }
}
