package com.hereliesaz.stencilartist.app

import kotlin.test.Test
import kotlin.test.assertEquals

class LibrarySheetTest {
    @Test fun theSheetHoldsBothAndNeitherNeedsTheOther() {
        val store = MemoryStore()
        assertEquals(setOf(Nag.GIFT, Nag.RATE), nagDue(true, true, store))
        assertEquals(setOf(Nag.GIFT), nagDue(true, false, store))
        assertEquals(setOf(Nag.RATE), nagDue(false, true, store))
        store.put("library_nag.rated", "1")
        assertEquals(setOf(Nag.GIFT), nagDue(true, true, store))
        assertEquals(emptySet(), nagDue(false, true, store))
    }
}
