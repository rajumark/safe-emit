package cases.safe.s01

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// The documented pattern: switch context for the work, emit outside
suspend fun fetch(): Int = 5

fun case(): Flow<Int> = flow {
    val data = withContext(Dispatchers.IO) { fetch() }
    emit(data)
}
