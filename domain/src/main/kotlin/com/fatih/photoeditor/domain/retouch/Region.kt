package com.fatih.photoeditor.domain.retouch

/**
 * The working copy one tool sees: a rectangle of the photo, with a margin around the part that can
 * change so filters have neighbours to look at. Tools read [pixels], which is never changed by them,
 * and write their result into [out]; only pixels with [cover] above zero may differ from the input.
 *
 * @property cover how much of the tool applies at each pixel, 0..1 (the brush shape); 0 in the margin
 * @property scale the long side of the whole photo in pixels; sizes that depend on the picture size
 *   are fractions of it, which is what makes the preview and the export agree
 * @property strength the strength chosen by the person, 0..1
 * @property source for tools that copy: the pixels the copy comes from, lined up with [pixels]
 * @property centers for tools that move pixels: the stroke points as x,y pairs in buffer pixels
 * @property brushRadius the brush radius in pixels, for the same tools
 */
internal class Region(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
    val cover: FloatArray,
    val scale: Float,
    val strength: Float,
    val source: IntArray? = null,
    val centers: FloatArray? = null,
    val brushRadius: Float = 0f,
) {
    val out: IntArray = pixels.copyOf()

    /** Makes the result so far the input of the next step of a tool that has several. */
    fun commit() {
        System.arraycopy(out, 0, pixels, 0, pixels.size)
    }
}
