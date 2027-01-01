package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.RgbaImage
import kotlin.test.Test
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.Sheet
import kotlin.test.AfterTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NewProjectTest {
    private val image = RgbaImage(8, 8, IntArray(64) { if (it < 32) 0xFF000000.toInt() else 0xFFFF0000.toInt() })

    private object NoModels : ModelLoader {
        override suspend fun load(fileName: String): Inference = error("no models in unit tests")
    }

    private object NoCatalogue : CatalogueLoader {
        override suspend fun readBytes(fileName: String): ByteArray = error("no catalogue in unit tests")
    }

    private val job = SupervisorJob()

    @Test fun aColourForEveryLayerPaintsTheBaseTooAndFewerLeaveItBlack() {
        val made = Separation(2, 1, listOf(Sheet(-0x1000000), Sheet(-1)), intArrayOf(0, 1))
        assertEquals(listOf(0, 1), paintByLightness(made, listOf(0x202020, 0xE0E0E0)).map { it.sheet }.sorted())
        assertEquals(listOf(1), paintByLightness(made, listOf(0xE0E0E0)).map { it.sheet })
    }

    @AfterTest fun stop() = job.cancel()

    @Test fun everyAnswerHasADefaultSoBeginWorksAtOnce() {
        var made: ProjectSetup? = null
        Screen { NewProjectScreen(image, StencilState(CoroutineScope(job), SubjectIsolator(NoModels), DepthEstimator(NoModels), NoCatalogue), { Isolation.NoSubject }, onCancel = {}, onCreate = { made = it }) }.use { screen ->
            for (name in listOf("Colours: 4 layers", "Fewer layers", "More layers")) assertTrue(screen.shows(name), name)
            for (name in listOf("Size", "Paper", "Auto")) assertTrue(!screen.shows(name), name)
            screen.press("More layers")
            screen.press("Begin")
        }
        val setup = assertNotNull(made)
        assertEquals(null, setup.colours)
        assertEquals(5, setup.sheets)
        assertEquals(NEW_WIDTH_MM, setup.widthMm)
    }
}

private fun <T : Any> assertNotNull(value: T?): T = kotlin.test.assertNotNull(value)

class ToneGraphTest {
    private object NoModels : ModelLoader {
        override suspend fun load(fileName: String): Inference = error("no models in unit tests")
    }

    private object NoCatalogue : CatalogueLoader {
        override suspend fun readBytes(fileName: String): ByteArray = error("no catalogue in unit tests")
    }

    private val job = SupervisorJob()

    @AfterTest fun stop() = job.cancel()

    @Test fun aPlacedPeakRecutsAndSurvivesASave() {
        val image = RgbaImage(64, 64, IntArray(64 * 64) { val v = (it % 64) * 4; (0xFF shl 24) or (v shl 16) or (v shl 8) or v })
        val state = StencilState(CoroutineScope(job), SubjectIsolator(NoModels), DepthEstimator(NoModels), NoCatalogue)
        fun settle() = runBlocking { withTimeout(60_000) { while (state.busy) delay(10) } }
        state.open(image); settle()
        state.selectMode(SeparationMode.TONE); settle()
        val peaks = state.tonePeaks
        assertEquals(state.sheetCount, peaks.size)
        val before = state.separation!!.index.copyOf()
        state.setTonePeak(0, peaks[1] - 1); settle()
        assertTrue(!before.contentEquals(state.separation!!.index))
        val saved = WorkspaceCodec.encode(WorkspaceSnapshot(state.checkpoint()!!, StudioUi().checkpoint()), "key")
        assertEquals(state.toneParams.peaks, WorkspaceCodec.decode(saved, WorkspaceCodec.encodeSource(image)).stencil.toneParams.peaks)
    }
}

class LayerHoldTest {
    @Test fun aHoldBuzzesLongAndAMoveBuzzesShort() {
        val felt = mutableListOf<HapticFeedbackType>()
        val haptics = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { felt += hapticFeedbackType }
        }
        var opened: Int? = null
        val state = StencilState(CoroutineScope(SupervisorJob()), SubjectIsolator(Models), DepthEstimator(Models), Catalogue)
        Screen {
            CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                LayerSwatches(state, listOf(Sheet(-0x1000000), Sheet(-1)), null, {}, onHold = { opened = it })
            }
        }.use { screen ->
            screen.hold("2, edit layer 2 colour #FFFFFF") { felt.isNotEmpty() }
            assertEquals(listOf(HapticFeedbackType.LongPress), felt)
            assertEquals(1, opened)
            felt.clear()
            screen.hold("2, edit layer 2 colour #FFFFFF", drag = -60f) { felt.isNotEmpty() }
        }
        assertEquals(listOf(HapticFeedbackType.LongPress, HapticFeedbackType.TextHandleMove), felt)
    }

    private object Models : ModelLoader {
        override suspend fun load(fileName: String): Inference = error("no models in unit tests")
    }

    private object Catalogue : CatalogueLoader {
        override suspend fun readBytes(fileName: String): ByteArray = error("no catalogue in unit tests")
    }
}
