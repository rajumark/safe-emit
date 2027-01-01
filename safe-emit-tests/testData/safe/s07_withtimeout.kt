package cases.safe.s07

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// withTimeout keeps the same context (withTimeoutOrNull around emit is checked separately, see u25)
fun case(): Flow<Int> = flow {
    withTimeout(5_000) { emit(1) }
    withTimeout(5_000) { emit(2) }
}
