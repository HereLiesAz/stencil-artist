package com.hereliesaz.stencilartist.app

import android.content.Intent
import com.hereliesaz.stencilartist.core.RgbaImage
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking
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

    @Test fun onlyANewActivityReadsItsLaunchIntent() {
        var accepted = 0
        IncomingShare.acceptLaunch(savedInstanceState = null, intentFlags = 0) { accepted++ }
        IncomingShare.acceptLaunch(savedInstanceState = Any(), intentFlags = 0) { accepted++ }
        IncomingShare.acceptLaunch(null, Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) { accepted++ }
        assertEquals(1, accepted)
    }

    private val picture = RgbaImage(1, 1, intArrayOf(0))

    private fun shareFromGraffitiXr() = runBlocking {
        IncomingShare.origin.offer(IncomingShare.GRAFFITIXR)
        openShared({ picture }, {}, {})
    }

    @Test fun anOpenedShareRemembersItsSenderAndAnUnreadableOneDoesNot() = runBlocking {
        IncomingShare.forgetOrigin()
        var error: String? = null
        IncomingShare.origin.offer(IncomingShare.GRAFFITIXR)
        openShared({ error("unreadable") }, {}, { error = it })
        assertEquals("Couldn't open that image.", error)
        assertFalse(IncomingShare.fromGraffitiXr)
        shareFromGraffitiXr()
        assertTrue(IncomingShare.fromGraffitiXr)
        IncomingShare.forgetOrigin()
    }

    @Test fun aPickedPictureIsNotSentBackButAFailedPickKeepsTheWork() = runBlocking {
        shareFromGraffitiXr()
        openPicked({ null }, {}, {})
        assertTrue(IncomingShare.fromGraffitiXr)
        openPicked({ picture }, {}, {})
        assertFalse(IncomingShare.fromGraffitiXr)
    }

    @Test fun aFailedExportWriteRemovesTheCreatedDocument() {
        val folder = createTempDirectory("stencil-export").toFile()
        try {
            val bytes = File(folder, "a.bin").apply { writeBytes(byteArrayOf(1, 2)) }
            val meta = File(folder, "a.meta").apply { writeText("a") }
            val out = ByteArrayOutputStream()
            var asked: String? = null
            var deleted = 0
            assertNull(writeExport(bytes, meta, { asked = it; out }, { deleted++ }))
            assertEquals("wt", asked)
            assertContentEquals(byteArrayOf(1, 2), out.toByteArray())
            assertEquals(0, deleted)
            assertFalse(bytes.exists() || meta.exists())
            bytes.writeBytes(byteArrayOf(3))
            assertNotNull(writeExport(bytes, meta, { null }, { deleted++ }))
            assertEquals(1, deleted)
            assertFalse(bytes.exists())
        } finally {
            folder.deleteRecursively()
        }
    }
}
