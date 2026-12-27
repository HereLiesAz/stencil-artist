package com.hereliesaz.stencilartist.app

import kotlin.test.Test
import kotlin.test.assertTrue

class AppVersionTest {
    /** About shows the build's real version, so a tester can say which build they have. */
    @Test
    fun aboutHasTheBuildsVersion() {
        assertTrue(Regex("""\d+\.\d+\.\d+(\.\d+)?""").matches(APP_VERSION), APP_VERSION)
        assertTrue(APP_VERSION != "0.0.0.0")
    }
}
