package com.hereliesaz.stencilartist.core

/** A rectangle of picture pixels: columns [x0] until [x1], rows [y0] until [y1]. Never empty. */
data class CropRect(val x0: Int, val y0: Int, val x1: Int, val y1: Int) {
    init { require(x0 >= 0 && y0 >= 0 && x1 > x0 && y1 > y0) { "empty or inverted crop ($x0, $y0)-($x1, $y1)" } }

    val width: Int get() = x1 - x0
    val height: Int get() = y1 - y0

    fun contains(x: Int, y: Int): Boolean = x in x0 until x1 && y in y0 until y1

    /** Whether this rectangle is the whole of a [width] x [height] picture. */
    fun isWhole(width: Int, height: Int): Boolean = x0 == 0 && y0 == 0 && x1 == width && y1 == height

    /** What remains of this rectangle on a [width] x [height] picture, or null if none of it lies there. */
    fun within(width: Int, height: Int): CropRect? {
        val left = x0.coerceAtLeast(0); val top = y0.coerceAtLeast(0)
        val right = x1.coerceAtMost(width); val bottom = y1.coerceAtMost(height)
        return if (right > left && bottom > top) CropRect(left, top, right, bottom) else null
    }

    companion object {
        /**
         * The box dragged from picture point ([ax], [ay]) to ([bx], [by]), in either direction, widened to whole pixels
         * and held on a [width] x [height] picture. Null when nothing (a tap, or a drag outside the picture) is left.
         */
        fun spanning(ax: Float, ay: Float, bx: Float, by: Float, width: Int, height: Int): CropRect? {
            if (width <= 0 || height <= 0) return null
            val left = minOf(ax, bx).coerceIn(0f, width.toFloat()); val right = maxOf(ax, bx).coerceIn(0f, width.toFloat())
            val top = minOf(ay, by).coerceIn(0f, height.toFloat()); val bottom = maxOf(ay, by).coerceIn(0f, height.toFloat())
            val x0 = kotlin.math.floor(left).toInt(); val x1 = kotlin.math.ceil(right).toInt().coerceAtMost(width)
            val y0 = kotlin.math.floor(top).toInt(); val y1 = kotlin.math.ceil(bottom).toInt().coerceAtMost(height)
            return if (x1 > x0 && y1 > y0) CropRect(x0, y0, x1, y1) else null
        }
    }
}

/**
 * The stencil's frame: the part of the picture that is cut and printed. Empty space is never part of it, so a
 * subject in the middle of a big picture is planned, tiled and priced as the subject alone.
 */
object Framing {
    /** Pixels kept around what is drawn, so closing and smoothing never meet the edge of the frame. */
    const val MARGIN = Subject.GAP_CLOSING

    /** [image] with everything outside [crop] made transparent (the picture keeps its size, so coordinates stay valid). */
    fun keepInside(image: RgbaImage, crop: CropRect): RgbaImage {
        val out = image.pixels.copyOf()
        for (y in 0 until image.height) for (x in 0 until image.width) if (!crop.contains(x, y)) out[y * image.width + x] = 0
        return RgbaImage(image.width, image.height, out)
    }

    /** Which pixels lie outside [crop] (everything, for null: nothing). */
    fun outside(width: Int, height: Int, crop: CropRect?): BooleanArray? =
        crop?.let { c -> BooleanArray(width * height) { !c.contains(it % width, it / width) } }

    /**
     * The frame of [image]: the box around every pixel that is drawn (not transparent, not [excluded]) and lies inside
     * [crop], with [margin] pixels around it, kept inside both. Null when nothing is drawn.
     */
    fun frame(image: RgbaImage, crop: CropRect? = null, excluded: BooleanArray? = null, margin: Int = MARGIN): CropRect? {
        require(excluded == null || excluded.size == image.pixels.size) { "the exclusions are not the picture's size" }
        if (image.width == 0 || image.height == 0) return null
        val limit = if (crop == null) CropRect(0, 0, image.width, image.height) else crop.within(image.width, image.height) ?: return null
        var x0 = Int.MAX_VALUE; var y0 = Int.MAX_VALUE; var x1 = -1; var y1 = -1
        for (y in limit.y0 until limit.y1) for (x in limit.x0 until limit.x1) {
            val i = y * image.width + x
            if (image.pixels[i] ushr 24 == 0 || excluded?.get(i) == true) continue
            x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y)
        }
        if (x1 < 0) return null
        return CropRect(maxOf(limit.x0, x0 - margin), maxOf(limit.y0, y0 - margin), minOf(limit.x1, x1 + 1 + margin), minOf(limit.y1, y1 + 1 + margin))
    }

    /** The part of [image] inside [frame]. */
    fun crop(image: RgbaImage, frame: CropRect): RgbaImage {
        require(frame.x1 <= image.width && frame.y1 <= image.height) { "the frame is larger than the picture" }
        val out = IntArray(frame.width * frame.height)
        for (y in 0 until frame.height) image.pixels.copyInto(out, y * frame.width, (frame.y0 + y) * image.width + frame.x0, (frame.y0 + y) * image.width + frame.x0 + frame.width)
        return RgbaImage(frame.width, frame.height, out)
    }

    /**
     * Display-only inverse of [crop]: place framed pixels at their original source coordinates,
     * leaving everything outside the frame transparent. Export dimensions remain the frame.
     * A null frame means the image already has the source dimensions.
     */
    fun inSource(image: RgbaImage, frame: CropRect?, width: Int, height: Int): RgbaImage {
        if (frame == null) {
            require(image.width == width && image.height == height) { "unframed image must match source dimensions" }
            return image
        }
        require(frame.x1 <= width && frame.y1 <= height && image.width == frame.width && image.height == frame.height) {
            "image does not match its source frame"
        }
        val pixels = IntArray(width * height)
        for (y in 0 until image.height) {
            image.pixels.copyInto(pixels, (frame.y0 + y) * width + frame.x0, y * image.width, (y + 1) * image.width)
        }
        return RgbaImage(width, height, pixels)
    }

    /** The part of [mask] (a picture [width] wide) inside [frame]. */
    fun crop(mask: BooleanArray, width: Int, frame: CropRect): BooleanArray =
        BooleanArray(frame.width * frame.height) { mask[(frame.y0 + it / frame.width) * width + frame.x0 + it % frame.width] }
}
