package com.hereliesaz.stencilartist.app

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.URL
import java.security.MessageDigest
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class DesktopPlatformTest {
    private fun <T> withFolder(block: (File) -> T): T {
        val folder = createTempDirectory("stencil-test").toFile()
        return try { block(folder) } finally { folder.deleteRecursively() }
    }

    private fun <T> serving(body: ByteArray, block: (URL) -> T): T {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/model") { exchange ->
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.write(body)
            exchange.close()
        }
        server.start()
        return try { block(URL("http://127.0.0.1:${server.address.port}/model")) } finally { server.stop(0) }
    }

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test fun bothShareArchivesAreAccepted() {
        assertTrue(isShareableArchive("stencil.fux"))
        assertFalse(isShareableArchive("stencil.stencilpack"))
        assertFalse(isShareableArchive("stencil.png"))
    }

    @Test fun aVerifiedDownloadAppearsAndABadOneDoesNot() = withFolder { folder ->
        val body = ByteArray(100_000) { it.toByte() }
        serving(body) { url ->
            val good = File(folder, "good")
            downloadVerified(url, good, sha(body), 1_000_000)
            assertContentEquals(body, good.readBytes())
            assertFailsWith<IllegalArgumentException> { downloadVerified(url, File(folder, "bad"), "00", 1_000_000) }
            assertEquals(listOf("good"), folder.list()!!.toList())
        }
    }

    @Test fun aCancelledWaitKeepsTheSharedLoadAndAFailedOneIsRetried() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val loads = SharedLoads<String, Int>(scope)
        val gate = CompletableDeferred<Int>()
        var started = 0
        val first = async(Dispatchers.Default) { loads.get("depth") { started++; gate.await() } }
        delay(100)
        first.cancelAndJoin()
        val second = async(Dispatchers.Default) { loads.get("depth") { started++; -1 } }
        gate.complete(7)
        assertEquals(7, second.await())
        assertEquals(1, started)

        assertFailsWith<IllegalStateException> { loads.get("other") { error("offline") } }
        assertEquals(3, loads.get("other") { 3 })
        scope.cancel()
    }

    @Test fun exitWaitsForASaveThatOutlastsTheGracePeriod() = runBlocking {
        val drain = SaveDrain(minimum = 50.milliseconds, settle = 50.milliseconds)
        var written = false
        val save = launch(Dispatchers.Default) { delay(20); drain.writing { delay(600); written = true } }
        drain.await { false }
        assertTrue(written)
        save.join()
    }

    @Test fun exitWaitsWhileWorkIsUnsaved() = runBlocking {
        val drain = SaveDrain(minimum = 10.milliseconds, settle = 10.milliseconds)
        UnsavedWork.changed()
        var saved = false
        val save = launch(Dispatchers.Default) { delay(300); saved = true; UnsavedWork.settled() }
        drain.await { UnsavedWork.pending }
        assertTrue(saved)
        save.join()
    }

    @Test fun exifOrientationIsFoundBehindAnXmpSegment() = withFolder { folder ->
        val out = ByteArrayOutputStream()
        fun segment(payload: ByteArray) {
            out.write(0xFF); out.write(0xE1)
            out.write((payload.size + 2) shr 8); out.write((payload.size + 2) and 255)
            out.write(payload)
        }
        out.write(0xFF); out.write(0xD8)
        segment("http://ns.adobe.com/xap/1.0/\u0000<x/>".toByteArray())
        // "Exif\0\0", a little-endian TIFF header, one entry: orientation (0x0112) = 6.
        segment("Exif\u0000\u0000II".toByteArray() + byteArrayOf(42, 0, 8, 0, 0, 0, 1, 0, 0x12, 1, 3, 0, 1, 0, 0, 0, 6, 0, 0, 0))
        out.write(0xFF); out.write(0xD9)
        val file = File(folder, "photo.jpg").apply { writeBytes(out.toByteArray()) }
        assertEquals(6, ExifOrientation.read(file))
    }
}
