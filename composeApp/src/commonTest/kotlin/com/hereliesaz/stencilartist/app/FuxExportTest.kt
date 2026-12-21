package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.Sheet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Graffux `.fux` export: one layer per sheet for Graffux, and the stencil `design` GraffitiXR reads. */
class FuxExportTest {
    private fun twoSheets(): Separation {
        val w = 8
        val h = 8
        val index = IntArray(w * h) { i -> if (i % w < 4) 0 else 1 }
        return Separation(w, h, listOf(Sheet(0xFF202020.toInt()), Sheet(0xFFE0E0E0.toInt())), index)
    }

    /** A stored ZIP keeps its entry bytes verbatim, so the text of project.json can be read straight out of it. */
    private fun text(file: ExportFile) = file.bytes.decodeToString()

    @Test
    fun namedAsAFuxWithItsOwnMime() {
        val file = RasterExports.fux(twoSheets())
        assertEquals("stencil.fux", file.name)
        assertEquals(RasterExports.FUX_MIME, file.mimeType)
    }

    @Test
    fun carriesAProjectManifestAndEverySheet() {
        val body = text(RasterExports.fux(twoSheets()))
        assertTrue("project.json" in body)
        assertTrue("thumbnail.png" in body)
        assertTrue("_sheet_1.png" in body && "_sheet_2.png" in body)
        assertTrue("design_stencil-" in body)
    }

    @Test
    fun oneLayerPerSheetForGraffuxAndAStencilDesignForGraffitiXr() {
        val body = text(RasterExports.fux(twoSheets()))
        assertTrue("\"layers\":[" in body)
        assertTrue("\"name\":\"Sheet 1\"" in body && "\"name\":\"Sheet 2\"" in body)
        assertTrue("\"isStencil\":true" in body)
        assertTrue("\"stencilSheets\":[" in body)
        // Sheet colours are unsigned ARGB: 0xFF202020 and 0xFFE0E0E0.
        assertTrue("\"color\":${0xFF202020L}" in body && "\"color\":${0xFFE0E0E0L}" in body)
        assertTrue("file:///projects/stencil-" in body)
    }
}
