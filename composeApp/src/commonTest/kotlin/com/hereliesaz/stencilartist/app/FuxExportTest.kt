package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.Sheet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The Graffux `.fux` export: one layer per sheet for Graffux, and the stencil `design` GraffitiXR reads. */
class FuxExportTest {
    private fun twoSheets(): Separation {
        val w = 8
        val h = 8
        val index = IntArray(w * h) { i -> if (i % w < 4) 0 else 1 }
        return Separation(w, h, listOf(Sheet(0xFF202020.toInt()), Sheet(0xFFE0E0E0.toInt())), index)
    }

    // FUX archive tests run on a host JVM. The archive contract only needs deterministic PNG payloads;
    // Android's Bitmap encoder is exercised by Android instrumentation, not by the host-JVM archive test.
    private fun export() = RasterExports.fux(twoSheets()) { _, _, _ -> byteArrayOf(1, 2, 3) }

    private fun entries(file: ExportFile): Map<String, ByteArray> {
        val bytes = file.bytes
        fun u16(at: Int) = (bytes[at].toInt() and 0xFF) or ((bytes[at + 1].toInt() and 0xFF) shl 8)
        fun u32(at: Int) = u16(at).toLong() or (u16(at + 2).toLong() shl 16)
        val result = linkedMapOf<String, ByteArray>()
        var offset = 0
        while (offset + 30 <= bytes.size && u32(offset) == 0x04034b50L) {
            val size = u32(offset + 18).toInt()
            val nameLength = u16(offset + 26)
            val extraLength = u16(offset + 28)
            val nameStart = offset + 30
            val dataStart = nameStart + nameLength + extraLength
            val name = bytes.copyOfRange(nameStart, nameStart + nameLength).decodeToString()
            result[name] = bytes.copyOfRange(dataStart, dataStart + size)
            offset = dataStart + size
        }
        return result
    }

    @Test
    fun namedAsAFuxWithItsOwnMime() {
        val file = export()
        assertEquals("stencil.fux", file.name)
        assertEquals(RasterExports.FUX_MIME, file.mimeType)
    }

    @Test
    fun carriesAProjectManifestAndEverySheet() {
        val archive = entries(export())
        val manifest = assertNotNull(archive["project.json"]).decodeToString()
        assertTrue("thumbnail.png" in archive)
        assertTrue(archive.keys.any { it.endsWith("_sheet_1.png") })
        assertTrue(archive.keys.any { it.endsWith("_sheet_2.png") })
        assertTrue(archive.keys.any { it.startsWith("design_stencil-") })
        assertTrue("\"layers\":[" in manifest)
    }

    @Test
    fun oneLayerPerSheetForGraffuxAndAStencilDesignForGraffitiXr() {
        val archive = entries(export())
        val body = assertNotNull(archive["project.json"]).decodeToString()
        assertTrue("\"name\":\"Sheet 1\"" in body && "\"name\":\"Sheet 2\"" in body)
        assertTrue("\"isStencil\":true" in body)
        assertTrue("\"stencilSheets\":[" in body)
        assertTrue("\"color\":${0xFF202020L}" in body && "\"color\":${0xFFE0E0E0L}" in body)
        assertTrue("file:///projects/stencil-" in body)
    }
}
