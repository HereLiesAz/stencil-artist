package com.hereliesaz.stencilartist.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class StencilTipsTest {
    @Test fun thePrintedPiecesAreTheWrittenTipsInOrder() {
        val written = File("../docs/STENCIL_TIPS.md").readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("By ") }
        assertEquals(written.joinToString(" "), StencilTips.pieces.joinToString(" "))
    }
}
