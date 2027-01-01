package com.hereliesaz.stencilartist.app

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PromoPopupTest {
    @Test fun opensOnceAndOnlyWhereTheOfferHolds() {
        val store = MemoryStore()
        assertFalse(promoPopupDue(offered = false, store = store))
        assertTrue(promoPopupDue(offered = true, store = store))
        store.put("promo.popup_seen", "1")
        assertFalse(promoPopupDue(offered = true, store = store))
    }
}
