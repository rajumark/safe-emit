package cases.hard.h10

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// The lambda goes through an interface; its only implementation switches context.
// flow-safe sees no body behind the interface call: a known miss (strict mode warns).
interface Runner { suspend fun run(block: suspend () -> Unit) }

class IoRunner : Runner {
    override suspend fun run(block: suspend () -> Unit) = withContext(Dispatchers.IO) { block() }
}

fun case(): Flow<Int> = flow {
    val runner: Runner = IoRunner()
    runner.run {
        emit(1) // known-miss: FLOW_EMIT_CONTEXT_VIOLATION // expect-strict: FLOW_EMIT_IN_UNRESOLVED_LAMBDA
    }
}
