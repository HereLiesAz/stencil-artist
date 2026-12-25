package com.hereliesaz.stencilartist.desktop

import com.hereliesaz.stencilartist.app.UnsavedWork
import java.awt.desktop.QuitResponse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ExitRequestsTest {
    private class Response(val done: CompletableDeferred<String>) : QuitResponse {
        override fun performQuit() { done.complete("quit") }
        override fun cancelQuit() { done.complete("cancelled") }
    }

    @Test fun theSystemQuitWaitsForUnsavedWork() = runBlocking {
        UnsavedWork.changed()
        try {
            val answer = CompletableDeferred<String>()
            // The default save, as Main.kt builds it.
            ExitRequests(CoroutineScope(Dispatchers.Default)).quitHandler().handleQuitRequestWith(null, Response(answer))
            delay(1000)
            assertFalse(answer.isCompleted, "quit before the work was saved")
            UnsavedWork.settled()
            assertEquals("quit", withTimeout(5000) { answer.await() })
        } finally {
            UnsavedWork.settled()
        }
    }

    @Test fun aSecondRequestSavesOnceAndTakesTheLatestWayOut() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var saves = 0
        val exits = ExitRequests(this) { saves++; gate.await() }
        val taken = mutableListOf<String>()
        exits.request { taken += "window" }
        exits.request { taken += "system" }
        delay(50)
        assertEquals(emptyList<String>(), taken)
        gate.complete(Unit)
        delay(50)
        assertEquals(1, saves)
        assertEquals(listOf("system"), taken)
    }
}
