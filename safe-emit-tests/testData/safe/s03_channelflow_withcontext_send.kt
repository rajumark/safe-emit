package cases.safe.s03

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import java.io.IOException

// channelFlow may switch context and send from anywhere
fun case(): Flow<Int> = channelFlow {
    withContext(Dispatchers.IO) { send(1) }
    launch { send(2) }
}
