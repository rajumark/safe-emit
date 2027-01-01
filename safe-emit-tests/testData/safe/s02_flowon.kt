package cases.safe.s02

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// flowOn changes the upstream context legally
fun case(): Flow<Int> = flow { emit(1) }.flowOn(Dispatchers.IO)
