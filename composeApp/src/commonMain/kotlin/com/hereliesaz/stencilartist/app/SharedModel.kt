package com.hereliesaz.stencilartist.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One model, loaded at most once at a time by a job no caller owns: a generation that an edit overtakes stops
 * waiting, but the download it started carries on and the next generation joins it. A failed load is forgotten,
 * so the next call tries again.
 */
internal class SharedModel(private val loader: ModelLoader, private val fileName: String) {
    private val lock = Mutex()
    private var loading: Deferred<Result<Inference>>? = null

    suspend fun get(): Inference {
        val pending = lock.withLock {
            loading?.takeUnless { it.isCompleted && it.await().isFailure }
                // The caller's dispatcher, but a job of its own.
                ?: CoroutineScope(currentCoroutineContext().minusKey(Job) + SupervisorJob())
                    .async { runCatching { loader.load(fileName) } }
                    .also { loading = it }
        }
        return pending.await().getOrThrow()
    }
}
