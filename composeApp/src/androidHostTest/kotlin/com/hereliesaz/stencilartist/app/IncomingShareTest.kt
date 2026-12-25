package com.hereliesaz.stencilartist.app

import android.content.Intent
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IncomingShareTest {
    @Test fun aRecreatedOrReopenedActivityDoesNotImportTheShareAgain() {
        assertTrue(IncomingShare.isFreshLaunch(restored = false, intentFlags = 0))
        assertFalse(IncomingShare.isFreshLaunch(restored = true, intentFlags = 0))
        assertFalse(IncomingShare.isFreshLaunch(false, Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    @Test fun theSenderBelongsToThePictureThatIsTheWork() {
        val origin = ShareOrigin()
        origin.offer(IncomingShare.GRAFFITIXR)
        assertNull(origin.sender)
        origin.opened()
        assertEquals(IncomingShare.GRAFFITIXR, origin.sender)
        // An unreadable later share leaves the work, and so its origin, as it was.
        origin.offer("other.app")
        origin.failed()
        assertEquals(IncomingShare.GRAFFITIXR, origin.sender)
        // A picked picture or an opened project is nobody's to send back.
        origin.replaced()
        assertNull(origin.sender)
    }

    @Test fun anExportTruncatesTheChosenDocument() {
        var asked: String? = null
        val out = ByteArrayOutputStream()
        overwriteDocument({ asked = it; out }, ByteArrayInputStream(byteArrayOf(1, 2, 3)))
        assertEquals("wt", asked)
        assertContentEquals(byteArrayOf(1, 2, 3), out.toByteArray())
    }
}
