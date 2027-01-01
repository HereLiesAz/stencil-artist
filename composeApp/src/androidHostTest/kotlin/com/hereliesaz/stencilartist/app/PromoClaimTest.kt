package com.hereliesaz.stencilartist.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PromoClaimTest {
    private val play = "com.android.vending"

    @Test
    fun offeredOnlyToAConfiguredPlayInstallWithoutGraffitiXr() {
        assertTrue(promoOffered("https://x", 1L, play, hasOther = false))
        assertFalse(promoOffered("", 1L, play, hasOther = false))
        assertFalse(promoOffered("https://x", 0L, play, hasOther = false))
        assertFalse(promoOffered("https://x", 1L, null, hasOther = false))
        assertFalse(promoOffered("https://x", 1L, play, hasOther = true))
    }

    /** The server computes the same value from the device id. */
    @Test
    fun requestHashIsUnpaddedBase64UrlSha256() {
        assertEquals("q6TFO5fR_a8cwH0_1slL0jRmcOMbckvohtjB6BCSV8U", promoRequestHash("phone-1"))
    }
}
