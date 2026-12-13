package com.fatih.photoeditor.domain.retouch

/**
 * Something the retouching can read pixels from and write pixels to. On the phone it is a bitmap;
 * in the tests it is a plain array. Only rectangles are copied, so a photo of any size can be
 * retouched without a second full-size copy.
 *
 * Pixels are ARGB ints, like android.graphics.Color. Rectangles are always inside the surface.
 */
interface PixelSurface {
    val width: Int
    val height: Int

    /** Copies the rectangle into [into], row after row without gaps. */
    fun read(left: Int, top: Int, width: Int, height: Int, into: IntArray)

    /** Replaces the rectangle with [from], laid out the same way. */
    fun write(left: Int, top: Int, width: Int, height: Int, from: IntArray)
}

/** A surface backed by an int array; used by the tests and by anything that already has pixels in memory. */
class ArraySurface(
    override val width: Int,
    override val height: Int,
    val pixels: IntArray = IntArray(width * height),
) : PixelSurface {

    init {
        require(width > 0 && height > 0) { "Surface must not be empty" }
        require(pixels.size == width * height) { "Pixel count does not match the size" }
    }

    override fun read(left: Int, top: Int, width: Int, height: Int, into: IntArray) {
        checkRect(left, top, width, height, into.size)
        for (row in 0 until height) {
            System.arraycopy(pixels, (top + row) * this.width + left, into, row * width, width)
        }
    }

    override fun write(left: Int, top: Int, width: Int, height: Int, from: IntArray) {
        checkRect(left, top, width, height, from.size)
        for (row in 0 until height) {
            System.arraycopy(from, row * width, pixels, (top + row) * this.width + left, width)
        }
    }

    private fun checkRect(left: Int, top: Int, w: Int, h: Int, size: Int) {
        require(left >= 0 && top >= 0 && w >= 0 && h >= 0 && left + w <= width && top + h <= height) {
            "Rectangle $left,$top ${w}x$h is outside the ${width}x$height surface"
        }
        require(size >= w * h) { "Buffer too small" }
    }

    fun copy(): ArraySurface = ArraySurface(width, height, pixels.copyOf())
}
