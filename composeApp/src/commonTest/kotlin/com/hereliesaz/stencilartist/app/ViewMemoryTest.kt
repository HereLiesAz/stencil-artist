package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.ViewTransform
import kotlin.test.Test
import kotlin.test.assertEquals

class ViewMemoryTest {
    @Test fun roundTrips() {
        val store = MemoryStore()
        ViewMemory.save(store, "a", ViewTransform(2.5f, -30f, 12.5f))
        assertEquals(ViewTransform(2.5f, -30f, 12.5f), ViewMemory.load(store, "a"))
    }

    @Test fun picturesKeepTheirOwnView() {
        val store = MemoryStore()
        ViewMemory.save(store, "a", ViewTransform(3f, 1f, 2f))
        assertEquals(ViewTransform.Identity, ViewMemory.load(store, "b"))
    }

    @Test fun garbageFallsBackToTheWholePicture() {
        val store = MemoryStore()
        for (bad in listOf("", "1,2", "x,y,z", "NaN,0,0", "0.2,0,0", "2,0,0,0")) {
            store.put("view/a", bad)
            assertEquals(ViewTransform.Identity, ViewMemory.load(store, "a"), bad)
        }
    }
}
