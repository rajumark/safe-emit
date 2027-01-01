package demo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

data class User(val id: Int, val name: String)

class UserRepository {
    private suspend fun queryDatabase(): List<User> = listOf(User(1, "Raju"))

    // A typical Android-style bug: switching to IO inside the flow builder.
    fun usersBuggy(): Flow<User> = flow {
        withContext(Dispatchers.IO) {
            queryDatabase().forEach { emit(it) }
        }
    }

    // The bug hidden behind a helper.
    fun usersViaHelper(): Flow<User> = flow { emitFromDisk() }

    private suspend fun FlowCollector<User>.emitFromDisk() = withContext(Dispatchers.IO) {
        emit(User(2, "cached"))
    }

    // The correct version.
    fun users(): Flow<User> = flow {
        queryDatabase().forEach { emit(it) }
    }.flowOn(Dispatchers.IO)
}
