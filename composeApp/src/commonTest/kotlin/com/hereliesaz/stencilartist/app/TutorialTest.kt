package com.hereliesaz.stencilartist.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TutorialTest {
    @Test
    fun aStepOpensOnceOnFirstVisitAndStaysSeenAcrossRuns() {
        val store = MemoryStore()
        val first = Tutorial(store)
        first.visit(TutorialScreen.SUBJECT)
        assertEquals(TutorialScreen.SUBJECT, first.showing)
        first.dismiss()
        first.visit(TutorialScreen.SUBJECT)
        assertNull(first.showing)
        val nextRun = Tutorial(store)
        nextRun.visit(TutorialScreen.SUBJECT)
        assertNull(nextRun.showing)
        nextRun.visit(TutorialScreen.CHECK)
        assertEquals(TutorialScreen.CHECK, nextRun.showing)
    }

    @Test
    fun aStepCanAlwaysBeAskedForAndNeverStacksOnAnother() {
        val tutorial = Tutorial(MemoryStore())
        tutorial.visit(TutorialScreen.START)
        tutorial.visit(TutorialScreen.PROJECTS)
        assertEquals(TutorialScreen.START, tutorial.showing)
        tutorial.dismiss()
        tutorial.open(TutorialScreen.START)
        assertEquals(TutorialScreen.START, tutorial.showing)
    }

    @Test
    fun everyScreenHasAStepAndNothingShowsWhileLoading() {
        assertNull(tutorialScreenFor(false, false, true, false, StudioTool.SUBJECT))
        assertEquals(TutorialScreen.PROJECTS, tutorialScreenFor(true, true, true, false, StudioTool.SUBJECT))
        assertEquals(TutorialScreen.START, tutorialScreenFor(true, false, false, false, StudioTool.SUBJECT))
        assertEquals(TutorialScreen.EXPORT, tutorialScreenFor(true, false, true, true, StudioTool.CHECK))
        for (tool in StudioTool.entries) assertTrue(tutorialScreenFor(true, false, true, false, tool) != null)
        assertTrue(TutorialScreen.entries.all { it.text.length < 260 })
    }
}
