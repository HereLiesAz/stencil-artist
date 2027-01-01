package com.hereliesaz.stencilartist.core

import com.hereliesaz.stencilartist.core.export.PrintOptions
import com.hereliesaz.stencilartist.core.export.PrintPdf
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

class PrintedTipsTest {
    private val w = 60
    private val h = 80
    private val stencil = Separation.fromMasks(
        w, h, listOf(Sheet(0xFF000000.toInt())),
        // An opening on every page, so every page is printed.
        listOf(BooleanArray(w * h) { it % w % 20 in 8..11 && it / w % 20 in 8..11 }),
    )

    @Test fun tipsAreScatteredAcrossThePagesAndStayPutBetweenExports() {
        // Wide enough to have pages for every piece, at no more than a couple each.
        val options = PrintOptions(widthMm = 900.0)
        val pdf = PrintPdf.make(stencil, options)
        assertContentEquals(pdf, PrintPdf.make(stencil, options))
        val text = pdf.decodeToString()
        // The first words of each piece: every one gets a turn before any comes round again.
        for (piece in StencilTips.pieces) assertTrue(piece.take(12) in text, "missing: $piece")
    }
}
