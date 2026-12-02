package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.Sheet
import com.hereliesaz.stencilartist.core.export.GcodeOptions
import com.hereliesaz.stencilartist.core.export.TileSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** CutterExports' file naming, ZIP bundling and 32 MiB in-memory bundle limit (CutterExports.kt). */
class ExportLimitsTest {
    private val limit = 32L * 1024 * 1024

    /** 24 x 24: sheet 0 is the whole subject (left 16 columns), sheet 1 a block over it. */
    private fun twoSheets(): Separation {
        val w = 24
        val h = 24
        val index = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            when {
                x >= 16 -> Separation.NONE
                x in 4..11 && y in 6..17 -> 1
                else -> 0
            }
        }
        return Separation(w, h, listOf(Sheet(0xFF202020.toInt()), Sheet(0xFFE0E0E0.toInt())), index)
    }

    @Test
    fun wholePieceIsOneFileInEveryFormat() {
        for (format in CutterFormat.entries) {
            val file = CutterExports.make(twoSheets(), format, widthMm = 200.0)
            assertEquals("stencil.${format.extension}", file.name, format.name)
            assertEquals(format.mimeType, file.mimeType)
            assertTrue(file.bytes.isNotEmpty())
        }
    }

    @Test
    fun oneSheetIsNamedAfterItsNumber() {
        val file = CutterExports.make(twoSheets(), CutterFormat.SVG, widthMm = 200.0, sheet = 1)
        assertEquals("stencil-sheet-02.svg", file.name)
    }

    @Test
    fun unknownSheetIsRefused() {
        assertFailsWith<IllegalArgumentException> { CutterExports.make(twoSheets(), CutterFormat.DXF, 200.0, sheet = 2) }
    }

    @Test
    fun splittingAcrossMatsMakesAZipOfOneFilePerSheetPerMat() {
        val mat = TileSpec(pageWidthMm = 120.0, pageHeightMm = 120.0, edgeMm = 5.0, overlapMm = 5.0)
        val file = CutterExports.make(twoSheets(), CutterFormat.HPGL, widthMm = 200.0, fit = mat)
        assertEquals("stencil-plt.zip", file.name)
        assertEquals("application/zip", file.mimeType)
        val names = readStoredZip(file.bytes).map { it.name }
        assertTrue(names.size >= 4, "a 200 mm piece on 120 mm mats is several tiles per sheet: $names")
        assertEquals(names.size, names.toSet().size)
        assertTrue(names.all { it.startsWith("stencil-sheet-0") && it.endsWith(".plt") && "-r" in it }, names.toString())
        assertTrue(names.any { it.startsWith("stencil-sheet-01") } && names.any { it.startsWith("stencil-sheet-02") })
    }

    @Test
    fun bundleLimitIsExactlyThirtyTwoMiB() {
        // G-code grows linearly with the pass count, so measure two sizes and aim either side of the limit.
        fun make(passes: Int) = CutterExports.make(
            twoSheets(), CutterFormat.GCODE, 200.0, sheet = 0, gcodeOptions = GcodeOptions(passes = passes),
        )
        val one = make(1).bytes.size.toLong()
        val perPass = make(2).bytes.size - one
        assertTrue(perPass > 0)
        val fits = ((limit - (one - perPass)) / perPass).toInt() - 2
        val ok = make(fits)
        assertTrue(ok.bytes.size <= limit, "${ok.bytes.size} should fit")
        assertTrue(ok.bytes.size > limit - 4 * perPass, "the passing case should sit just under the limit")
        val problem = assertFailsWith<IllegalArgumentException> { make(fits + 4) }
        assertTrue("32 MiB" in problem.message.orEmpty(), problem.message)
    }
}
