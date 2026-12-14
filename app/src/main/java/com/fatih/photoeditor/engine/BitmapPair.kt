package com.fatih.photoeditor.engine

import android.graphics.Bitmap

/**
 * Two bitmaps of one size that take turns being drawn into. The caller reports which bitmap the screen
 * shows through [markShown]; [next] then gives the other one, so the picture on the screen is never
 * written to while it is being drawn.
 */
internal class BitmapPair {
    private val pair = arrayOfNulls<Bitmap>(2)
    private var shown: Bitmap? = null

    @Synchronized
    fun markShown(bitmap: Bitmap) {
        if (pair[0] === bitmap || pair[1] === bitmap) shown = bitmap
    }

    /** The bitmap that is not on the screen, made (again) when it does not exist or has another size. */
    @Synchronized
    fun next(width: Int, height: Int): Bitmap {
        val index = if (pair[0] != null && pair[0] === shown) 1 else 0
        val existing = pair[index]
        if (existing != null && existing.width == width && existing.height == height) return existing
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { pair[index] = it }
    }

    /** Lets go of both bitmaps (not the one on the screen, which the screen may still draw). */
    @Synchronized
    fun release() {
        pair[0] = null
        pair[1] = null
        shown = null
    }
}
