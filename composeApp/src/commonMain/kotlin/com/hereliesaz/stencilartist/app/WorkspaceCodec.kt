package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.Overspray
import com.hereliesaz.stencilartist.core.*
import com.hereliesaz.stencilartist.core.export.Paper
import com.hereliesaz.stencilartist.core.paint.PaintMode
import kotlin.io.encoding.Base64

/** A single local editing checkpoint. It contains no jobs, bitmaps, model handles or export handles. */
internal data class WorkspaceSnapshot(val stencil: StencilSnapshot, val ui: StudioUiSnapshot)

internal data class StencilSnapshot(
    val source: RgbaImage,
    val mode: SeparationMode,
    val toneParams: TonalParams,
    val colorParams: ColorParams,
    val removeBackground: Boolean,
    val depthAssistedBackground: Boolean,
    val lighting: LightingParams,
    val flatLighting: LightingParams,
    val originalLightCompensation: OriginalLightCompensation,
    val sourceAdjustments: ImageAdjustments,
    val preparedAdjustments: ImageAdjustments,
    val maskStrokes: List<MaskStroke>,
    val depthEdits: DepthEdits,
    val paintMode: PaintMode,
    val pickCount: Int,
    val savedCans: String,
    val savedAllowed: String,
    val shownSheet: Int?,
    val viewProcessedImage: Boolean,
    val keptUnused: List<Int>,
    val depthRequested: Boolean,
    val lateColours: List<LateColour>,
    /** The crop box in source pixels; null keeps the whole picture. Stored as an optional tail (see [WorkspaceCodec]). */
    val crop: CropRect? = null,
    /** Areas to protect from smoothing, simplification and bridges, in source pixels. Same optional tail as [crop]. */
    val protectStrokes: List<MaskStroke> = emptyList(),
    /** Algorithm identity: old checkpoints remain on their original separator. */
    val progressive: Boolean = false,
    /** Explicit source anchors with exact paint identities; absent in older checkpoints. */
    val regionPaintConstraints: List<RegionPaintConstraint> = emptyList(),
    val manualCuts: List<ManualCutStroke> = emptyList(),
    /** Authored sheet locks: a locked sheet refuses recolour, reorder, removal and hand cuts. */
    val lockedSheets: Set<Int> = emptySet(),
    val overspray: Boolean = false,
    val overspraySteps: Int = Overspray.DEFAULT_STEPS,
)

internal data class StudioUiSnapshot(
    val step: Int,
    val view: WorkspaceView,
    val maskDraft: List<MaskStroke>,
    val depthDraft: DepthEdits,
    val maskRestore: Boolean,
    val maskOverlay: Boolean,
    val maskRadius: Float,
    val maskRegion: Boolean,
    val depthMode: DepthBrush,
    val depthRadius: Float,
    val depthStrength: Float,
    val depthHardness: Float,
    val depthTarget: Float,
    val yaw: Float,
    val pitch: Float,
    val printWidthMm: Float,
    val safeBridgeWidthMm: Float,
    val cutterFormat: CutterFormat,
    val cutterFitChoice: Int,
    val cutterCustomWidthMm: Double,
    val cutterCustomHeightMm: Double,
    val cutterRollWidthMm: Double,
    val cutterEdgeMm: Double,
    val cutterOverlapMm: Double,
    val cutterCutLines: Boolean,
    val gcodeLaser: Boolean,
    val gcodeFeed: Double,
    val gcodeTravel: Double,
    val gcodePower: Double,
    val gcodePasses: Int,
    val gcodeSafeZ: Double,
    val gcodeCutZ: Double,
    val paper: Paper?,
    val customWidthMm: Double,
    val customHeightMm: Double,
    val landscape: Boolean,
    val mountMode: Int,
    val boardWidthIn: Double,
    val boardHeightIn: Double,
    val borderIn: Double,
    val placeXMm: Double = 0.0,
    val placeYMm: Double = 0.0,
)

internal data class LateColour(
    val sheet: Int,
    val color: Int,
    val width: Int,
    val height: Int,
    val mask: String,
)

/** Thrown for structurally unreadable input (truncated, garbled): the file as a whole cannot be trusted. */
internal class CorruptWorkspace(message: String) : IllegalStateException(message)

/**
 * Versioned, length-prefixed tokens.
 *
 * The crop box and the protected areas are an optional tail after the studio block: a flag and four integers for
 * the crop, then the protect strokes. It is written only when either is set, so a checkpoint with neither is
 * byte-for-byte what it was before they existed, and one without a tail reads with neither. (An older build cannot
 * read a checkpoint that has one.)
 *
 * The beam of each light (width and height, as shares of the picture) is a second optional tail after the protect
 * strokes: four floats, flat then 3D, written only when either light is a beam. Absent, both are open.
 *
 * v9 writes the complete v8 prefix, crop/protect block and all four beam fields before authored locks.
 * v8 adds exact local cut geometry identities to manual strokes.
 * v7 adds manual cut strokes after source-region assignments, before optional tails.
 * v6 stores source-region paint constraints before the optional tails. v5 remains the
 * format for progressive work without constraints.
 * v5 adds the progressive flag after the studio block and before optional tails. Legacy
 * projects are still written as v4, without the flag.
 * v4 is v3 plus each lighting block's depth smoothing and relief detail, which v3 dropped (a custom
 * detail reset on reopen). v3 files still read, with those two at their defaults.
 *
 * v3 keeps the source image out of the checkpoint: [encode] writes a [sourceKey] and the image
 * itself is a separate blob ([encodeSource]) rewritten only when the source changes. v1/v2 embedded the
 * image first; they are still readable. Reading is tolerant of *values* (unknown enum names, out-of-range or
 * non-finite numbers fall back to a default or are clamped) and strict only about *structure*
 * ([CorruptWorkspace]); the caller keeps an unreadable file as a backup rather than overwriting it.
 */
internal object WorkspaceCodec {
    /** Version 10's layout (the peaks list may be empty), then the overspray range (now unread) and switch. */
    /** Version 12's layout, then where the piece was placed on its pages. */
    private const val VERSION_13 = "stencil-workspace/13"
    /** Version 11 with the overspray's simulated layers in place of its millimetre range. */
    private const val VERSION_12 = "stencil-workspace/12"
    private const val VERSION_11 = "stencil-workspace/11"
    /** Version 9's layout, then the placed tone peaks. */
    private const val VERSION_10 = "stencil-workspace/10"
    private const val VERSION_9 = "stencil-workspace/9"
    private const val VERSION = "stencil-workspace/8"
    private const val VERSION_7 = "stencil-workspace/7"
    private const val VERSION_6 = "stencil-workspace/6"
    private const val VERSION_5 = "stencil-workspace/5"
    private const val VERSION_4 = "stencil-workspace/4"
    private const val VERSION_3 = "stencil-workspace/3"
    private const val VERSION_2 = "stencil-workspace/2"
    private const val VERSION_1 = "stencil-workspace/1"

    /** Stable content key for [image]: dimensions plus a 64-bit FNV-1a of every pixel. */
    fun sourceKey(image: RgbaImage): String {
        var h = -3750763034362895579L // FNV offset basis
        fun mix(v: Int) { for (b in 0..3) { h = (h xor ((v ushr (b * 8)) and 255).toLong()) * 1099511628211L } }
        mix(image.width); mix(image.height)
        for (p in image.pixels) mix(p)
        return "${image.width}x${image.height}-" + h.toULong().toString(16)
    }

    /** The standalone source-image blob stored under [sourceKey]. */
    fun encodeSource(image: RgbaImage): String = Writer().apply { writeRgbaImage(image) }.finish()

    /** Reads a blob written by [encodeSource] (a source image or a gallery thumbnail). */
    fun decodeImage(blob: String): RgbaImage = Reader(blob).run {
        val image = readRgbaImage()
        if (!done()) throw CorruptWorkspace("Trailing image data")
        image
    }

    private const val LIBRARY = "stencil-library/1"

    /** The projects gallery's index: one line per saved version, newest last. */
    fun encodeLibrary(entries: List<ProjectEntry>): String = Writer().apply {
        string(LIBRARY)
        list(entries) { e -> string(e.id); string(e.name); string(e.sourceKey); string(e.order.toString()) }
    }.finish()

    /** Reads [encodeLibrary]; an unreadable index is [CorruptWorkspace] (the caller keeps the versions themselves). */
    fun decodeLibrary(encoded: String): List<ProjectEntry> = Reader(encoded).run {
        if (string() != LIBRARY) throw CorruptWorkspace("Unsupported library version")
        val entries = list {
            ProjectEntry(id = string(), name = string(), sourceKey = string(),
                order = string().toLongOrNull() ?: throw CorruptWorkspace("Bad library order"))
        }
        if (!done()) throw CorruptWorkspace("Trailing library data")
        entries
    }

    fun encode(value: WorkspaceSnapshot, sourceKey: String): String = Writer().apply {
        val peaks = value.stencil.toneParams.peaks
        val sprayed = value.stencil.overspray || value.stencil.overspraySteps != Overspray.DEFAULT_STEPS
        val placed = value.ui.placeXMm != 0.0 || value.ui.placeYMm != 0.0
        val full = value.stencil.lockedSheets.isNotEmpty() || peaks != null || sprayed || placed
        string(if (placed) VERSION_13
            else if (sprayed) VERSION_12
            else if (peaks != null) VERSION_10
            else if (value.stencil.lockedSheets.isNotEmpty()) VERSION_9
            else if (value.stencil.manualCuts.isNotEmpty()) VERSION
            else if (value.stencil.regionPaintConstraints.isNotEmpty()) VERSION_6
            else if (value.stencil.progressive) VERSION_5 else VERSION_4)
        string(sourceKey)
        writeStencilSnapshot(value.stencil, includeSource = false)
        writeStudioUiSnapshot(value.ui)
        if (value.stencil.regionPaintConstraints.isNotEmpty() || value.stencil.manualCuts.isNotEmpty() || full) {
            bool(value.stencil.progressive)
            list(value.stencil.regionPaintConstraints) { region -> int(region.x); int(region.y); int(region.color) }
        } else if (value.stencil.progressive) bool(true)
        if (value.stencil.manualCuts.isNotEmpty() || full) list(value.stencil.manualCuts) { edit ->
            int(edit.color); writeMaskStroke(edit.stroke)
            list(edit.expected) { int(it) }
        }
        val ordered = value.stencil.colorParams.keepColorOrder
        writeOptionalTail(value.stencil, mandatory = full || ordered)
        // v9 tail: authored locks only. View-only hidden sheets are deliberately not artwork state.
        if (full) list(value.stencil.lockedSheets.sorted()) { int(it) }
        // Last, and only when set, so every checkpoint without it reads and writes as before.
        if (ordered || peaks != null || sprayed || placed) bool(ordered)
        if (peaks != null || sprayed || placed) list(peaks.orEmpty()) { int(it) }
        if (sprayed || placed) { int(value.stencil.overspraySteps); bool(value.stencil.overspray) }
        if (placed) { double(value.ui.placeXMm); double(value.ui.placeYMm) }
    }.finish()

    /** The optional crop/protect/beam tail, shared so every version writes the identical structure. */
    private fun Writer.writeOptionalTail(stencil: StencilSnapshot, mandatory: Boolean = false) {
        val beamed = stencil.flatLighting.beamed || stencil.lighting.beamed
        if (mandatory || stencil.crop != null || stencil.protectStrokes.isNotEmpty() || beamed) {
            val box = stencil.crop
            bool(box != null)
            if (box != null) writeCrop(box)
            list(stencil.protectStrokes) { element -> writeMaskStroke(element) }
            if (mandatory || beamed) {
                float(stencil.flatLighting.beamWidth); float(stencil.flatLighting.beamHeight)
                float(stencil.lighting.beamWidth); float(stencil.lighting.beamHeight)
            }
        }
    }

    /**
     * v7 writer: manual cut strokes without exact identity, as older builds emitted them. Kept so the
     * read-only legacy branch has a fixture; v8 remains the format used for new saves.
     */
    internal fun encodeV7(value: WorkspaceSnapshot, sourceKey: String): String = Writer().apply {
        string(VERSION_7)
        string(sourceKey)
        writeStencilSnapshot(value.stencil, includeSource = false)
        writeStudioUiSnapshot(value.ui)
        bool(value.stencil.progressive)
        list(value.stencil.regionPaintConstraints) { region -> int(region.x); int(region.y); int(region.color) }
        list(value.stencil.manualCuts) { edit -> int(edit.color); writeMaskStroke(edit.stroke) }
        writeOptionalTail(value.stencil)
    }.finish()

    /** v3 writer (no smoothing or detail), kept so the previous read path stays testable. */
    internal fun encodeV3(value: WorkspaceSnapshot, sourceKey: String): String = Writer().apply {
        lightingExtras = false
        string(VERSION_3)
        string(sourceKey)
        writeStencilSnapshot(value.stencil, includeSource = false)
        writeStudioUiSnapshot(value.ui)
    }.finish()

    /** v2 writer (image inline), kept so the legacy read path stays testable. */
    internal fun encodeLegacy(value: WorkspaceSnapshot): String = Writer().apply {
        lightingExtras = false
        string(VERSION_2)
        writeStencilSnapshot(value.stencil, includeSource = true)
        writeStudioUiSnapshot(value.ui)
    }.finish()

    /** The source blob key a v3 [encoded] checkpoint refers to; null for legacy (inline image) or unreadable input. */
    fun sourceKeyOf(encoded: String): String? = try {
        Reader(encoded).run { if (string().let { it == VERSION || it == VERSION_13 || it == VERSION_12 || it == VERSION_11 || it == VERSION_10 || it == VERSION_9 || it == VERSION_7 || it == VERSION_6 || it == VERSION_5 || it == VERSION_4 || it == VERSION_3 }) string() else null }
    } catch (_: Exception) { null }

    /**
     * Decode a checkpoint. [sourceBlob] is the blob for [sourceKeyOf]; ignored for legacy checkpoints.
     * Throws [CorruptWorkspace] if the structure is unreadable; otherwise odd values are repaired.
     */
    fun decode(encoded: String, sourceBlob: String? = null): WorkspaceSnapshot = Reader(encoded).run {
        val version = string()
        if (version != VERSION && version != VERSION_13 && version != VERSION_12 && version != VERSION_11 && version != VERSION_10 && version != VERSION_9 && version != VERSION_7 && version != VERSION_6 && version != VERSION_5 && version != VERSION_4 && version != VERSION_3 && version != VERSION_2 && version != VERSION_1) throw CorruptWorkspace("Unsupported workspace version")
        val modern = version == VERSION || version == VERSION_13 || version == VERSION_9 || version == VERSION_10 || version == VERSION_11 || version == VERSION_12
        legacy = version == VERSION_1
        lightingExtras = modern || version == VERSION_7 || version == VERSION_6 || version == VERSION_5 || version == VERSION_4
        val source: RgbaImage
        if (modern || version == VERSION_7 || version == VERSION_6 || version == VERSION_5 || version == VERSION_4 || version == VERSION_3) {
            string() // key
            source = Reader(sourceBlob ?: throw CorruptWorkspace("Saved source image is missing")).readRgbaImage()
        } else source = readRgbaImage()
        val stencil = readStencilSnapshot(source)
        val ui = readStudioUiSnapshot()
        val progressive = if (modern || version == VERSION_7 || version == VERSION_6 || version == VERSION_5) bool() else false
        val regionPaint = if (modern || version == VERSION_7 || version == VERSION_6) list {
            val x = int(); val y = int(); val color = int()
            if (x !in 0 until source.width || y !in 0 until source.height) throw CorruptWorkspace("Invalid region anchor")
            RegionPaintConstraint(x, y, color)
        } else emptyList()
        val manualCuts = if (modern || version == VERSION_7) list {
            val color = int()
            val stroke = readMaskStroke() ?: throw CorruptWorkspace("Invalid manual cut stroke")
            if (stroke.region) throw CorruptWorkspace("Invalid manual cut region")
            val expected = if (modern) list {
                val signed = int()
                if (signed == 0 || signed == Int.MIN_VALUE || kotlin.math.abs(signed) > source.pixels.size)
                    throw CorruptWorkspace("Invalid cut identity")
                signed
            } else emptyList()
            ManualCutStroke(color, stroke, expected)
        } else emptyList()
        var crop: CropRect? = null
        var protect: List<MaskStroke> = emptyList()
        var beams: List<Float>? = null
        if (!done()) {
            if (bool()) crop = readCrop()?.within(source.width, source.height)
            protect = list { readMaskStroke() }.filterNotNull()
            if (!done()) beams = List(4) { float(LightingParams.BEAM_MIN, LightingParams.BEAM_OPEN, LightingParams.BEAM_OPEN) }
        }
        val lockedSheets = if (version == VERSION_13 || version == VERSION_9 || version == VERSION_10 || version == VERSION_11 || version == VERSION_12) list { int() }
            .filter { it >= 0 && it < ColorParams.MAX_SHEETS }.toSet() else emptySet()
        val keepColorOrder = !done() && bool()
        val peaks = if (version == VERSION_13 || version == VERSION_10 || version == VERSION_11 || version == VERSION_12) list { int(0, 255) }.distinct().sorted().ifEmpty { null } else null
        if (version == VERSION_11) float() // the old range in millimetres
        val spraySteps = if (version == VERSION_12 || version == VERSION_13) int(Overspray.MIN_STEPS, Overspray.MAX_STEPS) else Overspray.DEFAULT_STEPS
        val sprayed = (version == VERSION_11 || version == VERSION_12 || version == VERSION_13) && bool()
        val placeX = if (version == VERSION_13) double(0.0, 100_000.0, 0.0) else 0.0
        val placeY = if (version == VERSION_13) double(0.0, 100_000.0, 0.0) else 0.0
        if (!done()) throw CorruptWorkspace("Trailing checkpoint data")
        WorkspaceSnapshot(
            stencil.copy(
                lockedSheets = lockedSheets,
                overspray = sprayed,
                overspraySteps = spraySteps,
                toneParams = stencil.toneParams.copy(peaks = peaks),
                colorParams = stencil.colorParams.copy(keepColorOrder = keepColorOrder),
                crop = crop,
                protectStrokes = protect,
                progressive = progressive,
                regionPaintConstraints = regionPaint,
                manualCuts = manualCuts,
                flatLighting = beams?.let { stencil.flatLighting.copy(beamWidth = it[0], beamHeight = it[1]) } ?: stencil.flatLighting,
                lighting = beams?.let { stencil.lighting.copy(beamWidth = it[2], beamHeight = it[3]) } ?: stencil.lighting,
                shownSheet = stencil.shownSheet?.takeIf { it >= 0 },
                pickCount = stencil.pickCount.coerceIn(1, ColorParams.MAX_SHEETS),
                keptUnused = stencil.keptUnused.filter { it >= 0 },
            ),
            ui.copy(
                placeXMm = placeX,
                placeYMm = placeY,
                step = ui.step.coerceIn(0, 9),
                maskRadius = ui.maskRadius.coerceAtLeast(.5f),
                depthRadius = ui.depthRadius.coerceAtLeast(.5f),
            ),
        )
    }
}

private class Writer {
    /** Whether lighting blocks carry smoothing and detail (v4 on). */
    var lightingExtras = true
    private val out = StringBuilder()
    fun string(value: String) { out.append(value.length).append(':').append(value) }
    fun int(value: Int) = string(value.toString())
    fun float(value: Float) = string(value.toString())
    fun double(value: Double) = string(value.toString())
    fun bool(value: Boolean) = int(if (value) 1 else 0)
    fun <T> list(values: List<T>, write: (T) -> Unit) {
        int(values.size); values.forEach(write)
    }
    fun finish(): String = out.toString()
}

private class Reader(private val input: String) {
    private var cursor = 0
    var legacy = false
    /** Whether lighting blocks carry smoothing and detail (v4 on). */
    var lightingExtras = false
    private fun corrupt(why: String): Nothing = throw CorruptWorkspace(why)
    fun string(): String {
        val colon = input.indexOf(':', cursor)
        if (colon < cursor || colon - cursor !in 1..10) corrupt("Bad token at $cursor")
        val length = input.substring(cursor, colon).toIntOrNull() ?: corrupt("Bad length at $cursor")
        if (length < 0 || length > input.length - colon - 1) corrupt("Truncated token at $cursor")
        cursor = colon + 1
        return input.substring(cursor, cursor + length).also { cursor += length }
    }
    fun int(): Int = string().toIntOrNull() ?: corrupt("Bad integer")
    fun int(lo: Int, hi: Int): Int = int().coerceIn(lo, hi)
    /** Non-finite values become [default]; finite ones are clamped to [lo]..[hi]. */
    fun float(lo: Float = -Float.MAX_VALUE, hi: Float = Float.MAX_VALUE, default: Float = 0f): Float {
        val v = string().toFloatOrNull() ?: corrupt("Bad number")
        return if (v.isFinite()) v.coerceIn(lo, hi) else default
    }
    fun double(lo: Double = -Double.MAX_VALUE, hi: Double = Double.MAX_VALUE, default: Double = 0.0): Double {
        val v = string().toDoubleOrNull() ?: corrupt("Bad number")
        return if (v.isFinite()) v.coerceIn(lo, hi) else default
    }
    fun bool(): Boolean = when (int()) { 0 -> false; 1 -> true; else -> corrupt("Invalid boolean") }
    fun <E : Enum<E>> enum(values: Array<E>, default: E): E {
        val name = string()
        return values.firstOrNull { it.name == name } ?: default
    }
    fun <T> list(read: () -> T): List<T> {
        val count = int()
        if (count !in 0..minOf(2_000_000, (input.length - cursor) / 2)) corrupt("Bad list length")
        return List(count) { read() }
    }
    fun done(): Boolean = cursor == input.length
}

/** Build a value whose constructor enforces cross-field rules; if the (already fully read) values violate them, use [fallback]. */
private inline fun <T> guard(fallback: () -> T, build: () -> T): T =
    try { build() } catch (c: CorruptWorkspace) { throw c } catch (_: IllegalArgumentException) { fallback() }

private fun Writer.writeRgbaImage(v: RgbaImage) {
    int(v.width); int(v.height)
    val bytes = ByteArray(v.pixels.size * 4)
    v.pixels.forEachIndexed { i, p ->
        for (channel in 0..3) bytes[i * 4 + channel] = (p ushr (channel * 8)).toByte()
    }
    string(Base64.encode(bytes))
}

private fun Reader.readRgbaImage(): RgbaImage {
    val width = int(); val height = int()
    if (width !in 1..MAX_WORKING_EDGE || height !in 1..MAX_WORKING_EDGE) throw CorruptWorkspace("Bad image size")
    val encoded = string()
    if (encoded.length != ((width * height * 4 + 2) / 3) * 4) throw CorruptWorkspace("Bad image data length")
    val bytes = try { Base64.decode(encoded) } catch (_: IllegalArgumentException) { throw CorruptWorkspace("Bad image data") }
    if (bytes.size != width * height * 4) throw CorruptWorkspace("Bad image data size")
    return RgbaImage(width, height, IntArray(width * height) { i ->
        var p = 0
        for (channel in 0..3) p = p or ((bytes[i * 4 + channel].toInt() and 255) shl (channel * 8))
        p
    })
}

/** Store the exact cut of a late recolour, so regenerated unrelated geometry never receives it. */
internal fun Separation.checkpointMask(sheet: Int): String {
    val bits = ByteArray((index.size + 7) / 8)
    for (i in index.indices) if (covers(sheet, i)) {
        bits[i / 8] = (bits[i / 8].toInt() or (1 shl (i % 8))).toByte()
    }
    return Base64.encode(bits)
}

private fun Writer.writeTonalParams(v: TonalParams) {
    int(v.sheets)
    int(v.smoothing)
    int(v.closing)
    int(v.bias)
    string(v.base.name)
    bool(v.colors != null); v.colors?.let { item -> list(item) { element -> int(element) } }
}
private fun Reader.readTonalParams(): TonalParams {
    val sheets = int(1, TonalParams.MAX_SHEETS)
    val smoothing = int(1, 255).let { if (it % 2 == 0) it + 1 else it }
    val closing = int(1, 255)
    val bias = int(-255, 255)
    val base = enum(Base.entries.toTypedArray(), Base.AUTO)
    val colors = if (bool()) list { int() } else null
    return guard({ TonalParams() }) {
        TonalParams(sheets, smoothing, closing, bias, base, colors?.takeIf { it.size == sheets })
    }
}

private fun Writer.writeColorParams(v: ColorParams) {
    int(v.sheets)
    int(v.smoothing)
    int(v.closing)
    string(v.order.name)
    bool(v.colors != null); v.colors?.let { item -> list(item) { element -> int(element) } }
}
private fun Reader.readColorParams(): ColorParams {
    val sheets = int(1, ColorParams.MAX_SHEETS)
    val smoothing = int(1, 255).let { if (it % 2 == 0) it + 1 else it }
    val closing = int(1, 255)
    val order = enum(ColorOrder.entries.toTypedArray(), ColorOrder.AUTO)
    val colors = if (bool()) list { int() } else null
    return guard({ ColorParams() }) { ColorParams(sheets, smoothing, closing, order, colors?.takeIf { it.size == sheets }) }
}

private fun Writer.writeSceneLight(v: SceneLight) {
    string(v.kind.name)
    float(v.azimuth)
    float(v.elevation)
    float(v.distance)
    float(v.intensity)
    int(v.color)
    int(v.softness)
    bool(v.castsShadows)
    float(v.cone)
    float(v.targetX)
    float(v.targetY)
    float(v.targetZ)
}
private fun Reader.readSceneLight(): SceneLight {
    val kind = enum(SceneLightKind.entries.toTypedArray(), SceneLightKind.DIRECTIONAL)
    val azimuth = float(-180f, 180f, 45f)
    val elevation = float(-90f, 90f, 50f)
    val distance = float(1.5f, 4f, 1.5f)
    val intensity = float(0f, 4f, .7f)
    val color = int().coerceIn(0, 0xFFFFFF)
    val softness = int(0, 4)
    val casts = bool()
    val cone = float(5f, 85f, 35f)
    val tx = float(-.5f, .5f, 0f)
    val ty = float(-.5f, .5f, 0f)
    val tz = float(-.5f, 1f, 0f)
    return guard({ SceneLight() }) { SceneLight(kind, azimuth, elevation, distance, intensity, color, softness, casts, cone, tx, ty, tz) }
}

private fun Writer.writeLightingParams(v: LightingParams) {
    bool(v.enabled)
    float(v.azimuth)
    float(v.elevation)
    float(v.intensity)
    float(v.ambient)
    float(v.depthStrength)
    float(v.extrusionThickness)
    bool(v.reverseDepth)
    bool(v.castShadows)
    bool(v.lights != null); v.lights?.let { item -> list(item) { element -> writeSceneLight(element) } }
    bool(v.useSourceTexture)
    int(v.surfaceColor)
    float(v.flatMatteMix)
    bool(v.receiverEnabled)
    int(v.receiverColor)
    float(v.receiverGap)
    if (lightingExtras) { float(v.smoothing); float(v.detail) }
}
private fun Reader.readLightingParams(): LightingParams {
    val enabled = bool()
    val azimuth = float(-180f, 180f, 45f)
    val elevation = float(0f, 90f, 50f)
    val intensity = float(0f, 2f, .7f)
    val ambient = float(0f, 2f, .55f)
    val depthStrength = float(0f, 10f, 3f)
    val extrusion = float(.0001f, 1f, .05f)
    val reverse = bool()
    val casts = bool()
    val lights = if (bool()) list { readSceneLight() }.take(SceneLight.MAX_LIGHTS) else null
    val texture = bool()
    val surface = int().coerceIn(0, 0xFFFFFF)
    val matte = float(0f, 1f, 0f)
    val receiver = bool()
    val receiverColor = int().coerceIn(0, 0xFFFFFF)
    val gap = float(.01f, .2f, .05f)
    val smoothing = if (lightingExtras) float(0f, 2f, 1f) else 1f
    val detail = if (lightingExtras) float(0f, 1f, .5f) else .5f
    return guard({ LightingParams() }) {
        LightingParams(enabled, azimuth, elevation, intensity, ambient, depthStrength, extrusion, reverse, casts,
            lights, texture, surface, matte, receiver, receiverColor, gap, smoothing, detail)
    }
}

private fun Writer.writeOriginalLightCompensation(v: OriginalLightCompensation) {
    float(v.amount)
    float(v.azimuth)
    float(v.elevation)
    float(v.ambient)
    float(v.depthStrength)
    bool(v.reverseDepth)
}
private fun Reader.readOriginalLightCompensation(): OriginalLightCompensation {
    val amount = float(0f, 1f, 0f)
    val azimuth = float(-180f, 180f, 45f)
    val elevation = float(0f, 90f, 45f)
    val ambient = float(.15f, 1f, .25f)
    val depthStrength = float(0f, 10f, 3f)
    val reverse = bool()
    return guard({ OriginalLightCompensation() }) {
        OriginalLightCompensation(amount, azimuth, elevation, ambient, depthStrength, reverse)
    }
}

private fun Writer.writeToneCurve(v: ToneCurve) {
    int(v.black)
    int(v.shadow)
    int(v.midtone)
    int(v.highlight)
    int(v.white)
}
private fun Reader.readToneCurve(): ToneCurve {
    val v = IntArray(5) { int(0, 255) }
    return guard({ ToneCurve() }) { ToneCurve(v[0], v[1], v[2], v[3], v[4]) }
}

private fun Writer.writeImageAdjustments(v: ImageAdjustments) {
    float(v.exposure)
    float(v.brightness)
    float(v.contrast)
    float(v.gamma)
    float(v.black)
    float(v.white)
    bool(v.autoLevels)
    float(v.shadows)
    float(v.highlights)
    float(v.saturation)
    float(v.warmth)
    float(v.tint)
    bool(v.grayscale)
    bool(v.invert)
    bool(v.despeckle)
    int(v.edgeSmooth)
    int(v.blur)
    float(v.sharpen)
    float(v.clarity)
    int(v.posterize)
    writeToneCurve(v.curve)
}
private fun Reader.readImageAdjustments(): ImageAdjustments {
    val exposure = float(-2f, 2f, 0f)
    val brightness = float(-1f, 1f, 0f)
    val contrast = float(-1f, 1f, 0f)
    val gamma = float(.25f, 4f, 1f)
    val black = float(0f, .49f, 0f)
    val white = float(.51f, 1f, 1f)
    val autoLevels = bool()
    val shadows = float(-1f, 1f, 0f)
    val highlights = float(-1f, 1f, 0f)
    val saturation = float(0f, 2f, 1f)
    val warmth = float(-1f, 1f, 0f)
    val tint = float(-1f, 1f, 0f)
    val grayscale = bool()
    val invert = bool()
    val despeckle = bool()
    val edgeSmooth = int(0, 64)
    val blur = int(0, 8)
    val sharpen = float(0f, 2f, 0f)
    val clarity = float(-1f, 2f, 0f)
    val posterize = int().let { if (it == 0 || it in 2..16) it else 0 }
    val curve = readToneCurve()
    return guard({ ImageAdjustments() }) {
        ImageAdjustments(exposure, brightness, contrast, gamma, black, white, autoLevels, shadows, highlights,
            saturation, warmth, tint, grayscale, invert, despeckle, edgeSmooth, blur, sharpen, clarity, posterize, curve)
    }
}

private fun Writer.writeMaskPoint(v: MaskPoint) {
    float(v.x)
    float(v.y)
}
private fun Reader.readMaskPoint(): MaskPoint? {
    val x = float(default = Float.NaN); val y = float(default = Float.NaN)
    return if (x.isFinite() && y.isFinite()) MaskPoint(x, y) else null
}

private fun Writer.writeMaskStroke(v: MaskStroke) {
    list(v.points) { element -> writeMaskPoint(element) }
    float(v.radius)
    bool(v.restore)
    bool(v.region)
}
/** A stroke that cannot be rebuilt (no usable points, bad radius) is dropped, not fatal. */
private fun Reader.readMaskStroke(): MaskStroke? {
    val points = list { readMaskPoint() }.filterNotNull()
    val radius = float(.5f, Float.MAX_VALUE, 1f)
    val restore = bool()
    val region = if (legacy) false else bool()
    return guard({ null }) { MaskStroke(points, radius, restore, region) }
}

private fun Writer.writeDepthStroke(v: DepthStroke) {
    list(v.points) { element -> writeMaskPoint(element) }
    float(v.radius)
    string(v.mode.name)
    float(v.strength)
    float(v.hardness)
    float(v.target)
}
private fun Reader.readDepthStroke(): DepthStroke? {
    val points = list { readMaskPoint() }.filterNotNull()
    val radius = float(.5f, Float.MAX_VALUE, 1f)
    val mode = enum(DepthBrush.entries.toTypedArray(), DepthBrush.RAISE)
    val strength = float(0f, 1f, .25f)
    val hardness = float(0f, 1f, .75f)
    val target = float(0f, 1f, .5f)
    return guard({ null }) { DepthStroke(points, radius, mode, strength, hardness, target) }
}

private fun Writer.writeDepthEdits(v: DepthEdits) {
    list(v.strokes) { element -> writeDepthStroke(element) }
    int(v.smoothingPasses)
    float(v.edgeThreshold)
    float(v.flatten)
    float(v.flattenTarget)
    float(v.low)
    float(v.high)
    float(v.gamma)
}
private fun Reader.readDepthEdits(): DepthEdits {
    val strokes = list { readDepthStroke() }.filterNotNull()
    val smoothing = int(0, 4)
    val edge = float(.01f, 1f, .15f)
    val flatten = float(0f, 1f, 0f)
    val flattenTarget = float(0f, 1f, .5f)
    val low = float(0f, 1f, 0f)
    val high = float(0f, 1f, 1f)
    val gamma = float(.25f, 4f, 1f)
    return guard({ DepthEdits(strokes = strokes) }) {
        DepthEdits(strokes, smoothing, edge, flatten, flattenTarget, low, high, gamma)
    }
}

private fun Writer.writePaper(v: Paper) {
    string(v.name)
    double(v.widthMm)
    double(v.heightMm)
}
private fun Reader.readPaper(): Paper? {
    val name = string(); val w = double(default = -1.0); val h = double(default = -1.0)
    return guard({ null }) { Paper(name, w, h) }
}

private fun Writer.writeStudioUiSnapshot(v: StudioUiSnapshot) {
    int(v.step)
    string(v.view.name)
    list(v.maskDraft) { element -> writeMaskStroke(element) }
    writeDepthEdits(v.depthDraft)
    bool(v.maskRestore)
    bool(v.maskOverlay)
    float(v.maskRadius)
    bool(v.maskRegion)
    string(v.depthMode.name)
    float(v.depthRadius)
    float(v.depthStrength)
    float(v.depthHardness)
    float(v.depthTarget)
    float(v.yaw)
    float(v.pitch)
    float(v.printWidthMm)
    float(v.safeBridgeWidthMm)
    string(v.cutterFormat.name)
    int(v.cutterFitChoice)
    double(v.cutterCustomWidthMm)
    double(v.cutterCustomHeightMm)
    double(v.cutterRollWidthMm)
    double(v.cutterEdgeMm)
    double(v.cutterOverlapMm)
    bool(v.cutterCutLines)
    bool(v.gcodeLaser)
    double(v.gcodeFeed)
    double(v.gcodeTravel)
    double(v.gcodePower)
    int(v.gcodePasses)
    double(v.gcodeSafeZ)
    double(v.gcodeCutZ)
    bool(v.paper != null); v.paper?.let { item -> writePaper(item) }
    double(v.customWidthMm)
    double(v.customHeightMm)
    bool(v.landscape)
    int(v.mountMode)
    double(v.boardWidthIn)
    double(v.boardHeightIn)
    double(v.borderIn)
}
private fun Reader.readStudioUiSnapshot(): StudioUiSnapshot = StudioUiSnapshot(
    step = int(0, 9),
    view = enum(WorkspaceView.entries.toTypedArray(), WorkspaceView.PREVIEW),
    maskDraft = list { readMaskStroke() }.filterNotNull(),
    depthDraft = readDepthEdits(),
    maskRestore = bool(),
    maskOverlay = bool(),
    maskRadius = float(.5f, Float.MAX_VALUE, 1f),
    maskRegion = if (legacy) true else bool(),
    depthMode = enum(DepthBrush.entries.toTypedArray(), DepthBrush.RAISE),
    depthRadius = float(.5f, Float.MAX_VALUE, 1f),
    depthStrength = float(0f, 1f, .25f),
    depthHardness = float(0f, 1f, .75f),
    depthTarget = float(0f, 1f, .5f),
    yaw = float(-360f, 360f, 35f),
    pitch = float(-360f, 360f, 20f),
    printWidthMm = float(50f, 1000f, 203.2f),
    safeBridgeWidthMm = float(.5f, 5f, 1.5f),
    cutterFormat = enum(CutterFormat.entries.toTypedArray(), CutterFormat.SVG),
    cutterFitChoice = int(-1, 1000),
    cutterCustomWidthMm = double(1.0, 100_000.0, 304.8),
    cutterCustomHeightMm = double(1.0, 100_000.0, 304.8),
    cutterRollWidthMm = double(1.0, 100_000.0, 304.8),
    cutterEdgeMm = double(0.0, 1000.0, 6.35),
    cutterOverlapMm = double(0.0, 1000.0, 10.0),
    cutterCutLines = bool(),
    gcodeLaser = bool(),
    gcodeFeed = double(1.0, 1_000_000.0, 1200.0),
    gcodeTravel = double(1.0, 1_000_000.0, 6000.0),
    gcodePower = double(0.0, 1_000_000.0, 1000.0),
    gcodePasses = int(1, 1000),
    gcodeSafeZ = double(-10_000.0, 10_000.0, 5.0),
    gcodeCutZ = double(-10_000.0, 10_000.0, -1.0),
    paper = if (bool()) readPaper() else null,
    customWidthMm = double(1.0, 100_000.0, 210.0),
    customHeightMm = double(1.0, 100_000.0, 297.0),
    landscape = bool(),
    mountMode = int(0, 10),
    boardWidthIn = double(0.1, 10_000.0, 24.0),
    boardHeightIn = double(0.1, 10_000.0, 36.0),
    borderIn = double(0.0, 10_000.0, 0.0),
)

private fun Writer.writeStencilSnapshot(v: StencilSnapshot, includeSource: Boolean) {
    if (includeSource) writeRgbaImage(v.source)
    string(v.mode.name)
    writeTonalParams(v.toneParams)
    writeColorParams(v.colorParams)
    bool(v.removeBackground)
    bool(v.depthAssistedBackground)
    writeLightingParams(v.lighting)
    writeLightingParams(v.flatLighting)
    writeOriginalLightCompensation(v.originalLightCompensation)
    writeImageAdjustments(v.sourceAdjustments)
    writeImageAdjustments(v.preparedAdjustments)
    list(v.maskStrokes) { element -> writeMaskStroke(element) }
    writeDepthEdits(v.depthEdits)
    // The removed brush-mark settings' slots: written as they defaulted, so the format does not change.
    bool(false)
    string("PROCEDURAL")
    int(2)
    string(v.paintMode.name)
    int(v.pickCount)
    string(v.savedCans)
    string(v.savedAllowed)
    bool(v.shownSheet != null); v.shownSheet?.let { item -> int(item) }
    bool(v.viewProcessedImage)
    list(v.keptUnused) { element -> int(element) }
    bool(v.depthRequested)
    list(v.lateColours) { element -> writeLateColour(element) }
}
/** Reads past the three brush-mark slots older and current checkpoints carry. */
private fun Reader.skipBrushMarks() { bool(); string(); int() }

private fun Reader.readStencilSnapshot(source: RgbaImage): StencilSnapshot = StencilSnapshot(
    source = source,
    mode = enum(SeparationMode.entries.toTypedArray(), SeparationMode.TONE),
    toneParams = readTonalParams(),
    colorParams = readColorParams(),
    removeBackground = bool(),
    depthAssistedBackground = bool(),
    lighting = readLightingParams(),
    flatLighting = readLightingParams(),
    originalLightCompensation = readOriginalLightCompensation(),
    sourceAdjustments = readImageAdjustments(),
    preparedAdjustments = readImageAdjustments(),
    maskStrokes = list { readMaskStroke() }.filterNotNull(),
    depthEdits = readDepthEdits(),
    paintMode = skipBrushMarks().run { enum(PaintMode.entries.toTypedArray(), PaintMode.FREE) },
    pickCount = int(),
    savedCans = string(),
    savedAllowed = string(),
    shownSheet = if (bool()) int() else null,
    viewProcessedImage = bool(),
    keptUnused = list { int() },
    depthRequested = bool(),
    lateColours = list { readLateColour() },
)

private fun Writer.writeCrop(v: CropRect) {
    int(v.x0); int(v.y0); int(v.x1); int(v.y1)
}
/** The crop tail; a box that is empty or inverted is dropped rather than failing the whole checkpoint. */
private fun Reader.readCrop(): CropRect? {
    val x0 = int(); val y0 = int(); val x1 = int(); val y1 = int()
    return if (x0 >= 0 && y0 >= 0 && x1 > x0 && y1 > y0) CropRect(x0, y0, x1, y1) else null
}

private fun Writer.writeLateColour(v: LateColour) {
    int(v.sheet)
    int(v.color)
    int(v.width)
    int(v.height)
    string(v.mask)
}
private fun Reader.readLateColour(): LateColour = LateColour(
    sheet = int(),
    color = int(),
    width = int(),
    height = int(),
    mask = string(),
)

