package cases.safe.s11

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// Catching an I/O failure of the work, then emitting outside the try
suspend fun load(): Int = throw IOException("offline")

fun case(): Flow<Int> = flow {
    val value = try { load() } catch (e: IOException) { -1 }
    emit(value)
}
