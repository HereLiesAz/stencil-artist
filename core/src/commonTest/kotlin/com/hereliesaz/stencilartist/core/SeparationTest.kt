package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SeparationTest {

    private val black = 0xFF000000.toInt()
    private val grey = 0xFF808080.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val none = Separation.NONE

    /** One pixel outside the subject, then one showing each of three sheets. */
    private fun three(colors: List<Int>) = Separation(4, 1, colors.map { Sheet(it) }, intArrayOf(none, 0, 1, 2))

    @Test
    fun theFinishedPieceShowsEveryPixelInItsOwnSheetsColourAndLeavesCutOutsTransparent() {
        assertContentEquals(intArrayOf(0, black, grey, white), three(listOf(black, grey, white)).render())
        assertContentEquals(intArrayOf(0, white, grey, black), three(listOf(white, grey, black)).render())
    }

    @Test
    fun aDarkImageGoesBlackBaseGreyMidtoneWhiteSecondary() {
        val s = three(listOf(black, grey, white))
        assertContentEquals(intArrayOf(0, black, black, black), s.render(0), "base: the whole subject")
        assertContentEquals(intArrayOf(0, 0, grey, grey), s.render(1), "midtone: grey and lighter")
        assertContentEquals(intArrayOf(0, 0, 0, white), s.render(2), "secondary: the lightest")
    }

    @Test
    fun aLightImageGoesWhiteBaseGreyMidtoneBlackSecondary() {
        val s = three(listOf(white, grey, black))
        assertContentEquals(intArrayOf(0, white, white, white), s.render(0), "base: the whole subject")
        assertContentEquals(intArrayOf(0, 0, grey, grey), s.render(1), "midtone: grey and darker")
        assertContentEquals(intArrayOf(0, 0, 0, black), s.render(2), "secondary: the darkest")
    }

    @Test
    fun overpaintedSheetsNestAndExclusiveSheetsPartitionTheSubject() {
        val index = intArrayOf(none, 0, 1, 2, 3, 4, 2, 0)
        val s = Separation(8, 1, List(5) { Sheet(black) }, index)
        for (sheet in 1 until 5) {
            val outer = s.mask(sheet - 1)
            val inner = s.mask(sheet)
            for (i in index.indices) assertTrue(!inner[i] || outer[i], "sheet $sheet escapes sheet ${sheet - 1} at $i")
        }
        val counted = IntArray(index.size)
        for (sheet in 0 until 5) s.mask(sheet, Coverage.EXCLUSIVE).forEachIndexed { i, on -> if (on) counted[i]++ }
        assertContentEquals(IntArray(index.size) { if (index[it] == none) 0 else 1 }, counted)
    }

    @Test
    fun sheetsMayBeAnyColourAndAnyNumber() {
        val colors = List(40) { (0xFF shl 24) or (it * 6 shl 16) or (255 - it * 6 shl 8) or (it * 37 and 0xFF) }
        val index = IntArray(40) { it }
        val s = Separation(40, 1, colors.map { Sheet(it) }, index)
        assertContentEquals(colors.toIntArray(), s.render())
        assertEquals(colors[17], s.render(17)[39])
        assertEquals(0, s.render(17)[16])
    }

    @Test
    fun rasterExportPlanesPreserveStraightAlphaAndOnlyShowCutPixels() {
        val base = 0x80102030.toInt()
        val middle = 0x40305070
        val top = 0xFFDCBA98.toInt()
        // The fixture is specified in paint order with a hole at each end.
        val s = Separation(7, 1, listOf(Sheet(base), Sheet(middle), Sheet(top)),
            intArrayOf(none, 0, 1, 2, 1, 0, none))
        assertContentEquals(
            intArrayOf(0, base, base, base, base, base, 0),
            s.render(0), "First PNG must preserve the complete base cut and its supplied alpha")
        assertContentEquals(
            intArrayOf(0, 0, middle, middle, middle, 0, 0),
            s.render(1), "Second PNG overlays only its cut; uncut stock is transparent")
        assertContentEquals(
            intArrayOf(0, 0, 0, top, 0, 0, 0),
            s.render(2), "Final PNG contains only the smallest, latest cut")
        assertContentEquals(
            intArrayOf(0, base, middle, top, middle, base, 0),
            s.render(), "Composite PNG must match the finished preview, not flatten to white")
    }

    @Test
    fun rasterExportsNeverAssumeThreeSheetsOrAWhiteBackground() {
        val palette = listOf(0x80FF1122.toInt(), 0xFF00EE33.toInt(),
            0x200000FF, 0xFFFFCC00.toInt(), 0xFF102030.toInt())
        val s = Separation(3, 2, palette.map(::Sheet),
            intArrayOf(none, 0, 4, 2, 3, none))
        assertContentEquals(intArrayOf(0, palette[0], palette[4], palette[2],
            palette[3], 0), s.render())
        assertContentEquals(intArrayOf(0, 0, palette[4], 0, 0, 0),
            s.render(4))
        assertContentEquals(intArrayOf(0, palette[0], palette[0], palette[0],
            palette[0], 0), s.render(0))
        // All exported planes retain the same dimensions and pixel layout as the source.
        assertEquals(6, s.render(4).size)
        assertEquals(6, s.render().size)
    }

    @Test
    fun independentPaintOpeningsPermitDeferredReconstructionWithoutNestedCuts() {
        // Grey intentionally skips the eye. White later covers part of that unpainted area.
        // The grey bridge remains uncut even where its absence would be hidden by white.
        val masks = listOf(
            booleanArrayOf(false, true, true, true, true, false),
            booleanArrayOf(false, false, true, false, true, false),
            booleanArrayOf(false, false, true, true, false, false),
        )
        val s = Separation.fromMasks(6, 1, listOf(Sheet(black), Sheet(grey), Sheet(white)), masks)
        assertContentEquals(intArrayOf(none, 0, 2, 2, 1, none), s.index)
        assertContentEquals(booleanArrayOf(false, false, true, false, true, false), s.mask(1))
        assertContentEquals(booleanArrayOf(false, false, true, true, false, false), s.mask(2))
        assertContentEquals(intArrayOf(0, black, white, white, grey, 0), s.render())
        assertContentEquals(intArrayOf(0, 0, grey, 0, grey, 0), s.render(1))
        assertContentEquals(intArrayOf(0, 0, white, white, 0, 0), s.render(2))
        assertContentEquals(booleanArrayOf(false, false, true, true, false, false),
            s.mask(2, Coverage.EXCLUSIVE))
    }

    @Test
    fun cumulativePaintingShowsTheActualEarlierOpeningsIncludingHiddenUnderpaint() {
        val s = Separation.fromMasks(5, 1, listOf(Sheet(black), Sheet(grey), Sheet(white)), listOf(
            booleanArrayOf(true, true, false, false, false),
            booleanArrayOf(false, true, false, true, false),
            booleanArrayOf(true, false, true, true, false),
        ))
        assertContentEquals(intArrayOf(black, black, 0, 0, 0), s.renderThrough(0))
        assertContentEquals(intArrayOf(black, grey, 0, grey, 0), s.renderThrough(1))
        assertContentEquals(intArrayOf(white, grey, white, white, 0), s.renderThrough(2))
        assertContentEquals(intArrayOf(0, black, grey, grey), three(listOf(black, grey, white)).renderThrough(1))
        assertFailsWith<IllegalArgumentException> { s.renderThrough(-1) }
        assertFailsWith<IllegalArgumentException> { s.renderThrough(3) }
    }

    @Test
    fun independentMasksAreDefensivelyCopiedAndRequireValidDimensions() {
        val input = booleanArrayOf(true, false)
        val s = Separation.fromMasks(2, 1, listOf(Sheet(black)), listOf(input))
        input[0] = false
        val read = s.mask(0)
        read[0] = false
        assertContentEquals(booleanArrayOf(true, false), s.mask(0))
        assertFailsWith<IllegalArgumentException> {
            Separation.fromMasks(2, 1, listOf(Sheet(black)), listOf(booleanArrayOf(true)))
        }
        assertFailsWith<IllegalArgumentException> {
            Separation.fromMasks(2, 1, listOf(Sheet(black)), emptyList())
        }
    }

    @Test
    fun viewOnlyRenderVisibleRevealsActualUnderpaintAndKeepsExportUnchanged() {
        val independent = Separation.fromMasks(
            width = 4,
            height = 1,
            sheets = listOf(Sheet(black), Sheet(grey), Sheet(white)),
            masks = listOf(
                booleanArrayOf(true, true, false, true),
                booleanArrayOf(false, true, false, false),
                booleanArrayOf(true, false, true, true),
            ),
        )
        val committed = independent.render().copyOf()
        assertContentEquals(committed, independent.renderVisible(emptySet()))
        assertContentEquals(intArrayOf(black, grey, 0, black), independent.renderVisible(setOf(2)))
        assertContentEquals(intArrayOf(black, black, 0, black), independent.renderVisible(setOf(1, 2)))
        assertContentEquals(intArrayOf(0, 0, 0, 0), independent.renderVisible(setOf(0, 1, 2)))
        assertContentEquals(committed, independent.render(), "view-only visibility must never alter committed export output")

        val nested = three(listOf(black, grey, white))
        assertContentEquals(intArrayOf(0, black, grey, grey), nested.renderVisible(setOf(2)))
        assertContentEquals(intArrayOf(0, black, black, black), nested.renderVisible(setOf(1, 2)))
        assertContentEquals(intArrayOf(0, 0, grey, white), nested.renderVisible(setOf(0)))
    }

    @Test
    fun consolidationProvenanceSurvivesRecolourExclusionLiftZonesAndIslandRepair() {
        val w = 9
        val h = 9
        val base = BooleanArray(w * h) { true }
        val ring = BooleanArray(w * h)
        for (y in 2..6) for (x in 2..6) {
            if (x == 2 || x == 6 || y == 2 || y == 6) ring[y * w + x] = true
        }
        val top = BooleanArray(w * h).also { it[2 * w + 4] = true }
        val expected = ConsolidationProvenance(
            virtualLayers = 12,
            spatialRegions = 19,
            requestedSheets = 3,
            achievedSheets = 3,
            protectedPixels = 8,
        )
        val s = Separation.fromMasks(w, h, listOf(Sheet(black), Sheet(grey), Sheet(white)), listOf(base, ring, top), provenance = expected)
        assertEquals(expected, s.provenance)
        assertEquals(expected, s.withSheetColor(0, 0xFF112233.toInt()).provenance)
        assertEquals(expected, s.excluding(BooleanArray(w * h) { it == 0 }).provenance)
        assertEquals(expected, s.withLiftZones(listOf(LiftZone(0, 4, 4, LiftDirection.RIGHT))).provenance)
        assertEquals(expected, s.withProvenance(expected).provenance)
        assertEquals(expected, IslandPlanner.repair(s, minimumBridgePixels = 1).separation.provenance)
    }

    @Test
    fun localPaintAssignmentsReplayFromSourceAndRespectExcludedPixels() {
        val source = RgbaImage(5, 1, intArrayOf(black, black, white, black, black))
        val original = Separation(5, 1, listOf(Sheet(black), Sheet(white)), intArrayOf(0, none, 1, 0, 0))
        val edit = RegionPaintConstraint(0, 0, white)
        assertContentEquals(intArrayOf(1, none, 1, 0, 0), original.constrainRegions(source, null, listOf(edit)).index)
        assertContentEquals(intArrayOf(0, none, 1, 0, 0), original.index)
        assertContentEquals(intArrayOf(1, none, none, none, none),
            original.regionPaintTargets(source, null, listOf(edit)))
        val framed = Separation(2, 1, original.sheets, intArrayOf(0, 0))
        assertContentEquals(intArrayOf(1, 1), framed.constrainRegions(source, CropRect(3, 0, 5, 1),
            listOf(RegionPaintConstraint(4, 0, white))).index)
        assertFailsWith<IllegalArgumentException> {
            original.constrainRegions(source, null, listOf(RegionPaintConstraint(0, 0, grey)))
        }
    }

    @Test
    fun manualCutsChangeOnlyTheNamedSheetAndNeverOpenExcludedPixels() {
        val source = RgbaImage(4, 1, intArrayOf(black, black, white, white))
        val base = Separation.fromMasks(4, 1, listOf(Sheet(black), Sheet(white)), listOf(
            booleanArrayOf(true, true, false, false), booleanArrayOf(false, true, true, false)))
        val eligible = booleanArrayOf(true, true, true, false)
        fun stroke(x: Float, open: Boolean) = ManualCutStroke(white, MaskStroke(listOf(MaskPoint(x, .5f)), .5f, open))
        val changed = base.applyManualCuts(source, null, eligible, listOf(stroke(.5f, true), stroke(1.5f, false), stroke(3.5f, true)))
        assertContentEquals(booleanArrayOf(true, false, true, false), changed.mask(1))
        assertContentEquals(booleanArrayOf(true, true, false, false), changed.mask(0))
        assertContentEquals(intArrayOf(white, black, white, 0), changed.render())
        assertContentEquals(booleanArrayOf(false, true, true, false), base.mask(1))
        assertFailsWith<IllegalArgumentException> {
            base.applyManualCuts(source, null, eligible, listOf(ManualCutStroke(grey, stroke(.5f, true).stroke)))
        }
    }

    @Test
    fun manualCutIdentityRejectsSamePaintWithChangedLocalGeometry() {
        val source = RgbaImage(2, 1, intArrayOf(black, white))
        val base = Separation(2, 1, listOf(Sheet(black), Sheet(white)), intArrayOf(0, 1))
        val stroke = MaskStroke(listOf(MaskPoint(.5f, .5f)), .5f, true)
        assertEquals(listOf(-1), base.cutStrokeIdentity(source, null, 1, stroke))
        val edit = ManualCutStroke(white, stroke, listOf(-1))
        val changed = base.applyManualCuts(source, null, booleanArrayOf(true, true), listOf(edit))
        assertContentEquals(intArrayOf(white, white), changed.render())
        assertFailsWith<IllegalArgumentException> {
            changed.applyManualCuts(source, null, booleanArrayOf(true, true), listOf(edit))
        }
    }

    @Test
    fun aSheetThatIsNotThereIsRefused() {
        val s = three(listOf(black, grey, white))
        assertFailsWith<IllegalArgumentException> { s.render(3) }
        assertFailsWith<IllegalArgumentException> { s.mask(-1) }
    }

    @Test fun aPaintGivenAsRgbAloneStaysOpaque() {
        val s = Separation(1, 1, listOf(Sheet(0xFF000000.toInt())), intArrayOf(0))
        assertEquals(0xFF336699.toInt(), s.withSheetColor(0, 0x336699).render().single())
    }
}
