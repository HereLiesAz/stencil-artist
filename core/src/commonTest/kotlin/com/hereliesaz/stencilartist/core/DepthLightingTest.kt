package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DepthLightingTest {
    @Test
    fun redRgbBecomesImageNetNormalisedNchwTensor() {
        val image = RgbaImage(2, 2, IntArray(4) { 0xFFFF0000.toInt() })
        val tensor = DepthLighting.input(image)
        assertContentEquals(intArrayOf(1, 3, 518, 518), tensor.shape)
        val plane = 518 * 518
        assertEquals(2.2489f, tensor.values[0], 0.001f)
        assertEquals(-2.0357f, tensor.values[plane], 0.001f)
        assertEquals(-1.8044f, tensor.values[2 * plane], 0.001f)
    }

    @Test
    fun depthInputRetainsAspectAndViTPatchMultiples() {
        val image = RgbaImage(28, 14, IntArray(28 * 14) { 0xFF808080.toInt() })
        val input = DepthLighting.input(image)
        assertEquals(518, input.width)
        assertEquals(266, input.height)
        assertEquals(0, input.height % 14)
        assertEquals(0, input.width % 14)
        assertEquals(3 * 518 * 266, input.values.size)
    }

    @Test
    fun depthPredictionIsNormalisedAndEnlargedToSourceResolution() {
        val tensor = DepthLighting.TensorInput(FloatArray(3 * 14 * 14), 14, 14)
        val modelOutput = FloatArray(14 * 14) { (it % 14).toFloat() }
        val depth = DepthLighting.depth(modelOutput, tensor, 2, 1)
        assertEquals(2, depth.size)
        assertEquals(0.230769f, depth[0], 0.001f)
        assertEquals(0.769231f, depth[1], 0.001f)
    }

    @Test
    fun flatAndInvalidPredictionsNeverProduceArtificialRelief() {
        val tensor = DepthLighting.TensorInput(FloatArray(3 * 14 * 14), 14, 14)
        val flat = DepthLighting.depth(FloatArray(196) { 9f }, tensor, 2, 2)
        assertContentEquals(floatArrayOf(0f, 0f, 0f, 0f), flat)
        assertFailsWith<IllegalArgumentException> {
            DepthLighting.depth(FloatArray(196) { if (it == 4) Float.NaN else 0f }, tensor, 2, 2)
        }
    }

    @Test
    fun depthRefinesOnlyAmbiguousSilhouetteEdges() {
        val saliency = floatArrayOf(.95f, .95f, .95f, .95f, .05f, .05f, .05f, .05f, .5f, .5f)
        val depth = floatArrayOf(.9f, .9f, .9f, .9f, .1f, .1f, .1f, .1f, .85f, .15f)
        val refined = DepthLighting.refineMask(saliency, depth, saliency.size)
        for (i in 0 until 8) assertEquals(saliency[i], refined[i])
        assertTrue(refined[8] > .7f, "Foreground-like uncertain pixel should be retained")
        assertTrue(refined[9] < .3f, "Background-like uncertain pixel should be removed")
    }

    @Test
    fun modelDepthOrientationIsLearnedFromTheMaskNotHardCoded() {
        val saliency = floatArrayOf(.95f, .95f, .95f, .95f, .05f, .05f, .05f, .05f, .5f, .5f)
        val inverted = floatArrayOf(.1f, .1f, .1f, .1f, .9f, .9f, .9f, .9f, .15f, .85f)
        val refined = DepthLighting.refineMask(saliency, inverted, saliency.size)
        assertTrue(refined[8] > .7f)
        assertTrue(refined[9] < .3f)
    }

    /** The reported case: the saliency model scored a sunlit leg as background. */
    @Test
    fun depthRecoversAMissedLimbWithoutTakingTheFloor() {
        val width = 20
        val height = 10
        // A floor that comes nearer down the picture; a subject in columns 8..11 standing on it.
        val depth = FloatArray(width * height) { i ->
            if (i % width in 8..11) .9f else (i / width) * .07f
        }
        // Saliency finds the top half of the subject only. A second near object is not joined to it.
        val saliency = FloatArray(width * height) { i ->
            if (i % width in 8..11 && i / width < 5) .95f else .02f
        }
        for (y in 0 until 3) depth[y * width + 2] = .9f
        val refined = DepthLighting.refineMask(saliency, depth, width)
        for (y in 0 until height) {
            for (x in 8..11) assertTrue(refined[y * width + x] >= .5f, "subject lost at $x,$y")
            assertTrue(refined[y * width + 6] < .5f, "floor taken at row $y")
        }
        assertTrue(refined[2] < .5f, "an unconnected near object was taken")
    }

    @Test
    fun weakOrMissingSeedEvidenceNeverChangesTheOriginalMask() {
        val saliency = floatArrayOf(.95f, .05f, .5f, .5f)
        assertContentEquals(saliency,
            DepthLighting.refineMask(saliency, floatArrayOf(.9f, .1f, .9f, .1f), saliency.size))
        val larger = FloatArray(10) { if (it < 4) .95f else if (it < 8) .05f else .5f }
        assertContentEquals(larger, DepthLighting.refineMask(larger, FloatArray(10) { .5f }, larger.size))
    }

    @Test
    fun refineMaskNeverReturnsItsInputArray() {
        val saliency = floatArrayOf(.95f, .05f, .5f, .5f)
        // Too few seeds, flat depth, and a non-finite sample all fall back to the input values.
        val weak = DepthLighting.refineMask(saliency, floatArrayOf(.9f, .1f, .9f, .1f), saliency.size)
        assertTrue(weak !== saliency)
        val larger = FloatArray(10) { if (it < 4) .95f else if (it < 8) .05f else .5f }
        assertTrue(DepthLighting.refineMask(larger, FloatArray(10) { .5f }, larger.size) !== larger)
        val nan = FloatArray(10) { if (it == 3) Float.NaN else .5f }
        val fromNan = DepthLighting.refineMask(larger, nan, larger.size)
        assertTrue(fromNan !== larger)
        assertContentEquals(larger, fromNan)
        // So mutating the result cannot corrupt the caller's confidence.
        weak[0] = 0f
        assertEquals(.95f, saliency[0])
    }

    @Test
    fun relightingIsAppliedToSourceBeforeCutsAndNeverRewritesAlpha() {
        val colors = IntArray(25) { 0x801080F0.toInt() }
        colors[0] = 0x00123456
        val source = RgbaImage(5, 5, colors)
        val depth = FloatArray(25) { (it % 5) / 4f }
        val disabled = DepthLighting.relight(source, depth, LightingParams())
        assertContentEquals(source.pixels, disabled.pixels)
        val left = DepthLighting.relight(source, depth,
            LightingParams(enabled = true, azimuth = 0f, elevation = 0f,
                intensity = 1f, ambient = 0f, depthStrength = 10f))
        val right = DepthLighting.relight(source, depth,
            LightingParams(enabled = true, azimuth = 180f, elevation = 0f,
                intensity = 1f, ambient = 0f, depthStrength = 10f))
        assertTrue((right.pixels[12] and 255) > (left.pixels[12] and 255))
        assertContentEquals(source.pixels.map { it ushr 24 },
            right.pixels.map { it ushr 24 })
        assertEquals(colors[0], right.pixels[0])
    }

    @Test
    fun aTiltedPlaneIsNeutralAtWorkingImageResolution() {
        val source = RgbaImage(1600, 1, IntArray(1600) { 0xFFB4B4B4.toInt() })
        val map = FloatArray(1600) { it / 1599f }
        val light = LightingParams(enabled = true, azimuth = 0f, elevation = 0f, intensity = 1f, ambient = .18f)
        val dark = DepthLighting.relight(source, map, light)
        val bright = DepthLighting.relight(source, map, light.copy(azimuth = 180f))
        // A constant slope is a tilted plane: measured against the subject's own average it is neutral, so the
        // picture keeps its light whichever way the light comes from.
        assertTrue(kotlin.math.abs((dark.pixels[800] and 255) - 180) <= 6)
        assertTrue(kotlin.math.abs((bright.pixels[800] and 255) - 180) <= 6)
        assertContentEquals(bright.pixels, DepthLighting.relight(source, map, light.copy(reverseDepth = true)).pixels)
    }

    @Test
    fun transparentBackgroundCannotCreateArtificialSurfaceSlope() {
        val source = RgbaImage(3, 1, intArrayOf(0x00123456, 0x80FFFFFF.toInt(), 0xFFFFFFFF.toInt()))
        val light = LightingParams(enabled = true, elevation = 90f, ambient = 0f, intensity = 1f)
        val result = DepthLighting.relight(source, floatArrayOf(1f, .2f, .2f), light)
        assertContentEquals(source.pixels, result.pixels)
    }

    @Test
    fun matteCanReplaceBakedBlackWithoutInventingDepth() {
        val source = RgbaImage(2, 1, intArrayOf(0x80000000.toInt(), 0xFF804020.toInt()))
        val light = LightingParams(enabled = true, elevation = 90f, ambient = 0f, intensity = .5f, flatMatteMix = 1f)
        val result = DepthLighting.relight(source, floatArrayOf(.5f, .5f), light)
        assertContentEquals(intArrayOf(0x80FFFFFF.toInt(), 0xFFFFFFFF.toInt()), result.pixels)
        assertEquals(0x80000000.toInt(), source.pixels[0])
    }

    @Test
    fun originalLightCompensationIsOptionalAndFlatSurfaceIsNeutral() {
        val pixels = intArrayOf(0x00123456, 0x80402010.toInt(), 0xFF000000.toInt(), 0xFFF0A050.toInt())
        val source = RgbaImage(4, 1, pixels.copyOf())
        val flat = FloatArray(4) { .5f }
        assertTrue(DepthLighting.compensateOriginal(source, flat, OriginalLightCompensation()) === source)
        assertContentEquals(pixels, DepthLighting.compensateOriginal(source, flat,
            OriginalLightCompensation(amount = 1f)).pixels)
        assertContentEquals(pixels, source.pixels)
    }

    @Test
    fun compensationReversesAssumedLightAndBoundsGainWithoutChannelClipping() {
        val pixels = IntArray(10) { 0x80402010.toInt() }
        pixels[0] = 0x00123456
        pixels[7] = 0x80C06030.toInt()
        pixels[9] = 0x80000000.toInt()
        val source = RgbaImage(5, 2, pixels.copyOf())
        val ramp = FloatArray(10) { (it % 5) / 4f }
        val assumed = OriginalLightCompensation(amount = 1f, azimuth = 0f, elevation = 45f)
        val lifted = DepthLighting.compensateOriginal(source, ramp, assumed)
        // On the increasing ramp the normal faces away from this light: ambient-only
        // illumination needs >2x correction relative to the frontal reference.
        assertEquals(0x80804020.toInt(), lifted.pixels[2])
        assertEquals(0x80FF8040.toInt(), lifted.pixels[7])
        assertEquals(0x80000000.toInt(), lifted.pixels[9])
        assertEquals(pixels[0], lifted.pixels[0])
        val half = DepthLighting.compensateOriginal(source, ramp, assumed.copy(amount = .5f))
        assertEquals(0x80603018.toInt(), half.pixels[2])
        val opposite = DepthLighting.compensateOriginal(source, ramp, assumed.copy(azimuth = 180f))
        // Analytic surface normal is approximately (-.795, 0, .606); the opposite
        // light has diffuse about .991. The frontal reference is .780, so gain ~.785.
        assertTrue((opposite.pixels[2] ushr 16 and 255) in 49..52)
        assertTrue((opposite.pixels[2] ushr 8 and 255) in 24..26)
        assertContentEquals(pixels.map { it ushr 24 }, opposite.pixels.map { it ushr 24 })
        assertContentEquals(pixels, source.pixels)
        assertContentEquals(lifted.pixels, DepthLighting.compensateOriginal(source, ramp,
            assumed.copy(azimuth = 180f, reverseDepth = true)).pixels)
    }

}

class DepthServesTheImageTest {
    private val photo = RgbaImage(40, 40, IntArray(1600) { 0xFF8C8C8C.toInt() })
    private val bumps = FloatArray(1600) { .5f + .01f * kotlin.math.sin((it % 40) / 3f) * kotlin.math.cos((it / 40) / 3f) }
    private val light = LightingParams(enabled = true, azimuth = 45f, elevation = 50f)

    @Test
    fun aFlatSubjectIsLeftAlone() {
        val flat = DepthLighting.relight(photo, FloatArray(1600) { .5f }, light)
        assertContentEquals(photo.pixels, flat.pixels)
    }

    @Test
    fun depthRangeZeroLeavesEvenASharpDepthEdgeAlone() {
        val step = FloatArray(1600) { if (it % 40 < 20) .1f else .9f }
        val none = light.withDepthRange(0f)
        assertEquals(0f, none.depthRange)
        assertContentEquals(photo.pixels, DepthLighting.relight(photo, step, none).pixels)
        assertContentEquals(photo.pixels, DepthLighting.relight(photo, bumps, none).pixels)
    }

    @Test
    fun depthNeverBlowsAMidGreyToWhiteOrBlack() {
        val out = DepthLighting.relight(photo, bumps, light.withDepthRange(3f))
        for (p in out.pixels) assertTrue((p and 255) in 84..252, "channel ${p and 255} left the bounded range")
    }

    @Test
    fun widerDepthRangeSpreadsTheLightMore() {
        fun spread(range: Float): Int {
            val v = DepthLighting.relight(photo, bumps, light.withDepthRange(range)).pixels.map { it and 255 }
            return v.max() - v.min()
        }
        assertTrue(spread(2f) > spread(.5f))
    }

    @Test
    fun theLightComesFromWhereItIsAndTheOverallLightStays() {
        val n = 41
        val dome = FloatArray(n * n) { val x = (it % n - 20) / 20f; val y = (it / n - 20) / 20f; kotlin.math.sqrt(maxOf(0f, 1f - x * x - y * y)) }
        val src = RgbaImage(n, n, IntArray(n * n) { 0xFF8C8C8C.toInt() })
        fun relit(azimuth: Float) = DepthLighting.relight(src, dome, light.copy(azimuth = azimuth, elevation = 30f))
        val fromRight = relit(0f)
        fun left(i: Int) = i % n < 10
        fun right(i: Int) = i % n > 30
        val leftSide = fromRight.pixels.indices.filter { left(it) }.map { fromRight.pixels[it] and 255 }.average()
        val rightSide = fromRight.pixels.indices.filter { right(it) }.map { fromRight.pixels[it] and 255 }.average()
        assertTrue(rightSide > leftSide, "light from azimuth 0 reaches the right-hand slope")
        val all = fromRight.pixels.map { it and 255 }
        assertTrue(all.average() in 105.0..165.0, "overall brightness stays near the photo's 140")
        assertTrue(all.all { it in 84..196 }, "bounded: nothing clips")
    }

    @Test
    fun theBeamGrowsAcrossAndDownOnItsOwn() {
        // A flat surface, so only the beam can make one part brighter than another.
        val n = 41
        val flat = FloatArray(n * n) { .5f }
        val src = RgbaImage(n, n, IntArray(n * n) { 0xFF8C8C8C.toInt() })
        fun at(out: RgbaImage, x: Int, y: Int) = out.pixels[y * n + x] and 255
        val base = light.copy(elevation = 70f)
        val wide = DepthLighting.relight(src, flat, base.copy(beamWidth = 2f, beamHeight = .2f))
        val tall = DepthLighting.relight(src, flat, base.copy(beamWidth = .2f, beamHeight = 2f))
        // A wide, short beam reaches the sides but not the top; a tall, narrow one the reverse.
        assertTrue(at(wide, 20, 20) > at(wide, 20, 3) && at(wide, 3, 20) > at(wide, 20, 3), "short beam: the top is out of the pool")
        assertTrue(at(tall, 20, 20) > at(tall, 3, 20) && at(tall, 20, 3) > at(tall, 3, 20), "narrow beam: the side is out of the pool")
        assertContentEquals(src.pixels, DepthLighting.relight(src, flat, base).pixels)
    }

    @Test
    fun theBeamStillLightsItsPoolWithNoDepth() {
        val n = 41
        val depth = FloatArray(n * n) { (it % n) / n.toFloat() }
        val src = RgbaImage(n, n, IntArray(n * n) { 0xFF8C8C8C.toInt() })
        val beam = light.copy(beamWidth = .4f, beamHeight = .4f)
        for (none in listOf(beam.withDepthRange(0f), beam.copy(depthStrength = 0f))) {
            val out = DepthLighting.relight(src, depth, none)
            assertTrue((out.pixels[20 * n + 20] and 255) > (out.pixels[0] and 255), "the pool is brighter than the corner")
        }
        assertContentEquals(src.pixels, DepthLighting.relight(src, depth, light.withDepthRange(0f)).pixels, "no beam, no depth: no change")
    }
}
