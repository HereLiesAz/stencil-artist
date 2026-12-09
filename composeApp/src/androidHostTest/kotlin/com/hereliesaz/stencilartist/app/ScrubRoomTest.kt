package com.hereliesaz.stencilartist.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A scrub field is changed by dragging its number sideways, and a finger stops at the screen's edge. The number
 * must therefore never sit against the right edge: [ScrubField] keeps [SCRUB_ROOM] to its right, so an increase has
 * as much travel as a decrease. Guarded in the source, as the layout itself needs a device.
 */
class ScrubRoomTest {
    private val widgets: String by lazy {
        val root = listOf("src/commonMain", "composeApp/src/commonMain").map(::File).first { it.isDirectory }
        root.walkTopDown().first { it.name == "Widgets.kt" }.readText()
    }

    @Test fun aScrubFieldKeepsRoomToItsRightToDragAnIncrease() {
        val field = widgets.substringAfter("internal fun ScrubField(").substringBefore("internal fun ScrubNumber(")
        val number = field.indexOf("ScrubNumber(")
        val room = field.indexOf("Spacer(Modifier.width(SCRUB_ROOM))")
        assertTrue(number in 0 until room, "ScrubField must end its row with the room after the number")
        assertTrue(SCRUB_ROOM.value >= 64f, "room to drag right must be at least 64dp, is ${SCRUB_ROOM.value}")
    }
}
