package cases.safe.s06

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// coroutineScope keeps the same context
fun case(): Flow<Int> = flow {
    coroutineScope { emit(1) }
    supervisorScope { emit(2) }
}
