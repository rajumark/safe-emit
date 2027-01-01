package cases.safe.s14

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// transformLatest gives the block its own collector
fun case(): Flow<Int> = flowOf(1, 2).transformLatest { value -> emit(value) }
