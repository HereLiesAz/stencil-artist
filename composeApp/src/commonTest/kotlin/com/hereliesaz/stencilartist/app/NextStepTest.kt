package com.hereliesaz.stencilartist.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NextStepTest {
    @Test fun thePredictionWalksTheUsualOrderAndRestsOnExport() {
        var visited = emptySet<RingItem>()
        for (expected in listOf(RingItem.CUT, RingItem.COLOUR, RingItem.CHECK, RingItem.TAKE)) {
            assertEquals(expected, predictNext(true, false, visited))
            visited = visited + expected
        }
        assertEquals(RingItem.TAKE, predictNext(true, false, visited))
    }

    @Test fun aLoneLayerPredictsItsPaint() {
        assertEquals(RingItem.COLOUR, predictNext(true, true, emptySet()))
    }

    @Test fun whatCannotApplyIsLeftOutAndNeverPredicted() {
        val without = applicable(false)
        for (item in listOf(RingItem.CHECK, RingItem.LOOK, RingItem.TAKE)) assertFalse(item in without, item.label)
        assertEquals(RingItem.entries.toList(), applicable(true))
        assertEquals(RingItem.COLOUR, predictNext(false, false, setOf(RingItem.CUT, RingItem.COLOUR)))
    }

    @Test fun choosingFromTheRingOpensItsControlsAndClosingLeavesOnlyThePicture() {
        val ui = StudioUi()
        assertFalse(ui.panelOpen)
        assertFalse(ui.removedShown, "no red marks over a picture nobody is cutting out")
        ui.choose(RingItem.CUT, {}, {}, {})
        assertTrue(ui.panelOpen)
        assertEquals(StudioTool.SUBJECT, ui.tool)
        assertTrue(RingItem.CUT in ui.visited)
        ui.cropping = true
        ui.closePanel()
        assertFalse(ui.panelOpen)
        assertFalse(ui.cropping)
        ui.choose(RingItem.TAKE, {}, {}, {})
        assertTrue(ui.exportOpen)
    }
}
