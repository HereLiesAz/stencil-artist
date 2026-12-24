package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable
import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.StencilPackManifest

/** A finished file, held in memory, ready to be handed to the user. */
class ExportFile(val name: String, val mimeType: String, val bytes: ByteArray)

/**
 * Hands a file to the user the way this platform does it: on Android the system's "save as"
 * chooser, in a browser a download.
 */
interface FileSaver {
    /** A system document request can outlive the controller that launched it. */
    val pending: Boolean get() = false

    /**
     * Offers [file] to the user. [onResult] gets true once it has been written (or, in a browser,
     * once the download has been started, which is all a page can know) and false if the user
     * backed out, the selection became stale, or the write failed. [isCurrent] is called on the
     * UI thread before handoff and again after a live system chooser returns, before writing.
     * Android process-death recovery can complete the explicitly selected frozen snapshot.
     */
    fun save(file: ExportFile, isCurrent: () -> Boolean, onResult: (Boolean) -> Unit)
}

/** This platform's [FileSaver]. */
@Composable
expect fun rememberFileSaver(): FileSaver

/** Share a generated StencilPack through the Android chooser or download it on the web. */
interface StencilPackSharer {
    /** Recheck [isCurrent] before presenting the file to another app or writing it. */
    suspend fun share(file: ExportFile, isCurrent: () -> Boolean)
}

@Composable
expect fun rememberStencilPackSharer(): StencilPackSharer

/**
 * Straight-alpha ARGB [pixels], row-major, as a PNG file with its transparency intact. Done by the
 * platform's own encoder: both have one, and neither is worth rewriting.
 */
expect fun encodePng(pixels: IntArray, width: Int, height: Int): ByteArray

/**
 * Raster outputs of the current separation, not the source photograph or an intermediate layer.
 * Uses exactly the preview's [Separation.render] contract and the platform PNG encoder, so
 * alpha, sheet colours, paint order and geometry are identical on Android and the web.
 */
object RasterExports {
    private const val PNG_MIME = "image/png"
    // The store-only ZIP writer holds both source images and a final archive in memory. Keep
    // archive exports bounded on mobile; individual PNGs have no sheet-count or ZIP limit.
    private const val MAX_ZIP_PAYLOAD_BYTES = 32L * 1024 * 1024

    /** Finished piece if [sheet] is null, otherwise this sheet's overpaint stencil only. */
    fun png(separation: Separation, sheet: Int? = null): ExportFile {
        require(separation.width > 0 && separation.height > 0 && separation.sheets.isNotEmpty()) {
            "A PNG needs a non-empty stencil"
        }
        val name = if (sheet == null) {
            "stencil-composite.png"
        } else {
            require(sheet in separation.sheets.indices) { "There is no sheet ${sheet + 1}" }
            val digits = maxOf(3, separation.sheets.size.toString().length)
            "stencil-sheet-${(sheet + 1).toString().padStart(digits, '0')}.png"
        }
        return ExportFile(
            name,
            PNG_MIME,
            encodePng(separation.render(sheet), separation.width, separation.height),
        )
    }

    /**
     * Versioned, portable stencil-layer archive for Graffux and GraffitiXR.
     * The paint order is bottom-to-top and every PNG uses the same transparent pixel grid.
     * The manifest carries names/colours, instead of forcing importers to guess from filenames.
     */
    fun stencilPack(separation: Separation): ExportFile {
        require(separation.width in 1..8192 && separation.height in 1..8192)
        require(separation.sheets.size in 1..1024)
        val pngs = ArrayList<ExportFile>(separation.sheets.size + 1)
        var payload = 0L
        fun add(file: ExportFile) {
            payload += file.bytes.size.toLong()
            require(payload <= MAX_ZIP_PAYLOAD_BYTES) {
                "Stencil package exceeds 32 MiB. Export individual PNGs instead."
            }
            pngs += file
        }
        for (i in separation.sheets.indices) add(png(separation, i))
        add(png(separation))
        val manifest = StencilPackManifest.encode(separation)
        val files = listOf(ExportFile("manifest.json", "application/json", manifest.encodeToByteArray())) + pngs
        return ExportFile(
            "stencil-layers.stencilpack",
            "application/vnd.hereliesaz.stencilpack+zip",
            Zip.store(files),
        )
    }

    /** Graffux's project file: a ZIP of `project.json` and the PNGs it names. No registered MIME type exists for it. */
    const val FUX_MIME = "application/vnd.hereliesaz.fux+zip"

    /**
     * A Graffux `.fux` project, with one raster layer per sheet in paint order (bottom first), so every sheet opens
     * as its own layer. The same `project.json` also carries a stencil `design` (the composite plus each sheet's
     * file, name, colour and visibility), which is what GraffitiXR reads; each app ignores the field it does not
     * know. Every file is named under `/projects/<id>/`, the form both apps rewrite to their own storage on import.
     */
    fun fux(separation: Separation): ExportFile = fux(separation, ::encodePng)

    /** Injects the platform encoder so archive structure can be tested on a host JVM without Android Bitmap. */
    internal fun fux(separation: Separation, encoder: (IntArray, Int, Int) -> ByteArray): ExportFile {
        require(separation.width in 1..8192 && separation.height in 1..8192)
        require(separation.sheets.size in 1..1024)
        val id = "stencil-" + kotlin.random.Random.nextLong().toULong().toString(16)
        val root = "file:///projects/$id/"
        val files = ArrayList<ExportFile>(separation.sheets.size + 3)
        var payload = 0L
        fun add(file: ExportFile) {
            payload += file.bytes.size.toLong()
            require(payload <= MAX_ZIP_PAYLOAD_BYTES) { "Project exceeds 32 MiB. Export individual PNGs instead." }
            files += file
        }
        fun fuxPng(sheet: Int? = null): ExportFile {
            val name = if (sheet == null) "stencil-composite.png" else {
                val digits = maxOf(3, separation.sheets.size.toString().length)
                "stencil-sheet-${(sheet + 1).toString().padStart(digits, '0')}.png"
            }
            return ExportFile(name, PNG_MIME, encoder(separation.render(sheet), separation.width, separation.height))
        }
        val sheetFiles = separation.sheets.indices.map { "stencil_${id}_sheet_${it + 1}.png" }
        val composite = fuxPng()
        for (i in separation.sheets.indices) add(ExportFile(sheetFiles[i], "image/png", fuxPng(i).bytes))
        add(ExportFile("design_$id.png", "image/png", composite.bytes))
        add(ExportFile("thumbnail.png", "image/png", composite.bytes))
        // Graffux scales a layer to fit its screen; a layer is a canvas-sized picture, so shrink the big ones.
        val scale = minOf(1f, 1000f / separation.width)
        val layers = separation.sheets.indices.joinToString(",") { i ->
            """{"id":"$id-layer-${i + 1}","name":"Sheet ${i + 1}","uri":"$root${sheetFiles[i]}","scale":$scale}"""
        }
        val sheets = separation.sheets.mapIndexed { i, sheet ->
            """{"name":"Sheet ${i + 1}","uri":"$root${sheetFiles[i]}","color":${sheet.color.toUInt().toLong()},"visible":true}"""
        }.joinToString(",")
        val manifest = """{"id":"$id","name":"Stencil","thumbnailUri":"${root}thumbnail.png",""" +
            """"layers":[$layers],""" +
            """"design":{"id":"$id-design","name":"Stencil","uri":"${root}design_$id.png","isStencil":true,"stencilSheets":[$sheets]}}"""
        return ExportFile(
            "stencil.fux",
            FUX_MIME,
            Zip.store(listOf(ExportFile("project.json", "application/json", manifest.encodeToByteArray())) + files),
        )
    }

    /**
     * One download for every sheet, in paint order, and the assembled preview. The ZIP contains
     * the original-size, transparent PNGs, never a white matte or an enlarged approximation.
     * Rejects an overlarge bundle with an actionable message; individual sheet export remains
     * available, even when the sheet count is higher than this device can archive safely.
     */
    fun allPngsZip(separation: Separation): ExportFile {
        require(separation.sheets.isNotEmpty()) { "A bundle needs at least one sheet" }
        val files = ArrayList<ExportFile>(separation.sheets.size + 1)
        var payload = 0L
        fun add(file: ExportFile) {
            payload += file.bytes.size.toLong()
            require(payload <= MAX_ZIP_PAYLOAD_BYTES) {
                "PNG bundle exceeds the 32 MiB in-memory limit. Export the sheets one at a time."
            }
            files += file
        }
        for (sheet in separation.sheets.indices) add(png(separation, sheet))
        add(png(separation))
        return ExportFile("stencil-pngs.zip", "application/zip", Zip.store(files))
    }
}
