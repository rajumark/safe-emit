package cases.safe.s09

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// The emit belongs to an inner flow that is collected inside withContext
fun case(): Flow<Int> = flow {
    val items = withContext(Dispatchers.IO) { flow { emit(1); emit(2) }.toList() }
    items.forEach { emit(it) }
}
