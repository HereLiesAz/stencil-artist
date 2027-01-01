package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.ColorParams
import com.hereliesaz.stencilartist.core.CropRect
import com.hereliesaz.stencilartist.core.MaskPoint
import com.hereliesaz.stencilartist.core.MaskStroke
import com.hereliesaz.stencilartist.core.RgbaImage
import com.hereliesaz.stencilartist.core.TonalParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [StencilState] logic that needs no image, no model and no UI: with no source opened, parameter
 * changes only update settings (the pipeline returns before doing any work).
 */
class StencilStateTest {
    private val job = Job()

    private object NoModels : ModelLoader {
        override suspend fun load(fileName: String): Inference = error("no models in unit tests")
    }

    private object NoCatalogue : CatalogueLoader {
        override suspend fun readBytes(fileName: String): ByteArray = error("no catalogue in unit tests")
    }

    private fun state() = StencilState(
        CoroutineScope(job),
        SubjectIsolator(NoModels),
        DepthEstimator(NoModels),
        NoCatalogue,
    )

    @Test fun aNewStencilSimplifiesNothing() {
        val state = state()
        for (size in listOf(state.toneParams.smoothing, state.toneParams.closing,
            state.colorParams.smoothing, state.colorParams.closing)) assertEquals(FULL_DETAIL, size)
    }

    @AfterTest
    fun stop() = job.cancel()

    @Test
    fun maxSheetsFollowsTheActiveMode() {
        val s = state()
        s.selectMode(SeparationMode.TONE)
        assertEquals(TonalParams.MAX_SHEETS, s.maxSheets)
        assertEquals(256, s.maxSheets)
        s.selectMode(SeparationMode.COLOUR)
        assertEquals(ColorParams.MAX_SHEETS, s.maxSheets)
        assertEquals(1024, s.maxSheets)
    }

    @Test
    fun eachModeKeepsItsOwnSheetCount() {
        val s = state()
        s.selectMode(SeparationMode.TONE)
        s.setSheetCount(7)
        s.selectMode(SeparationMode.COLOUR)
        s.setSheetCount(3)
        assertEquals(3, s.sheetCount)
        s.selectMode(SeparationMode.TONE)
        assertEquals(7, s.sheetCount)
    }

    @Test
    fun lockingThePaletteKeepsCountAndUnlockingReturnsToAutomatic() {
        val s = state()
        s.selectMode(SeparationMode.TONE)
        s.setSheetCount(3)
        assertNull(s.customPalette)
        val suggested = s.editablePalette
        assertEquals(3, suggested.size)
        s.useCustomPalette(true)
        assertEquals(suggested, s.customPalette)
        s.useCustomPalette(false)
        assertNull(s.customPalette)
        assertEquals(3, s.sheetCount)
    }

    @Test
    fun changingCountResizesALockedPaletteKeepingExistingSlots() {
        val s = state()
        s.selectMode(SeparationMode.TONE)
        s.setSheetCount(2)
        s.setSheetColor(0, 0xFF112233.toInt())
        val locked = assertNotNull(s.customPalette)
        s.setSheetCount(4)
        val grown = assertNotNull(s.customPalette)
        assertEquals(4, grown.size)
        assertEquals(locked.take(2), grown.take(2))
    }

    @Test
    fun duplicateSheetColourIsRefusedWithAMessage() {
        val s = state()
        s.selectMode(SeparationMode.TONE)
        s.setSheetCount(2)
        s.setSheetColor(0, 0xFF336699.toInt())
        s.setSheetColor(1, 0xFF336699.toInt())
        assertEquals("Another sheet already has that colour.", s.message)
        assertTrue(assertNotNull(s.customPalette).map { it and 0xFFFFFF }.let { it[0] != it[1] })
    }

    @Test
    fun sheetColourOutsideTheCountIsIgnored() {
        val s = state()
        s.selectMode(SeparationMode.TONE)
        s.setSheetCount(2)
        s.setSheetColor(5, 0xFF000001.toInt())
        assertNull(s.customPalette)
        assertEquals(2, s.sheetCount)
    }

    @Test
    fun removingALayerKeepsTheOtherColoursInOrder() {
        val s = state()
        s.selectMode(SeparationMode.TONE)
        s.setSheetCount(3)
        val before = s.editablePalette
        s.removeSheet(1)
        assertEquals(2, s.sheetCount)
        assertEquals(listOf(before[0], before[2]), s.editablePalette)
    }

    @Test
    fun theLastLayerCannotBeRemoved() {
        val s = state()
        s.selectMode(SeparationMode.TONE)
        s.setSheetCount(1)
        s.removeSheet(0)
        assertEquals(1, s.sheetCount)
        assertEquals("A stencil needs at least one layer.", s.message)
    }

    @Test
    fun movingALayerReordersTheColours() {
        val s = state()
        s.selectMode(SeparationMode.TONE)
        s.setSheetCount(3)
        val before = s.editablePalette
        s.moveSheet(0, 2)
        assertEquals(listOf(before[1], before[2], before[0]), s.editablePalette)
        assertEquals(3, s.sheetCount)
    }

    @Test
    fun failReportsTheTextUntilReplaced() {
        val s = state()
        s.fail("nope")
        assertEquals("nope", s.message)
    }

    @Test
    fun aLockedSheetRefusesEveryStructuralEditUntilUnlocked() {
        val s = state()
        s.selectMode(SeparationMode.TONE)
        s.setSheetCount(3)
        val before = s.editablePalette
        s.toggleSheetLock(1)
        s.setSheetColor(1, 0xFF112233.toInt())
        assertEquals(before, s.editablePalette)
        assertEquals("Sheet 2 is locked. Unlock it first.", s.message)
        s.removeSheet(1)
        assertEquals(3, s.sheetCount)
        s.moveSheet(1, 2)
        assertEquals(before, s.editablePalette)
        s.toggleSheetLock(1)
        s.setSheetColor(1, 0xFF112233.toInt())
        assertEquals(0x112233, s.editablePalette[1] and 0xFFFFFF)
    }

    @Test
    fun stageCacheAccountingReportsHitsAndMissesAndResetsWithTheWork() {
        val stats = StencilState.StageCacheStats()
        assertEquals("cache=prepared:0h/0m separation:0h/0m fine:0h/0m approx_bytes=0", stats.summary())
        stats.preparedHits++
        stats.preparedMisses += 2
        stats.separationHits += 3
        stats.separationMisses++
        stats.fineHits += 4
        stats.fineMisses++
        stats.approxBytes = 4096L
        assertEquals(
            "cache=prepared:1h/2m separation:3h/1m fine:4h/1m approx_bytes=4096",
            stats.summary(),
        )
        stats.reset()
        assertEquals("cache=prepared:0h/0m separation:0h/0m fine:0h/0m approx_bytes=0", stats.summary())
    }

    @Test
    fun lightGuideShowsOnlyWhileAdjustingOrUpdating() {
        assertTrue(lightGuideVisible(adjusting = true, updating = false))
        assertTrue(lightGuideVisible(adjusting = false, updating = true))
        assertEquals(false, lightGuideVisible(adjusting = false, updating = false))
    }

    @Test
    fun physicalScaleIsValidatedBeforeItBecomesAPlanningInput() {
        val s = state()
        s.updatePrintWidth(320.0)
        assertEquals(320.0, s.printWidthMm)
        s.updatePrintWidth(Double.NaN)
        s.updatePrintWidth(0.0)
        assertEquals(320.0, s.printWidthMm)
        assertNull(s.separation)
        assertNull(s.provisionalComposite)
    }

    @Test
    fun aDragPushesThePieceNoFurtherThanOnePageOrHalfOfIt() {
        assertEquals(203.0, placementLimit(203.0, 900.0))
        assertEquals(50.0, placementLimit(203.0, 100.0))
    }

    @Test
    fun aCropNeedsAPictureAndIsHeldToIt() {
        val s = state()
        s.updateCrop(CropRect(0, 0, 5, 5))
        assertNull(s.crop, "nothing is open to crop")
        assertNull(s.frame)
        s.open(RgbaImage(4, 4, IntArray(16) { 0xFF000000.toInt() or it }))
        s.updateCrop(CropRect(1, 1, 500, 500))
        assertEquals(CropRect(1, 1, 4, 4), s.crop, "held to the picture")
    }

    @Test
    fun protectedAreasNeedAPicture() {
        val s = state()
        s.updateProtect(listOf(MaskStroke(listOf(MaskPoint(1f, 1f)), 2f, restore = true)))
        assertEquals(emptyList(), s.protectStrokes, "nothing is open to protect")
    }
}
