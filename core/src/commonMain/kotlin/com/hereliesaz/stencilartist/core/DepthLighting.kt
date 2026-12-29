package com.hereliesaz.stencilartist.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Artist-assumed original photographic illumination, independent of the new scene lights.
 * [amount] blends identity with bounded compensation; zero disables it. [ambient] is a
 * nonzero diffuse floor, not a measured environmental light level. [depthStrength] and
 * [reverseDepth] describe the original surface, not later geometry edits.
 */
data class OriginalLightCompensation(
    val amount: Float = 0f,
    val azimuth: Float = 45f,
    val elevation: Float = 45f,
    val ambient: Float = .25f,
    val depthStrength: Float = 3f,
    val reverseDepth: Boolean = false,
) {
    init {
        require(amount in 0f..1f && azimuth in -180f..180f && elevation in 0f..90f)
        require(ambient in .15f..1f && depthStrength in 0f..10f)
    }
}

/** Lighting changes the source image before tonal separation, never individual cut layers. */
data class LightingParams(
    val enabled: Boolean = false,
    val azimuth: Float = 45f,
    val elevation: Float = 50f,
    val intensity: Float = 0.7f,
    val ambient: Float = 0.55f,
    val depthStrength: Float = 3f,
    val extrusionThickness: Float = .05f,
    val reverseDepth: Boolean = false,
    val castShadows: Boolean = true,
    /** Null preserves the original single directional light; an empty list means ambient only. */
    val lights: List<SceneLight>? = null,
    /** Skin the front with source RGB; otherwise coat the entire solid with [surfaceColor]. */
    val useSourceTexture: Boolean = true,
    /** Opaque material RGB (source alpha is retained independently). */
    val surfaceColor: Int = 0xFFFFFF,
    /** Flat relight only: mix source RGB toward neutral white before applying the new light. */
    val flatMatteMix: Float = 0f,
    /** Opt-in, image-sized receive-only backdrop behind the extruded solid. */
    val receiverEnabled: Boolean = false,
    val receiverColor: Int = 0xFFFFFF,
    /** Gap behind the back cap, in relative scene units. */
    val receiverGap: Float = .05f,
    /**
     * Depth-smoothing strength for [DepthLighting.relight] and [ReliefScene.prepare]: 0 uses the raw
     * depth and faceted normals; 1 (default) is an edge-preserving guided filter, smooth vertex
     * normals and a soft rim; 2 is roughly twice the filter reach. Real depth edges stay sharp.
     */
    val smoothing: Float = 1f,
    /**
     * The "Detail" control (see [meshEdge]): multi-scale detail. 0 leaves the relief as is. Above 0, broad forms are smoothed with a
     * wide edge-preserving filter and the fine detail left over is boosted, by `1 + 2 * detail`
     * (see [DepthSmoothing.sharpenDetail]).
     */
    val detail: Float = .5f,
    /**
     * The light's beam on the subject: how wide and how tall the lit pool is, each as a share of the picture and each
     * set on its own (a slit of light, a wide wash), never one size scaled. [BEAM_OPEN] is no pool at all.
     */
    val beamWidth: Float = BEAM_OPEN,
    val beamHeight: Float = BEAM_OPEN,
) {
    init {
        require(azimuth in -180f..180f && elevation in 0f..90f)
        require(intensity in 0f..2f && ambient in 0f..2f && depthStrength in 0f..10f)
        require(extrusionThickness in .0001f..1f)
        require(lights == null || lights.size <= SceneLight.MAX_LIGHTS)
        require(surfaceColor in 0..0xFFFFFF)
        require(flatMatteMix in 0f..1f)
        require(receiverColor in 0..0xFFFFFF && receiverGap in .01f.. .2f)
        require(smoothing in 0f..2f && detail in 0f..1f)
        require(beamWidth in BEAM_MIN..BEAM_OPEN && beamHeight in BEAM_MIN..BEAM_OPEN)
    }

    /**
     * The one "Detail" control, spent in three places so a small feature (an eye, a lip) is not lost to the
     * depth: the 3D relief grid gets finer ([meshEdge]), the depth filter reaches less far ([filterStrength]),
     * and [DepthSmoothing.sharpenDetail] boosts what remains. The default, 0.5, is exactly what the app did before
     * the control existed (a [MESH_DEFAULT]-cell grid and the whole [smoothing]); higher keeps more, lower smooths more.
     * Zero [smoothing] still means raw depth.
     */
    val meshEdge: Int get() = (MESH_DEFAULT * 2.5f.pow(2f * (detail - .5f))).roundToInt().coerceIn(MESH_MIN, MESH_MAX)

    /** [smoothing] after [detail] has had its say: untouched at 0.5, and 0 only when [smoothing] is 0. */
    val filterStrength: Float get() = smoothing * (1f - DETAIL_SOFTENING * (detail - .5f))

    companion object {
        /** Cells on the long edge of the relief grid at detail 0.5, the coarsest and the finest. */
        const val MESH_DEFAULT = 128
        const val MESH_MIN = 64
        const val MESH_MAX = 320

        /** The narrowest beam, as a share of the picture, and the value that means the light is not a beam at all. */
        const val BEAM_MIN = .1f
        const val BEAM_OPEN = 2f

        /** [extrusionThickness] at depth range 1. */
        const val DEPTH_RANGE_UNIT = .05f

        /** The fixed solid behind the 3D relief; the depth range, not the slab, is what the artist sets. */
        const val SLAB = .05f

        /** How much of the depth filter each unit of detail above 0.5 takes away (and below 0.5 adds). */
        const val DETAIL_SOFTENING = 1.7f
    }

    /**
     * The "Depth range" control: how far apart the nearest and furthest parts of the subject are pushed (0 flat,
     * 1 as inferred, up to 3 exaggerated). It multiplies the relief of both renderers. Stored in [extrusionThickness]
     * (the old slab thickness) so saved workspaces keep their layout: the old default, [DEPTH_RANGE_UNIT], is range 1.
     */
    val depthRange: Float get() = extrusionThickness / DEPTH_RANGE_UNIT

    fun withDepthRange(range: Float): LightingParams =
        copy(extrusionThickness = (range * DEPTH_RANGE_UNIT).coerceIn(.0001f, 1f))

    /** Whether the light is a beam: its pool is narrower than the picture can be in at least one direction. */
    val beamed: Boolean get() = beamWidth < BEAM_OPEN || beamHeight < BEAM_OPEN

    /** Resolve the legacy key-light controls or the explicitly edited emitter list. */
    fun sceneLights(): List<SceneLight> = lights ?: listOf(SceneLight(azimuth = azimuth, elevation = elevation, intensity = intensity))
}

/**
 * Depth Anything V2 Small (quantised ONNX, Apache-2.0): relative inverse depth.
 * Model: onnx-community/depth-anything-v2-small, onnx/model_quantized.onnx.
 * DPT processing: keep aspect, multiples of 14, ImageNet RGB normalization, NCHW float32.
 */
object DepthLighting {
    const val MODEL_FILE = "depth-anything-v2-small-int8.onnx"
    const val INPUT_EDGE = 518
    private const val PATCH = 14
    private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val STD = floatArrayOf(0.229f, 0.224f, 0.225f)

    data class TensorInput(val values: FloatArray, val width: Int, val height: Int) {
        val shape: IntArray get() = intArrayOf(1, 3, height, width)
    }

    /** The long edge the subject on its own is read at, for the light to have a form to fall on. */
    const val SUBJECT_EDGE = 770
    private const val GREY = 127

    /** The subject cut to its own bounds on flat grey, and where it came from. */
    class SubjectView internal constructor(val image: RgbaImage, private val left: Int, private val top: Int) {
        /** [depth] of [image] put back where it was in a [width] x [height] picture; 0 elsewhere. */
        fun place(depth: FloatArray, width: Int, height: Int): FloatArray {
            require(depth.size == image.width * image.height)
            val out = FloatArray(width * height)
            for (y in 0 until image.height) depth.copyInto(out, (top + y) * width + left, y * image.width, (y + 1) * image.width)
            return out
        }
    }

    /**
     * What to estimate depth from when lighting [subject]. In the whole photograph a person is a sliver of the
     * depth range and comes back as a flat cut-out; alone and larger, the same model finds the roundness of
     * limbs and clothes. Null when nothing is visible.
     */
    fun subjectView(subject: RgbaImage): SubjectView? {
        var x0 = subject.width; var y0 = subject.height; var x1 = -1; var y1 = -1
        for (y in 0 until subject.height) for (x in 0 until subject.width) {
            if (subject.pixels[y * subject.width + x] ushr 24 >= 128) {
                x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
            }
        }
        if (x1 < 0) return null
        val w = x1 - x0 + 1
        val pixels = IntArray(w * (y1 - y0 + 1)) { i ->
            val p = subject.pixels[(y0 + i / w) * subject.width + x0 + i % w]
            val a = p ushr 24
            fun channel(shift: Int) = (((p ushr shift) and 255) * a + GREY * (255 - a) + 127) / 255
            (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
        }
        return SubjectView(RgbaImage(w, y1 - y0 + 1, pixels), x0, y0)
    }

    fun input(image: RgbaImage, edge: Int = INPUT_EDGE): TensorInput {
        require(image.width > 0 && image.height > 0)
        require(edge >= PATCH && edge % PATCH == 0)
        val scale = edge.toDouble() / max(image.width, image.height)
        fun dimension(size: Int): Int =
            ((size * scale / PATCH).roundToInt().coerceAtLeast(1) * PATCH).coerceAtMost(edge)
        val width = dimension(image.width)
        val height = dimension(image.height)
        val count = image.width * image.height
        val planeSize = width * height
        val tensor = FloatArray(planeSize * 3)
        for (channel in 0..2) {
            val shift = 16 - channel * 8
            val pixels = FloatArray(count) { i -> ((image.pixels[i] ushr shift) and 255) / 255f }
            val scaled = Resample.bilinear(pixels, image.width, image.height, width, height)
            for (i in 0 until planeSize) {
                tensor[channel * planeSize + i] = (scaled[i] - MEAN[channel]) / STD[channel]
            }
        }
        return TensorInput(tensor, width, height)
    }

    /** Normalise a model output to [0,1] and resize to the original image dimensions. */
    fun depth(output: FloatArray, tensor: TensorInput, imageWidth: Int, imageHeight: Int): FloatArray {
        require(output.size == tensor.width * tensor.height) {
            "Expected " + tensor.width + "x" + tensor.height + " depth; got " + output.size + " samples"
        }
        var lo = Float.POSITIVE_INFINITY
        var hi = Float.NEGATIVE_INFINITY
        for (sample in output) {
            require(sample.isFinite()) { "Depth estimator produced an invalid sample" }
            if (sample < lo) lo = sample
            if (sample > hi) hi = sample
        }
        val range = hi - lo
        if (range <= 1e-6f) return FloatArray(imageWidth * imageHeight)
        val normal = FloatArray(output.size) { ((output[it] - lo) / range).coerceIn(0f, 1f) }
        val resized = Resample.bilinear(normal, tensor.width, tensor.height, imageWidth, imageHeight)
        for (i in resized.indices) resized[i] = resized[i].coerceIn(0f, 1f)
        return resized
    }

    /**
     * Conservatively refine ambiguous U²-Net edges using foreground/background depth seeds.
     * Depth has no fixed near direction: seed medians establish the orientation per image.
     * Confident mask pixels never change; uninformative depth leaves the mask untouched. Always a new
     * array, never [confidence] itself, so the caller may modify either freely.
     */
    fun refineMask(confidence: FloatArray, depth: FloatArray): FloatArray {
        require(confidence.size == depth.size)
        val foreground = ArrayList<Float>()
        val background = ArrayList<Float>()
        // Bound median-estimation work on 1600px working images; exhaustive Float boxing
        // would otherwise retain millions of seed objects on Android and Wasm.
        val stride = (depth.size / 8192).coerceAtLeast(1)
        for (i in depth.indices step stride) {
            val d = depth[i]
            if (!d.isFinite()) return confidence.copyOf()
            when {
                confidence[i] >= 0.9f -> foreground += d
                confidence[i] <= 0.1f -> background += d
            }
        }
        if (foreground.size < 4 || background.size < 4) return confidence.copyOf()
        foreground.sort()
        background.sort()
        val near = foreground[foreground.size / 2]
        val far = background[background.size / 2]
        val difference = near - far
        if (kotlin.math.abs(difference) < 0.15f) return confidence.copyOf()
        val midpoint = (near + far) / 2
        val direction = if (difference > 0) 1f else -1f
        val reach = kotlin.math.abs(difference).coerceAtLeast(0.2f)
        return FloatArray(confidence.size) { i ->
            val c = confidence[i]
            if (c <= 0.25f || c >= 0.75f || !depth[i].isFinite()) c else {
                val gate = (1f - kotlin.math.abs(c - 0.5f) / 0.25f).coerceIn(0f, 1f)
                val depthScore = ((depth[i] - midpoint) * direction / reach + 0.5f)
                    .coerceIn(0f, 1f)
                (c + (depthScore - c) * 0.7f * gate).coerceIn(0f, 1f)
            }
        }
    }

    /**
     * Approximate removal of an assumed original directional diffuse light. Reuse the
     * mask-aware surface-normal renderer on a white matte to estimate illumination, then
     * divide relative to a front-facing reference. Gain is bounded to [0.5, 2] before
     * blending, and capped uniformly at the RGB gamut boundary to retain hue. Black,
     * hidden RGB, alpha, dimensions and the input image are unchanged. The estimate uses
     * relative depth, not calibrated geometry; it cannot recover clipped highlights,
     * cast shadows or unique intrinsic albedo.
     */
    fun compensateOriginal(image: RgbaImage, inferredDepth: FloatArray, settings: OriginalLightCompensation): RgbaImage {
        require(inferredDepth.size == image.pixels.size)
        if (settings.amount == 0f || settings.depthStrength == 0f || image.pixels.isEmpty()) return image
        val assumed = LightingParams(enabled = true, azimuth = settings.azimuth,
            elevation = settings.elevation, ambient = settings.ambient,
            intensity = 1f - settings.ambient, depthStrength = settings.depthStrength,
            reverseDepth = settings.reverseDepth, flatMatteMix = 1f)
        val shadeOf = shadeField(image, smoothedDepth(image, inferredDepth, assumed, null), assumed) ?: return image
        val frontal = ((settings.ambient + (1f - settings.ambient) *
            sin(settings.elevation * PI / 180.0)) * 255).roundToInt()
        val output = IntArray(image.pixels.size) { i ->
            val p = image.pixels[i]
            if (p ushr 24 == 0) p else {
                val level = maxOf(p ushr 16 and 255, p ushr 8 and 255, p and 255)
                if (level == 0) p else {
                    val shade = (shadeOf[i] * 255f).roundToInt().coerceIn(0, 255).coerceAtLeast(1)
                    val correction = (frontal.toFloat() / shade).coerceIn(.5f, 2f)
                    val gain = minOf(1f + settings.amount * (correction - 1f), 255f / level)
                    fun channel(shift: Int) = ((p ushr shift and 255) * gain).roundToInt().coerceIn(0, 255)
                    (p and 0xFF000000.toInt()) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
                }
            }
        }
        return RgbaImage(image.width, image.height, output)
    }

    /**
     * Flat depth relighting (no extrusion or cast shadows). Convert normalized relative depth
     * to image-relative height; central or one-sided differences yield a normal without crossing
     * transparent background. Robust foreground contrast prevents distant background or a single
     * depth outlier from flattening the subject, with a floor to avoid amplifying tiny depth noise.
     * Matte mixing deliberately replaces baked RGB contrast; it is not recovered intrinsic albedo.
     * Depth is first denoised with [DepthSmoothing] ([LightingParams.smoothing]; 0 disables).
     * Alpha and dimensions are unchanged. The original image is never mutated.
     */
    fun relight(image: RgbaImage, depth: FloatArray, params: LightingParams, protect: BooleanArray? = null): RgbaImage {
        require(protect == null || protect.size == image.pixels.size) { "the protected area is not the picture's size" }
        require(depth.size == image.pixels.size) { "Depth doesn't match the image" }
        if (!params.enabled || params.depthStrength == 0f || depth.isEmpty()) return image
        return relightPrepared(image, smoothedDepth(image, depth, params, protect), params)
    }

    /** [depth] after the edge-preserving filter ([LightingParams.smoothing]); protected pixels keep the raw depth. */
    private fun smoothedDepth(image: RgbaImage, depth: FloatArray, params: LightingParams, protect: BooleanArray?): FloatArray {
        require(depth.all { it.isFinite() && it in 0f..1f }) { "Depth must be normalized and finite" }
        // Edge-preserving smoothing (masked guided filter) removes stair-steps and noise while
        // keeping real depth discontinuities; the radius scales with image size.
        val smoothed = if (params.smoothing > 0f) {
            val weight = FloatArray(depth.size) { if (image.pixels[it] ushr 24 != 0) 1f else 0f }
            DepthSmoothing.smooth(depth, weight, image.width, image.height,
                radius = (max(image.width, image.height) / 100f * params.filterStrength).roundToInt().coerceIn(1, 24),
                epsilon = DepthSmoothing.epsilon(params.filterStrength))
        } else depth
        // Protected detail keeps the raw depth: nothing smooths it over.
        return if (protect == null || smoothed === depth) smoothed else FloatArray(depth.size) { if (protect[it]) depth[it] else smoothed[it] }
    }

    /** The most a pixel's own light can be dimmed or lifted by depth; nothing clips at the top for an ordinary photo. */
    private const val MIN_GAIN = .6f
    private const val MAX_GAIN = 1.4f

    /** 1 + [swing] squashed into (MIN_GAIN, MAX_GAIN): near 1 it is the swing itself, and it never reaches the ends. */
    private fun squash(swing: Float): Float {
        val room = if (swing >= 0f) MAX_GAIN - 1f else 1f - MIN_GAIN
        return 1f + room * tanh(swing / room)
    }
    private const val MIN_REFERENCE_SHADE = .05f

    /** Squared distance (in beam radii) inside which the beam is at full strength. */
    private const val BEAM_CORE = .3f

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * The absolute illumination ([LightingParams.ambient] + intensity x diffuse) the light puts on each visible pixel
     * of a surface made from [depth], 0 on hidden pixels; null when nothing is visible. Both the relight and the
     * original-light estimate are built on it.
     */
    private fun shadeField(image: RgbaImage, depth: FloatArray, params: LightingParams): FloatArray? {
        val w = image.width
        val h = image.height
        val histogram = IntArray(256)
        var count = 0
        for (i in depth.indices) if (image.pixels[i] ushr 24 != 0) {
            histogram[(depth[i] * 255f).roundToInt()]++
            count++
        }
        if (count == 0) return null
        fun percentile(rank: Int): Int {
            var n = 0
            for (i in histogram.indices) {
                n += histogram[i]
                if (n > rank) return i
            }
            return 255
        }
        val lo = percentile((count - 1) / 50)
        val hi = percentile((count - 1) - (count - 1) / 50)
        val range = ((hi - lo) / 255f).coerceAtLeast(.15f)
        // At strength 3 a full normalized ramp rises 1.05 image widths, rather than the
        // old ~0.28. Divide by the actual sample distance even at silhouette boundaries.
        val scale = .35f * params.depthStrength * params.depthRange * max(w, h) / range *
            (if (params.reverseDepth) -1f else 1f)
        val az = params.azimuth * PI / 180.0
        val el = params.elevation * PI / 180.0
        val lightX = (cos(az) * cos(el)).toFloat()
        val lightY = (sin(az) * cos(el)).toFloat()
        val lightZ = sin(el).toFloat()
        fun visible(i: Int) = image.pixels[i] ushr 24 != 0
        fun gradient(i: Int, before: Int, after: Int): Float {
            val left = before >= 0 && visible(before)
            val right = after >= 0 && visible(after)
            return when {
                left && right -> (depth[after] - depth[before]) * .5f
                left -> depth[i] - depth[before]
                right -> depth[after] - depth[i]
                else -> 0f
            }
        }
        val shade = FloatArray(depth.size)
        // The beam's pool is centred on the subject and sized as a share of the picture, width and height apart.
        var minX = w; var maxX = -1; var minY = h; var maxY = -1
        if (params.beamed) for (y in 0 until h) for (x in 0 until w) if (visible(y * w + x)) {
            if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y
        }
        val poolX = (minX + maxX) / 2f
        val poolY = (minY + maxY) / 2f
        val reachX = (w * params.beamWidth / 2f).coerceAtLeast(1f)
        val reachY = (h * params.beamHeight / 2f).coerceAtLeast(1f)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (!visible(i)) continue
            val dx = gradient(i, if (x > 0) i - 1 else -1, if (x + 1 < w) i + 1 else -1) * scale
            val dy = gradient(i, if (y > 0) i - w else -1, if (y + 1 < h) i + w else -1) * scale
            val diffuse = (-dx * lightX - dy * lightY + lightZ) / sqrt(dx * dx + dy * dy + 1f)
            val pool = if (!params.beamed) 1f else {
                val nx = (x - poolX) / reachX; val ny = (y - poolY) / reachY
                1f - smoothstep(BEAM_CORE, 1f, nx * nx + ny * ny)
            }
            shade[i] = params.ambient + params.intensity * maxOf(0f, diffuse) * pool
        }
        return shade
    }

    private fun relightPrepared(image: RgbaImage, depth: FloatArray, params: LightingParams): RgbaImage {
        val shade = shadeField(image, depth, params) ?: return image
        fun visible(i: Int) = image.pixels[i] ushr 24 != 0
        val output = IntArray(depth.size)
        // Depth adds to the picture's own light; it never replaces it. The new light's shade is measured against the
        // subject's own average shade, so the picture keeps its overall brightness: the side the light reaches is
        // lifted and the side it leaves is dimmed by about as much. A flat subject, or depth range 0, changes
        // nothing. The swing is squashed smoothly into [MIN_GAIN, MAX_GAIN], so a steep or noisy slope can't clip to
        // white or black and no hard threshold is left for the separator to flip into speckle.
        var total = 0.0
        var count = 0
        for (i in depth.indices) if (visible(i)) { total += shade[i]; count++ }
        val mean = (total / count).toFloat().coerceAtLeast(MIN_REFERENCE_SHADE)
        for (i in depth.indices) {
            val original = image.pixels[i]
            if (!visible(i)) {
                output[i] = original
                continue
            }
            val gain = squash(shade[i] / mean - 1f)
            fun channel(shift: Int): Int {
                val rgb = (original ushr shift) and 255
                val material = rgb + (255 - rgb) * params.flatMatteMix
                return (material * gain).roundToInt().coerceIn(0, 255)
            }
            output[i] = (original and 0xFF000000.toInt()) or
                (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
        }
        return RgbaImage(image.width, image.height, output)
    }
}

/**
 * Deterministic, pure-Kotlin edge-preserving depth smoothing. A masked guided filter (He et al.)
 * self-guided by depth: flat noise and quantisation stairs are averaged away, linear ramps are
 * reproduced, and steps larger than about sqrt(epsilon) survive. Every window is a separable
 * running-sum box, so cost is O(pixels) per pass regardless of radius. Weights (0 outside the
 * subject) use normalised convolution, so background depth never leaks into the subject.
 */
object DepthSmoothing {
    /** Variance floor for a strength: edges steeper than ~0.07 normalised depth survive. */
    fun epsilon(strength: Float): Float { val e = .035f * strength.coerceAtLeast(.25f); return e * e }

    fun smooth(values: FloatArray, weight: FloatArray, w: Int, h: Int, radius: Int, epsilon: Float, passes: Int = 2): FloatArray {
        require(values.size == w * h && weight.size == values.size)
        if (radius <= 0 || values.isEmpty()) return values.copyOf()
        val n = values.size
        val total = box(weight, w, h, radius)
        var cur = values.copyOf()
        val tmp = FloatArray(n)
        repeat(passes) {
            for (i in 0 until n) tmp[i] = weight[i] * cur[i]
            val mean = box(tmp, w, h, radius)
            for (i in 0 until n) tmp[i] = weight[i] * cur[i] * cur[i]
            val meanSq = box(tmp, w, h, radius)
            val a = FloatArray(n); val b = FloatArray(n)
            for (i in 0 until n) if (weight[i] > 0f && total[i] > 0f) {
                val m = mean[i] / total[i]
                val v = (meanSq[i] / total[i] - m * m).coerceAtLeast(0f)
                a[i] = v / (v + epsilon); b[i] = m - a[i] * m
            }
            for (i in 0 until n) tmp[i] = weight[i] * a[i]
            val ma = box(tmp, w, h, radius)
            for (i in 0 until n) tmp[i] = weight[i] * b[i]
            val mb = box(tmp, w, h, radius)
            val next = cur.copyOf()
            for (i in 0 until n) if (weight[i] > 0f && total[i] > 0f)
                next[i] = ((ma[i] * cur[i] + mb[i]) / total[i]).coerceIn(0f, 1f)
            cur = next
        }
        return cur
    }

    const val MIN_DETAIL_GRID = 16

    /**
     * Smooth big features, sharpen small ones. [samples] is split into a coarse layer (a wide, masked,
     * edge-preserving filter, so broad forms come out smooth and real steps stay) and the fine detail that
     * remains; the detail is boosted by `1 + 2 * detail` and added back. [detail] 0 returns the input.
     * Cells outside [mask] are untouched and never feed the filter. Deterministic.
     */
    fun sharpenDetail(samples: FloatArray, mask: BooleanArray, w: Int, h: Int, detail: Float): FloatArray {
        require(samples.size == w * h && mask.size == samples.size)
        // Grids under 16 cells a side have no separate large and small scales to work with.
        if (detail <= 0f || min(w, h) < MIN_DETAIL_GRID || !mask.any { it }) return samples.copyOf()
        val radius = (min(w, h) / 12).coerceAtLeast(2)
        val coarse = smooth(samples, FloatArray(samples.size) { if (mask[it]) 1f else 0f }, w, h, radius, epsilon(1f))
        val gain = 1f + 2f * detail
        return FloatArray(samples.size) {
            if (mask[it]) (coarse[it] + (samples[it] - coarse[it]) * gain).coerceIn(0f, 1f) else samples[it]
        }
    }

    /** Chamfer distance, in cells, from each occupied cell to the nearest empty cell or image border. */
    fun rimDistance(mask: BooleanArray, w: Int, h: Int): FloatArray {
        val big = 1e6f
        val d = FloatArray(mask.size) { if (mask[it]) big else 0f }
        fun at(x: Int, y: Int) = if (x in 0 until w && y in 0 until h) d[y * w + x] else 0f
        for (y in 0 until h) for (x in 0 until w) if (mask[y * w + x]) {
            d[y * w + x] = minOf(at(x - 1, y) + 1f, at(x, y - 1) + 1f, at(x - 1, y - 1) + 1.4142f, at(x + 1, y - 1) + 1.4142f)
        }
        for (y in h - 1 downTo 0) for (x in w - 1 downTo 0) if (mask[y * w + x]) {
            d[y * w + x] = minOf(d[y * w + x], at(x + 1, y) + 1f, at(x, y + 1) + 1f, at(x + 1, y + 1) + 1.4142f, at(x - 1, y + 1) + 1.4142f)
        }
        return d
    }

    /**
     * Unit surface normals (xyz triples) of height field [height]; [zScale] converts height to
     * pixel units (1 = one pixel of rise per unit). Differences never cross unmasked cells.
     */
    fun heightNormals(height: FloatArray, mask: BooleanArray, w: Int, h: Int, zScale: Float = 1f): FloatArray {
        val out = FloatArray(height.size * 3)
        fun grad(i: Int, b: Int, a: Int): Float {
            val l = b >= 0 && mask[b]; val r = a >= 0 && mask[a]
            return when { l && r -> (height[a] - height[b]) * .5f; l -> height[i] - height[b]; r -> height[a] - height[i]; else -> 0f }
        }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (!mask[i]) { out[i * 3 + 2] = 1f; continue }
            val dx = grad(i, if (x > 0) i - 1 else -1, if (x + 1 < w) i + 1 else -1) * zScale
            val dy = grad(i, if (y > 0) i - w else -1, if (y + 1 < h) i + w else -1) * zScale
            val len = sqrt(dx * dx + dy * dy + 1f)
            out[i * 3] = -dx / len; out[i * 3 + 1] = -dy / len; out[i * 3 + 2] = 1f / len
        }
        return out
    }

    private fun box(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val tmp = FloatArray(src.size); val out = FloatArray(src.size)
        val prefix = DoubleArray(max(w, h) + 1)
        for (y in 0 until h) {
            for (x in 0 until w) prefix[x + 1] = prefix[x] + src[y * w + x]
            for (x in 0 until w) tmp[y * w + x] = (prefix[minOf(w, x + r + 1)] - prefix[max(0, x - r)]).toFloat()
        }
        for (x in 0 until w) {
            for (y in 0 until h) prefix[y + 1] = prefix[y] + tmp[y * w + x]
            for (y in 0 until h) out[y * w + x] = (prefix[minOf(h, y + r + 1)] - prefix[max(0, y - r)]).toFloat()
        }
        return out
    }
}
