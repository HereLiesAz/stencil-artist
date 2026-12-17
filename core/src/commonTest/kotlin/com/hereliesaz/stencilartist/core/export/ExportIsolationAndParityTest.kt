package com.hereliesaz.stencilartist.core.export

import com.hereliesaz.stencilartist.core.DiagnosticOverlays
import com.hereliesaz.stencilartist.core.RgbaImage
import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.Sheet
import com.hereliesaz.stencilartist.core.StencilInspection
import com.hereliesaz.stencilartist.core.StencilPackManifest
import com.hereliesaz.stencilartist.core.vector.Vectorizer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/**
 * P6.7: running every diagnostic overlay and cut inspection between two export passes must leave the
 * separation's pixels, masks, manifest and every export byte-identical. The fixture is asymmetric, framed,
 * has a transparent hole and nested (overlapping) independent masks so a mirrored or re-rasterised result
 * would be caught.
 */
class ExportIsolationAndParityTest {
    private val w = 40
    private val h = 24

    private fun fixture(): Separation {
        val frame = BooleanArray(w * h) { i -> val x = i % w; val y = i / w; x in 2..30 && y in 2..20 && !(x in 8..14 && y in 7..13) }
        val island = BooleanArray(w * h) { i -> val x = i % w; val y = i / w; x in 10..12 && y in 9..11 }
        val nested = BooleanArray(w * h) { i -> val x = i % w; val y = i / w; x in 20..36 && y in 4..9 }
        return Separation.fromMasks(
            w, h,
            listOf(Sheet(0xFF202020.toInt()), Sheet(0xFFCC3300.toInt()), Sheet(0xFF33AA66.toInt())),
            listOf(frame, island, nested),
        )
    }

    private data class Snapshot(
        val renders: List<List<Int>>,
        val masks: List<List<Boolean>>,
        val manifest: String,
        val exports: List<String>,
        val pdf: List<Byte>,
    )

    private fun snapshot(s: Separation): Snapshot {
        val drawing = Vectorizer.vectorize(s)
        val size = PhysicalSize(300.0)
        val exports = buildList {
            add(SvgExporter.export(drawing, size))
            add(DxfExporter.export(drawing, size))
            add(HpglExporter.export(drawing, size))
            add(GcodeExporter.export(drawing, size))
            for (sheet in s.sheets.indices) {
                add(SvgExporter.export(drawing, size, sheet))
                add(HpglExporter.export(drawing, size, sheet))
            }
        }
        return Snapshot(
            renders = listOf(s.render().toList()) + s.sheets.indices.map { s.render(it).toList() },
            masks = s.sheets.indices.map { s.mask(it).toList() },
            manifest = StencilPackManifest.encode(s),
            exports = exports,
            pdf = PrintPdf.make(s, PrintOptions(300.0)).toList(),
        )
    }

    private fun runAllDiagnostics(s: Separation) {
        val source = RgbaImage(w, h, s.render())
        DiagnosticOverlays.crop(w, h, null)
        DiagnosticOverlays.depthContours(source, FloatArray(w * h) { (it % w).toFloat() / w })
        DiagnosticOverlays.depthContours(source, null)
        DiagnosticOverlays.difference(source, RgbaImage(w, h, IntArray(w * h)))
        for (sheet in s.sheets.indices) {
            DiagnosticOverlays.gradient(s, sheet)
            DiagnosticOverlays.bridges(s, sheet, 300.0)
            StencilInspection.inspect(s, sheet, 300.0, 2.0)
            StencilInspection.assessIslands(s.mask(sheet), w, h, 300.0)
        }
    }

    @Test
    fun diagnosticsAndInspectionNeverChangeSeparationOrExports() {
        val s = fixture()
        val before = snapshot(s)
        runAllDiagnostics(s)
        val after = snapshot(s)
        assertEquals(before.pdf, after.pdf, "PDF changed")
        assertEquals(before.manifest, after.manifest)
        assertEquals(before.masks, after.masks)
        assertEquals(before.renders, after.renders)
        assertEquals(before.exports.size, after.exports.size)
        before.exports.zip(after.exports).forEachIndexed { i, (a, b) -> assertEquals(a, b, "export $i changed") }
    }

    @Test
    fun fixtureKeepsTransparentHoleAndAsymmetry() {
        val s = fixture()
        val pixels = s.render()
        // Hole inside the frame stays transparent (no sheet paints it except the island in its centre).
        assertEquals(0, pixels[8 * w + 9] ushr 24)
        // Island inside the hole is painted.
        assertEquals(0xFFCC3300.toInt(), pixels[10 * w + 11])
        // Asymmetric: the mirrored position is not the same colour.
        assertContentEqualsNot(pixels, IntArray(pixels.size) { i -> pixels[(i / w) * w + (w - 1 - i % w)] })
    }

    private fun assertContentEqualsNot(a: IntArray, b: IntArray) {
        try {
            assertContentEquals(a, b)
        } catch (_: AssertionError) {
            return
        }
        throw AssertionError("fixture is mirror-symmetric")
    }
}
