package com.hereliesaz.stencilartist.app

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.hereliesaz.stencilartist.core.DepthLighting
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.FloatBuffer
import java.security.MessageDigest
import kotlin.concurrent.thread

private fun neuralModelFolder(): File = DesktopPaths.folder(DesktopPaths.data, "neural-models")

/**
 * Import a user-selected ONNX model after checking its hash and its actual input/output signatures.
 * Checkpoint bytes never leave this computer; a failed import cannot replace a working model.
 */
@Composable
actual fun rememberNeuralModelImporter(
    onImported: (NeuralModelPart) -> Unit,
    onError: (String) -> Unit,
): (NeuralModelPart) -> Unit {
    val scope = rememberCoroutineScope()
    val imported = rememberUpdatedState(onImported)
    val failed = rememberUpdatedState(onError)
    return remember(scope) {
        { part ->
            scope.launch {
                val chosen = chooseFileToOpen("Select ${part.fileName}") { _, name -> name.endsWith(".onnx", ignoreCase = true) }
                    ?: return@launch
                // Keep the Throwable, not its message: a message-less exception must still count as a failure.
                val failure: Throwable? = withContext(Dispatchers.IO) { runCatching { importModel(chosen, part) }.exceptionOrNull() }
                if (failure is CancellationException) throw failure
                if (failure == null) imported.value(part) else failed.value(describeFailure(failure))
            }
        }
    }
}

private fun importModel(chosen: File, part: NeuralModelPart) {
    val folder = neuralModelFolder()
    val temporary = File.createTempFile("neural-import-", ".onnx", folder)
    try {
        val hash = MessageDigest.getInstance("SHA-256")
        var bytes = 0L
        chosen.inputStream().use { input ->
            temporary.outputStream().buffered().use { output ->
                val buffer = ByteArray(65536)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    bytes += n
                    require(bytes <= 150_000_000L) { "ONNX file exceeds 150 MB." }
                    hash.update(buffer, 0, n)
                    output.write(buffer, 0, n)
                }
            }
        }
        require(hex(hash.digest()) == part.sha256) { wrongModelMessage(part) }
        OrtEnvironment.getEnvironment().createSession(temporary.absolutePath).use { session ->
            val expectedInputs = when (part) {
                NeuralModelPart.PAINT_TRANSFORMER -> setOf("image", "canvas")
                NeuralModelPart.COMPOSITIONAL_REGION,
                NeuralModelPart.COMPOSITIONAL_PAINTER -> setOf("canvas", "target")
            }
            val expectedOutputs = when (part) {
                NeuralModelPart.PAINT_TRANSFORMER -> setOf("params", "decisions")
                NeuralModelPart.COMPOSITIONAL_REGION -> setOf("region")
                NeuralModelPart.COMPOSITIONAL_PAINTER -> setOf("strokes")
            }
            require(session.inputNames == expectedInputs && session.outputNames == expectedOutputs) {
                wrongPortsMessage(part)
            }
        }
        moveAtomically(temporary, File(folder, part.fileName))
    } finally {
        temporary.delete()
    }
}

@Composable
actual fun rememberModelLoader(): ModelLoader = remember { DesktopModelLoader }

/** Sessions whose users never close them; a load outlives the generation that asked for it. */
private val sharedModels = SharedLoads<String, Inference>(CoroutineScope(SupervisorJob() + Dispatchers.IO))

/**
 * U²-Net is bundled in the app's resources. The 27.3 MB Depth Anything V2 Small quantised ONNX model is
 * downloaded only on first use, SHA-256 verified, and cached in the user's cache folder.
 */
private object DesktopModelLoader : ModelLoader {
    override val supportsNeuralStrokes = true

    override suspend fun load(fileName: String): Inference =
        // Imported stroke graphs are closed by their caller after each use, so each call opens its own.
        if (NeuralModelPart.entries.any { it.fileName == fileName }) open(fileName)
        else sharedModels.get(fileName) { open(fileName) }

    private suspend fun open(fileName: String): Inference = withContext(Dispatchers.IO) {
        val environment = OrtEnvironment.getEnvironment()
        val sourcePath = when {
            fileName == DepthLighting.MODEL_FILE -> depthModelFile().absolutePath
            NeuralModelPart.entries.any { it.fileName == fileName } -> {
                val model = File(neuralModelFolder(), fileName)
                require(model.isFile) { "Import $fileName from the Stroke construction panel first." }
                model.absolutePath
            }
            else -> null
        }
        currentCoroutineContext().ensureActive()
        val session = if (sourcePath != null) {
            environment.createSession(sourcePath)
        } else {
            // Bundled subject isolation is unaffected by network availability.
            val loader = Thread.currentThread().contextClassLoader ?: DesktopModelLoader::class.java.classLoader
            val stream = loader.getResourceAsStream("models/$fileName") ?: error("The model $fileName is not bundled in this build.")
            val bytes = stream.use { it.readBytes() }
            currentCoroutineContext().ensureActive()
            environment.createSession(bytes)
        }
        try {
            // If cancellation arrived during native session construction, release its resources.
            currentCoroutineContext().ensureActive()
            OrtInference(environment, session)
        } catch (cancelled: Throwable) {
            session.close()
            throw cancelled
        }
    }

    private suspend fun depthModelFile(): File {
        val folder = DesktopPaths.folder(DesktopPaths.cache, "model-cache")
        val target = File(folder, DepthLighting.MODEL_FILE)
        if (target.isFile && sha256(target) == DEPTH_SHA256) return target
        target.delete()

        downloadVerified(URL(DEPTH_URL), target, DEPTH_SHA256, MAX_MODEL_BYTES)
        return target
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { stream ->
            val buffer = ByteArray(65536)
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return hex(digest.digest())
    }

    const val DEPTH_URL =
        "https://huggingface.co/onnx-community/depth-anything-v2-small/resolve/f7421df0cc30f121782ab050d42f0a423291dcde/onnx/model_quantized.onnx"
    const val DEPTH_SHA256 = "fcf51f1b230362b28690bb9d1809bf0431f29cad20534e3f589bd7285547f20d"
    const val MAX_MODEL_BYTES = 40_000_000L
}

/**
 * Downloads [url] to [target], which appears only once its size and SHA-256 [sha256] check out. Cancelling
 * returns at once: the read runs on a thread of its own, because the JDK's `disconnect()` waits for the read
 * it is meant to end. That thread drops the download at its next chunk, or at the read timeout.
 */
internal suspend fun downloadVerified(url: URL, target: File, sha256: String, maxBytes: Long): Unit =
    suspendCancellableCoroutine { continuation ->
        thread(isDaemon = true, name = "model-download") {
            continuation.resumeWith(runCatching {
                fetch(url, target, sha256, maxBytes) {
                    if (!continuation.isActive) throw CancellationException("Model download cancelled")
                }
            })
        }
    }

private fun fetch(url: URL, target: File, sha256: String, maxBytes: Long, checkWanted: () -> Unit) {
    val temp = File.createTempFile("depth-download-", ".tmp", target.parentFile)
    var connection: HttpURLConnection? = null
    try {
        val opened = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 30000
            readTimeout = 120000
            instanceFollowRedirects = true
        }
        connection = opened
        checkWanted()
        require(opened.responseCode == HttpURLConnection.HTTP_OK) { "Depth model download returned HTTP " + opened.responseCode }
        require(opened.contentLengthLong in -1L..maxBytes) { "Depth model exceeds the maximum supported download size" }
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        opened.inputStream.use { input ->
            temp.outputStream().buffered().use { output ->
                val buffer = ByteArray(65536)
                while (true) {
                    checkWanted()
                    val n = input.read(buffer)
                    if (n < 0) break
                    size += n
                    require(size <= maxBytes) { "Depth model download is too large" }
                    digest.update(buffer, 0, n)
                    output.write(buffer, 0, n)
                }
            }
        }
        checkWanted()
        require(hex(digest.digest()) == sha256) { "Depth model failed its SHA-256 integrity check" }
        moveAtomically(temp, target)
    } finally {
        connection?.disconnect()
        temp.delete()
    }
}

private fun hex(bytes: ByteArray): String = buildString(bytes.size * 2) {
    for (b in bytes) append("%02x".format(b.toInt() and 255))
}

private class OrtInference(private val environment: OrtEnvironment, private val session: OrtSession) : NeuralInference {
    override fun close() = session.close()

    override suspend fun run(input: FloatArray, shape: IntArray): FloatArray = withContext(Dispatchers.Default) {
        val name = session.inputNames.first()
        OnnxTensor.createTensor(environment, FloatBuffer.wrap(input), LongArray(shape.size) { shape[it].toLong() }).use { tensor ->
            session.run(mapOf(name to tensor)).use { outputs ->
                val buffer = (outputs[0] as OnnxTensor).floatBuffer
                FloatArray(buffer.remaining()).also { buffer.get(it) }
            }
        }
    }

    override suspend fun runNamed(inputs: Map<String, ModelTensor>): Map<String, FloatArray> =
        withContext(Dispatchers.Default) {
            require(inputs.keys == session.inputNames) { "Unexpected ONNX input ports." }
            // Created inside the try: if a later createTensor throws, the earlier ones are still closed.
            val tensors = LinkedHashMap<String, OnnxTensor>()
            try {
                for ((name, input) in inputs) {
                    tensors[name] = OnnxTensor.createTensor(
                        environment, FloatBuffer.wrap(input.values),
                        LongArray(input.shape.size) { input.shape[it].toLong() },
                    )
                }
                session.run(tensors).use { results ->
                    session.outputNames.associateWith { name ->
                        val value = results.get(name).orElseThrow {
                            IllegalStateException("Missing ONNX output: $name")
                        } as OnnxTensor
                        val buffer = value.floatBuffer
                        FloatArray(buffer.remaining()).also { buffer.get(it) }
                    }
                }
            } finally {
                tensors.values.forEach { it.close() }
            }
        }
}
