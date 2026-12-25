package com.hereliesaz.stencilartist.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Loads each key once, in [scope] rather than in whoever asked. A generation that is cancelled while it
 * waits stops waiting at once but abandons nothing: the next one joins the same load instead of starting
 * a second download and leaking the first one's native session. A load that fails is tried again next time.
 */
internal class SharedLoads<K, V>(private val scope: CoroutineScope) {
    private val lock = Mutex()
    private val loads = HashMap<K, Deferred<V>>()

    suspend fun get(key: K, load: suspend () -> V): V {
        val pending = lock.withLock {
            loads[key]?.takeUnless { it.isCancelled } ?: scope.async { load() }.also { loads[key] = it }
        }
        return pending.await()
    }
}
