package cases.safe.s26

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*

// emit() inside transformLatest { } goes to transformLatest's own collector, which is legal,
// even when the whole thing sits inside an outer flow { } whose collector is also in scope.
@OptIn(ExperimentalCoroutinesApi::class)
fun case(): Flow<String> = flow {
    val source = flowOf("a" to 1, "b" to 2)
    var last = ""
    emitAll(
        source.transformLatest { (name, count) ->
            last = name
            emit(name)
            if (count > 1) {
                delay(10)
                emit("$name again")
            }
        },
    )
}
