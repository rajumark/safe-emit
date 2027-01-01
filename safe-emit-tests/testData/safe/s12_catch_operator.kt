package cases.safe.s12

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// The catch operator is the exception-transparent way to recover
fun case(): Flow<Int> = flow<Int> { throw IOException("boom") }
    .catch { emit(-1) }
