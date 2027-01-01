package com.hereliesaz.stencilartist.app

import kotlin.test.Test
import kotlin.test.assertEquals

class NumberFieldTest {
    @Test fun aSliderValueIsKeptToItsDecimals() {
        assertEquals(6.35, rounded(6.349999904632568, 2))
        assertEquals(1200.0, rounded(1199.9999, 0))
        assertEquals(-1.0, rounded(-0.999999, 2))
    }

    @Test fun aValueFromElsewhereStaysOnTheSlider() {
        assertEquals(50f..1200f, holding(50f..1200f, 300f))
        assertEquals(50f..2000f, holding(50f..1200f, 2000f))
        assertEquals(10f..1200f, holding(50f..1200f, 10f))
    }
}
