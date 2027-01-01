package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.hereliesaz.stencilartist.core.ColorParams
import com.hereliesaz.stencilartist.core.ColorSeparator
import com.hereliesaz.stencilartist.core.CropRect
import com.hereliesaz.stencilartist.core.Framing
import com.hereliesaz.stencilartist.core.Overspray
import com.hereliesaz.stencilartist.core.PaletteColor
import com.hereliesaz.stencilartist.core.Tones
import com.hereliesaz.stencilartist.core.Base
import com.hereliesaz.stencilartist.core.ReliefScene
import com.hereliesaz.stencilartist.core.DepthLighting
import com.hereliesaz.stencilartist.core.DepthEdits
import com.hereliesaz.stencilartist.core.LightingParams
import com.hereliesaz.stencilartist.core.OriginalLightCompensation
import com.hereliesaz.stencilartist.core.LoadingNotice
import com.hereliesaz.stencilartist.core.IslandPlanner
import com.hereliesaz.stencilartist.core.SoftGradientZones
import com.hereliesaz.stencilartist.core.SubjectColours
import com.hereliesaz.stencilartist.core.RgbaImage
import com.hereliesaz.stencilartist.core.VirtualPaintEvidence
import com.hereliesaz.stencilartist.core.MaskCorrections
import com.hereliesaz.stencilartist.core.MaskStroke
import com.hereliesaz.stencilartist.core.RegionPaintConstraint
import com.hereliesaz.stencilartist.core.constrainRegions
import com.hereliesaz.stencilartist.core.regionPaintTargets
import com.hereliesaz.stencilartist.core.ManualCutStroke
import com.hereliesaz.stencilartist.core.applyManualCuts
import com.hereliesaz.stencilartist.core.cutStrokeIdentity
import com.hereliesaz.stencilartist.core.ImageAdjustments
import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.TonalParams
import com.hereliesaz.stencilartist.core.ProtectedAreas
import com.hereliesaz.stencilartist.core.TonalSeparator
import com.hereliesaz.stencilartist.core.paint.Can
import com.hereliesaz.stencilartist.core.paint.CanFilter
import com.hereliesaz.stencilartist.core.paint.PaintCatalogue
import com.hereliesaz.stencilartist.core.paint.PaintMode
import com.hereliesaz.stencilartist.core.paint.PaintPersistence
import com.hereliesaz.stencilartist.core.paint.PaintPlan
import com.hereliesaz.stencilartist.core.paint.Selection
import com.hereliesaz.stencilartist.core.paint.ShoppingItem
import com.hereliesaz.stencilartist.core.paint.SnappedLayer
import com.hereliesaz.stencilartist.core.paint.UserBarcodes
import com.hereliesaz.stencilartist.core.paint.UserCanColours
import com.hereliesaz.stencilartist.core.paint.displayName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.TimeSource

/** How the subject is split into sheets: by brightness or by colour distance, with arbitrary paint colours. */
enum class SeparationMode { TONE, COLOUR }

/** Nominal retained-stock connection requested from the island planner, in working pixels. */
internal const val NOMINAL_BRIDGE_PIXELS = 2

/**
 * Everything the screen shows, and the one place it changes. The stencil is re-made whenever the
 * image or a parameter changes, off the main thread where the platform has one to spare, and a
 * run that has been overtaken is cancelled, not finished.
 */
class StencilState(
    private val scope: CoroutineScope,
    private val isolator: SubjectIsolator,
    private val depthEstimator: DepthEstimator,
    private val catalogueLoader: CatalogueLoader,
    private val store: KeyValueStore = MemoryStore(),
) {

    /** The opened image, or null before one is opened. */
    var source: RgbaImage? by mutableStateOf(null)
        private set

    /** Which separator makes the sheets. Each mode keeps its own settings, so switching back loses nothing. */
    var mode: SeparationMode by mutableStateOf(SeparationMode.TONE)
        private set

    /** Persisted algorithm selection; old projects keep their original geometry. */
    var progressive: Boolean by mutableStateOf(false)
        private set

    /**
     * Authored sheet locks: distinct from view-only hiding and from the palette editor's selection. A lock stops
     * that sheet being repainted, moved, removed (also by asking for fewer layers) or hand-cut; what would re-match or
     * re-order every paint (the separator, the paint order, the cans) is refused while any sheet is locked. It does not freeze
     * its openings: settings that make the stencil again still reshape every sheet.
     */
    var lockedSheets: Set<Int> by mutableStateOf(emptySet())
        private set

    /** The settings of the tonal separator, used in [SeparationMode.TONE]. */
    var toneParams: TonalParams by mutableStateOf(TonalParams(base = Base.DARK))
        private set

    /** The settings of the colour separator, used in [SeparationMode.COLOUR]. */
    var colorParams: ColorParams by mutableStateOf(ColorParams())
        private set

    /** How many sheets the active mode is asked for; a colour image with fewer colours makes fewer. */
    val sheetCount: Int get() = if (mode == SeparationMode.TONE) toneParams.sheets else colorParams.sheets

    /** The most sheets the active mode can be asked for. */
    val maxSheets: Int get() = if (mode == SeparationMode.TONE) TonalParams.MAX_SHEETS else ColorParams.MAX_SHEETS

    /** Median-filter side of the active mode. */
    val smoothing: Int get() = if (mode == SeparationMode.TONE) toneParams.smoothing else colorParams.smoothing

    /** Edge-closing side of the active mode. */
    val closing: Int get() = if (mode == SeparationMode.TONE) toneParams.closing else colorParams.closing

    /**
     * Printed width. It matters when files are generated, not when the stencil is made: changing it never
     * remakes anything. The next stencil made for another reason reinforces its islands for this width; the
     * Check view always uses the live width.
     */
    var printWidthMm: Double = 203.2
        private set

    fun updatePrintWidth(next: Double) {
        if (!next.isFinite() || next <= 0.0 || next == printWidthMm) return
        printWidthMm = next
    }

    /** Whether the stencil suggests where to overspray, and how many in-between layers that stands for. */
    var overspray: Boolean by mutableStateOf(false)
        private set
    var overspraySteps: Int by mutableStateOf(Overspray.DEFAULT_STEPS)
        private set

    fun useOverspray(on: Boolean) {
        if (overspray == on) return
        overspray = on
        remake(settle = false, restoring = true)
    }

    fun setOversprayLayers(steps: Int) {
        val next = steps.coerceIn(Overspray.MIN_STEPS, Overspray.MAX_STEPS)
        if (overspraySteps == next) return
        overspraySteps = next
        if (overspray) remake(settle = true, restoring = true)
    }

    // --- Paint: making the layers real cans -------------------------------------------------------

    /**
     * Where the colour sheets' colours come from. Only [SeparationMode.COLOUR] uses it; like the
     * tone and colour settings it is kept when the mode is switched away and back.
     */
    var paintMode: PaintMode by mutableStateOf(PaintMode.FREE)
        private set

    /** How many layers [PaintMode.PICK_FOR_ME] asks for. */
    var pickCount: Int by mutableStateOf(4)
        private set

    /** The subject's own colours, simplified ([SubjectColours]); offered wherever paint is chosen. */
    var pictureColours: List<Int> by mutableStateOf(emptyList())
        private set
    private var pictureColoursSource: RgbaImage? = null

    /** Whether a tried colour has been kept on the made sheets, which the palette slots do not show. */
    val hasKeptColours: Boolean get() = lateColours.isNotEmpty()

    /** The brands and lines [PaintMode.PICK_FOR_ME] may use, as [CanFilter] entries; empty allows all. */
    var allowed: Set<String> by mutableStateOf(emptySet())
        private set

    /** The cans the user chose for [PaintMode.MY_CANS], in the order chosen. Every one has a colour value. */
    var selected: List<Can> by mutableStateOf(emptyList())
        private set

    /** Barcodes the user taught the app; consulted before the catalogue by [addCanByBarcode]. */
    var userBarcodes: UserBarcodes by mutableStateOf(UserBarcodes.EMPTY)
        private set

    /** Approximate can RGB values this user entered locally, never added to bundled paint data. */
    var userCanColours: UserCanColours by mutableStateOf(UserCanColours.EMPTY)
        private set

    /** The most recent unrecognized barcode; picker can associate it with a catalogue can. */
    var unknownBarcode: String? by mutableStateOf(null)
        private set

    /** The last scan result, independent of stencil-generation messages. */
    var barcodeNote: String? by mutableStateOf(null)
        private set

    /** The paint catalogue, null until it is first needed and has loaded. */
    var catalogue: PaintCatalogue? by mutableStateOf(null)
        private set

    /** True while the catalogue is loading. */
    var catalogueLoading: Boolean by mutableStateOf(false)
        private set

    /** Why the catalogue could not be loaded, worded for the user, or null. */
    var catalogueError: String? by mutableStateOf(null)
        private set

    /** The most layers [PaintMode.PICK_FOR_ME] can ask for: the distinct colours among the allowed cans. */
    var pickMax: Int by mutableStateOf(1)
        private set

    /** The sheets of the current stencil as cans, in paint order; empty unless the stencil was made from cans. */
    var paintLayers: List<SnappedLayer> by mutableStateOf(emptyList())
        private set

    /** Colours (24-bit RGB) of unused layers the user chose to keep on the lists. */
    var keptUnused: Set<Int> by mutableStateOf(emptySet())
        private set

    /** Whether the current stencil is made from cans: Colour mode with a paint mode other than free. */
    val snapped: Boolean get() = mode == SeparationMode.COLOUR && paintMode.snapped

    /** The layer count the screen shows: the layers actually used (plus those kept), not the count asked for. */
    val layersUsed: Int get() = PaintPlan.layerCount(paintLayers, keptUnused)

    private var catalogueJob: Job? = null
    /** Unmodified catalogue to restore the maker's RGB or missing-colour state on clearing a user value. */
    private var bundledCatalogue: PaintCatalogue? = null
    private var savedCans by mutableStateOf("")
    private var savedAllowed by mutableStateOf("")

    init {
        // Brands and cans are text keys until the catalogue is there to resolve them (see ensureCatalogue).
        paintMode = store.get(KEY_MODE)?.let { name -> PaintMode.entries.firstOrNull { it.name == name } } ?: PaintMode.FREE
        pickCount = store.get(KEY_PICK)?.toIntOrNull()?.coerceIn(1, ColorParams.MAX_SHEETS) ?: 4
        savedCans = store.get(KEY_CANS).orEmpty()
        savedAllowed = store.get(KEY_ALLOWED).orEmpty()
        userBarcodes = store.get(KEY_BARCODES)?.let(UserBarcodes::decode) ?: UserBarcodes.EMPTY
        userCanColours = store.get(KEY_USER_COLOURS)?.let(UserCanColours::decode) ?: UserCanColours.EMPTY
    }

    /**
     * Loads the catalogue if it is not loaded or loading. It is read on first need, not at start, so
     * a session that never uses cans never fetches it. When it arrives the saved cans and brands are
     * resolved through it (what it no longer has is dropped) and, if the stencil is made from cans,
     * the stencil is made again.
     */
    fun ensureCatalogue() {
        if (catalogue != null || catalogueJob?.isActive == true) return
        val recoveringFromFailure = catalogueError != null
        catalogueLoading = true
        catalogueError = null
        catalogueJob = scope.launch {
            try {
                val bundled = catalogueLoader.loadPaintCatalogue()
                bundledCatalogue = bundled
                val loaded = bundled.withUserColours(userCanColours)
                selected = PaintPersistence.decodeCans(savedCans, loaded).filter { it.rgb != null }
                allowed = PaintPersistence.decodeAllowed(savedAllowed, loaded)
                catalogue = loaded
                pickMax = pickLimit(loaded, allowed)
                pickCount = pickCount.coerceAtMost(pickMax)
                // A failed load can leave a free-colour fallback, or one still being computed.
                // A successful retry must replace either, even before a fallback has rendered.
                if (recoveringFromFailure && snapped && source != null) remake(settle = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                catalogueError = (error as? CatalogueUnavailableException)?.message ?: "The paint catalogue couldn't be loaded."
            } finally {
                catalogueLoading = false
            }
        }
    }

    private fun pickLimit(of: PaintCatalogue, filter: Set<String>): Int =
        PaintPlan.availableColours(of, filter).coerceIn(1, ColorParams.MAX_SHEETS)

    /** Chooses where the colour sheets' colours come from and makes the stencil again. */
    fun selectPaintMode(next: PaintMode) {
        if (next == paintMode) return
        if (mode == SeparationMode.COLOUR && refuseRepaint()) return
        paintMode = next
        store.put(KEY_MODE, next.name)
        if (next.snapped) ensureCatalogue()
        if (mode == SeparationMode.COLOUR) changedParams(sheetCount)
    }

    /** Sets how many layers [PaintMode.PICK_FOR_ME] asks for, within what the allowed cans can supply. */
    fun choosePickCount(count: Int) {
        val next = count.coerceIn(1, pickMax)
        if (next == pickCount) return
        if (snapped && paintMode == PaintMode.PICK_FOR_ME && refuseRepaint()) return
        pickCount = next
        store.put(KEY_PICK, next.toString())
        if (snapped && paintMode == PaintMode.PICK_FOR_ME) changedParams(sheetCount)
    }

    private fun changeAllowed(next: Set<String>) {
        val cat = catalogue ?: return
        if (snapped && paintMode == PaintMode.PICK_FOR_ME && refuseRepaint()) return
        allowed = next
        savedAllowed = PaintPersistence.encodeAllowed(next)
        store.put(KEY_ALLOWED, savedAllowed)
        pickMax = pickLimit(cat, next)
        pickCount = pickCount.coerceAtMost(pickMax)
        if (snapped && paintMode == PaintMode.PICK_FOR_ME) changedParams(sheetCount)
    }

    /** Taps a brand chip of the Pick for me filter. */
    fun toggleBrand(brand: String) = changeAllowed(CanFilter.toggleBrand(allowed, brand))

    /** Taps a line chip of the Pick for me filter. */
    fun toggleLine(brand: String, line: String) {
        val cat = catalogue ?: return
        changeAllowed(CanFilter.toggleLine(allowed, cat, brand, line))
    }

    /** "All": every brand and line is allowed again. */
    fun allowAll() = changeAllowed(emptySet())

    /** False when a lock refuses the change. */
    private fun changeSelected(next: List<Can>): Boolean {
        if (snapped && paintMode == PaintMode.MY_CANS && refuseRepaint()) return false
        selected = next
        savedCans = PaintPersistence.encodeCans(next)
        store.put(KEY_CANS, savedCans)
        if (snapped && paintMode == PaintMode.MY_CANS) changedParams(sheetCount)
        return true
    }

    /**
     * Adds [can] to the chosen cans, or removes it if it is chosen. A can with no colour value
     * cannot be a layer and is refused with a message.
     */
    fun toggleCan(can: Can) {
        if (can in selected) removeCan(can)
        else if (can.rgb == null) message = "${can.name} has no colour value, so it can't be a layer."
        else changeSelected(selected + can)
    }

    /** Removes [can] from the chosen cans. */
    fun removeCan(can: Can) {
        if (can in selected) changeSelected(selected - can)
    }

    /** Clears the chosen cans. */
    fun clearCans() {
        if (selected.isNotEmpty()) changeSelected(emptyList())
    }

    /**
     * Give a catalogue can a locally supplied approximation. The app never modifies the bundled
     * catalogue or claims this RGB came from the maker. Every catalogue lookup, selected can,
     * scanner result and paint-matching index immediately sees the same updated colour.
     */
    fun saveCanColour(can: Can, argb: Int) {
        val bundled = bundledCatalogue ?: return
        if (bundled.byKey(can.canKey) == null) return
        if (snapped && refuseRepaint()) return
        try {
            applyCanColours(userCanColours.withColour(can.canKey, argb), bundled)
            message = "Saved your colour for ${can.displayName}."
        } catch (invalid: IllegalArgumentException) {
            message = "Enter a valid opaque colour for this can."
        }
    }

    /** Clear a user-assigned colour and restore the catalogue's original RGB (or missing value). */
    fun clearCanColour(can: Can) {
        val bundled = bundledCatalogue ?: return
        if (userCanColours.colourFor(can.canKey) == null) return
        if (snapped && refuseRepaint()) return
        applyCanColours(userCanColours.withoutColour(can.canKey), bundled)
        message = "Cleared your colour for ${can.displayName}."
    }

    /** Rebuild all catalogue indexes and selection references from the original data. */
    private fun applyCanColours(next: UserCanColours, bundled: PaintCatalogue) {
        userCanColours = next
        store.put(KEY_USER_COLOURS, next.encode())
        val updated = bundled.withUserColours(next)
        catalogue = updated
        selected = PaintPersistence.decodeCans(savedCans, updated).filter { it.rgb != null }
        // A removed last known colour cannot remain secretly selected and reappear on the next load.
        savedCans = PaintPersistence.encodeCans(selected)
        store.put(KEY_CANS, savedCans)
        pickMax = pickLimit(updated, allowed)
        pickCount = pickCount.coerceAtMost(pickMax)
        if (snapped && source != null) changedParams(sheetCount)
    }

    /** Keeps (or stops keeping) an unused layer of colour [rgb] on the paint list and in the print PDF's shopping list. */
    fun keepUnused(rgb: Int, keep: Boolean) {
        val colour = rgb and 0xFFFFFF
        keptUnused = if (keep) keptUnused + colour else keptUnused - colour
    }

    /**
     * The shopping list for an export of [sheet] (a sheet index; null for every sheet), for the
     * print PDF: empty unless the stencil is made from cans, and without unused layers the user
     * has not kept.
     */
    fun shoppingFor(sheet: Int?): List<ShoppingItem> =
        if (!snapped) emptyList() else PaintPlan.shopping(paintLayers, sheet?.let(::listOf), keptUnused)

    // --- Barcode scanner -------------------------------------------------------------------------

    /**
     * Resolves a valid scanned or typed [gtin] through learned barcodes and the catalogue.
     * Recognized cans are added, never toggled off by repeated scans. Unknown codes remain in
     * [unknownBarcode] until identified in the can picker. Colourless cans cannot form layers.
     */
    fun addCanByBarcode(gtin: String) {
        unknownBarcode = null
        barcodeNote = "Looking up $gtin…"
        ensureCatalogue()
        scope.launch {
            catalogueJob?.join()
            val cat = catalogue ?: run {
                barcodeNote = catalogueError ?: "The paint catalogue isn't available."
                message = barcodeNote
                return@launch
            }
            val can = cat.resolve(gtin, userBarcodes)
            when {
                can == null -> {
                    unknownBarcode = gtin
                    barcodeNote = "Barcode $gtin isn't in the catalogue. Find its can below to remember it."
                }
                can in selected -> barcodeNote = "${can.displayName} is already chosen."
                can.rgb == null -> barcodeNote = "${can.displayName} has no colour value, so it can't be a layer."
                else -> barcodeNote = if (changeSelected(selected + can)) "Added ${can.displayName}." else message
            }
            message = barcodeNote
        }
    }

    /**
     * Stores [gtin] as belonging to [can], overriding a catalogue match on future reads.
     * A successful association is immediately resolved again to select the can when possible.
     */
    fun learnBarcode(gtin: String, can: Can) {
        try {
            userBarcodes = userBarcodes.learn(gtin, can.canKey)
            store.put(KEY_BARCODES, userBarcodes.encode())
            if (unknownBarcode == gtin) unknownBarcode = null
            addCanByBarcode(gtin)
        } catch (refused: IllegalArgumentException) {
            barcodeNote = "That isn't a valid barcode."
            message = barcodeNote
        }
    }

    /**
     * Whether the background is removed before the stencil is made, so the base sheet is the
     * subject's silhouette and not the whole frame. On by default, as in GraffitiXR. An image that
     * arrives with transparency is taken as already cut out and left alone.
     */
    var removeBackground: Boolean by mutableStateOf(true)
        private set

    /** Depth helps uncertain U²-Net boundaries, using a model downloaded only when needed. */
    var depthAssistedBackground: Boolean by mutableStateOf(true)
        private set

    /** Changes to light and depth modify the base image before stencil separation. */
    var lighting: LightingParams by mutableStateOf(LightingParams())
        private set

    /** Separate flat-mode settings retain their own defaults and do not overwrite scene lights. */
    var flatLighting: LightingParams by mutableStateOf(LightingParams(elevation = 35f, intensity = 1f,
        ambient = .18f, flatMatteMix = .65f))
        private set

    /** One assumed photographic light, shared by both textured lighting modes. */
    var originalLightCompensation by mutableStateOf(OriginalLightCompensation())
        private set

    /** The current relief scene, available only for the current generation's orbit preview. */
    var reliefScene: ReliefScene? by mutableStateOf(null)
        private set

    var viewProcessedImage: Boolean by mutableStateOf(false)
        private set

    /** Source adjustments alter the isolated image or its scene skin, not model inference. */
    var sourceAdjustments: ImageAdjustments by mutableStateOf(ImageAdjustments())
        private set

    /** Prepared adjustments run after all lighting modes, before every separator. */
    var preparedAdjustments: ImageAdjustments by mutableStateOf(ImageAdjustments())
        private set

    /** Update one non-destructive stack without changing the other. */
    fun updateSourceAdjustments(next: ImageAdjustments) {
        if (next == sourceAdjustments) return
        sourceAdjustments = next
        remake(settle = true)
    }

    fun updatePreparedAdjustments(next: ImageAdjustments) {
        if (next == preparedAdjustments) return
        preparedAdjustments = next
        remake(settle = true)
    }

    // Inferred depth is read-only to callers; never feed corrected depth into segmentation.
    private var depthMap: FloatArray? by mutableStateOf(null)
    val inferredDepth: FloatArray? get() = lightDepth ?: depthMap

    /** The subject's own depth, read for lighting, and the cut-out it was read from. */
    private var lightDepth: FloatArray? by mutableStateOf(null)
    private var lightDepthFor: RgbaImage? = null

    /** Current corrected subject, before RGB filters, for mask-aware depth editing. */
    var depthSubject: RgbaImage? by mutableStateOf(null)
        private set

    /** Non-destructive edits are scoped to one source image. */
    var depthEdits: DepthEdits by mutableStateOf(DepthEdits())
        private set

    /** Explicitly request inference, even when both lighting modes are off. */
    fun requestDepth() {
        if (busy || source == null || depthMap != null) return
        depthRequested = true
        depthAttempted = false
        depthError = null
        remake(settle = false, requestDepth = true)
    }

    /** Commit the draft once; never regenerate on brush motion. */
    fun updateDepthEdits(expectedSource: RgbaImage, next: DepthEdits) {
        if (source !== expectedSource || depthMap == null || next == depthEdits) return
        depthEdits = next.copy(strokes = next.strokes.map { it.copy(points = it.points.toList()) })
        remake(settle = false)
    }

    private var depthAttempted = false
    private var depthError: String? = null

    /** The prepared image (masked, adjusted and lit) the current stencil was separated from; null while pending. */
    var prepared: RgbaImage? by mutableStateOf(null)
        private set
    /** Full-source evidence survives masking, light and count changes; never a physical cut. */
    var sourceVirtualEvidence: VirtualPaintEvidence? by mutableStateOf(null)
        private set
    /** Committed evaluated fine features, paired with [prepared] and [frame], not export geometry. */
    var preparedVirtualEvidence: VirtualPaintEvidence? by mutableStateOf(null)
        private set
    private var processed: RgbaImage?
        get() = prepared
        set(value) { prepared = value }

    /** [source] with its background removed, once that has been done and found a subject. */
    private var cutOut: RgbaImage? = null

    /** Automatic, unlit mask baseline for the manual editor, published for the current source. */
    var automaticMask: RgbaImage? by mutableStateOf(null)
        private set

    /** Committed corrections survive inference setting changes, but not a new source. */
    var maskStrokes: List<MaskStroke> by mutableStateOf(emptyList())
        private set

    /**
     * Areas the artist has painted to protect, in source pixels. Depth lighting does not smooth them, the layers
     * keep their fine detail and bridges are routed around them. Committed strokes survive setting changes.
     */
    var protectStrokes: List<MaskStroke> by mutableStateOf(emptyList())
        private set

    /** Replace the protected areas (paint, erase, or an empty list to clear) and remake. */
    fun updateProtect(strokes: List<MaskStroke>) {
        if (source == null || strokes == protectStrokes) return
        protectStrokes = strokes.map { it.copy(points = it.points.toList()) }
        remake(settle = false)
    }

    /** Commit a batch of brush edits; regeneration immediately invalidates the old stencil. */
    fun updateMaskEdits(expectedSource: RgbaImage, strokes: List<MaskStroke>) {
        if (source !== expectedSource || !removeBackground || strokes == maskStrokes) return
        maskStrokes = strokes.map { it.copy(points = it.points.toList()) }
        remake(settle = false)
    }

    /**
     * The crop box, in source pixels. Everything outside it is background: removed with the subject's background,
     * never given a sheet and never printed. Null keeps the whole picture.
     */
    var crop: CropRect? by mutableStateOf(null)
        private set

    /**
     * Where the stencil sits in [source]: the picture trimmed to what is actually drawn (inside the [crop], plus a
     * small margin). Empty space is never part of it, so every sheet, print size, tile and export covers the subject
     * alone. Null while the stencil is the whole picture, or not made yet.
     */
    var frame: CropRect? by mutableStateOf(null)
        private set

    /** Set or clear (null) the crop box; it is held to the picture, and drawing it again replaces it. */
    fun updateCrop(next: CropRect?) {
        val image = source ?: return
        val held = next?.within(image.width, image.height)?.takeUnless { it.isWhole(image.width, image.height) }
        if (held == crop) return
        crop = held
        remake(settle = true)
    }

    /** Whether the model has been asked about [source]; it is not asked again until the person asks for another try. */
    private var isolationTried = false
    /** Why that try gave no answer (a failed download, say); null when it answered. */
    private var isolationFailure: String? = null

    /** The stencil made from the masked, optionally relit source with the active mode's settings, or null while pending. */
    var separation: Separation? by mutableStateOf(null)
        private set

    /** Display-only initial composite. It is never a committed separation or an export input. */
    var provisionalComposite: ImageBitmap? by mutableStateOf(null)
        private set

    /** The colours in [provisionalComposite], so the swatches name what is on screen while the stencil is made. */
    var provisionalColours: List<Int> by mutableStateOf(emptyList())
        private set

    /** The sheet on show, as an index into the separation's sheets; null shows the finished piece. */
    var shownSheet: Int? by mutableStateOf(null)
        private set

    /** Processing state. Every generation runs without a modal: progress is shown in place, over the picture. */
    var loadingNotice: LoadingNotice by mutableStateOf(LoadingNotice())
        private set

    /** Actual processing state. */
    val busy: Boolean get() = loadingNotice.processing

    /**
     * Processing is running. The picture stays on screen and interaction is not blocked; [busy] is
     * still true, so exports stay disabled and the pending (or stale) stencil is never exportable.
     * The workspace shows [processingProgress] in place.
     */
    val updating: Boolean get() = loadingNotice.updating

    /**
     * Fraction of completed processing stages (depth, masking, relighting, separation,
     * finishing). Determinate milestones, not a guess at elapsed runtime.
     */
    var processingProgress: Float by mutableFloatStateOf(0f)
        private set

    /**
     * Why the last generation made no stencil; null while one is running or after one succeeded. Unlike
     * [message] it stays until the stencil is made again.
     */
    var failure: String? by mutableStateOf(null)
        private set

    /** Something that went wrong, worded for the user; null when nothing has. */
    var message: String? by mutableStateOf(null)
        private set

    /** The message the last generation's notes made, which may recur on every run; other messages are answers. */
    internal var repeatableNote: String? = null
        private set

    /** Persist whether depth was explicitly requested even without enabled lighting. */
    private var depthRequested by mutableStateOf(false)
    private var lateColours: List<LateColour> by mutableStateOf(emptyList())
    /** The made sheets' colours before any paint was put on them: what the stencil is cut by. */
    private var cutColours: List<Int> by mutableStateOf(emptyList())
    /** How much of the picture has each tone, as the tone separator sees it; null until split by tone. */
    var toneHistogram: IntArray? by mutableStateOf(null)
        private set
    /** Whether the darkest tone is the base sheet. */
    var toneDark: Boolean by mutableStateOf(true)
        private set

    /** Where each sheet's tone sits, darkest first: as placed by hand, else where the picture puts them. */
    val tonePeaks: List<Int>
        get() = toneParams.peaks?.takeIf { it.size == toneParams.sheets }
            ?: toneHistogram?.let { TonalSeparator.peaksOf(it, toneParams.sheets) }.orEmpty()

    /** Moves the [rank]th tone from the dark end to [level], stopping short of its neighbours. */
    fun setTonePeak(rank: Int, level: Int) {
        val peaks = tonePeaks
        if (rank !in peaks.indices) return
        val low = if (rank == 0) 0 else peaks[rank - 1] + 1
        val high = if (rank == peaks.lastIndex) 255 else peaks[rank + 1] - 1
        update(toneParams.copy(peaks = peaks.toMutableList().also { it[rank] = level.coerceIn(low, high) }))
    }

    /** Colours chosen with the project, still waiting for the first stencil to be painted with them. */
    private var chosenPaints: List<Int>? = null
    var workspaceWarning: String? by mutableStateOf(null)
        internal set
    var workspaceSaved: Boolean by mutableStateOf(false)
        internal set

    /** Explicit local paint assignments are replayed from source, independent of sheet order. */
    var regionPaintConstraints: List<RegionPaintConstraint> by mutableStateOf(emptyList())
        private set

    fun assignRegionPaint(x: Int, y: Int, color: Int) {
        val image = source ?: return
        if (busy || !progressive || snapped || x !in 0 until image.width || y !in 0 until image.height ||
            image.pixels[y * image.width + x] ushr 24 == 0) return
        val next = regionPaintConstraints.filterNot { it.x == x && it.y == y } + RegionPaintConstraint(x, y, color)
        if (next == regionPaintConstraints) return
        regionPaintConstraints = next
        remake(settle = true)
    }

    /** Remove the last authored assignment without discarding other regions. */
    fun removeLastRegionPaintConstraint() {
        if (regionPaintConstraints.isEmpty()) return
        regionPaintConstraints = regionPaintConstraints.dropLast(1)
        remake(settle = true)
    }

    fun clearRegionPaintConstraints() {
        if (regionPaintConstraints.isEmpty()) return
        regionPaintConstraints = emptyList()
        remake(settle = true)
    }

    /** Manual cuts are authored state, not cached masks or view annotations. */
    var manualCuts: List<ManualCutStroke> by mutableStateOf(emptyList())
        private set

    fun editCut(expected: Separation, sheet: Int, stroke: MaskStroke) {
        if (busy || separation !== expected || sheet !in expected.sheets.indices || stroke.region) return
        if (refuseLocked(sheet)) return
        if (expected.sheets.size > 16) {
            fail("Manual cuts work up to 16 layers.")
            return
        }
        // Cuts are matched to the colour a sheet was cut as, whatever it is painted now.
        val color = cutColours.getOrNull(sheet) ?: expected.sheets[sheet].color
        if (cutColours.count { it == color } != 1) {
            fail("Choose a uniquely coloured sheet before editing its cuts.")
            return
        }
        val image = source ?: return
        val identity = expected.cutStrokeIdentity(image, frame, sheet, stroke)
        if (identity.isEmpty()) return
        manualCuts = manualCuts + ManualCutStroke(color, stroke.copy(points = stroke.points.toList()), identity)
        remake(settle = true)
    }

    /** Remove the last authored cut even if a conflict prevents evaluation. */
    fun removeLastManualCut() {
        if (manualCuts.isEmpty()) return
        manualCuts = manualCuts.dropLast(1)
        remake(settle = true)
    }

    fun clearManualCuts() {
        if (manualCuts.isEmpty()) return
        manualCuts = emptyList()
        remake(settle = true)
    }

    /** Capture authored state, never a pending generation or stale export. */
    internal fun checkpoint(): StencilSnapshot? {
        val image = source ?: return null
        return StencilSnapshot(
            source = image,
            mode = mode,
            progressive = progressive,
            regionPaintConstraints = regionPaintConstraints,
            manualCuts = manualCuts,
            lockedSheets = lockedSheets,
            toneParams = toneParams,
            colorParams = colorParams,
            removeBackground = removeBackground,
            depthAssistedBackground = depthAssistedBackground,
            lighting = lighting,
            flatLighting = flatLighting,
            originalLightCompensation = originalLightCompensation,
            sourceAdjustments = sourceAdjustments,
            preparedAdjustments = preparedAdjustments,
            maskStrokes = maskStrokes,
            crop = crop,
            protectStrokes = protectStrokes,
            depthEdits = depthEdits,
            paintMode = paintMode,
            pickCount = pickCount,
            savedCans = savedCans,
            savedAllowed = savedAllowed,
            shownSheet = shownSheet,
            viewProcessedImage = viewProcessedImage,
            lateColours = lateColours,
            depthRequested = depthRequested || depthMap != null,
            keptUnused = keptUnused.toList(),
            overspray = overspray,
            overspraySteps = overspraySteps,
        )
    }

    /** Restore validated authoring state before starting exactly one new generation. */
    internal fun restoreCheckpoint(saved: StencilSnapshot, widthMm: Double = printWidthMm) {
        require(widthMm.isFinite() && widthMm > 0.0)
        printWidthMm = widthMm
        if (source !== saved.source) {
            depthMap = null
            lightDepth = null
            lightDepthFor = null
            depthAttempted = false
            depthError = null
            forgetIsolation()
        }
        preparedCache = null
        separationCache = null
        fineCache = null
        sourceFineKey = null
        sourceVirtualEvidence = null
        preparedVirtualEvidence = null
        cacheStats.reset()
        source = saved.source
        mode = saved.mode
        progressive = saved.progressive
        regionPaintConstraints = saved.regionPaintConstraints
        manualCuts = saved.manualCuts
        lockedSheets = saved.lockedSheets
        toneParams = saved.toneParams
        colorParams = saved.colorParams
        removeBackground = saved.removeBackground
        depthAssistedBackground = saved.depthAssistedBackground
        lighting = saved.lighting
        flatLighting = saved.flatLighting
        originalLightCompensation = saved.originalLightCompensation
        sourceAdjustments = saved.sourceAdjustments
        preparedAdjustments = saved.preparedAdjustments
        maskStrokes = saved.maskStrokes
        crop = saved.crop
        frame = null // derived from the stencil of the source that made it; this one is made again
        protectStrokes = saved.protectStrokes
        depthEdits = saved.depthEdits
        paintMode = saved.paintMode
        pickCount = saved.pickCount
        savedCans = saved.savedCans
        savedAllowed = saved.savedAllowed
        shownSheet = saved.shownSheet
        viewProcessedImage = saved.viewProcessedImage
        depthRequested = saved.depthRequested
        lateColours = saved.lateColours
        keptUnused = saved.keptUnused.toSet()
        overspray = saved.overspray
        overspraySteps = saved.overspraySteps
        remake(settle = false, requestDepth = depthRequested, restoring = true, blocking = true)
    }

    /**
     * Undo and redo land here: every authored setting of [saved] becomes current and one new stencil is
     * made, keeping the picture on screen meanwhile. A snapshot of another image reopens that image.
     * Which sheet is shown, and whether depth was loaded, are views, not edits, and are kept.
     */
    internal fun applyEdit(saved: StencilSnapshot) {
        if (saved.source !== source) {
            restoreCheckpoint(saved.copy(shownSheet = null, viewProcessedImage = viewProcessedImage))
            return
        }
        if (saved.depthAssistedBackground != depthAssistedBackground) {
            forgetIsolation()
        }
        mode = saved.mode
        progressive = saved.progressive
        regionPaintConstraints = saved.regionPaintConstraints
        manualCuts = saved.manualCuts
        lockedSheets = saved.lockedSheets
        toneParams = saved.toneParams
        colorParams = saved.colorParams
        removeBackground = saved.removeBackground
        depthAssistedBackground = saved.depthAssistedBackground
        lighting = saved.lighting
        flatLighting = saved.flatLighting
        originalLightCompensation = saved.originalLightCompensation
        sourceAdjustments = saved.sourceAdjustments
        preparedAdjustments = saved.preparedAdjustments
        maskStrokes = saved.maskStrokes
        crop = saved.crop
        protectStrokes = saved.protectStrokes
        depthEdits = saved.depthEdits
        keptUnused = saved.keptUnused.toSet()
        overspray = saved.overspray
        overspraySteps = saved.overspraySteps
        lateColours = saved.lateColours
        if (saved.paintMode != paintMode) {
            paintMode = saved.paintMode
            store.put(KEY_MODE, paintMode.name)
        }
        pickCount = saved.pickCount
        if (saved.savedCans != savedCans || saved.savedAllowed != savedAllowed) {
            savedCans = saved.savedCans
            savedAllowed = saved.savedAllowed
            store.put(KEY_CANS, savedCans)
            store.put(KEY_ALLOWED, savedAllowed)
            catalogue?.let { cat ->
                selected = PaintPersistence.decodeCans(savedCans, cat).filter { it.rgb != null }
                allowed = PaintPersistence.decodeAllowed(savedAllowed, cat)
                pickMax = pickLimit(cat, allowed)
            }
        }
        shownSheet = shownSheet?.takeIf { it < sheetCount }
        remake(settle = false, restoring = true)
    }

    /** The settings a [Look] decides, as they are now. */
    internal val lookSettings: LookSettings
        get() = LookSettings(mode, sheetCount, sourceAdjustments)

    /** Applies [look] in one step: one new stencil, not one per setting it changes. */
    internal fun applyLook(look: Look) {
        val next = look.applyTo(lookSettings)
        if (next.sheets < sheetCount && dropsLocked(next.sheets)) return
        if (next.mode != mode && refuseRepaint()) return
        mode = next.mode
        val colors = customPalette?.let { PaletteColor.resize(it, next.sheets) }
        when (next.mode) {
            SeparationMode.TONE -> toneParams = toneParams.copy(sheets = next.sheets, colors = colors)
            SeparationMode.COLOUR -> colorParams = colorParams.copy(sheets = next.sheets, colors = colors)
        }
        sourceAdjustments = next.adjustments
        if (snapped) ensureCatalogue()
        changedParams(next.sheets)
    }

    /** The colour (opaque RGB) of the prepared image, or failing that the source, at image pixel ([x], [y]). */
    fun colourAt(x: Int, y: Int): Int? {
        val image = prepared ?: source ?: return null
        if (x !in 0 until image.width || y !in 0 until image.height) return null
        val p = image.pixels[y * image.width + x]
        return if (p ushr 24 == 0) null else p or 0xFF000000.toInt()
    }

    private var run: Job? = null
    private var generation = 0L
    private var preparedCache: CachedStage<PreparedStageKey, PreparedStageValue>? = null
    private var separationCache: CachedStage<SeparationStageKey, SeparationStageValue>? = null
    /** Exactly one prepared evidence entry and one full-source entry; neither contains virtual masks. */
    private var fineCache: CachedStage<FineStageKey, VirtualPaintEvidence>? = null
    private var sourceFineKey: Pair<RgbaImage, SeparationMode>? = null

    /** Observable account of dependency-keyed stage reuse; reset with the work, never changed by view actions. */
    internal val cacheStats = StageCacheStats()

    /** Monotonic evaluator identity, captured with exports before asynchronous work begins. */
    internal val evaluationRevision: Long get() = generation

    internal fun open(image: RgbaImage, setup: ProjectSetup? = null) {
        preparedCache = null
        separationCache = null
        fineCache = null
        sourceFineKey = null
        sourceVirtualEvidence = null
        preparedVirtualEvidence = null
        cacheStats.reset()
        source = image
        progressive = true
        pictureColours = emptyList()
        pictureColoursSource = null
        regionPaintConstraints = emptyList()
        manualCuts = emptyList()
        lockedSheets = emptySet()
        overspray = false
        overspraySteps = Overspray.DEFAULT_STEPS
        depthRequested = false
        lateColours = emptyList()
        maskStrokes = emptyList()
        crop = null
        frame = null
        protectStrokes = emptyList()
        automaticMask = null
        forgetIsolation()
        depthMap = null
        lightDepth = null
        lightDepthFor = null
        depthSubject = null
        depthEdits = DepthEdits()
        depthAttempted = false
        depthError = null
        processed = null
        viewProcessedImage = false
        shownSheet = null
        message = null
        // A newly opened image defaults to depth relight (flat mode); Original stays selectable.
        // Restored workspaces go through restoreCheckpoint and keep exactly what was saved.
        flatLighting = flatLighting.copy(enabled = true)
        lighting = lighting.copy(enabled = false)
        // A new project starts by tone, on a black base.
        if (setup != null) {
            mode = SeparationMode.TONE
            toneParams = toneParams.copy(base = Base.DARK, peaks = null)
        }
        // Sensible defaults from the image itself: as many layers as a flat image has colours (up to four)
        // and auto levels for a photograph. A locked palette or cans keep their own count.
        val plan = ImportDefaults.forImage(image)
        if (customPalette == null && !snapped) when (mode) {
            SeparationMode.TONE -> toneParams = toneParams.copy(sheets = plan.sheets)
            SeparationMode.COLOUR -> colorParams = colorParams.copy(sheets = plan.sheets)
        }
        // What the artist asked for when making the project outranks what the picture suggests.
        if (setup != null && !snapped) {
            val colours = setup.colours?.takeIf { it.isNotEmpty() }
            // The base is black, so black is not an extra layer.
            val count = setup.sheets ?: colours?.let { list -> list.count { it and 0xFFFFFF != 0 } + 1 } ?: plan.sheets
            toneParams = toneParams.copy(sheets = count.coerceAtMost(TonalParams.MAX_SHEETS), colors = null)
            colorParams = colorParams.copy(sheets = count.coerceAtMost(ColorParams.MAX_SHEETS), colors = null, keepColorOrder = false)
        }
        if (setup != null) removeBackground = setup.cutOut
        chosenPaints = setup?.colours?.takeIf { it.isNotEmpty() }
        // Cleanup starts at full strength, so sizes saved with an earlier picture do not carry over.
        toneParams = toneParams.copy(smoothing = TonalParams().smoothing, closing = TonalParams().closing)
        colorParams = colorParams.copy(smoothing = ColorParams().smoothing, closing = ColorParams().closing)
        sourceAdjustments = ImageAdjustments(autoLevels = plan.autoLevels)
        preparedAdjustments = ImageAdjustments()
        remake(settle = false, blocking = true)
    }

    fun fail(text: String) {
        if (text == repeatableNote) repeatableNote = null
        message = text
    }

    /** Test-only: commit [value] as if the pipeline had just produced it, so export races can be driven without models. */
    internal fun commitSeparationForTest(value: Separation?) {
        separation = value
    }

    /** The person has read the message line; it goes until something new needs saying. */
    fun dismissMessage() {
        message = null
    }

    fun update(next: TonalParams) {
        if (next == toneParams) return
        if (next.sheets < toneParams.sheets && dropsLocked(next.sheets)) return
        val repaints = next.base != toneParams.base || (toneParams.colors != null && next.colors == null)
        if (repaints && refuseRepaint()) return
        toneParams = next
        changedParams(next.sheets)
    }

    fun update(next: ColorParams) {
        if (next == colorParams) return
        if (next.sheets < colorParams.sheets && !snapped && dropsLocked(next.sheets)) return
        val repaints = next.order != colorParams.order || (colorParams.keepColorOrder && !next.keepColorOrder) ||
            (colorParams.colors != null && next.colors == null)
        if (repaints && refuseRepaint()) return
        colorParams = next
        changedParams(next.sheets)
    }

    /** Switches the separator. The pipeline is the same up to it; only the separation is made again. */
    fun selectMode(next: SeparationMode) {
        if (next == mode || refuseRepaint()) return
        mode = next
        if (snapped) ensureCatalogue()
        changedParams(sheetCount)
    }

    /** Explicit palette is independent of the current rendered separation, including before opening an image. */
    val customPalette: List<Int>?
        get() = if (mode == SeparationMode.TONE) toneParams.colors else colorParams.colors

    /** Editable slots always match the requested count, even without a source or completed separation.
     * An automatic palette is a suggestion until the artist explicitly locks or edits it. */
    val editablePalette: List<Int>
        get() {
            val made = separation?.let { cutColours.takeIf { c -> c.size == it.sheets.size } ?: it.sheets.map { s -> s.color } }
            // While the separator still orders the chosen colours itself, the slots are shown (and so edited)
            // in the order they are actually sprayed.
            val asSprayed = made?.takeIf { mode == SeparationMode.COLOUR && !colorParams.keepColorOrder &&
                customPalette?.let { custom -> custom.size == it.size && custom.map(::rgb).toSet() == it.map(::rgb).toSet() } == true }
            val suggested = asSprayed ?: customPalette ?: made
                ?: if (mode == SeparationMode.TONE) Tones.ramp(sheetCount, toneParams.base != Base.LIGHT).map { it.color }
                else emptyList()
            return PaletteColor.resize(suggested, sheetCount)
        }

    private fun rgb(argb: Int): Int = argb and 0xFFFFFF

    /** The base coat: the first sheet in paint order, as opaque RGB. The solid relief starts as this colour. */
    val baseColour: Int
        get() = (editablePalette.firstOrNull() ?: 0xFFFFFF) and 0xFFFFFF

    /** Lock the displayed colours or return to automatic image/tonal colours without changing count. */
    fun useCustomPalette(on: Boolean) {
        if (!on && lateColours.isNotEmpty() && !snapped) {
            lateColours = emptyList()
            if (customPalette == null) { remake(settle = false); return }
        }
        if (snapped || on == (customPalette != null)) return
        val colors = if (on) editablePalette else null
        when (mode) {
            SeparationMode.TONE -> update(toneParams.copy(colors = colors))
            SeparationMode.COLOUR -> update(colorParams.copy(colors = colors, keepColorOrder = on && colorParams.keepColorOrder))
        }
    }

    /** Change count; retain explicitly selected colours and fill new slots with editable suggestions. */
    fun setSheetCount(count: Int) {
        if (count == sheetCount) return
        val colors = customPalette?.let { PaletteColor.resize(it, count) }
        when (mode) {
            SeparationMode.TONE -> update(toneParams.copy(sheets = count, colors = colors))
            SeparationMode.COLOUR -> update(colorParams.copy(sheets = count, colors = colors))
        }
    }

    /** Sets the median-filter side (odd) of the active mode. */
    fun setSmoothing(side: Int) {
        when (mode) {
            SeparationMode.TONE -> update(toneParams.copy(smoothing = side))
            SeparationMode.COLOUR -> update(colorParams.copy(smoothing = side))
        }
    }

    /** Sets the edge-closing side of the active mode. */
    fun setClosing(side: Int) {
        when (mode) {
            SeparationMode.TONE -> update(toneParams.copy(closing = side))
            SeparationMode.COLOUR -> update(colorParams.copy(closing = side))
        }
    }

    /** Locks or unlocks [sheet]; see [lockedSheets] for what a lock holds. */
    fun toggleSheetLock(sheet: Int) {
        if (sheet !in lockedSheets && sheet !in 0 until (separation?.sheets?.size ?: editablePalette.size)) return
        lockedSheets = if (sheet in lockedSheets) lockedSheets - sheet else lockedSheets + sheet
    }

    /** True, with the reason said, when asking for [count] layers would drop a locked one. */
    private fun dropsLocked(count: Int): Boolean =
        refuseLocked(*lockedSheets.filter { it >= count }.sorted().toIntArray())

    /** For a change that would re-match or re-order every paint: true, with the reason said, while any sheet is locked. */
    private fun refuseRepaint(): Boolean = refuseLocked(*lockedSheets.sorted().toIntArray())

    /** The one lock check. A lock left over from a sheet the stencil no longer has holds nothing. */
    private fun refuseLocked(vararg sheets: Int): Boolean {
        val made = separation?.sheets?.size ?: Int.MAX_VALUE
        val hit = sheets.firstOrNull { it in lockedSheets && it < made } ?: return false
        message = "Sheet ${hit + 1} is locked. Unlock it first."
        return true
    }

    /**
     * Edit a requested palette slot [sheet] before or after rendering. Keep the requested count
     * and every other slot; lock the palette on the first edit. Slots are in paint order, and an
     * edited colour palette is sprayed in that order. Refuse duplicate RGB.
     */
    fun setSheetColor(sheet: Int, argb: Int) {
        if (snapped) {
            message = "The colours come from the cans. Change the cans instead."
            return
        }
        if (refuseLocked(sheet)) return
        // Once there is a stencil a colour is only paint: nothing is cut again.
        separation?.let { made ->
            if (sheet in made.sheets.indices) recolorSheet(made, sheet, argb)
            return
        }
        val current = editablePalette
        if (sheet !in current.indices) return
        val colors = current.toMutableList().also { it[sheet] = argb or 0xFF000000.toInt() }
        if (colors.map { it and 0xFFFFFF }.toSet().size != colors.size) {
            message = "Another sheet already has that colour."
            return
        }
        when (mode) {
            SeparationMode.TONE -> update(toneParams.copy(sheets = colors.size, colors = colors))
            SeparationMode.COLOUR -> update(colorParams.copy(sheets = colors.size, colors = colors, keepColorOrder = true))
        }
    }

    /** Takes layer [sheet] out of the palette, leaving the other colours as they are. The last layer stays. */
    fun removeSheet(sheet: Int) {
        if (snapped) { message = "The colours come from the cans. Change the cans instead."; return }
        val current = editablePalette
        if (sheet !in current.indices) return
        if (refuseLocked(sheet)) return
        if (current.size <= 1) { message = "A stencil needs at least one layer."; return }
        val locks = lockedSheets
        // The locks move with their sheets before the palette is applied, so the count check sees where they end up.
        lockedSheets = locks.map { if (it > sheet) it - 1 else it }.toSet()
        val paints = lateColours
        // Paint follows its layer to its new place.
        lateColours = paints.filter { it.sheet != sheet }.map { if (it.sheet > sheet) it.copy(sheet = it.sheet - 1) else it }
        if (!setPalette(current.filterIndexed { i, _ -> i != sheet })) { lockedSheets = locks; lateColours = paints }
    }

    /** Moves layer [from] to position [to] in paint order; the colours keep their layers' colours. */
    fun moveSheet(from: Int, to: Int) {
        if (snapped) { message = "The colours come from the cans. Change the cans instead."; return }
        val current = editablePalette
        if (from !in current.indices || to !in current.indices || from == to) return
        // Every sheet between the two changes place, so a locked one anywhere in that stretch refuses the move.
        if (refuseLocked(*(minOf(from, to)..maxOf(from, to)).toList().toIntArray())) return
        // Fixed-mask preview: what the existing openings would show sprayed in the new order, before the
        // replan regenerates them. Only meaningful when the palette maps one-to-one onto the made sheets.
        separation?.takeIf { it.sheets.size == current.size }?.let { made ->
            val changed = com.hereliesaz.stencilartist.core.SheetReorder.preview(made, from, to).changedPixels
            message = if (changed == 0) "Same picture in the new order; the layers don't overlap."
                else "With the current cuts, $changed pixels would change colour. Re-planning for the new order."
        }
        val order = current.indices.toMutableList().also { it.add(to, it.removeAt(from)) }
        lateColours = lateColours.filter { it.sheet in order }.map { it.copy(sheet = order.indexOf(it.sheet)) }
        setPalette(current.toMutableList().also { it.add(to, it.removeAt(from)) })
    }

    private fun setPalette(colors: List<Int>): Boolean {
        when (mode) {
            SeparationMode.TONE -> update(toneParams.copy(sheets = colors.size, colors = colors))
            SeparationMode.COLOUR -> update(colorParams.copy(sheets = colors.size, colors = colors, keepColorOrder = true))
        }
        return customPalette == colors
    }

    /** Assign paint to an already-made sheet, never to the separator's input palette.
     * New separation identity invalidates in-flight exports. Rebuilding geometry later discards
     * these assignments rather than silently transferring them onto unrelated shapes. */
    fun recolorSheet(expected: Separation, sheet: Int, argb: Int): Boolean {
        if (busy || snapped || separation !== expected || sheet !in expected.sheets.indices) return false
        if (refuseLocked(sheet)) return false
        val color = argb or 0xFF000000.toInt()
        lateColours = lateColours.filterNot { it.sheet == sheet } + LateColour(
            sheet, color, expected.width, expected.height, expected.checkpointMask(sheet),
        )
        separation = expected.withSheetColor(sheet, color)
        show(shownSheet)
        return true
    }

    /** The next generation asks the model about the picture afresh. */
    private fun forgetIsolation() {
        cutOut = null
        isolationTried = false
        isolationFailure = null
    }

    /** Settings changed: a sheet that no longer exists cannot stay selected, and the stencil is made again. */
    private fun changedParams(sheets: Int) {
        shownSheet = shownSheet?.takeIf { it < sheets }
        remake(settle = true)
    }

    fun removeBackground(on: Boolean) {
        if (on == removeBackground) return
        removeBackground = on
        // Turning it on again is how a failed removal is retried.
        if (on && isolationFailure != null) forgetIsolation()
        remake(settle = false)
    }

    fun depthAssistedBackground(on: Boolean) {
        if (on == depthAssistedBackground) return
        depthAssistedBackground = on
        forgetIsolation()
        if (on && depthMap == null) {
            depthAttempted = false // An explicit toggle retries a failed depth download.
            depthError = null
        }
        remake(settle = false)
    }

    fun updateLighting(next: LightingParams) {
        if (next == lighting) return
        if (next.enabled && !lighting.enabled && depthMap == null) {
            depthAttempted = false
            depthError = null
        }
        lighting = next
        if (next.enabled) flatLighting = flatLighting.copy(enabled = false)
        remake(settle = true)
    }

    /** Select flat depth relighting without changing the saved 3D scene configuration. */
    fun updateFlatLighting(next: LightingParams) {
        if (next == flatLighting) return
        if (next.enabled && !flatLighting.enabled && depthMap == null) {
            depthAttempted = false
            depthError = null
        }
        flatLighting = next
        if (next.enabled) lighting = lighting.copy(enabled = false)
        remake(settle = true)
    }

    /** Change only the assumed original light, never the inferred depth or new scene lights. */
    fun updateOriginalLightCompensation(next: OriginalLightCompensation) {
        if (next == originalLightCompensation) return
        originalLightCompensation = next
        remake(settle = true)
    }

    fun showProcessed(on: Boolean) {
        viewProcessedImage = on
    }

    fun show(sheet: Int?) {
        shownSheet = sheet
        viewProcessedImage = false
    }

    /**
     * Makes the stencil again. With [settle], waits a moment first, so dragging a slider makes one
     * stencil when the drag pauses and not one per pixel of travel.
     */
    private fun remake(
        settle: Boolean,
        requestDepth: Boolean = false,
        restoring: Boolean = false,
        blocking: Boolean = false,
    ) {
        val image = source ?: return
        if (!restoring) {
            // An authored change drops the locks of sheets the settled stencil turned out not to have. It happens
            // here, as part of that edit, so undo does not meet a state that changes itself as soon as it is restored.
            separation?.takeIf { !busy }?.let { made -> lockedSheets = lockedSheets.filter { it < made.sheets.size }.toSet() }
        }
        val restoredColours = lateColours
        val wantedDepthRequest = depthRequested
        val wantedMode = mode
        val wantedProgressive = progressive
        val wantedRegionPaint = regionPaintConstraints
        val wantedManualCuts = manualCuts
        val wantedTone = toneParams
        val wantedColor = colorParams
        val wantedLighting = lighting
        val wantedFlatLighting = flatLighting
        val wantedCompensation = originalLightCompensation
        val wantedMaskStrokes = maskStrokes
        val wantedCrop = crop
        val wantedProtect = protectStrokes
        val wantedDepthEdits = depthEdits
        val wantedSourceAdjustments = sourceAdjustments
        val wantedPreparedAdjustments = preparedAdjustments
        val wantedPrintWidth = printWidthMm
        val wantedOverspray = overspraySteps.takeIf { overspray }
        val wantedPaint = if (wantedMode == SeparationMode.COLOUR) paintMode else PaintMode.FREE
        val remove = removeBackground
        val assist = depthAssistedBackground
        val request = ++generation
        run?.cancel()
        failure = null
        val rawKey = image to wantedMode
        if (sourceFineKey != rawKey || !wantedProgressive) {
            sourceFineKey = null
            sourceVirtualEvidence = null
        }
        // Only a newly opened image clears the old picture. A setting change keeps the last good
        // picture, scene and layers on screen until the new result replaces them; busy keeps
        // every export and edit disabled meanwhile.
        if (blocking) {
            reliefScene = null
            automaticMask = null
            depthSubject = null
            processed = null
            frame = null
            separation = null
            provisionalComposite = null
            preparedVirtualEvidence = null
            paintLayers = emptyList()
        }
        // Never blocking: the first load of an image shows its progress in place, like any update.
        loadingNotice = loadingNotice.begin(1, blocking = false)
        processingProgress = 0f
        run = scope.launch {
            // Diagnostics are local and opt-in. No image content, paths or network telemetry.
            // Never worth failing a generation over (a JVM test has no platform log at all).
            val timings = if (runCatching { stencilPerformanceEnabled() }.getOrDefault(false)) ArrayList<String>() else null
            val started = if (timings != null) TimeSource.Monotonic.markNow() else null
            var previousMs = 0L
            val depthCached = depthMap != null
            var cancelledRun = false
            fun profileStage(name: String) {
                val elapsed = started?.elapsedNow()?.inWholeMilliseconds ?: return
                timings?.add("$name=${elapsed - previousMs}")
                previousMs = elapsed
            }
            // A previous cancelled run must never update the new run's progress.
            fun markStage(value: Float) {
                if (generation == request) processingProgress = value
            }
            try {
                if (settle) delay(SETTLE_MILLIS)
                delay(1) // Allow the busy indicator to paint before inference in the browser.
                profileStage("settle_ms")
                val notes = ArrayList<String>()
                // Raw virtual evidence precedes mask/crop, lighting, and physical reduction. A
                // source or mode change replaces the sole raw cache; downstream edits reuse it.
                if (wantedProgressive && sourceVirtualEvidence == null) {
                    val raw = try {
                        withContext(Dispatchers.Default) { VirtualPaintEvidence.fromSource(image, wantedMode == SeparationMode.TONE) }
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Throwable) { null }
                    if (generation != request) return@launch
                    if (raw != null) {
                        sourceFineKey = rawKey
                        sourceVirtualEvidence = raw
                    }
                }
                val rawEvidence = sourceVirtualEvidence
                // Give a new project a real paint composite before optional model acquisition.
                // No physical cuts, masks, prepared image or export state are published here.
                if (wantedProgressive && separation == null) {
                    if (wantedPaint.snapped) ensureCatalogue()
                    val candidate = try {
                        withContext(Dispatchers.Default) {
                            initialComposite(image, wantedMode, wantedTone, wantedColor, wantedCrop,
                                wantedPaint, catalogue, pickCount, allowed, selected, rawEvidence)
                        }?.let { (drawn, colours) -> argbToImageBitmap(drawn.pixels, drawn.width, drawn.height) to colours }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) { null }
                    if (generation != request) return@launch
                    if (candidate != null) {
                        provisionalComposite = candidate.first
                        provisionalColours = candidate.second
                    }
                }
                val needsDepth = requestDepth || wantedDepthRequest || wantedLighting.enabled || wantedFlatLighting.enabled ||
                    (remove && assist && !image.hasTransparency())
                if (needsDepth && depthMap == null && !depthAttempted) {
                    try {
                        val calculated = depthEstimator.estimate(image)
                        if (generation == request) {
                            depthMap = calculated
                            depthAttempted = true
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Throwable) {
                        if (generation == request) {
                            depthAttempted = true
                            depthError = "Depth unavailable; using standard masking and original lighting."
                        }
                    }
                }
                if (needsDepth && depthMap == null) {
                    notes += depthError ?: "Depth unavailable; using standard masking and original lighting."
                }
                profileStage("depth_ms")
                markStage(0.20f)
                if (remove && !isolationTried && !image.hasTransparency()) {
                    val isolation = isolator.isolate(image, if (assist) depthMap else null)
                    if (generation != request) return@launch
                    when (isolation) {
                        is Isolation.Cut -> cutOut = isolation.image
                        Isolation.NoSubject -> notes += "No subject found. Using the whole image."
                        is Isolation.Unavailable -> isolationFailure =
                            "Background removal unavailable. Using the whole image. Turn Cut out subject off and on to try again."
                    }
                    // Tried once, whatever came of it: an edit must not fetch the model again.
                    isolationTried = true
                }
                if (remove) isolationFailure?.let { notes += it }
                profileStage("isolation_ms")
                markStage(0.40f)
                val automatic = cutOut?.takeIf { remove } ?: image
                automaticMask = automatic
                val lightOn = wantedLighting.enabled || wantedFlatLighting.enabled
                if (lightDepthFor !== automatic) {
                    lightDepth = null
                    lightDepthFor = null
                }
                // A picture that arrived already cut out is alone in its own depth; only our cuts need a second read.
                if (lightOn && depthMap != null && automatic !== image && lightDepthFor == null) {
                    // Light needs form, which the whole picture's depth does not have: read the subject alone.
                    val own = try {
                        val view = withContext(Dispatchers.Default) { DepthLighting.subjectView(automatic) }
                        view?.let { it.place(depthEstimator.estimate(it.image, DepthLighting.SUBJECT_EDGE), automatic.width, automatic.height) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Throwable) {
                        null // The whole picture's depth still lights it.
                    }
                    if (generation != request) return@launch
                    lightDepth = own
                    lightDepthFor = automatic
                }
                val rawDepth = if (lightOn) lightDepth ?: depthMap else depthMap
                val preparedKey = PreparedStageKey(
                    source = image,
                    automatic = automatic,
                    rawDepth = rawDepth,
                    remove = remove,
                    maskStrokes = wantedMaskStrokes,
                    crop = wantedCrop,
                    protectStrokes = wantedProtect,
                    depthEdits = wantedDepthEdits,
                    sourceAdjustments = wantedSourceAdjustments,
                    compensation = wantedCompensation,
                    flatLighting = wantedFlatLighting,
                    lighting = wantedLighting,
                    preparedAdjustments = wantedPreparedAdjustments,
                )
                val preparedHit = preparedCache?.takeIf { it.key == preparedKey }?.value
                if (generation == request) {
                    if (preparedHit == null) cacheStats.preparedMisses++ else cacheStats.preparedHits++
                }
                val lit: RgbaImage
                val drawn: CropRect?
                val excluded: BooleanArray?
                val protect: BooleanArray?
                // What the layers keep crisp: [protect] and the picture's own fine structure. Bridges may cross the latter.
                val keep: BooleanArray?
                if (preparedHit == null) {
                    val correction = if (remove && wantedMaskStrokes.isNotEmpty()) withContext(Dispatchers.Default) {
                        MaskCorrections.apply(image, automatic, wantedMaskStrokes)
                    } else null
                    if (generation != request) return@launch
                    profileStage("mask_edits_ms")
                    val corrected = correction?.image ?: automatic
                    // The crop box is part of removing the background: what lies outside it goes with the background.
                    val cropBox = wantedCrop?.within(corrected.width, corrected.height)
                    val isolated = if (cropBox != null) Framing.keepInside(corrected, cropBox) else corrected
                    depthSubject = isolated
                    val effectiveDepth = if (rawDepth != null && (wantedFlatLighting.enabled || wantedLighting.enabled)) {
                        withContext(Dispatchers.Default) { wantedDepthEdits.apply(rawDepth, isolated) }
                    } else null
                    if (generation != request) return@launch
                    profileStage("depth_edits_ms")
                    val adjusted = withContext(Dispatchers.Default) { wantedSourceAdjustments.apply(isolated) }
                    if (generation != request) return@launch
                    profileStage("source_adjustments_ms")
                    // Compensate assumed original illumination using unedited inference, not
                    // the artist's new geometry or new light. Solid material ignores source RGB.
                    val compensated = if (rawDepth != null && wantedCompensation.amount > 0f &&
                        (wantedFlatLighting.enabled || (wantedLighting.enabled && wantedLighting.useSourceTexture))) {
                        withContext(Dispatchers.Default) {
                            DepthLighting.compensateOriginal(adjusted, rawDepth, wantedCompensation)
                        }
                    } else adjusted
                    if (generation != request) return@launch
                    profileStage("original_light_ms")
                    // Region membership is authored on the immutable source, not the cropped or relit pixels.
                    val guard = withContext(Dispatchers.Default) { ProtectedAreas.mask(image, wantedProtect) }
                    if (generation != request) return@launch
                    reliefScene = null // never pair a previous scene with this generation's result
                    val lightingNotes = ArrayList<String>()
                    val renderedImage = if (wantedFlatLighting.enabled && effectiveDepth != null) {
                        val map = effectiveDepth
                        withContext(Dispatchers.Default) { DepthLighting.relight(compensated, map, wantedFlatLighting, guard) }
                    } else if (wantedLighting.enabled && effectiveDepth != null) {
                        val map = effectiveDepth
                        try {
                            val rendered = withContext(Dispatchers.Default) {
                                val scene = ReliefScene.prepare(compensated, map, wantedLighting, guard)
                                scene to scene.renderSource(wantedLighting)
                            }
                            if (generation != request) return@launch
                            reliefScene = rendered.first
                            rendered.second
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Throwable) {
                            lightingNotes += "3D scene rendering unavailable; using original lighting."
                            adjusted
                        }
                    } else adjusted
                    notes.addAll(lightingNotes)
                    if (generation != request) return@launch
                    profileStage("lighting_ms")
                    val litFull = withContext(Dispatchers.Default) { wantedPreparedAdjustments.apply(renderedImage) }
                    if (generation != request) return@launch
                    // Manual exclusions are authoritative unless an explicitly enabled backdrop
                    // has replaced transparency with a new background; outside the crop box is always excluded.
                    val outsideCrop = Framing.outside(litFull.width, litFull.height, cropBox)
                    val excludedFull = if (correction == null && outsideCrop == null) null else BooleanArray(litFull.pixels.size) {
                        (correction?.excluded?.get(it) == true && litFull.pixels[it] ushr 24 == 0) || outsideCrop?.get(it) == true
                    }
                    // The frame: the stencil is the drawn part of the picture and nothing else, so empty space never
                    // gets a sheet, a print size, a tile or a cut. Everything downstream sees only the frame.
                    drawn = Framing.frame(litFull, cropBox, excludedFull)?.takeUnless { it.isWhole(litFull.width, litFull.height) }
                    lit = if (drawn != null) Framing.crop(litFull, drawn) else litFull
                    excluded = if (drawn != null) excludedFull?.let { Framing.crop(it, litFull.width, drawn) } else excludedFull
                    // Depth informs the stencil's edges: where depth jumps, the layer edge is kept, not rounded off. The picture's
                    // own tones, never the depth, decide what is light and what is dark.
                    val edgesFull = if (effectiveDepth != null) ProtectedAreas.depthEdges(compensated, effectiveDepth) else null
                    val keepFull = ProtectedAreas.union(guard, edgesFull)
                    protect = if (drawn != null) keepFull?.let { Framing.crop(it, litFull.width, drawn) } else keepFull
                    val keptFull = withContext(Dispatchers.Default) {
                        // The artist's strokes go over what was found, so Unprotect lets an area be simplified.
                        ProtectedAreas.union(ProtectedAreas.mask(image, wantedProtect, over = ProtectedAreas.detail(litFull)), edgesFull)
                    }
                    if (generation != request) return@launch
                    keep = if (drawn != null) keptFull?.let { Framing.crop(it, litFull.width, drawn) } else keptFull
                    preparedCache = CachedStage(
                        preparedKey,
                        PreparedStageValue(isolated, reliefScene, drawn, lit, excluded, protect, keep, lightingNotes),
                    )
                    profileStage("prepared_adjustments_ms")
                } else {
                    depthSubject = preparedHit.isolated
                    reliefScene = preparedHit.reliefScene
                    drawn = preparedHit.drawn
                    lit = preparedHit.lit
                    excluded = preparedHit.excluded
                    protect = preparedHit.protect
                    keep = preparedHit.keep
                    notes.addAll(preparedHit.notes)
                    profileStage("mask_edits_ms")
                    profileStage("depth_edits_ms")
                    profileStage("source_adjustments_ms")
                    profileStage("original_light_ms")
                    profileStage("lighting_ms")
                    profileStage("prepared_adjustments_ms")
                }
                markStage(0.60f)
                // The original colours of the cut-out subject, before light or levels touch them.
                val subject = depthSubject ?: image
                if (pictureColoursSource !== subject) {
                    val found = withContext(Dispatchers.Default) { SubjectColours.of(subject) }
                    if (generation != request) return@launch
                    pictureColours = found
                    pictureColoursSource = subject
                }
                // The filtered prepared image feeds every separator, paint plan, island and export.
                // Neither the original image nor an orbit/diagnostic view enters this pipeline.
                val fineSmoothing = if (wantedMode == SeparationMode.TONE) wantedTone.smoothing else wantedColor.smoothing
                val fineKey = FineStageKey(lit, keep, wantedMode, fineSmoothing)
                val fineHit = fineCache?.takeIf { it.key == fineKey }?.value
                val fine = fineHit ?: withContext(Dispatchers.Default) {
                    if (lit === image && keep == null && fineSmoothing == 1 && rawEvidence != null) rawEvidence
                    else when (wantedMode) {
                        SeparationMode.TONE -> TonalSeparator.prepareFine(lit, fineSmoothing, keep)
                        SeparationMode.COLOUR -> ColorSeparator.prepareFine(lit, fineSmoothing, keep)
                    }
                }
                if (generation != request) return@launch
                if (wantedMode == SeparationMode.TONE) {
                    val dark = withContext(Dispatchers.Default) { TonalSeparator.isDark(lit, wantedTone.base) }
                    if (generation != request) return@launch
                    toneHistogram = TonalSeparator.histogram(fine)
                    toneDark = dark
                }
                if (fineHit == null) {
                    cacheStats.fineMisses++
                    fineCache = CachedStage(fineKey, fine)
                } else cacheStats.fineHits++
                profileStage("fine_features_ms")
                val cat = if (wantedPaint.snapped) {
                    // Cans need the catalogue; the stencil waits for it rather than being made in free colours first.
                    ensureCatalogue()
                    catalogueJob?.join()
                    catalogue
                } else null
                val separationKey = SeparationStageKey(
                    lit = lit,
                    protect = keep,
                    mode = wantedMode,
                    progressive = wantedProgressive,
                    tone = wantedTone,
                    color = wantedColor,
                    paint = wantedPaint,
                    catalogue = cat,
                    pickCount = if (wantedPaint.snapped) pickCount else 0,
                    allowed = if (wantedPaint.snapped) allowed else emptySet(),
                    selected = if (wantedPaint.snapped) selected else emptyList(),
                )
                val separationHit = separationCache?.takeIf { it.key == separationKey }?.value
                if (generation == request) {
                    if (separationHit == null) cacheStats.separationMisses++ else cacheStats.separationHits++
                }
                var asked = if (wantedMode == SeparationMode.TONE) wantedTone.sheets else wantedColor.sheets
                var layers: List<SnappedLayer> = emptyList()
                var why = "Couldn't make a stencil from this image."
                var result: Separation? = null
                if (separationHit == null) {
                    var free = !wantedPaint.snapped
                    val sepNotes = ArrayList<String>()
                    if (wantedPaint.snapped) {
                        if (cat == null) {
                            sepNotes += (catalogueError ?: "The paint catalogue isn't available.") + " Using free colours."
                            free = true
                        } else {
                            // Catalogue loading restores restrictions and clamps pickCount.
                            // Snapshot only after it completes, never before the await.
                            val wantedPick = pickCount
                            val wantedAllowed = allowed
                            val chosen = selected
                            val picked = withContext(Dispatchers.Default) {
                                PaintPlan.layersFor(wantedPaint, cat, lit, wantedPick, wantedAllowed, chosen)
                            }
                            if (picked.isEmpty()) {
                                why = if (wantedPaint == PaintMode.MY_CANS) "Choose the cans to use under Paint."
                                else "None of the allowed cans has a colour value to match."
                            } else {
                                asked = picked.size
                                val made = withContext(Dispatchers.Default) { PaintPlan.separate(lit, wantedColor, picked, keep, evidence = fine) }
                                result = made?.separation
                                layers = made?.layers.orEmpty()
                            }
                        }
                    }
                    if (free) {
                        result = withContext(Dispatchers.Default) {
                            when (wantedMode) {
                                SeparationMode.TONE -> TonalSeparator.separate(lit, wantedTone, keep, progressive = wantedProgressive, evidence = fine)?.separation
                                SeparationMode.COLOUR -> ColorSeparator.separate(lit, wantedColor, keep, progressive = wantedProgressive, evidence = fine)?.separation
                            }
                        }
                    }
                    notes.addAll(sepNotes)
                    if (!wantedPaint.snapped || cat != null) {
                        separationCache = CachedStage(
                            separationKey,
                            SeparationStageValue(result, layers, asked, why, sepNotes),
                        )
                    }
                } else {
                    result = separationHit.result
                    layers = separationHit.layers
                    asked = separationHit.asked
                    why = separationHit.failure
                    notes.addAll(separationHit.notes)
                }
                if (generation != request) return@launch
                profileStage("separation_ms")
                markStage(0.80f)
                if (result == null) {
                    processed = lit
                    frame = drawn
                    preparedVirtualEvidence = fine.takeIf { wantedProgressive }
                    separation = null
                    paintLayers = emptyList()
                    failure = why
                    message = why
                } else {
                    // Plan islands across paint order: remove earlier stock only when later cuts
                    // reproduce it exactly, else use fully concealed negative-stroke bridges.
                    // Exposed corrections remain explicit island warnings.
                    // Gradient-lift notes are derived from the processed SOURCE, not from flat masks.
                    val finished = if (excluded == null) result else result.excluding(excluded)
                    val planned = withContext(Dispatchers.Default) {
                        require(wantedRegionPaint.isEmpty() || !wantedPaint.snapped) {
                            "Local paint assignments require free paint mode. Clear them or switch back."
                        }
                        // Overspray makes up part of each upper layer, so those layers are cut smaller first.
                        val sized = if (wantedOverspray == null) finished else Overspray.shrink(lit, finished, wantedOverspray)
                        val constrained = sized.constrainRegions(image, drawn, wantedRegionPaint)
                        val correctedCuts = if (excluded == null) constrained else constrained.excluding(excluded)
                        val bridgePlan = IslandPlanner.repair(correctedCuts, lit, minimumBridgePixels = NOMINAL_BRIDGE_PIXELS, physicalWidthMm = wantedPrintWidth, protect = protect)
                        val actual = bridgePlan.separation.applyManualCuts(image, drawn,
                            BooleanArray(finished.index.size) { finished.index[it] != Separation.NONE }, wantedManualCuts)
                        if (wantedRegionPaint.isNotEmpty()) {
                            val targets = sized.regionPaintTargets(image, drawn, wantedRegionPaint)
                            require(actual.sheets == finished.sheets && targets.indices.all { i ->
                                targets[i] == Separation.NONE || targets[i] == actual.index[i]
                            }) {
                                "Cut planning conflicts with a region paint assignment. Change the paint or clear the constraint."
                            }
                        }
                        val softEdges = SoftGradientZones.locate(lit, actual)
                        val guided = actual.withLiftZones(softEdges)
                        bridgePlan to if (wantedOverspray == null) guided else guided.withOverspray(Overspray.plan(lit, guided, wantedOverspray))
                    }
                    if (generation != request) return@launch
                    val bridgePlan = planned.first
                    var output = planned.second
                    // Paint goes on last and changes colours only: the sheets are cut without knowing about it.
                    val bare = output.sheets.map { it.color }
                    if (!wantedPaint.snapped) {
                        chosenPaints?.let { chosen ->
                            lateColours = paintByLightness(output, chosen)
                            chosenPaints = null
                        }
                        val paints = if (lateColours.isEmpty()) emptyList() else
                            lateColours.filter { it.sheet in output.sheets.indices }
                        for (paint in paints) output = output.withSheetColor(paint.sheet, paint.color)
                    }
                    cutColours = bare
                    if (wantedManualCuts.isNotEmpty()) {
                        notes += "Manual cuts applied after automatic repair. Inspect the final sheets; automatic repair estimates do not certify these edits."
                    }
                    if (wantedManualCuts.isEmpty() && bridgePlan.sourceGuidedIslands > 0) {
                        notes += islands(bridgePlan.sourceGuidedIslands) + " rebuilt with matching paint marks. Check each layer before cutting."
                    }
                    if (wantedManualCuts.isEmpty() && bridgePlan.unresolved > 0) {
                        notes += islands(bridgePlan.unresolved) + " still need a bridge. See Checks."
                    }
                    if (bridgePlan.skipped) {
                        notes += "Above 16 layers, islands are not repaired. See Checks for cut risks."
                    }
                    paintLayers = layers
                    if (wantedOverspray != null && output.overspray.all { it == null }) {
                        notes += "No in-between tone here is worth overspraying."
                    }
                    if (output.sheets.size < asked) {
                        notes += "The image has only ${output.sheets.size} distinct colour" +
                            (if (output.sheets.size == 1) "" else "s") + ", so that is how many sheets it makes."
                    }
                    cacheStats.approxBytes = lit.pixels.size.toLong() * 4L +
                        output.index.size.toLong() * 4L + (protect?.size ?: 0).toLong() +
                        fine.retainedArrayBytes + (rawEvidence?.takeUnless { it === fine }?.retainedArrayBytes ?: 0L)
                    // Keep the old separation and its frame paired until the new cuts are ready.
                    processed = lit
                    frame = drawn
                    preparedVirtualEvidence = fine.takeIf { wantedProgressive }
                    separation = output
                    provisionalComposite = null
                    // A colour image can make fewer sheets than asked: keep the shown one in range.
                    shownSheet = shownSheet?.takeIf { it < output.sheets.size }
                    repeatableNote = notes.joinToString(" ").ifEmpty { null }
                    message = repeatableNote
                }
                profileStage("finish_ms")
                markStage(1f)
            } catch (cancelled: CancellationException) {
                cancelledRun = true
                throw cancelled
            } catch (error: Throwable) {
                if (generation == request) {
                    separation = null
                    preparedVirtualEvidence = null
                    paintLayers = emptyList()
                    reliefScene = null
                    val why = "Couldn't make a stencil: " + describeFailure(error)
                    failure = why
                    message = why
                }
            } finally {
                // Both success and failure end the work; an obsolete job cannot.
                if (generation == request) {
                    loadingNotice = loadingNotice.finish()
                    if (started != null && !cancelledRun) {
                        val mode = when {
                            wantedFlatLighting.enabled -> "flat"
                            wantedLighting.enabled -> "relief"
                            else -> "original"
                        }
                        // Snapshot only this completed generation; elapsed times include dispatch
                        // and model acquisition, not just CPU execution.
                        runCatching {
                            reportStencilPerformance(
                                "generation=$request width=${image.width} height=${image.height} " +
                                    "mode=$mode separator=$wantedMode sheets=${separation?.sheets?.size ?: 0} " +
                                    "depth_cached=$depthCached depth_available=${depthMap != null} " +
                                    "relief_available=${reliefScene != null} " +
                                    "status=${if (separation != null) "ok" else "failed"} " +
                                    "total_ms=${started.elapsedNow().inWholeMilliseconds} " +
                                    cacheStats.summary() + " " +
                                    timings.orEmpty().joinToString(" "),
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Initial source-based candidate, using the fine hierarchy without smoothing or physical
     * repairs. The full evaluation always follows. Explicit palette colours and chosen cans remain exact.
     * Never assign the returned pixels to [separation], even if inference later fails.
     */
    private fun initialComposite(
        image: RgbaImage,
        mode: SeparationMode,
        tone: TonalParams,
        colour: ColorParams,
        crop: CropRect?,
        paintMode: PaintMode = PaintMode.FREE,
        catalogue: PaintCatalogue? = null,
        pickCount: Int = 4,
        allowed: Set<String> = emptySet(),
        selected: List<Can> = emptyList(),
        rawEvidence: VirtualPaintEvidence? = null,
    ): Pair<RgbaImage, List<Int>>? {
        val box = crop?.within(image.width, image.height)
        val input = box?.let { Framing.keepInside(image, it) } ?: image
        val candidate = when {
            mode == SeparationMode.TONE ->
                TonalSeparator.separate(input, tone.copy(smoothing = 1, closing = 1), progressive = true, evidence = rawEvidence)?.separation
            paintMode.snapped -> {
                val layers = when {
                    catalogue != null -> PaintPlan.layersFor(paintMode, catalogue, input, pickCount, allowed, selected)
                    paintMode == PaintMode.MY_CANS -> Selection(selected).distinctColours().take(ColorParams.MAX_SHEETS)
                    else -> emptyList()
                }
                if (layers.isNotEmpty()) PaintPlan.separate(input, colour.copy(smoothing = 1, closing = 1), layers, evidence = rawEvidence)?.separation
                else null
            }
            else -> ColorSeparator.separate(input, colour.copy(smoothing = 1, closing = 1), progressive = true, evidence = rawEvidence)?.separation
        } ?: return null
        val excluded = Framing.outside(input.width, input.height, box)
        val result = if (excluded == null) candidate else candidate.excluding(excluded)
        return RgbaImage(result.width, result.height, result.render()) to result.sheets.map { it.color }
    }

    /**
     * Hit/miss and retained-size accounting for dependency-keyed stages. Counts are an
     * evaluation diagnostic, not artwork: view-only gestures and overlays never touch them. [approxBytes]
     * is a lower-bound estimate over the published prepared pixels, sheet index and protection mask,
     * not a measured heap total.
     */
    internal data class StageCacheStats(
        var preparedHits: Int = 0,
        var preparedMisses: Int = 0,
        var separationHits: Int = 0,
        var separationMisses: Int = 0,
        var fineHits: Int = 0,
        var fineMisses: Int = 0,
        var approxBytes: Long = 0,
    ) {
        fun reset() {
            preparedHits = 0; preparedMisses = 0
            separationHits = 0; separationMisses = 0
            fineHits = 0; fineMisses = 0
            approxBytes = 0L
        }

        fun summary(): String =
            "cache=prepared:${preparedHits}h/${preparedMisses}m separation:${separationHits}h/${separationMisses}m " +
                "fine:${fineHits}h/${fineMisses}m approx_bytes=$approxBytes"
    }

    private class CachedStage<K, V>(val key: K, val value: V)

    private data class PreparedStageKey(
        val source: RgbaImage,
        val automatic: RgbaImage,
        val rawDepth: FloatArray?,
        val remove: Boolean,
        val maskStrokes: List<MaskStroke>,
        val crop: CropRect?,
        val protectStrokes: List<MaskStroke>,
        val depthEdits: DepthEdits,
        val sourceAdjustments: ImageAdjustments,
        val compensation: OriginalLightCompensation,
        val flatLighting: LightingParams,
        val lighting: LightingParams,
        val preparedAdjustments: ImageAdjustments,
    )

    private class PreparedStageValue(
        val isolated: RgbaImage,
        val reliefScene: ReliefScene?,
        val drawn: CropRect?,
        val lit: RgbaImage,
        val excluded: BooleanArray?,
        val protect: BooleanArray?,
        val keep: BooleanArray?,
        val notes: List<String>,
    )

    private data class FineStageKey(val lit: RgbaImage, val protect: BooleanArray?, val mode: SeparationMode, val smoothing: Int)

    private data class SeparationStageKey(
        val lit: RgbaImage,
        val protect: BooleanArray?,
        val mode: SeparationMode,
        val progressive: Boolean,
        val tone: TonalParams,
        val color: ColorParams,
        val paint: PaintMode,
        val catalogue: PaintCatalogue?,
        val pickCount: Int,
        val allowed: Set<String>,
        val selected: List<Can>,
    )

    private class SeparationStageValue(
        val result: Separation?,
        val layers: List<SnappedLayer>,
        val asked: Int,
        val failure: String,
        val notes: List<String>,
    )

    private fun RgbaImage.hasTransparency(): Boolean = pixels.any { it ushr 24 != 0xFF }

    private companion object {
        const val SETTLE_MILLIS = 120L
        const val KEY_MODE = "paint.mode"
        const val KEY_PICK = "paint.pick"
        const val KEY_CANS = "paint.cans"
        const val KEY_ALLOWED = "paint.allowed"
        const val KEY_BARCODES = "paint.barcodes"
        const val KEY_USER_COLOURS = "paint.user-colours"
    }
}

/**
 * A user-presentable reason for [error]. Message-less errors and out-of-memory / missing-native-library
 * errors (which are [Error]s, not [Exception]s) still say something useful.
 */
internal fun describeFailure(error: Throwable): String {
    val name = error::class.simpleName.orEmpty()
    return when {
        name == "OutOfMemoryError" -> "The device ran out of memory. Close other apps or use a smaller image."
        name == "UnsatisfiedLinkError" || name == "NoClassDefFoundError" || name == "ExceptionInInitializerError" ->
            "A required on-device component couldn't be loaded (${error.message ?: name})."
        !error.message.isNullOrBlank() -> error.message!!
        name.isNotEmpty() -> name
        else -> "Unknown processing error."
    }
}

/** "1 loose island" or "3 loose islands", for notes about cuts. */
private fun islands(count: Int): String = if (count == 1) "1 loose island" else "$count loose islands"
