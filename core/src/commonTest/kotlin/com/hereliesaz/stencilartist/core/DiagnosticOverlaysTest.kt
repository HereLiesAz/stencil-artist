package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Display-only rasters: literal patterns, alignment and a hard no-mutation guarantee. */
class DiagnosticOverlaysTest {

    @Test
    fun cropOverlayDimsOnlyOutsideTheBox() {
        val result = DiagnosticOverlays.crop(3, 2, CropRect(1, 0, 2, 2))
        assertEquals(
            listOf(DiagnosticOverlays.OUTSIDE_CROP, 0, DiagnosticOverlays.OUTSIDE_CROP,
                DiagnosticOverlays.OUTSIDE_CROP, 0, DiagnosticOverlays.OUTSIDE_CROP),
            result.pixels.toList(),
        )
        assertTrue(DiagnosticOverlays.crop(3, 2, null).pixels.all { it == 0 })
    }

    @Test
    fun depthContoursNeedRealDepthAndPreserveSourcePixels() {
        val source = RgbaImage(2, 2, intArrayOf(0xFF000001.toInt(), 0xFF000002.toInt(), 0xFF000003.toInt(), 0xFF000004.toInt()))
        val before = source.pixels.copyOf()
        assertNull(DiagnosticOverlays.depthContours(source, null))
        val edges = assertNotNull(DiagnosticOverlays.depthContours(source, floatArrayOf(0f, 1f, 0f, 1f)))
        assertEquals(2, edges.width)
        assertTrue(edges.pixels.any { it != 0 })
        assertContentEquals(before, source.pixels, "the builder must not touch the source")
    }

    @Test
    fun gradientMarksOnlyTheSelectedSheetAndPointsDownstream() {
        val stencil = Separation.fromMasks(
            5, 5, listOf(Sheet(0xFF000000.toInt()), Sheet(0xFFFFFFFF.toInt())),
            listOf(BooleanArray(25), BooleanArray(25)),
            liftZones = listOf(LiftZone(1, 1, 1, LiftDirection.RIGHT), LiftZone(0, 3, 3, LiftDirection.UP)),
        )
        val marked = DiagnosticOverlays.gradient(stencil, 1)
        assertEquals(DiagnosticOverlays.GRADIENT_MARKER, marked.pixels[1 * 5 + 1])
        assertEquals(DiagnosticOverlays.GRADIENT_MARKER, marked.pixels[1 * 5 + 2])
        assertEquals(DiagnosticOverlays.GRADIENT_MARKER, marked.pixels[1 * 5 + 3])
        assertEquals(0, marked.pixels[3 * 5 + 3], "another sheet's zone is not drawn")
        assertEquals(3, marked.pixels.count { it != 0 })
    }

    @Test
    fun bridgeOverlayNeverChangesTheCommittedCuts() {
        val cut = BooleanArray(81) { i ->
            val x = i % 9; val y = i / 9
            x in 2..6 && y in 2..6 && (x == 2 || x == 6 || y == 2 || y == 6)
        }
        val stencil = Separation.fromMasks(9, 9, listOf(Sheet(0xFF111111.toInt())), listOf(cut))
        val before = stencil.mask(0)
        val result = DiagnosticOverlays.bridges(stencil, 0, 90.0)
        assertEquals(81, result.pixels.size)
        assertTrue(result.pixels.all {
            it == 0 || it == DiagnosticOverlays.BRIDGE_CONCEALED || it == DiagnosticOverlays.BRIDGE_EXPOSED || it == DiagnosticOverlays.BRIDGE_WEAK
        })
        assertContentEquals(before, stencil.mask(0), "an overlay is display data, never a cut")
        val solid = Separation.fromMasks(3, 3, listOf(Sheet(0xFF111111.toInt())), listOf(BooleanArray(9)))
        assertTrue(DiagnosticOverlays.bridges(solid, 0, 3.0).pixels.all { it == 0 })
    }

    /** A ring round a 12 mm island on a 30 mm sheet, open for two pixels on the given rows. */
    private fun ringCut(vararg gapRows: Int) = BooleanArray(900) { i ->
        val x = i % 30; val y = i / 30
        val ring = x in 8..21 && y in 8..21 && !(x in 9..20 && y in 9..20)
        ring && !(x in 14..15 && y in gapRows)
    }

    @Test
    fun bridgeOverlayColoursTheHoldingStockByLaterCoverage() {
        val cut = ringCut(8, 21)
        val stencil = Separation.fromMasks(30, 30, listOf(Sheet(0xFF111111.toInt()), Sheet(0xFFEEEEEE.toInt())),
            listOf(cut, BooleanArray(900) { it / 30 < 15 }))
        val pixels = DiagnosticOverlays.bridges(stencil, 0, 30.0).pixels
        assertEquals(DiagnosticOverlays.BRIDGE_CONCEALED, pixels[8 * 30 + 14])
        assertEquals(DiagnosticOverlays.BRIDGE_EXPOSED, pixels[21 * 30 + 14])
        for (i in pixels.indices) if (cut[i]) assertEquals(0, pixels[i], "openings are never coloured")
    }

    @Test
    fun aLoneBridgeIsDrawnAsWeak() {
        val stencil = Separation.fromMasks(30, 30, listOf(Sheet(0xFF111111.toInt())), listOf(ringCut(8)))
        val pixels = DiagnosticOverlays.bridges(stencil, 0, 30.0).pixels
        assertEquals(DiagnosticOverlays.BRIDGE_WEAK, pixels[8 * 30 + 14])
    }

    @Test
    fun differenceIsTransparentOnEqualityAndTintsOnlyChangedPixels() {
        val reference = RgbaImage(2, 1, intArrayOf(0xFF000000.toInt(), 0xFF112233.toInt()))
        val candidate = RgbaImage(2, 1, intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt()))
        val before = candidate.pixels.copyOf()
        val result = DiagnosticOverlays.difference(reference, candidate)
        assertEquals(0, result.pixels[0])
        assertTrue(result.pixels[1] != 0)
        assertEquals(1, result.pixels.count { it != 0 })
        assertContentEquals(before, candidate.pixels, "comparison is read-only")
    }
}
