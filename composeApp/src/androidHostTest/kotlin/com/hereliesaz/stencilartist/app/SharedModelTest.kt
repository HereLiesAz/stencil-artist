package com.hereliesaz.stencilartist.app

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class SharedModelTest {
    private val model = object : Inference {
        override suspend fun run(input: FloatArray, shape: IntArray) = input
    }

    @Test fun aLoadOutlivesTheCallerThatStartedIt() = runBlocking<Unit> {
        val gate = CompletableDeferred<Unit>()
        var loads = 0
        val shared = SharedModel(object : ModelLoader {
            override suspend fun load(fileName: String): Inference { loads++; gate.await(); return model }
        }, "m.onnx")
        val first = launch(start = CoroutineStart.UNDISPATCHED) { shared.get() }
        first.cancelAndJoin()
        val second = async(start = CoroutineStart.UNDISPATCHED) { shared.get() }
        gate.complete(Unit)
        assertSame(model, second.await())
        assertEquals(1, loads)
    }

    @Test fun aFailedLoadIsTriedAgain() = runBlocking<Unit> {
        var loads = 0
        val shared = SharedModel(object : ModelLoader {
            override suspend fun load(fileName: String): Inference { if (++loads == 1) error("offline"); return model }
        }, "m.onnx")
        assertFailsWith<IllegalStateException> { shared.get() }
        assertSame(model, shared.get())
    }
}
