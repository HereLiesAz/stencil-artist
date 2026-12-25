package com.hereliesaz.stencilartist.app

import java.io.File
import java.io.RandomAccessFile

/**
 * javax.imageio ignores a photograph's EXIF orientation, so a phone picture would open on its side.
 * This reads the tag from a JPEG (without a library) and turns the pixels upright, as Android's ImageDecoder does.
 */
internal object ExifOrientation {
    /** The orientation tag (1 = as stored, 2 to 8 = turned and/or mirrored), or 1 if there is none or the file cannot be read. */
    fun read(file: File): Int = try {
        RandomAccessFile(file, "r").use { read(it) }
    } catch (_: Exception) {
        1
    }

    private fun read(input: RandomAccessFile): Int {
        if (input.readUnsignedShort() != 0xFFD8) return 1
        while (true) {
            var marker = input.readUnsignedShort()
            // Fill bytes before a marker.
            while (marker == 0xFFFF) marker = 0xFF00 or input.readUnsignedByte()
            if (marker == 0xFFDA || marker == 0xFFD9 || marker and 0xFF00 != 0xFF00) return 1
            val length = input.readUnsignedShort() - 2
            if (length < 0) return 1
            if (marker != 0xFFE1) {
                input.seek(input.filePointer + length)
                continue
            }
            val segment = ByteArray(length)
            input.readFully(segment)
            // APP1 also carries XMP, often ahead of the Exif block: keep looking past it.
            if (isExif(segment)) return fromExifSegment(segment)
        }
    }

    private fun isExif(segment: ByteArray): Boolean =
        segment.size >= 6 && String(segment, 0, 6, Charsets.ISO_8859_1) == "Exif\u0000\u0000"

    /** [segment] is an APP1 payload: "Exif\0\0" and a TIFF structure. */
    internal fun fromExifSegment(segment: ByteArray): Int {
        if (segment.size < 14 || !isExif(segment)) return 1
        val little = when (String(segment, 6, 2, Charsets.ISO_8859_1)) {
            "II" -> true
            "MM" -> false
            else -> return 1
        }
        fun u16(at: Int): Int {
            if (at < 0 || at + 2 > segment.size) throw IndexOutOfBoundsException()
            val a = segment[at].toInt() and 255
            val b = segment[at + 1].toInt() and 255
            return if (little) a or (b shl 8) else (a shl 8) or b
        }
        fun u32(at: Int): Int = if (little) u16(at) or (u16(at + 2) shl 16) else (u16(at) shl 16) or u16(at + 2)
        return try {
            val base = 6
            val ifd = base + u32(base + 4)
            val count = u16(ifd)
            for (i in 0 until count) {
                val entry = ifd + 2 + i * 12
                if (u16(entry) == 0x0112) return u16(entry + 8).takeIf { it in 1..8 } ?: 1
            }
            1
        } catch (_: IndexOutOfBoundsException) {
            1
        }
    }

    /** [pixels] ([width] by [height], row-major) turned upright for EXIF [orientation]; may swap the sides. */
    fun apply(pixels: IntArray, width: Int, height: Int, orientation: Int): com.hereliesaz.stencilartist.core.RgbaImage {
        if (orientation !in 2..8) return com.hereliesaz.stencilartist.core.RgbaImage(width, height, pixels)
        val swap = orientation >= 5
        val outWidth = if (swap) height else width
        val outHeight = if (swap) width else height
        val out = IntArray(pixels.size)
        for (dy in 0 until outHeight) for (dx in 0 until outWidth) {
            val sx: Int
            val sy: Int
            when (orientation) {
                2 -> { sx = width - 1 - dx; sy = dy }
                3 -> { sx = width - 1 - dx; sy = height - 1 - dy }
                4 -> { sx = dx; sy = height - 1 - dy }
                5 -> { sx = dy; sy = dx }
                6 -> { sx = dy; sy = height - 1 - dx }
                7 -> { sx = width - 1 - dy; sy = height - 1 - dx }
                else -> { sx = width - 1 - dy; sy = dx }
            }
            out[dy * outWidth + dx] = pixels[sy * width + sx]
        }
        return com.hereliesaz.stencilartist.core.RgbaImage(outWidth, outHeight, out)
    }
}
