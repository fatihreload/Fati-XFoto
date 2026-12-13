package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import com.fatih.photoeditor.domain.retouch.PixelSurface

/**
 * Lets the retouching read and write a bitmap one rectangle at a time. The bitmap must be mutable
 * to be written to. Pixels are un-premultiplied ARGB, as [Bitmap.getPixels] gives them, so on
 * pictures with transparency the brushed pixels are rounded once.
 */
class BitmapSurface(val bitmap: Bitmap) : PixelSurface {

    override val width: Int get() = bitmap.width
    override val height: Int get() = bitmap.height

    override fun read(left: Int, top: Int, width: Int, height: Int, into: IntArray) {
        bitmap.getPixels(into, 0, width, left, top, width, height)
    }

    override fun write(left: Int, top: Int, width: Int, height: Int, from: IntArray) {
        bitmap.setPixels(from, 0, width, left, top, width, height)
    }
}
