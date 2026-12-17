package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

class VirtualPaintEvidenceTest {
    @Test fun colourCellsHaveStableIdsRecoverableSamplesAndStraightAlpha() {
        val pixels = intArrayOf(0xFF000000.toInt(), 0x80060704.toInt(), -1, 0x00112233, 0xFFFF0000.toInt(), -1)
        val image = RgbaImage(3, 2, pixels.copyOf())
        val evidence = VirtualPaintEvidence.fromSource(image, tonal = false)
        assertEquals(listOf(0, 31744, 32767), evidence.paintIds)
        assertEquals(3, evidence.spatialRegions)
        assertEquals(0, evidence.paintIdAt(1))
        assertNull(evidence.paintIdAt(3))
        assertEquals(0x00112233, evidence.sampleAt(3))
        // Mean of (0,0,0) and (6,7,4), rounded to (3,4,2); alpha is not averaged.
        assertContentEquals(intArrayOf(0xFF030402.toInt(), 0x80030402.toInt(), -1, 0, 0xFFFF0000.toInt(), -1),
            evidence.render().pixels)
        val quality = evidence.reconstructionError()
        assertEquals(5, quality.comparedPixels)
        assertEquals(0, quality.alphaMismatch)
        assertTrue(quality.meanDeltaE > 0.0)
        assertContentEquals(pixels, image.pixels)
        val reversed = VirtualPaintEvidence.fromSource(RgbaImage(3, 2, pixels.reversedArray()), tonal = false)
        assertEquals(evidence.paintIds, reversed.paintIds)
        assertEquals(0xFF030402.toInt(), reversed.paintColor(0))
    }

    @Test fun toneReferenceDoesNotPremultiplyPartialAlphaTwice() {
        val image = RgbaImage(3, 1, intArrayOf(0x80FFFFFF.toInt(), 0xFF808080.toInt(), 0))
        val fine = VirtualPaintEvidence.fromSource(image, tonal = true)
        assertEquals(listOf(128), fine.paintIds)
        assertContentEquals(image.pixels, fine.render().pixels)
        assertEquals(0.0, fine.reconstructionError().meanDeltaE)
        assertEquals(0, fine.reconstructionError().alphaMismatch)
    }

    @Test fun disconnectedRegionsOfOnePaintHaveDistinctNeighboursAndBoundaryWeights() {
        val image = RgbaImage(3, 3, IntArray(9) { if (it % 3 == 1) -1 else 0xFF000000.toInt() })
        val fine = VirtualPaintEvidence.fromSource(image, tonal = false)
        val middle = assertNotNull(fine.regionAt(1, 2))
        assertEquals(1, middle.anchor)
        assertEquals(3, middle.pixels)
        assertEquals(CropRect(1, 0, 2, 3), middle.bounds)
        assertEquals(listOf(VirtualRegionNeighbour(0, 0, 3), VirtualRegionNeighbour(2, 0, 3)), middle.neighbours)
        assertEquals(2, middle.neighbourCount)
        val bounded = assertNotNull(fine.regionAt(1, 0, maxNeighbours = 1))
        assertEquals(1, bounded.neighbours.size)
        assertEquals(2, bounded.neighbourCount)
        assertEquals(3, fine.spatialRegions)
        assertNull(fine.regionAt(-1, 0))
    }

    @Test fun checkerboardAndEmptySourceHaveBoundedEvidenceWithoutInventedPaint() {
        val image = RgbaImage(32, 32, IntArray(1024) { if ((it % 32 + it / 32) % 2 == 0) -1 else 0xFF000000.toInt() })
        val fine = VirtualPaintEvidence.fromSource(image, tonal = false)
        assertEquals(2, fine.virtualLayers)
        assertEquals(1024, fine.spatialRegions)
        // 1,024 shorts plus 32,768 fixed palette entries of 20 primitive bytes each.
        assertEquals(657408L, fine.retainedArrayBytes)
        val region = assertNotNull(fine.regionAt(10, 10))
        assertEquals(1, region.pixels)
        assertEquals(listOf(298, 329, 331, 362), region.neighbours.map { it.anchor })
        assertTrue(region.neighbours.all { it.sharedEdges == 1 })
        val empty = VirtualPaintEvidence.fromSource(RgbaImage(2, 2, IntArray(4)), tonal = false)
        assertEquals(0, empty.virtualLayers)
        assertEquals(0, empty.spatialRegions)
        assertNull(empty.regionAt(0, 0))
        assertContentEquals(IntArray(4), empty.render().pixels)
    }

    @Test fun colourAndToneReuseFineFeaturesAcrossSheetCountsAndRejectAnotherSource() {
        val image = RgbaImage(12, 12, IntArray(144) { if (it % 12 < 6) 0xFF000000.toInt() else -1 })
        val colour = ColorSeparator.prepareFine(image, 1)
        val tone = TonalSeparator.prepareFine(image, 1)
        for (count in listOf(2, 1, 2)) {
            val c = assertNotNull(ColorSeparator.separate(image, ColorParams(count, 1, 1), progressive = true, evidence = colour))
            val t = assertNotNull(TonalSeparator.separate(image, TonalParams(count, 1, 1, base = Base.DARK), progressive = true, evidence = tone))
            assertSame(colour, c.evidence)
            assertSame(tone, t.evidence)
            assertEquals(count, c.separation.sheets.size)
            assertEquals(count, t.separation.sheets.size)
            if (count == 2) {
                assertContentEquals(image.pixels, c.separation.render())
                assertContentEquals(image.pixels, t.separation.render())
            }
        }
        val changed = RgbaImage(12, 12, IntArray(144) { 0xFFFF0000.toInt() })
        val result = assertNotNull(ColorSeparator.separate(changed, ColorParams(2, 1, 1), progressive = true, evidence = colour))
        assertNotSame(colour, result.evidence)
        assertEquals(listOf(31744), result.evidence.paintIds)
        assertContentEquals(changed.pixels, result.separation.render())
    }

    @Test fun mutatedArraysAreRejectedRatherThanReusingStaleLabels() {
        val input = RgbaImage(8, 8, IntArray(64))
        val before = VirtualPaintEvidence.fromSource(input, false)
        input.pixels.fill(-1) // invalid use of borrowed input, but must not crash the separator
        assertFailsWith<IllegalArgumentException> { before.render() }
        val repaired = assertNotNull(ColorSeparator.separate(input, ColorParams(1, 1, 1), progressive = true, evidence = before))
        assertContentEquals(IntArray(64) { -1 }, repaired.separation.render())
        val protected = BooleanArray(64)
        val guarded = ColorSeparator.prepareFine(input, 3, protected)
        protected[0] = true
        val refreshed = assertNotNull(ColorSeparator.separate(input, ColorParams(1, 3, 1), protected, progressive = true, evidence = guarded))
        assertNotSame(guarded, refreshed.evidence)
        assertEquals(1, refreshed.separation.provenance?.protectedPixels)
    }

    @Test fun regionQueriesCanBeCancelledWithoutChangingEvidence() {
        val source = RgbaImage(128, 128, IntArray(16384) { -1 })
        val virtual = VirtualPaintEvidence.fromSource(source, false)
        var checks = 0
        assertFailsWith<IllegalStateException> {
            virtual.regionAt(0, 0, checkCancelled = { if (++checks == 3) error("cancel") })
        }
        assertEquals(16384, assertNotNull(virtual.regionAt(0, 0)).pixels)
    }

    @Test fun preparedSmoothingProtectionAndCropDoNotDestroyOriginalAtomEvidence() {
        val center = 40
        val image = RgbaImage(9, 9, IntArray(81) { if (it == center) 0xFF000000.toInt() else 0xFF808080.toInt() })
        val raw = VirtualPaintEvidence.fromSource(image, false)
        val smooth = ColorSeparator.prepareFine(image, 3)
        val protect = BooleanArray(81) { it == center }
        val guarded = ColorSeparator.prepareFine(image, 3, protect)
        assertEquals(0, raw.paintIdAt(center))
        assertEquals(16912, smooth.paintIdAt(center))
        assertEquals(0, guarded.paintIdAt(center))
        val rebuilt = assertNotNull(ColorSeparator.separate(image, ColorParams(2, 3, 1), protect, progressive = true, evidence = smooth))
        assertNotSame(smooth, rebuilt.evidence)
        assertEquals(0, rebuilt.evidence.paintIdAt(center))
        val cropped = Framing.keepInside(image, CropRect(0, 0, 3, 3))
        assertNull(ColorSeparator.prepareFine(cropped, 1).paintIdAt(center))
        assertEquals(0xFF000000.toInt(), raw.sampleAt(center))
        assertEquals(1, assertNotNull(raw.regionAt(4, 4)).pixels)
    }
}
