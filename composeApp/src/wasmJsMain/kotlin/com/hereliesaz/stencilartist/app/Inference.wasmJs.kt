@file:OptIn(ExperimentalWasmJsInterop::class)

package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.hereliesaz.stencilartist.core.DepthLighting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.await
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.Promise

/**
 * Loads ONNX Runtime Web (once, with a script tag: see composeApp/build.gradle.kts for why it is not
 * bundled) and opens a session on the model at [url]. Resolves to the session.
 *
 * One thread: more needs cross-origin isolation headers, which a static host such as GitHub Pages
 * cannot send.
 */
private fun openSession(url: String, expectedSha256: String): Promise<JsAny> = js(
    """(async () => {
        // One shared promise: two first loads must not inject the script twice and reset its settings.
        if (!globalThis.stencilOrt) {
            globalThis.stencilOrt = new Promise((resolve, reject) => {
                const script = document.createElement('script');
                script.src = 'ort/ort.wasm.min.js';
                script.onload = () => {
                    globalThis.ort.env.wasm.wasmPaths = new URL('ort/', document.baseURI).href;
                    globalThis.ort.env.wasm.numThreads = 1;
                    // Run sessions in a Web Worker: on the page's thread one inference freezes the UI for seconds.
                    globalThis.ort.env.wasm.proxy = true;
                    resolve();
                };
                script.onerror = () => reject(new Error('ONNX Runtime Web failed to load'));
                document.head.appendChild(script);
            }).catch((error) => { globalThis.stencilOrt = null; throw error; });
        }
        await globalThis.stencilOrt;
        // A model from a remote host is fetched into memory and checked against its SHA-256 BEFORE
        // ONNX Runtime sees a byte (the Android build does the same, Inference.android.kt). A bundled
        // same-origin model (expectedSha256 empty) is part of the app and is passed by URL.
        if (!expectedSha256) {
            return await globalThis.ort.InferenceSession.create(new URL(url, document.baseURI).href, { executionProviders: ['wasm'] });
        }
        const maxBytes = 40000000;
        const response = await fetch(url);
        if (!response.ok) throw new Error('Depth model download returned HTTP ' + response.status);
        const declared = Number(response.headers.get('content-length') || '0');
        if (declared > maxBytes) throw new Error('Depth model exceeds the maximum supported download size');
        const bytes = new Uint8Array(await response.arrayBuffer());
        if (bytes.length > maxBytes) throw new Error('Depth model download is too large');
        if (!globalThis.crypto || !globalThis.crypto.subtle) {
            throw new Error('Cannot verify the depth model: this page is not a secure context');
        }
        const digest = new Uint8Array(await globalThis.crypto.subtle.digest('SHA-256', bytes));
        let hex = '';
        for (const b of digest) hex += (b < 16 ? '0' : '') + b.toString(16);
        if (hex !== expectedSha256) {
            // Do not leave the bad bytes in the service worker's cache, or every retry would reuse them.
            try {
                for (const name of await caches.keys()) await (await caches.open(name)).delete(url);
            } catch (_) { }
            throw new Error('Depth model failed its SHA-256 integrity check');
        }
        return await globalThis.ort.InferenceSession.create(bytes, { executionProviders: ['wasm'] });
    })()"""
)

/** Runs [session] on [data] (a Float32Array) shaped [dims]; resolves to the first output's Float32Array. */
private fun runSession(session: JsAny, data: JsAny, dims: JsAny): Promise<JsAny> = js(
    """(async () => {
        const feeds = {};
        feeds[session.inputNames[0]] = new globalThis.ort.Tensor('float32', data, dims);
        const results = await session.run(feeds);
        return results[session.outputNames[0]].data;
    })()"""
)

private fun newFloat32Array(size: Int): JsAny = js("new Float32Array(size)")
private fun setFloat(array: JsAny, index: Int, value: Float): Unit = js("{ array[index] = value; }")
private fun getFloat(array: JsAny, index: Int): Float = js("array[index]")
private fun lengthOf(array: JsAny): Int = js("array.length")
private fun newArray(): JsAny = js("[]")
private fun push(array: JsAny, value: Int): Unit = js("{ array.push(value); }")

@Composable
actual fun rememberNeuralModelImporter(
    onImported: (NeuralModelPart) -> Unit,
    onError: (String) -> Unit,
): (NeuralModelPart) -> Unit {
    val error = androidx.compose.runtime.rememberUpdatedState(onError)
    return remember { { _: NeuralModelPart -> error.value("Neural ONNX import isn't available on the web. Use the Android or desktop app.") } }
}

@Composable
actual fun rememberModelLoader(): ModelLoader = remember { WebModelLoader }

/** U²-Net is bundled, while quantised depth is requested and HTTP-cached on first use. */
private object WebModelLoader : ModelLoader {
    private const val DEPTH_URL =
        "https://huggingface.co/onnx-community/depth-anything-v2-small/resolve/f7421df0cc30f121782ab050d42f0a423291dcde/onnx/model_quantized.onnx"

    /** Same digest the Android build pins (Inference.android.kt DEPTH_SHA256): one revision, one file. */
    private const val DEPTH_SHA256 = "fcf51f1b230362b28690bb9d1809bf0431f29cad20534e3f589bd7285547f20d"

    /** A cancelled wait does not stop a fetch, so the load is shared and every later caller joins it. */
    private val sessions = SharedLoads<String, Inference>(CoroutineScope(SupervisorJob() + Dispatchers.Default))

    override suspend fun load(fileName: String): Inference = sessions.get(fileName) { open(fileName) }

    private suspend fun open(fileName: String): Inference {
        val depth = fileName == DepthLighting.MODEL_FILE
        val url = if (depth) DEPTH_URL else "models/$fileName"
        return WebInference(openSession(url, if (depth) DEPTH_SHA256 else "").await())
    }
}

private class WebInference(private val session: JsAny) : Inference {
    override suspend fun run(input: FloatArray, shape: IntArray): FloatArray {
        val data = newFloat32Array(input.size)
        for (i in input.indices) setFloat(data, i, input[i])
        val dims = newArray()
        for (d in shape) push(dims, d)
        val output: JsAny = runSession(session, data, dims).await()
        return FloatArray(lengthOf(output)) { getFloat(output, it) }
    }
}
