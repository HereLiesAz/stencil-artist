package com.hereliesaz.stencilartist.core

import kotlin.math.ceil
import kotlin.math.floor

/** Image-space brush centre; pixel centres lie at x + .5, y + .5. */
data class MaskPoint(val x: Float, val y: Float) {
    init { require(x.isFinite() && y.isFinite()) }
}

/** One undoable mask edit. [region] selects the connected region at a single source-space seed;
 * otherwise [points] and [radius] describe a swept-disc brush stroke. Restore uses original alpha. */
data class MaskStroke(val points: List<MaskPoint>, val radius: Float, val restore: Boolean, val region: Boolean = false) {
    init {
        require(points.isNotEmpty() && radius.isFinite() && radius >= .5f)
        require(!region || points.size == 1)
    }
}

/** Corrected source and explicit exclusions, distinct from automatic-mask holes. */
class MaskCorrection(val image: RgbaImage, val excluded: BooleanArray)

/** Non-destructive foreground/background edits in working-image coordinates. */
object MaskCorrections {
    /** Last edit wins. Region taps and swept brush discs share the same exclusion and restore semantics. */
    fun apply(source: RgbaImage, automatic: RgbaImage, strokes: List<MaskStroke>): MaskCorrection {
        require(source.width == automatic.width && source.height == automatic.height)
        val w = source.width; val h = source.height
        val pixels = automatic.pixels.copyOf()
        val excluded = BooleanArray(pixels.size)
        // Region scratch, allocated once for every region stroke and cleaned after each by un-marking
        // only the pixels it visited, so replaying many taps costs their area, not their count x image.
        val scratch = RegionScratch(pixels.size)
        for (stroke in strokes) {
            val edit: (Int) -> Unit = { i ->
                excluded[i] = !stroke.restore
                pixels[i] = if (stroke.restore) source.pixels[i] else source.pixels[i] and 0xFFFFFF
            }
            if (stroke.region) visitRegionPixels(source, stroke.points.single(), scratch, edit)
            else visitBrushPixels(w, h, stroke.points, stroke.radius) { i, _ -> edit(i) }
        }
        return MaskCorrection(RgbaImage(w, h, pixels), excluded)
    }

    /** Original photograph tinted red where alpha was removed. Diagnostic only. */
    fun overlay(source: RgbaImage, masked: RgbaImage): RgbaImage {
        require(source.width == masked.width && source.height == masked.height)
        return RgbaImage(source.width, source.height, IntArray(source.pixels.size) { i ->
            val p = source.pixels[i]; val a = p ushr 24
            if (a == 0) p else {
                val removed = (a - (masked.pixels[i] ushr 24)).coerceAtLeast(0)
                val mix = removed * .65f / a
                fun tint(shift: Int, target: Int): Int {
                    val channel = p ushr shift and 255
                    return (channel + (target - channel) * mix + .5f).toInt().coerceIn(0, 255)
                }
                (p and 0xFF000000.toInt()) or (tint(16, 255) shl 16) or (tint(8, 24) shl 8) or tint(0, 48)
            }
        })
    }
}

/** Visit pixel centres in the swept image-space disc. Multiple segments can visit the same
 * pixel; callers requiring one application per stroke must accumulate maximum coverage. */
internal fun visitBrushPixels(width: Int, height: Int, points: List<MaskPoint>, radius: Float,
    visit: (Int, Float) -> Unit) {
    fun segment(a: MaskPoint, b: MaskPoint) {
        val x0 = floor(minOf(a.x, b.x) - radius).toInt().coerceIn(0, width)
        val x1 = ceil(maxOf(a.x, b.x) + radius).toInt().coerceIn(0, width)
        val y0 = floor(minOf(a.y, b.y) - radius).toInt().coerceIn(0, height)
        val y1 = ceil(maxOf(a.y, b.y) + radius).toInt().coerceIn(0, height)
        val dx = b.x - a.x; val dy = b.y - a.y
        val length = dx * dx + dy * dy
        for (y in y0 until y1) for (x in x0 until x1) {
            val px = x + .5f - a.x; val py = y + .5f - a.y
            val t = if (length == 0f) 0f else ((px * dx + py * dy) / length).coerceIn(0f, 1f)
            val ex = px - t * dx; val ey = py - t * dy
            val squared = ex * ex + ey * ey
            if (squared <= radius * radius) visit(y * width + x, kotlin.math.sqrt(squared) / radius)
        }
    }
    segment(points.first(), points.first())
    for (i in 1 until points.size) segment(points[i - 1], points[i])
}

/** Visit the four-connected colour region containing [seed] in the original image.
 * Seed similarity prevents drift across gradual colour changes, while adjacent-pixel similarity
 * stops at hard edges. Source alpha also participates; no automatic mask or prior edit changes
 * the selected region on replay. The queue visits at most one entry per accepted pixel. */
internal class RegionScratch(size: Int) {
    val queued = BooleanArray(size)
    val queue = IntArray(size)
}

internal fun visitRegionPixels(source: RgbaImage, seed: MaskPoint, scratch: RegionScratch, visit: (Int) -> Unit) {
    val w = source.width; val h = source.height
    if (seed.x < 0 || seed.y < 0 || seed.x >= w || seed.y >= h) return
    val start = seed.y.toInt() * w + seed.x.toInt()
    val pixels = source.pixels
    if (pixels[start] ushr 24 == 0) return
    // Maximum channel difference in 8-bit ARGB. Fixed thresholds make stored seeds replayable.
    fun difference(a: Int, b: Int): Int = maxOf(
        kotlin.math.abs((a ushr 24) - (b ushr 24)),
        kotlin.math.abs((a ushr 16 and 255) - (b ushr 16 and 255)),
        kotlin.math.abs((a ushr 8 and 255) - (b ushr 8 and 255)),
        kotlin.math.abs((a and 255) - (b and 255)),
    )
    val seedColor = pixels[start]
    val queued = scratch.queued
    val queue = scratch.queue
    var head = 0; var tail = 1
    queue[0] = start; queued[start] = true
    fun enqueue(from: Int, next: Int) {
        if (queued[next] || pixels[next] ushr 24 == 0 ||
            difference(seedColor, pixels[next]) > 48 || difference(pixels[from], pixels[next]) > 24) return
        queued[next] = true; queue[tail++] = next
    }
    while (head < tail) {
        val i = queue[head++]
        visit(i)
        if (i % w > 0) enqueue(i, i - 1)
        if (i % w < w - 1) enqueue(i, i + 1)
        if (i >= w) enqueue(i, i - w)
        if (i < pixels.size - w) enqueue(i, i + w)
    }
    for (k in 0 until tail) queued[queue[k]] = false
}

/** Authored source-space region anchor and exact paint identity. The immutable source and the
 * existing bounded region flood determine membership again on every evaluation. */
data class RegionPaintConstraint(val x: Int, val y: Int, val color: Int)

/** Resolve region anchors against the current framed candidate, before physical mask construction.
 * Last authored constraint wins on overlapping source regions. Exclusions always win. Missing
 * paint identities are conflicts, never silently mapped to a different sheet. */
fun Separation.constrainRegions(source: RgbaImage, frame: CropRect?, constraints: List<RegionPaintConstraint>): Separation {
    if (constraints.isEmpty()) return this
    val targets = regionPaintTargets(source, frame, constraints)
    val ranks = index.copyOf()
    for (i in ranks.indices) if (targets[i] != Separation.NONE) ranks[i] = targets[i]
    return Separation(width, height, sheets, ranks, provenance = provenance)
}

/** Resolve only eligible pixels against the pre-repair candidate. Used again to verify that
 * physical repair has neither erased a constrained pixel nor changed its assigned paint. */
fun Separation.regionPaintTargets(source: RgbaImage, frame: CropRect?, constraints: List<RegionPaintConstraint>): IntArray {
    val ranks = IntArray(index.size) { Separation.NONE }
    val scratch = RegionScratch(source.pixels.size)
    for (constraint in constraints) {
        val sheet = sheets.indexOfFirst { it.color == constraint.color }
        require(sheet >= 0 && sheets.count { it.color == constraint.color } == 1) { "A region paint is absent from the current palette. Restore that paint or clear the region constraint." }
        require(constraint.x in 0 until source.width && constraint.y in 0 until source.height)
        visitRegionPixels(source, MaskPoint(constraint.x.toFloat(), constraint.y.toFloat()), scratch) { i ->
            val x = i % source.width - (frame?.x0 ?: 0)
            val y = i / source.width - (frame?.y0 ?: 0)
            if (x in 0 until width && y in 0 until height) {
                val p = y * width + x
                if (index[p] != Separation.NONE) ranks[p] = sheet
            }
        }
    }
    return ranks
}

/** A manual opening/stock brush, addressed by exact paint identity rather than sheet ordinal.
 * [stroke] uses immutable source coordinates; restore means open, erase means retained stock.
 * Manual cuts may introduce weak or loose stock; inspection of the final cuts is mandatory. */
data class ManualCutStroke(val color: Int, val stroke: MaskStroke, val expected: List<Int> = emptyList())

/** Exact signed source pixel indices touched by the stroke: positive = opening, negative = stock.
 * Index plus one avoids ambiguous zero. This records local geometry, not the entire sheet. */
fun Separation.cutStrokeIdentity(source: RgbaImage, frame: CropRect?, sheet: Int, stroke: MaskStroke): List<Int> {
    require(sheet in sheets.indices && !stroke.region)
    val touched = mutableSetOf<Int>()
    visitBrushPixels(source.width, source.height, stroke.points, stroke.radius) { i, _ -> touched.add(i) }
    return touched.sorted().mapNotNull { i ->
        val x = i % source.width - (frame?.x0 ?: 0)
        val y = i / source.width - (frame?.y0 ?: 0)
        if (x !in 0 until width || y !in 0 until height) null
        else if (covers(sheet, y * width + x)) i + 1 else -(i + 1)
    }
}

/** Replays manual cut strokes on actual independent masks without changing any untouched opening.
 * Last stroke wins. Opening outside the eligible subject or addressing an absent/ambiguous paint
 * is an explicit conflict. The caller supplies the pre-repair subject so a previous stock edit
 * cannot prevent a later opening. */
fun Separation.applyManualCuts(
    source: RgbaImage, frame: CropRect?, eligible: BooleanArray, edits: List<ManualCutStroke>,
): Separation {
    if (edits.isEmpty()) return this
    require(eligible.size == index.size)
    require(sheets.size <= 16) { "Manual cut editing is limited to 16 sheets." }
    val masks = sheets.indices.map { mask(it) }
    for (edit in edits) {
        val sheet = sheets.indexOfFirst { it.color == edit.color }
        require(sheet >= 0 && sheets.count { it.color == edit.color } == 1) {
            "Manual cut paint is missing or ambiguous. Restore its paint or clear the manual cuts."
        }
        val stroke = edit.stroke
        require(!stroke.region)
        if (edit.expected.isNotEmpty()) {
            val touched = mutableSetOf<Int>()
            visitBrushPixels(source.width, source.height, stroke.points, stroke.radius) { i, _ ->
                val x = i % source.width - (frame?.x0 ?: 0)
                val y = i / source.width - (frame?.y0 ?: 0)
                if (x in 0 until width && y in 0 until height) touched.add(i)
            }
            require(edit.expected.size == touched.size && edit.expected.all {
                it != Int.MIN_VALUE && kotlin.math.abs(it) - 1 in touched
            } && edit.expected.map { kotlin.math.abs(it) }.toSet().size == touched.size) {
                "Manual cut footprint changed. Restore the previous frame or remove the conflicting cut."
            }
            for (signed in edit.expected) {
                require(signed != 0 && signed != Int.MIN_VALUE)
                val i = kotlin.math.abs(signed) - 1
                require(i in source.pixels.indices)
                val x = i % source.width - (frame?.x0 ?: 0)
                val y = i / source.width - (frame?.y0 ?: 0)
                require(x in 0 until width && y in 0 until height &&
                    masks[sheet][y * width + x] == (signed > 0)) {
                    "Manual cut geometry changed. Undo the upstream edit or remove the conflicting cut."
                }
            }
        }
        visitBrushPixels(source.width, source.height, stroke.points, stroke.radius) { i, _ ->
            val x = i % source.width - (frame?.x0 ?: 0)
            val y = i / source.width - (frame?.y0 ?: 0)
            if (x in 0 until width && y in 0 until height) {
                val p = y * width + x
                if (!stroke.restore || eligible[p]) masks[sheet][p] = stroke.restore
            }
        }
    }
    return Separation.fromMasks(width, height, sheets, masks, provenance = provenance)
}
