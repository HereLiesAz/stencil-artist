package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The single Detail control: it must buy resolution and give back smoothing, never the other way round. */
class DetailControlTest {
    private fun image(size: Int) = RgbaImage(size, size, IntArray(size * size) { 0xFF808080.toInt() })
    private fun depth(size: Int) = FloatArray(size * size) { .5f }

    @Test fun theDefaultDetailIsExactlyTheOldBehaviour() {
        val default = LightingParams()
        assertEquals(.5f, default.detail)
        assertEquals(LightingParams.MESH_DEFAULT, default.meshEdge, "the grid was 128 cells before the control existed")
        assertEquals(default.smoothing, default.filterStrength, "the depth filter was applied whole")
        assertEquals(LightingParams(smoothing = 1.7f).smoothing, LightingParams(smoothing = 1.7f).filterStrength)
    }

    @Test fun detailSpansTheWholeMeshRange() {
        assertEquals(LightingParams.MESH_MIN, LightingParams(detail = 0f).meshEdge)
        assertEquals(LightingParams.MESH_MAX, LightingParams(detail = 1f).meshEdge)
        assertTrue(LightingParams(detail = .25f).meshEdge < LightingParams(detail = .75f).meshEdge)
        assertTrue(LightingParams.MESH_MAX <= ReliefMesh.MAX_EDGE, "the mesh must accept the finest grid detail asks for")
    }

    @Test fun moreDetailFiltersTheDepthLess() {
        val soft = LightingParams(smoothing = 1f, detail = 0f).filterStrength
        val fine = LightingParams(smoothing = 1f, detail = 1f).filterStrength
        assertTrue(soft > 1f, "less detail smooths more than before")
        assertTrue(fine in 0f..0.2f, "full detail keeps only a sliver of the filter, got $fine")
        assertEquals(0f, LightingParams(smoothing = 0f, detail = 1f).filterStrength, "raw depth stays raw")
        assertEquals(0f, LightingParams(smoothing = 0f, detail = 0f).filterStrength)
    }

    @Test fun aFinerReliefHasMoreVerticesOnTheSameImage() {
        val size = 400
        val coarse = ReliefScene.prepare(image(size), depth(size), LightingParams(enabled = true, detail = 0f))
        val fine = ReliefScene.prepare(image(size), depth(size), LightingParams(enabled = true, detail = 1f))
        assertTrue(fine.meshVertexCount > coarse.meshVertexCount * 4, "${coarse.meshVertexCount} -> ${fine.meshVertexCount}")
    }

    @Test fun aSmallImageIsNeverUpsampledPastItsPixels() {
        val size = 40
        val scene = ReliefScene.prepare(image(size), depth(size), LightingParams(enabled = true, detail = 1f))
        assertTrue(scene.meshVertexCount <= (size + 1) * (size + 1) * 4, "one cell per pixel at most, not a grid of ${LightingParams.MESH_MAX}")
    }
}
