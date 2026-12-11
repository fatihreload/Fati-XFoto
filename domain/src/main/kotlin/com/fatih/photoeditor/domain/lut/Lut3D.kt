package com.fatih.photoeditor.domain.lut

/**
 * A 3D colour look-up table: [size]^3 output colours (r, g, b as floats) laid out with red
 * changing fastest, which is the order of `.cube` files. Inputs are mapped through
 * [domainMin]..[domainMax] and interpolated trilinearly.
 */
class Lut3D(
    val size: Int,
    val data: FloatArray,
    val domainMin: FloatArray = floatArrayOf(0f, 0f, 0f),
    val domainMax: FloatArray = floatArrayOf(1f, 1f, 1f),
) {
    init {
        require(size in MIN_SIZE..MAX_SIZE) { "LUT size $size is not supported" }
        require(data.size == size * size * size * 3) { "LUT data has the wrong length" }
        require(domainMin.size == 3 && domainMax.size == 3) { "Domain needs 3 values" }
        for (c in 0..2) require(domainMax[c] > domainMin[c]) { "Domain is empty" }
    }

    private val scaleR = (size - 1) / (domainMax[0] - domainMin[0])
    private val scaleG = (size - 1) / (domainMax[1] - domainMin[1])
    private val scaleB = (size - 1) / (domainMax[2] - domainMin[2])

    /**
     * Writes the colour for input ([r], [g], [b]) into [out] (3 floats, not clamped).
     * Allocates nothing and keeps no state, so many threads may call it at once.
     */
    fun sample(r: Float, g: Float, b: Float, out: FloatArray) {
        val last = size - 1
        val x = ((r - domainMin[0]) * scaleR).coerceIn(0f, last.toFloat())
        val y = ((g - domainMin[1]) * scaleG).coerceIn(0f, last.toFloat())
        val z = ((b - domainMin[2]) * scaleB).coerceIn(0f, last.toFloat())
        val x0 = minOf(x.toInt(), last - 1)
        val y0 = minOf(y.toInt(), last - 1)
        val z0 = minOf(z.toInt(), last - 1)
        val fx = x - x0
        val fy = y - y0
        val fz = z - z0
        val rowStep = size * 3
        val planeStep = size * size * 3
        val base = z0 * planeStep + y0 * rowStep + x0 * 3
        for (c in 0..2) {
            val c000 = data[base + c]
            val c100 = data[base + 3 + c]
            val c010 = data[base + rowStep + c]
            val c110 = data[base + rowStep + 3 + c]
            val c001 = data[base + planeStep + c]
            val c101 = data[base + planeStep + 3 + c]
            val c011 = data[base + planeStep + rowStep + c]
            val c111 = data[base + planeStep + rowStep + 3 + c]
            val c00 = c000 + (c100 - c000) * fx
            val c10 = c010 + (c110 - c010) * fx
            val c01 = c001 + (c101 - c001) * fx
            val c11 = c011 + (c111 - c011) * fx
            val c0 = c00 + (c10 - c00) * fy
            val c1 = c01 + (c11 - c01) * fy
            out[c] = c0 + (c1 - c0) * fz
        }
    }

    companion object {
        const val MIN_SIZE = 2
        const val MAX_SIZE = 65

        /** Builds a table by evaluating [look] at every grid point (inputs 0..1). */
        fun build(size: Int, look: (r: Float, g: Float, b: Float, out: FloatArray) -> Unit): Lut3D {
            val data = FloatArray(size * size * size * 3)
            val out = FloatArray(3)
            val step = 1f / (size - 1)
            var i = 0
            for (bi in 0 until size) for (gi in 0 until size) for (ri in 0 until size) {
                look(ri * step, gi * step, bi * step, out)
                data[i++] = out[0]
                data[i++] = out[1]
                data[i++] = out[2]
            }
            return Lut3D(size, data)
        }

        fun identity(size: Int): Lut3D = build(size) { r, g, b, out ->
            out[0] = r
            out[1] = g
            out[2] = b
        }
    }
}
