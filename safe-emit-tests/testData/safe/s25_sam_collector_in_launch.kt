package cases.safe.s25

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// A plain function converted to a FlowCollector is not a flow's collector: collecting into it from launch is fine
// (regression test for a false alarm found in an open-source app)
fun <T> CoroutineScope.deliver(source: Flow<T>, block: (T) -> Unit): Job =
    launch(Dispatchers.IO) { source.collect(block) }

fun case(): Flow<Int> = flow {
    coroutineScope { deliver(flowOf(1)) { println(it) }.join() }
    emit(1)
}
