package cases.safe.s24

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// MutableSharedFlow / MutableStateFlow are FlowCollectors, but hot flows accept emissions from any context
val events = MutableSharedFlow<Int>(replay = 1)
val state = MutableStateFlow(0)

fun case(): Flow<Int> = flow {
    withContext(Dispatchers.IO) {
        events.emit(1)
        state.emit(2)
    }
    emit(state.value)
}
