package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LoadingNoticeTest {
    @Test
    fun firstShowKeepsOneTipThroughCompletionAndDismissal() {
        val initial = LoadingNotice()
        assertFalse(initial.visible)
        val loading = initial.begin(8)
        assertEquals(0, loading.tipIndex)
        assertTrue(loading.visible && loading.processing)
        val ready = loading.finish()
        assertTrue(ready.visible)
        assertFalse(ready.processing)
        assertEquals(loading.tipIndex, ready.tipIndex)
        val hidden = ready.dismiss()
        assertFalse(hidden.visible)
        assertEquals(0, hidden.tipIndex)
    }

    @Test
    fun tapsCannotDismissActiveWork() {
        val loading = LoadingNotice().begin(8)
        assertEquals(loading, loading.dismiss())
        assertEquals(LoadingNotice(), LoadingNotice().dismiss())
    }

    @Test
    fun everyRestartAdvancesEvenWhileOverlayIsVisible() {
        val loading = LoadingNotice().begin(8)
        val restarted = loading.begin(8)
        assertEquals(1, restarted.tipIndex)
        assertTrue(restarted.visible && restarted.processing)
        assertEquals(restarted, restarted.dismiss())
        val completed = restarted.finish()
        assertEquals(1, completed.tipIndex)
        assertEquals(completed, completed.finish())
        val next = completed.begin(8)
        assertEquals(2, next.tipIndex)
        assertTrue(next.visible && next.processing)
        assertEquals(next, next.dismiss())
    }

    @Test
    fun repeatedRestartsWrapWithoutDismissingOverlay() {
        var notice = LoadingNotice()
        for (expected in listOf(0, 1, 2, 0, 1)) {
            notice = notice.begin(3)
            assertEquals(expected, notice.tipIndex)
            assertTrue(notice.visible && notice.processing)
        }
        assertFalse(notice.finish().dismiss().visible)
    }

    @Test
    fun eachNewProcessAdvancesAndWraps() {
        var notice = LoadingNotice()
        for (expected in listOf(0, 1, 2, 0, 1)) {
            notice = notice.begin(3)
            assertEquals(expected, notice.tipIndex)
            notice = notice.finish().dismiss()
            assertFalse(notice.visible)
        }
    }

    @Test
    fun settingChangesNeverShowOrAdvanceTips() {
        val idle = LoadingNotice().finish()
        val updating = idle.begin(8, blocking = false)
        assertFalse(updating.visible)
        assertTrue(updating.processing && updating.updating && !updating.blocking)
        assertEquals(idle.tipIndex, updating.tipIndex)
        val done = updating.finish()
        assertFalse(done.visible || done.processing || done.updating)
        assertEquals(done, done.dismiss())
        // The next blocking generation still gets the very first tip.
        assertEquals(0, done.begin(8).tipIndex)
    }

    @Test
    fun settingChangeDuringFirstLoadKeepsItBlockingWithoutAdvancing() {
        val loading = LoadingNotice().begin(8)
        val changed = loading.begin(8, blocking = false)
        assertEquals(loading, changed)
        assertFalse(changed.updating)
        assertEquals(changed, changed.dismiss())
    }

    @Test
    fun settingChangeAfterAcknowledgedTipDoesNotResurrectIt() {
        val ready = LoadingNotice().begin(8).finish()
        val updating = ready.begin(8, blocking = false)
        assertFalse(updating.visible)
        assertTrue(updating.updating)
        assertEquals(ready.tipIndex, updating.tipIndex)
        assertEquals(1, updating.begin(8).tipIndex)
    }
}
