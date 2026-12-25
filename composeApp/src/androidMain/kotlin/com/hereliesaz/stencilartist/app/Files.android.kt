package com.hereliesaz.stencilartist.app

import android.app.Activity
import android.content.Context
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Files in app cache older than this are leftovers (an abandoned save, a share nobody is reading any more). */
private const val STALE_AFTER_MS = 24L * 60 * 60 * 1000

private fun deleteStale(directory: File, keep: Set<String> = emptySet()) {
    val cutoff = System.currentTimeMillis() - STALE_AFTER_MS
    directory.listFiles()?.forEach { if (it.name !in keep && it.lastModified() < cutoff) it.delete() }
}

/**
 * Replaces the whole of a chosen document. "wt" truncates: the plain default may not, which leaves the end of
 * a longer file that was there before after the new bytes.
 */
internal fun overwriteDocument(open: (mode: String) -> OutputStream?, source: InputStream) {
    val out = open("wt") ?: error("Could not open the chosen document")
    out.use { source.copyTo(it) }
}

/**
 * Writes the stashed export [bytes] into the document the user chose; returns why it failed, or null. A failed write
 * removes the document the system had already created ([deleteDocument]). The stash goes either way.
 */
internal fun writeExport(bytes: File, meta: File, open: (mode: String) -> OutputStream?, deleteDocument: () -> Unit): Throwable? =
    runCatching {
        check(bytes.isFile) { "The export was no longer available" }
        bytes.inputStream().use { overwriteDocument(open, it) }
    }.exceptionOrNull().also {
        if (it != null) runCatching(deleteDocument)
        bytes.delete()
        meta.delete()
    }

@Composable
actual fun rememberFileSaver(): FileSaver {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    // The token survives activity recreation and process death (it is saved instance state); the bytes live in a
    // cache file it names, so the write can be completed even if the process that started the export is gone.
    var token by rememberSaveable { mutableStateOf<String?>(null) }
    val saver = remember { DocumentSaver(context, scope) }
    saver.token = token
    saver.setToken = { token = it }
    // The system's "save as" screen: the user picks where the file goes, and the app needs no
    // storage permission because it is only ever given that one document.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        saver.finish(if (result.resultCode == Activity.RESULT_OK) result.data else null)
    }
    saver.openPicker = { launcher.launch(it) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            deleteStale(DocumentSaver.directory(context), setOfNotNull(token?.let { "$it.bin" }, token?.let { "$it.meta" }))
        }
    }
    return saver
}

/** Who started which export, and whom to tell. Process-wide, because a recreated activity gets a new saver. */
private object PendingExports {
    class Waiting(val owner: Any, val isCurrent: () -> Boolean, val onResult: (Boolean) -> Unit)
    val waiting = ConcurrentHashMap<String, Waiting>()
}

private class DocumentSaver(private val context: Context, private val scope: CoroutineScope) : FileSaver {
    var openPicker: (Intent) -> Unit = {}
    var token: String? by mutableStateOf(null)
    private var saving by mutableStateOf(false)
    override val pending: Boolean get() = token != null || saving
    var setToken: (String?) -> Unit = {}

    override fun save(file: ExportFile, isCurrent: () -> Boolean, onResult: (Boolean) -> Unit) {
        if (pending || !isCurrent()) { onResult(false); return }
        // DocumentsUI appends the canonical MIME extension if the requested filename
        // disagrees with it (e.g. stencil.plt.hpgl or stencil.gcode.txt).
        // Cutter filenames are part of their import contract. Ask Android for the
        // MIME it associates with that extension, or an opaque document if unknown.
        // Leave the shared ExportFile MIME and all other Android save types intact.
        val extension = file.name.substringAfterLast('.', "").lowercase()
        val documentMime = when (extension) {
            CutterFormat.HPGL.extension, CutterFormat.GCODE.extension ->
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
            else -> file.mimeType
        }
        val fresh = UUID.randomUUID().toString()
        saving = true
        scope.launch {
            try {
                // Stash the bytes before the picker opens: the picker can outlive this activity instance.
                val stashed = withContext(Dispatchers.IO) {
                    runCatching {
                        val folder = directory(context)
                        File(folder, "$fresh.bin").writeBytes(file.bytes)
                        File(folder, "$fresh.meta").writeText(file.name + "\n" + file.mimeType)
                    }.exceptionOrNull()
                }
                if (stashed is CancellationException) throw stashed
                if (stashed != null) { onResult(false); return@launch }
                if (!isCurrent()) {
                    withContext(Dispatchers.IO) {
                        File(directory(context), "$fresh.bin").delete()
                        File(directory(context), "$fresh.meta").delete()
                    }
                    onResult(false)
                    return@launch
                }
                PendingExports.waiting[fresh] = PendingExports.Waiting(this@DocumentSaver, isCurrent, onResult)
                token = fresh
                setToken(fresh)
                try {
                    openPicker(
                        Intent(Intent.ACTION_CREATE_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE)
                            .setType(documentMime)
                            .putExtra(Intent.EXTRA_TITLE, file.name)
                    )
                } catch (error: Exception) {
                    PendingExports.waiting.remove(fresh)
                    token = null
                    setToken(null)
                    withContext(Dispatchers.IO) {
                        File(directory(context), "$fresh.bin").delete()
                        File(directory(context), "$fresh.meta").delete()
                    }
                    if (error is CancellationException) throw error
                    onResult(false)
                }
            } finally { saving = false }
        }
    }

    fun finish(chosen: Intent?) {
        val current = token ?: return
        saving = true
        token = null
        setToken(null)
        val waiting = PendingExports.waiting.remove(current)
        val uri = chosen?.data
        val bytesFile = File(directory(context), "$current.bin")
        val metaFile = File(directory(context), "$current.meta")
        // Only the saver that started the export may report to its caller; a recreated one (or one restored after
        // the process died) tells the user itself, because the original caller no longer exists.
        val live = waiting != null && waiting.owner === this
        scope.launch {
            try {
                val name = withContext(Dispatchers.IO) { runCatching { metaFile.readLines().firstOrNull() }.getOrNull() } ?: "your file"
                if (uri == null) {
                    withContext(Dispatchers.IO) { bytesFile.delete(); metaFile.delete() }
                    // The user backed out: only a live caller needs to hear it; there is nothing to announce otherwise.
                    if (live) waiting?.onResult?.invoke(false)
                    return@launch
                }
                // The platform already created a destination. Reject an outdated live request
                // before opening it, and remove the empty destination just as on a write failure.
                if (waiting != null && !waiting.isCurrent()) {
                    withContext(Dispatchers.IO) {
                        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                        bytesFile.delete(); metaFile.delete()
                    }
                    if (live) waiting.onResult(false)
                    else toast("The stencil changed. Export it again.")
                    return@launch
                }
                val failure = withContext(Dispatchers.IO) {
                    writeExport(
                        bytesFile, metaFile,
                        open = { mode -> context.contentResolver.openOutputStream(uri, mode) },
                        deleteDocument = { DocumentsContract.deleteDocument(context.contentResolver, uri) },
                    )
                }
                if (failure is CancellationException) throw failure
                if (live) waiting?.onResult?.invoke(failure == null)
                else toast(if (failure == null) "Saved $name" else "Couldn't save $name: export again")
            } finally { saving = false }
        }
    }

    private fun toast(text: String) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }

    companion object {
        fun directory(context: Context) = File(context.cacheDir, "pending-exports").apply { mkdirs() }
    }
}

@Composable
actual fun rememberStencilPackSharer(): StencilPackSharer {
    val context = LocalContext.current
    return remember(context) {
        object : StencilPackSharer {
            override suspend fun share(file: ExportFile, isCurrent: () -> Boolean) {
                check(isCurrent()) { "The stencil changed before sharing. Share it again." }
                require(file.name.endsWith(".stencilpack") || file.name.endsWith(".fux")) { "Only StencilPack and Graffux project archives can be shared here" }
                val written = withContext(Dispatchers.IO) {
                    val folder = File(context.cacheDir, "stencil-shares").apply { mkdirs() }
                    // The share target reads the file after we hand it over, so only old ones can go.
                    deleteStale(folder)
                    folder.resolve("stencil-layers-${UUID.randomUUID()}.${file.name.substringAfterLast('.')}")
                        .also { it.writeBytes(file.bytes) }
                }
                if (!isCurrent()) {
                    withContext(Dispatchers.IO) { written.delete() }
                    error("The stencil changed before sharing. Share it again.")
                }
                val uri = FileProvider.getUriForFile(
                    context, "${context.packageName}.stencilpack.fileprovider", written,
                )
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = file.mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newRawUri(file.name, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                // A Graffux project made from a picture GraffitiXR sent goes straight back to it, no chooser. GraffitiXR
                // opens only .fux, so a StencilPack never does. If it cannot take it (not installed any more), or the
                // picture came from somewhere else, the usual chooser opens.
                if (IncomingShare.fromGraffitiXr && file.name.endsWith(".fux")) {
                    val direct = Intent(send).setPackage(IncomingShare.GRAFFITIXR)
                    try {
                        context.startActivity(direct)
                        return
                    } catch (e: android.content.ActivityNotFoundException) { /* fall through to the chooser */ }
                }
                context.startActivity(Intent.createChooser(send, "Send stencil layers"))
            }
        }
    }
}

actual fun encodePng(pixels: IntArray, width: Int, height: Int): ByteArray {
    val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    try {
        val output = ByteArrayOutputStream()
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) { "PNG encoding failed" }
        return output.toByteArray()
    } finally {
        // Bundling many sheets should not retain an extra native 1600px bitmap per PNG.
        bitmap.recycle()
    }
}
