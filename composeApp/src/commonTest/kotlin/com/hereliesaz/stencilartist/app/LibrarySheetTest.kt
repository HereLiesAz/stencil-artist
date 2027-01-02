package com.hereliesaz.stencilartist.app

import kotlin.test.Test
import kotlin.test.assertEquals

class LibrarySheetTest {
    @Test fun theSheetHoldsBothAndNeitherNeedsTheOther() {
        val store = MemoryStore()
        assertEquals(setOf(Nag.GIFT, Nag.RATE), nagDue(true, true, 100, store))
        assertEquals(setOf(Nag.GIFT), nagDue(true, false, 100, store))
        assertEquals(setOf(Nag.RATE), nagDue(false, true, 100, store))
        store.put("library_nag.rated", "1")
        assertEquals(setOf(Nag.GIFT), nagDue(true, true, 100, store))
        assertEquals(emptySet(), nagDue(false, true, 100, store))
    }

    @Test fun itReturnsAfterAWeek() {
        val store = MemoryStore()
        store.put("library_nag.shown_day", "100")
        assertEquals(emptySet(), nagDue(true, true, 106, store))
        assertEquals(setOf(Nag.GIFT, Nag.RATE), nagDue(true, true, 107, store))
    }
}
