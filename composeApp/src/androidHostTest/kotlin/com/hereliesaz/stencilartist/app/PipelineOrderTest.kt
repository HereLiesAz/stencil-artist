package com.hereliesaz.stencilartist.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The order a stencil is made in. The pipeline runs inside a coroutine that needs models, so it is guarded here by
 * the order of its profiled stages in the source: lighting settles before any colour or tone separation, and the
 * crop and the frame are fixed before either, so no layer is ever made from an unlit or untrimmed picture.
 */
class PipelineOrderTest {
    private val remake: String by lazy {
        val root = listOf("src/commonMain", "composeApp/src/commonMain").map(::File).first { it.isDirectory }
        val file = root.walkTopDown().first { it.name == "StencilState.kt" }
        file.readText().lines().joinToString("\n") { it.replace(Regex("""//.*$"""), "") }
    }

    private fun at(marker: String): Int = remake.indexOf(marker).also { assertTrue(it >= 0, "missing in StencilState: $marker") }

    @Test fun lightingIsDoneBeforeAnyLayerIsMade() {
        val order = listOf(
            "profileStage(\"isolation_ms\")", "profileStage(\"mask_edits_ms\")", "profileStage(\"depth_edits_ms\")",
            "profileStage(\"source_adjustments_ms\")", "profileStage(\"original_light_ms\")", "profileStage(\"lighting_ms\")",
            "profileStage(\"prepared_adjustments_ms\")", "profileStage(\"separation_ms\")",
        ).map(::at)
        assertTrue(order == order.sorted(), "stages are out of order: $order")
        // Both separators and the paint plan read the lit picture, never the isolated or the adjusted one.
        val separation = at("profileStage(\"separation_ms\")")
        val lighting = at("profileStage(\"lighting_ms\")")
        for (call in listOf("PaintPlan.layersFor(", "PaintPlan.separate(", "TonalSeparator.separate(", "ColorSeparator.separate(")) {
            val use = at(call)
            assertTrue(use in lighting until separation, "$call must come after lighting and before the separation stage")
        }
    }

    @Test fun provisionalCompositeIsCalculatedBeforeInferenceAndNeverBecomesCommittedCuts() {
        val candidate = at("initialComposite(image, wantedMode")
        val inference = at("depthEstimator.estimate(image)")
        assertTrue(candidate < inference)
        assertTrue(at("provisionalComposite = argbToImageBitmap(candidate.pixels") < inference)
        assertTrue(at("separation = output") > at("profileStage(\"separation_ms\")"))
    }

    @Test fun virtualSourcePrecedesInferenceAndPreparedFeaturesPrecedePhysicalCuts() {
        val raw = at("VirtualPaintEvidence.fromSource(image, wantedMode")
        assertTrue(raw < at("initialComposite(image, wantedMode"))
        assertTrue(raw < at("depthEstimator.estimate(image)"))
        val fine = at("profileStage(\"fine_features_ms\")")
        assertTrue(at("profileStage(\"prepared_adjustments_ms\")") < fine)
        assertTrue(fine < at("PaintPlan.separate(lit, wantedColor, picked, protect, evidence = fine)"))
        assertTrue(fine < at("TonalSeparator.separate(lit, wantedTone, protect, progressive = wantedProgressive, evidence = fine)"))
        assertTrue(fine < at("ColorSeparator.separate(lit, wantedColor, protect, progressive = wantedProgressive, evidence = fine)"))
    }

    @Test fun protectionUsesImmutableSourceAndTheSameFramedMask() {
        val guard = at("ProtectedAreas.mask(image, wantedProtect)")
        assertTrue(guard < at("DepthLighting.relight(compensated, map, wantedFlatLighting, guard)"))
        assertTrue(guard < at("Framing.crop(it, litFull.width, drawn)"))
    }

    @Test fun theCropAndTheFrameAreFixedBeforeLayersAreMade() {
        val crop = at("Framing.keepInside(corrected")
        val frame = at("Framing.frame(litFull")
        val firstLayer = at("PaintPlan.layersFor(")
        assertTrue(crop in at("profileStage(\"mask_edits_ms\")") until at("profileStage(\"depth_edits_ms\")"), "the crop is applied with the mask, before depth and light")
        assertTrue(frame < firstLayer, "the frame is cut before any layer is made")
        assertTrue(at("Framing.crop(litFull") < firstLayer)
    }
}
