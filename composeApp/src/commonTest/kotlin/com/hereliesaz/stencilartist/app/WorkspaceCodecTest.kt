package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.LightingParams
import com.hereliesaz.stencilartist.core.*
import com.hereliesaz.stencilartist.core.export.Paper
import com.hereliesaz.stencilartist.core.paint.PaintMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The checkpoint format: exact round trips, the legacy layouts, and tolerance of odd values vs. strictness about structure. */
class WorkspaceCodecTest {
    private val image = RgbaImage(2, 2, intArrayOf(0xFF102030.toInt(), 0x80FFFFFF.toInt(), 0x00000000, 0xFFABCDEF.toInt()))

    private fun populated(): WorkspaceSnapshot {
        val light = SceneLight(SceneLightKind.SPOT, 10f, 20f, 2f, 1.5f, 0x123456, 2, false, 40f, .1f, -.2f, .3f)
        val lighting = LightingParams(
            enabled = true, azimuth = -90f, elevation = 33f, intensity = 1.2f, ambient = .4f, depthStrength = 5f,
            extrusionThickness = .2f, reverseDepth = true, castShadows = false, lights = listOf(light, SceneLight()),
            useSourceTexture = false, surfaceColor = 0xABCDEF, flatMatteMix = .5f, receiverEnabled = true,
            receiverColor = 0x112233, receiverGap = .1f, smoothing = 0f, detail = .8f,
        )
        val adjustments = ImageAdjustments(
            exposure = .5f, brightness = .1f, contrast = -.2f, gamma = 1.5f, black = .1f, white = .9f, autoLevels = true,
            shadows = .2f, highlights = -.3f, saturation = 1.4f, warmth = .1f, tint = -.1f, grayscale = true, invert = true,
            despeckle = true, edgeSmooth = 3, blur = 2, sharpen = .5f, clarity = .4f, posterize = 4,
            curve = ToneCurve(5, 70, 130, 200, 250),
        )
        val stroke = MaskStroke(listOf(MaskPoint(1f, 2f), MaskPoint(3f, 4f)), 6f, restore = true, region = false)
        val region = MaskStroke(listOf(MaskPoint(.5f, .5f)), 2f, restore = false, region = true)
        val depth = DepthEdits(
            strokes = listOf(DepthStroke(listOf(MaskPoint(1f, 1f)), 3f, DepthBrush.SMOOTH, .5f, .6f, .7f)),
            smoothingPasses = 2, edgeThreshold = .3f, flatten = .4f, flattenTarget = .6f, low = .1f, high = .8f, gamma = 1.3f,
        )
        return WorkspaceSnapshot(
            StencilSnapshot(
                source = image, mode = SeparationMode.COLOUR,
                toneParams = TonalParams(3, 7, 3, -20, Base.AUTO, listOf(0x000000, 0x808080, 0xFFFFFF)),
                colorParams = ColorParams(3, 5, 2, ColorOrder.AUTO, listOf(0xFF0000, 0x00FF00, 0x0000FF)),
                removeBackground = true, depthAssistedBackground = true, lighting = lighting,
                flatLighting = lighting.copy(enabled = false), originalLightCompensation =
                    OriginalLightCompensation(.5f, 30f, 40f, .3f, 4f, true),
                sourceAdjustments = adjustments, preparedAdjustments = adjustments.copy(blur = 1),
                maskStrokes = listOf(stroke, region), depthEdits = depth,
                paintMode = PaintMode.entries.last(),
                pickCount = 29, savedCans = "cans:abc", savedAllowed = "brands:x", shownSheet = 1, viewProcessedImage = true,
                keptUnused = listOf(0, 2), depthRequested = true,
                lateColours = listOf(LateColour(1, 0x445566, 2, 2, "AQ==")),
            ),
            StudioUiSnapshot(
                step = 6, view = WorkspaceView.CUT_RISKS, maskDraft = listOf(stroke), depthDraft = depth,
                maskRestore = true, maskOverlay = false, maskRadius = 12.125f, maskRegion = false,
                depthMode = DepthBrush.FLATTEN, depthRadius = 8.375f, depthStrength = .3f, depthHardness = .2f, depthTarget = .9f,
                yaw = -40f, pitch = 15f, printWidthMm = 333.25f, safeBridgeWidthMm = 2f, cutterFormat = CutterFormat.GCODE,
                cutterFitChoice = 2, cutterCustomWidthMm = 100.5, cutterCustomHeightMm = 200.5, cutterRollWidthMm = 610.0,
                cutterEdgeMm = 5.0, cutterOverlapMm = 8.0, cutterCutLines = false, gcodeLaser = false, gcodeFeed = 900.0,
                gcodeTravel = 5000.0, gcodePower = 800.0, gcodePasses = 3, gcodeSafeZ = 4.0, gcodeCutZ = -2.0,
                paper = Paper("Custom", 100.0, 200.0), customWidthMm = 150.0, customHeightMm = 250.0, landscape = true,
                mountMode = 1, boardWidthIn = 30.0, boardHeightIn = 40.0, borderIn = 1.5,
            ),
        )
    }

    private fun assertSame(expected: WorkspaceSnapshot, actual: WorkspaceSnapshot) {
        assertEquals(expected.stencil.source.width, actual.stencil.source.width)
        assertEquals(expected.stencil.source.pixels.toList(), actual.stencil.source.pixels.toList())
        assertEquals(expected.stencil.copy(source = image), actual.stencil.copy(source = image))
        assertEquals(expected.ui, actual.ui)
    }

    private fun roundTrip(value: WorkspaceSnapshot): WorkspaceSnapshot {
        val key = WorkspaceCodec.sourceKey(value.stencil.source)
        val main = WorkspaceCodec.encode(value, key)
        assertEquals(key, WorkspaceCodec.sourceKeyOf(main))
        return WorkspaceCodec.decode(main, WorkspaceCodec.encodeSource(value.stencil.source))
    }

    /** Splits a codec string into its length-prefixed tokens. */
    private fun tokens(encoded: String): MutableList<String> {
        val out = ArrayList<String>()
        var at = 0
        while (at < encoded.length) {
            val colon = encoded.indexOf(':', at)
            val length = encoded.substring(at, colon).toInt()
            out += encoded.substring(colon + 1, colon + 1 + length)
            at = colon + 1 + length
        }
        return out
    }

    private fun join(tokens: List<String>) = tokens.joinToString("") { "${it.length}:$it" }

    @Test fun fullyPopulatedSnapshotRoundTrips() {
        val value = populated()
        assertSame(value, roundTrip(value))
    }

    @Test fun progressiveAlgorithmIdentitySurvivesReopening() {
        val legacy = populated()
        assertEquals("stencil-workspace/4", tokens(WorkspaceCodec.encode(legacy, "k")).first())
        assertEquals(false, roundTrip(legacy).stencil.progressive)
        val progressive = legacy.copy(stencil = legacy.stencil.copy(progressive = true,
            crop = CropRect(0, 0, 1, 2), protectStrokes = legacy.stencil.maskStrokes,
            flatLighting = legacy.stencil.flatLighting.copy(beamWidth = .5f)))
        assertEquals("stencil-workspace/5", tokens(WorkspaceCodec.encode(progressive, "k")).first())
        assertSame(progressive, roundTrip(progressive))
        assertEquals(false, WorkspaceCodec.decode(WorkspaceCodec.encodeV3(progressive, "k"),
            WorkspaceCodec.encodeSource(image)).stencil.progressive)
    }

    @Test fun regionPaintAnchorsSurviveCheckpointRoundTrip() {
        val value = populated()
        val changed = value.copy(stencil = value.stencil.copy(progressive = true,
            regionPaintConstraints = listOf(RegionPaintConstraint(0, 0, -1))))
        assertEquals("stencil-workspace/6", tokens(WorkspaceCodec.encode(changed, "k")).first())
        assertSame(changed, roundTrip(changed))
        assertTrue(roundTrip(value).stencil.regionPaintConstraints.isEmpty())
    }

    @Test fun manualCutStrokesSurviveVersionEightCheckpoints() {
        val value = populated()
        val changed = value.copy(stencil = value.stencil.copy(progressive = true,
            manualCuts = listOf(ManualCutStroke(-1, MaskStroke(listOf(MaskPoint(.5f, .5f)), .5f, false), listOf(1)))))
        assertEquals("stencil-workspace/8", tokens(WorkspaceCodec.encode(changed, "k")).first())
        assertSame(changed, roundTrip(changed))
        assertTrue(roundTrip(value).stencil.manualCuts.isEmpty())
    }

    @Test fun versionSevenCutsDecodeWithoutIdentityAndKeepTheirOtherAuthoredState() {
        val value = populated()
        val cut = MaskStroke(listOf(MaskPoint(.5f, .5f)), .5f, false)
        val changed = value.copy(stencil = value.stencil.copy(
            progressive = true,
            regionPaintConstraints = listOf(RegionPaintConstraint(0, 0, -1)),
            manualCuts = listOf(ManualCutStroke(-1, cut, listOf(123))),
            crop = CropRect(0, 0, 1, 2),
        ))
        val key = WorkspaceCodec.sourceKey(changed.stencil.source)
        val encoded = WorkspaceCodec.encodeV7(changed, key)
        assertEquals("stencil-workspace/7", tokens(encoded).first())
        assertEquals(key, WorkspaceCodec.sourceKeyOf(encoded))
        val decoded = WorkspaceCodec.decode(encoded, WorkspaceCodec.encodeSource(changed.stencil.source))
        assertEquals(1, decoded.stencil.manualCuts.size)
        assertEquals(cut, decoded.stencil.manualCuts.first().stroke)
        assertEquals(emptyList<Int>(), decoded.stencil.manualCuts.first().expected)
        assertEquals(changed.stencil.regionPaintConstraints, decoded.stencil.regionPaintConstraints)
        assertEquals(changed.stencil.crop, decoded.stencil.crop)
        assertTrue(decoded.stencil.progressive)
    }

    @Test fun everyOptionalTailCombinationSurvivesCurrentAndVersionSevenCheckpoints() {
        val base = populated()
        val crop = CropRect(0, 0, 1, 2)
        val protect = listOf(MaskStroke(listOf(MaskPoint(1f, 1f)), 2f, true, false))
        val beamed = base.stencil.flatLighting.copy(beamWidth = .4f, beamHeight = .3f)
        val combinations = listOf(
            Triple<CropRect?, List<MaskStroke>, LightingParams>(null, emptyList(), base.stencil.flatLighting),
            Triple(crop, emptyList(), base.stencil.flatLighting),
            Triple(null, protect, base.stencil.flatLighting),
            Triple(crop, protect, base.stencil.flatLighting),
            Triple(null, emptyList(), beamed),
            Triple(crop, emptyList(), beamed),
            Triple(null, protect, beamed),
            Triple(crop, protect, beamed),
        )
        combinations.forEachIndexed { index, (box, guard, light) ->
            val value = base.copy(stencil = base.stencil.copy(
                crop = box, protectStrokes = guard, flatLighting = light,
                manualCuts = listOf(ManualCutStroke(-1, guard.firstOrNull() ?: cutOf(), emptyList())),
            ))
            val key = WorkspaceCodec.sourceKey(value.stencil.source)
            val blob = WorkspaceCodec.encodeSource(value.stencil.source)
            val v8 = WorkspaceCodec.decode(WorkspaceCodec.encode(value, key), blob)
            assertEquals(box, v8.stencil.crop, "v8 crop, combination $index")
            assertEquals(guard, v8.stencil.protectStrokes, "v8 protect, combination $index")
            assertEquals(light.beamWidth, v8.stencil.flatLighting.beamWidth, "v8 beam, combination $index")
            val v7 = WorkspaceCodec.decode(WorkspaceCodec.encodeV7(value, key), blob)
            assertEquals(box, v7.stencil.crop, "v7 crop, combination $index")
            assertEquals(guard, v7.stencil.protectStrokes, "v7 protect, combination $index")
            assertEquals(light.beamWidth, v7.stencil.flatLighting.beamWidth, "v7 beam, combination $index")
        }
    }

    private fun cutOf() = MaskStroke(listOf(MaskPoint(.5f, .5f)), .5f, false)

    /**
     * v2 (inline image) and v3 (keyed source) predate the tail writers, but the reader accepts the same
     * optional crop/protect/beam tail after them. The tail bytes are taken from a v7 writer as the suffix
     * that differs from the same snapshot written without a tail, then appended to the legacy layouts.
     */
    @Test fun everyOptionalTailCombinationSurvivesVersionTwoAndThreeCheckpoints() {
        val base = populated()
        val crop = CropRect(0, 0, 1, 2)
        val protect = listOf(MaskStroke(listOf(MaskPoint(1f, 1f)), 2f, true, false))
        val open = base.stencil.flatLighting
        val beamed = open.copy(beamWidth = .4f, beamHeight = .3f)
        val plain = base.copy(stencil = base.stencil.copy(crop = null, protectStrokes = emptyList(), flatLighting = open))
        val key = WorkspaceCodec.sourceKey(plain.stencil.source)
        val blob = WorkspaceCodec.encodeSource(plain.stencil.source)
        val withoutTail = WorkspaceCodec.encodeV7(plain, key)
        for (box in listOf(null, crop)) for (guard in listOf(emptyList(), protect)) for (light in listOf(open, beamed)) {
            if (box == null && guard.isEmpty() && light == open) continue
            val full = WorkspaceCodec.encodeV7(plain.copy(stencil = plain.stencil.copy(
                crop = box, protectStrokes = guard, flatLighting = light)), key)
            assertTrue(full.startsWith(withoutTail), "tail must be a pure suffix")
            val tail = full.substring(withoutTail.length)
            val label = "crop=${box != null} protect=${guard.isNotEmpty()} beam=${light != open}"
            for ((name, decoded) in listOf(
                "v3" to WorkspaceCodec.decode(WorkspaceCodec.encodeV3(plain, key) + tail, blob),
                "v2" to WorkspaceCodec.decode(WorkspaceCodec.encodeLegacy(plain) + tail),
            )) {
                assertEquals(box, decoded.stencil.crop, "$name crop, $label")
                assertEquals(guard, decoded.stencil.protectStrokes, "$name protect, $label")
                assertEquals(light.beamWidth, decoded.stencil.flatLighting.beamWidth, "$name beam width, $label")
                assertEquals(light.beamHeight, decoded.stencil.flatLighting.beamHeight, "$name beam height, $label")
            }
        }
    }

    @Test fun locksRoundTripWithEveryOptionalTailAndConstraintCombination() {
        val base = populated()
        val crop = CropRect(0, 0, 1, 2)
        val protect = listOf(MaskStroke(listOf(MaskPoint(0f, 0f)), 1f, true))
        val anchor = RegionPaintConstraint(0, 0, -1)
        val cut = ManualCutStroke(-1, MaskStroke(listOf(MaskPoint(0f, 0f)), 1f, true), listOf(1))
        for (progressive in listOf(false, true))
            for (regions in listOf(emptyList(), listOf(anchor)))
                for (cuts in listOf(emptyList(), listOf(cut)))
                    for (box in listOf(null, crop))
                        for (guards in listOf(emptyList(), protect))
                            for (beam in listOf(2f, .4f)) {
                                val expected = base.copy(stencil = base.stencil.copy(
                                    progressive = progressive, regionPaintConstraints = regions, manualCuts = cuts,
                                    crop = box, protectStrokes = guards,
                                    flatLighting = base.stencil.flatLighting.copy(beamWidth = beam),
                                    lockedSheets = setOf(0, 2),
                                ))
                                assertEquals("stencil-workspace/9", tokens(WorkspaceCodec.encode(expected, "k")).first())
                                assertSame(expected, roundTrip(expected))
                            }
    }

    @Test fun everyOptionalTailCombinationSurvivesVersionsFourFiveAndSix() {
        val base = populated()
        val crop = CropRect(0, 0, 1, 2)
        val protect = listOf(MaskStroke(listOf(MaskPoint(0f, 0f)), 1f, true, true))
        for (version in 4..6) for (box in listOf(null, crop))
            for (guards in listOf(emptyList(), protect)) for (beam in listOf(2f, .4f)) {
                val expected = base.copy(stencil = base.stencil.copy(
                    progressive = version >= 5,
                    regionPaintConstraints = if (version == 6) listOf(RegionPaintConstraint(0, 0, -1)) else emptyList(),
                    crop = box, protectStrokes = guards,
                    flatLighting = base.stencil.flatLighting.copy(beamWidth = beam),
                ))
                assertEquals("stencil-workspace/$version", tokens(WorkspaceCodec.encode(expected, "k")).first())
                assertSame(expected, roundTrip(expected))
            }
    }

    @Test fun sourceKeyDependsOnContentAndSize() {
        val other = RgbaImage(2, 2, image.pixels.copyOf().also { it[3] = 1 })
        assertEquals(WorkspaceCodec.sourceKey(image), WorkspaceCodec.sourceKey(RgbaImage(2, 2, image.pixels.copyOf())))
        assertTrue(WorkspaceCodec.sourceKey(image) != WorkspaceCodec.sourceKey(other))
        assertTrue(WorkspaceCodec.sourceKey(RgbaImage(1, 4, image.pixels)) != WorkspaceCodec.sourceKey(image))
    }

    @Test fun checkpointDoesNotEmbedTheImage() {
        val value = populated()
        val main = WorkspaceCodec.encode(value, WorkspaceCodec.sourceKey(image))
        assertTrue(main.length < WorkspaceCodec.encodeSource(image).length + 4000)
        assertTrue(WorkspaceCodec.encodeSource(image) !in main)
    }

    @Test fun version3ReadsWithDefaultSmoothingAndDetail() {
        val value = populated()
        val key = WorkspaceCodec.sourceKeyOf(WorkspaceCodec.encodeV3(value, "k"))
        assertEquals("k", key)
        val read = WorkspaceCodec.decode(WorkspaceCodec.encodeV3(value, "k"), WorkspaceCodec.encodeSource(image))
        assertEquals(value.stencil.lighting.copy(smoothing = 1f, detail = .5f), read.stencil.lighting)
        assertEquals(value.ui, read.ui)
    }

    @Test fun reliefDetailAndSmoothingSurviveTheRoundTrip() {
        val read = WorkspaceCodec.decode(WorkspaceCodec.encode(populated(), "k"), WorkspaceCodec.encodeSource(image))
        assertEquals(.8f, read.stencil.lighting.detail)
        assertEquals(0f, read.stencil.lighting.smoothing)
    }

    @Test fun version2WithInlineImageStillReads() {
        val value = populated()
        // v2 predates lighting smoothing and detail, so they read back as the defaults.
        val expected = value.copy(stencil = value.stencil.copy(
            lighting = value.stencil.lighting.copy(smoothing = 1f, detail = .5f),
            flatLighting = value.stencil.flatLighting.copy(smoothing = 1f, detail = .5f),
        ))
        assertSame(expected, WorkspaceCodec.decode(WorkspaceCodec.encodeLegacy(value)))
        assertNull(WorkspaceCodec.sourceKeyOf(WorkspaceCodec.encodeLegacy(value)))
    }

    /**
     * v1 predates the per-stroke `region` flag and the UI's `maskRegion` flag. The repository history holds no
     * v1 writer, so the fixture is the v2 layout with exactly those tokens removed and the version string rewritten.
     */
    @Test fun version1FixtureReadsWithLegacyDefaults() {
        val ui = populated().ui
        val value = WorkspaceSnapshot(
            populated().stencil.copy(maskStrokes = listOf(MaskStroke(listOf(MaskPoint(1f, 2f)), 4f, restore = true))),
            ui.copy(maskDraft = emptyList(), maskRegion = true),
        )
        val v2 = tokens(WorkspaceCodec.encodeLegacy(value))
        val flipped = tokens(WorkspaceCodec.encodeLegacy(
            WorkspaceSnapshot(
                value.stencil.copy(maskStrokes = listOf(MaskStroke(listOf(MaskPoint(1f, 2f)), 4f, restore = true, region = true))),
                value.ui.copy(maskRegion = false),
            )))
        val differing = v2.indices.filter { v2[it] != flipped[it] }
        assertEquals(2, differing.size, "exactly the stroke region flag and the UI maskRegion flag differ")
        val v1 = v2.toMutableList()
        v1[0] = "stencil-workspace/1"
        differing.sortedDescending().forEach { v1.removeAt(it) }
        val decoded = WorkspaceCodec.decode(join(v1))
        assertEquals(false, decoded.stencil.maskStrokes.single().region)
        assertEquals(true, decoded.ui.maskRegion)
        assertEquals(value.stencil.toneParams, decoded.stencil.toneParams)
        assertEquals(value.ui.cutterFormat, decoded.ui.cutterFormat)
        assertEquals(image.pixels.toList(), decoded.stencil.source.pixels.toList())
        // v1 strokes have no region token, including any protection strokes in its optional tail.
        for (crop in listOf(false, true)) for (protect in listOf(false, true)) for (beam in listOf(false, true)) {
            val tail = mutableListOf<String>()
            if (crop || protect || beam) {
                tail += if (crop) "1" else "0"
                if (crop) tail += listOf("0", "0", "1", "2")
                tail += if (protect) "1" else "0"
                if (protect) tail += listOf("1", "0.0", "0.0", "1.0", "1") // point count, x, y, radius, restore
                if (beam) tail += listOf("0.4", "0.5", "0.6", "0.7")
            }
            val restored = WorkspaceCodec.decode(join(v1 + tail)).stencil
            assertEquals(if (crop) CropRect(0, 0, 1, 2) else null, restored.crop)
            assertEquals(if (protect) listOf(MaskStroke(listOf(MaskPoint(0f, 0f)), 1f, true)) else emptyList(), restored.protectStrokes)
            assertEquals(if (beam) .4f else 2f, restored.flatLighting.beamWidth)
        }
    }

    @Test fun unknownEnumNamesFallBackToDefaults() {
        val value = populated()
        val key = WorkspaceCodec.sourceKey(image)
        val replaced = tokens(WorkspaceCodec.encode(value, key)).map {
            when (it) {
                "COLOUR", "CUT_RISKS", "GCODE", "FLATTEN", "SPOT", "SMOOTH" -> "FROM_THE_FUTURE"
                PaintMode.entries.last().name -> "FROM_THE_FUTURE"
                else -> it
            }
        }
        val decoded = WorkspaceCodec.decode(join(replaced), WorkspaceCodec.encodeSource(image))
        assertEquals(SeparationMode.TONE, decoded.stencil.mode)
        assertEquals(PaintMode.FREE, decoded.stencil.paintMode)
        assertEquals(WorkspaceView.PREVIEW, decoded.ui.view)
        assertEquals(CutterFormat.SVG, decoded.ui.cutterFormat)
        assertEquals(DepthBrush.RAISE, decoded.ui.depthMode)
        assertEquals(SceneLightKind.DIRECTIONAL, decoded.stencil.lighting.lights!!.first().kind)
        // Everything unrelated survives.
        assertEquals(value.ui.printWidthMm, decoded.ui.printWidthMm)
        assertEquals(value.stencil.sourceAdjustments, decoded.stencil.sourceAdjustments)
    }

    private fun MutableList<String>.only(value: String): Int {
        assertEquals(1, count { it == value }, "sentinel $value must occur exactly once")
        return indexOf(value)
    }

    @Test fun outOfRangeAndNonFiniteNumbersAreRepairedNotFatal() {
        val value = populated()
        val tokens = tokens(WorkspaceCodec.encode(value, WorkspaceCodec.sourceKey(image)))
        tokens[tokens.only("333.25")] = "1.0E9"
        tokens[tokens.only("12.125")] = "NaN"
        tokens[tokens.only("8.375")] = "Infinity"
        tokens[tokens.only("6")] = "99"
        tokens[tokens.only("29")] = "0"
        val decoded = WorkspaceCodec.decode(join(tokens), WorkspaceCodec.encodeSource(image))
        assertEquals(1000f, decoded.ui.printWidthMm)
        assertTrue(decoded.ui.maskRadius.isFinite() && decoded.ui.maskRadius >= .5f)
        assertTrue(decoded.ui.depthRadius.isFinite() && decoded.ui.depthRadius >= .5f)
        assertEquals(9, decoded.ui.step)
        assertEquals(1, decoded.stencil.pickCount)
    }

    @Test fun aCheckpointSavedWithBrushMarksStillOpens() {
        val value = populated()
        val key = WorkspaceCodec.sourceKey(image)
        val old = tokens(WorkspaceCodec.encode(value, key))
        val at = old.indexOf("PROCEDURAL")
        assertEquals("0", old[at - 1])
        old[at - 1] = "1"; old[at] = "COMPOSITIONAL"; old[at + 1] = "13"
        assertSame(value, WorkspaceCodec.decode(join(old), WorkspaceCodec.encodeSource(image)))
    }

    @Test fun oversprayTravelsWithTheCheckpoint() {
        val value = populated()
        val sprayed = value.copy(stencil = value.stencil.copy(overspray = true, overspraySteps = 5))
        assertEquals("stencil-workspace/12", tokens(WorkspaceCodec.encode(sprayed, "k")).first())
        assertSame(sprayed, roundTrip(sprayed))
    }

    @Test fun whereThePieceSitsOnItsPagesTravelsWithTheCheckpoint() {
        val value = populated()
        val placed = value.copy(ui = value.ui.copy(placeXMm = 40.0, placeYMm = 12.5))
        assertEquals("stencil-workspace/13", tokens(WorkspaceCodec.encode(placed, "k")).first())
        assertSame(placed, roundTrip(placed))
    }

    @Test fun constructorRuleViolationsFallBackPerObject() {
        val value = populated()
        val key = WorkspaceCodec.sourceKey(image)
        // 250 / 130 / 70 / 200 / 5 is not an ascending tone curve; the adjustments keep everything else.
        val tokens = tokens(WorkspaceCodec.encode(value, key))
        val at = tokens.indexOf("70") // first of the two curves: the source adjustments
        assertTrue(tokens[at - 1] == "5" && tokens[at + 3] == "250")
        tokens[at - 1] = "250"
        val decoded = WorkspaceCodec.decode(join(tokens), WorkspaceCodec.encodeSource(image))
        assertEquals(ToneCurve(), decoded.stencil.sourceAdjustments.curve)
        assertEquals(value.stencil.sourceAdjustments.exposure, decoded.stencil.sourceAdjustments.exposure)
    }

    @Test fun aStrokeWithAnUnreadableRadiusKeepsADefaultOne() {
        val value = populated()
        val withBadStroke = value.copy(stencil = value.stencil.copy(
            maskStrokes = listOf(MaskStroke(listOf(MaskPoint(1f, 1f)), 3.375f, false))))
        val tokens = tokens(WorkspaceCodec.encode(withBadStroke, WorkspaceCodec.sourceKey(image)))
        // Corrupt the only mask stroke's radius to NaN: it clamps to a default radius rather than dropping the file.
        tokens[tokens.only("3.375")] = "NaN"
        val decoded = WorkspaceCodec.decode(join(tokens), WorkspaceCodec.encodeSource(image))
        val radius = assertNotNull(decoded.stencil.maskStrokes.singleOrNull()).radius
        assertTrue(radius.isFinite() && radius > 0f)
    }

    @Test fun truncatedInputIsReportedAsCorruptNeverAsASilentPartialRead() {
        val value = populated()
        val key = WorkspaceCodec.sourceKey(image)
        val blob = WorkspaceCodec.encodeSource(image)
        val main = WorkspaceCodec.encode(value, key)
        for (cut in listOf(0, 1, 5, 20, main.length / 4, main.length / 2, main.length - 20, main.length - 1)) {
            assertFailsWith<CorruptWorkspace>("cut at $cut") { WorkspaceCodec.decode(main.substring(0, cut), blob) }
        }
        assertFailsWith<CorruptWorkspace> { WorkspaceCodec.decode(main + "1:x", blob) }
        assertFailsWith<CorruptWorkspace> { WorkspaceCodec.decode(main, blob.substring(0, blob.length / 2)) }
        assertFailsWith<CorruptWorkspace> { WorkspaceCodec.decode(main, null) }
        assertFailsWith<CorruptWorkspace> { WorkspaceCodec.decode("17:stencil-workspace/9") }
        assertFailsWith<CorruptWorkspace> { WorkspaceCodec.decode("not a checkpoint") }
    }

    @Test fun aCropBoxSurvivesTheRoundTrip() {
        val value = populated().let { it.copy(stencil = it.stencil.copy(crop = CropRect(0, 1, 2, 2))) }
        val read = WorkspaceCodec.decode(WorkspaceCodec.encode(value, "k"), WorkspaceCodec.encodeSource(image))
        assertEquals(CropRect(0, 1, 2, 2), read.stencil.crop)
        assertEquals(value.ui, read.ui)
    }

    @Test fun noCropWritesNothingExtra() {
        val plain = populated()
        val encoded = WorkspaceCodec.encode(plain, "k")
        assertNull(WorkspaceCodec.decode(encoded, WorkspaceCodec.encodeSource(image)).stencil.crop)
        // A crop adds a flag, four integers and an empty protect list after the studio block, and changes nothing before it.
        val cropped = WorkspaceCodec.encode(plain.copy(stencil = plain.stencil.copy(crop = CropRect(0, 0, 1, 1))), "k")
        assertTrue(cropped.startsWith(encoded))
        assertEquals("1:11:01:01:11:11:0", cropped.removePrefix(encoded))
    }

    @Test fun protectedAreasSurviveTheRoundTripWithOrWithoutACrop() {
        val strokes = listOf(MaskStroke(listOf(MaskPoint(1f, 1f), MaskPoint(2f, 1f)), 3f, restore = true),
            MaskStroke(listOf(MaskPoint(0f, 0f)), 1f, restore = false))
        for (box in listOf<CropRect?>(null, CropRect(0, 0, 2, 2))) {
            val value = populated().let { it.copy(stencil = it.stencil.copy(crop = box, protectStrokes = strokes)) }
            val read = WorkspaceCodec.decode(WorkspaceCodec.encode(value, "k"), WorkspaceCodec.encodeSource(image))
            assertEquals(strokes, read.stencil.protectStrokes)
            assertEquals(box, read.stencil.crop)
        }
    }

    @Test fun aBeamsWidthAndHeightSurviveTheRoundTripAndAnOpenBeamWritesNothing() {
        val plain = populated()
        val open = WorkspaceCodec.encode(plain, "k")
        val beamed = plain.copy(stencil = plain.stencil.copy(
            flatLighting = plain.stencil.flatLighting.copy(beamWidth = .4f, beamHeight = 1.5f),
            lighting = plain.stencil.lighting.copy(beamWidth = .8f, beamHeight = .2f)))
        val encoded = WorkspaceCodec.encode(beamed, "k")
        assertTrue(encoded.startsWith(open), "the beam is a tail: nothing before it changes")
        val read = WorkspaceCodec.decode(encoded, WorkspaceCodec.encodeSource(image)).stencil
        assertEquals(.4f, read.flatLighting.beamWidth); assertEquals(1.5f, read.flatLighting.beamHeight)
        assertEquals(.8f, read.lighting.beamWidth); assertEquals(.2f, read.lighting.beamHeight)
        val openRead = WorkspaceCodec.decode(open, WorkspaceCodec.encodeSource(image)).stencil
        assertEquals(LightingParams.BEAM_OPEN, openRead.flatLighting.beamWidth)
    }

    @Test fun noProtectedAreaWritesNothingExtra() {
        val plain = populated()
        val encoded = WorkspaceCodec.encode(plain, "k")
        assertEquals(emptyList(), WorkspaceCodec.decode(encoded, WorkspaceCodec.encodeSource(image)).stencil.protectStrokes)
        // Protection is a tail: without it the checkpoint ends where one that has it carries on.
        val stroke = MaskStroke(listOf(MaskPoint(1f, 1f)), 2f, restore = true)
        val guarded = WorkspaceCodec.encode(plain.copy(stencil = plain.stencil.copy(protectStrokes = listOf(stroke))), "k")
        assertTrue(guarded.startsWith(encoded) && guarded.length > encoded.length)
    }

    @Test fun aHandOrderedPaletteSurvivesAndAnAutomaticOrderWritesNothing() {
        val plain = populated().let { it.copy(stencil = it.stencil.copy(colorParams = it.stencil.colorParams.copy(keepColorOrder = false))) }
        val ordered = plain.copy(stencil = plain.stencil.copy(colorParams = plain.stencil.colorParams.copy(keepColorOrder = true)))
        val blob = WorkspaceCodec.encodeSource(image)
        assertTrue(WorkspaceCodec.decode(WorkspaceCodec.encode(ordered, "k"), blob).stencil.colorParams.keepColorOrder)
        assertEquals(false, WorkspaceCodec.decode(WorkspaceCodec.encode(plain, "k"), blob).stencil.colorParams.keepColorOrder)
        assertTrue(WorkspaceCodec.encode(ordered, "k").startsWith(WorkspaceCodec.encode(plain, "k")))
    }

    @Test fun aCropLargerThanThePictureIsHeldToIt() {
        val value = populated().let { it.copy(stencil = it.stencil.copy(crop = CropRect(1, 1, 500, 500))) }
        val read = WorkspaceCodec.decode(WorkspaceCodec.encode(value, "k"), WorkspaceCodec.encodeSource(image))
        assertEquals(CropRect(1, 1, 2, 2), read.stencil.crop)
    }

    @Test fun anEmptyCropTailIsDroppedNotFatal() {
        val plain = populated()
        val encoded = WorkspaceCodec.encode(plain, "k") + "1:11:51:51:21:21:0"
        assertNull(WorkspaceCodec.decode(encoded, WorkspaceCodec.encodeSource(image)).stencil.crop)
    }
}
