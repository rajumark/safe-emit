package cases.safe.s23

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// emit() directly inside withContext(Dispatchers.IO)
// Emitting to the outer collector from a crossinline operator lambda: legal at run time, but flow-safe
// cannot prove it from the signature, so strict mode asks for a second look.
fun case(): Flow<Int> = flow {
    flowOf(1, 2).map { value ->
        emit(value) // expect-strict: FLOW_EMIT_IN_UNRESOLVED_LAMBDA
        value
    }.collect()
}
