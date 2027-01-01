package cases.safe.s19

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// Build the list on another dispatcher, emit everything afterwards
fun case(): Flow<Int> = flow {
    val list = withContext(Dispatchers.Default) { (1..3).toList() }
    emitAll(list.asFlow())
}
