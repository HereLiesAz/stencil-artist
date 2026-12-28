package com.hereliesaz.stencilartist.app

import kotlin.test.Test
import kotlin.test.assertEquals

/** One length, four ways of saying it. */
class UnitsTest {
    @Test fun aLengthReadsInEveryUnit() {
        assertEquals(listOf("61.0", "24.0", "2.00", "0.610"), LengthUnit.entries.map { it.text(609.6f) })
    }

    @Test fun typingInAUnitComesBackToTheSameMillimetres() {
        for (unit in LengthUnit.entries) assertEquals(605f, unit.toMm(unit.of(605f)), 0.01f)
    }
}
