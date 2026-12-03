package com.hereliesaz.stencilartist.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditHistoryTest {
    @Test fun nothingToUndoBeforeASecondValue() {
        val h = EditHistory<String>()
        assertFalse(h.canUndo)
        assertNull(h.undo())
        h.record("a")
        assertFalse(h.canUndo, "the first value is where the history starts")
        assertNull(h.undo())
        assertEquals("a", h.current)
    }

    @Test fun undoAndRedoWalkTheSteps() {
        val h = EditHistory<String>()
        h.record("a"); h.record("b"); h.record("c")
        assertEquals("b", h.undo())
        assertEquals("a", h.undo())
        assertNull(h.undo())
        assertTrue(h.canRedo)
        assertEquals("b", h.redo())
        assertEquals("c", h.redo())
        assertNull(h.redo())
        assertEquals("c", h.current)
    }

    @Test fun recordingTheCurrentValueIsNotAStep() {
        val h = EditHistory<String>()
        h.record("a"); h.record("b")
        h.undo()
        // The undone value comes back through the same observer that records edits: it must not count.
        h.record("a")
        assertTrue(h.canRedo, "re-recording the undone value keeps the redo branch")
        assertEquals("b", h.redo())
    }

    @Test fun aNewEditAfterUndoDropsTheRedoBranch() {
        val h = EditHistory<String>()
        h.record("a"); h.record("b"); h.undo()
        h.record("x")
        assertFalse(h.canRedo)
        assertEquals("a", h.undo())
    }

    @Test fun theOldestStepIsForgottenFirst() {
        val h = EditHistory<Int>(limit = 3)
        for (i in 0..10) h.record(i)
        assertEquals(3, h.undoDepth)
        assertEquals(9, h.undo()); assertEquals(8, h.undo()); assertEquals(7, h.undo())
        assertNull(h.undo())
    }

    @Test fun resetStartsAgain() {
        val h = EditHistory<String>()
        h.record("a"); h.record("b"); h.undo()
        h.reset("z")
        assertFalse(h.canUndo); assertFalse(h.canRedo)
        assertEquals("z", h.current)
    }

    @Test fun aLimitBelowOneIsRefused() {
        assertFailsWith<IllegalArgumentException> { EditHistory<String>(limit = 0) }
    }
}
