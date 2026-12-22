package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.geometry.FrameInfo
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Everything that changes the pixels of the picture: the colour edits of [PixelPipeline] and the
 * Stage 4 effects, in this order per pixel:
 *
 * noise reduction -> colour edits (adjustments, grading, filter) -> texture / sharpness / clarity
 * -> dehaze -> creative effects (RGB split, edge blur, glow, duotone, fade) -> vignette -> grain.
 *
 * Effects that look at neighbouring pixels need rows above and below the ones being computed, so
 * the picture is processed in bands: [processBand] takes a band together with [halo] extra rows on
 * each side. Whatever the band size, the result for a pixel is the same as when the whole picture
 * is processed at once, which is what makes banded, multi-threaded rendering safe.
 *
 * An instance holds only read-only data, so several threads may use it at once, each with its own
 * [Scratch].
 *
 * @param width width of the bitmap that will be processed, in pixels
 * @param frame where that bitmap sits in the finished picture
 */
class ImagePipeline(
    val color: PixelPipeline,
    private val effects: Effects,
    private val frame: FrameInfo,
    private val width: Int,
) {
    private val noise = effects[EffectKind.NOISE_REDUCTION]
    private val sharpness = effects[EffectKind.SHARPNESS]
    private val texture = effects[EffectKind.TEXTURE]
    private val clarity = effects[EffectKind.CLARITY]
    private val dehaze = effects[EffectKind.DEHAZE]
    private val vignette = effects[EffectKind.VIGNETTE]
    private val grain = effects[EffectKind.GRAIN]
    private val glow = effects[EffectKind.GLOW]
    private val blur = effects[EffectKind.BLUR]
    private val rgbSplit = effects[EffectKind.RGB_SPLIT]
    private val fade = effects[EffectKind.FADE]
    private val duotone = effects[EffectKind.DUOTONE]

    // Radii grow with the size of the finished picture, so a preview and an export look alike.
    private val longSide = frame.longSide.toFloat()
    private val noiseRadius = if (noise > 0) (if (longSide >= LARGE_PICTURE) 3 else 2) else 0
    private val sharpRadius = if (sharpness > 0) (longSide * SHARP_RADIUS).roundToInt().coerceIn(1, 3) else 0
    private val textureRadius = if (texture != 0) (longSide * TEXTURE_RADIUS).roundToInt().coerceIn(2, 6) else 0

    // A blur is two box passes of the same radius, so it reaches twice as far as one pass.
    private val blurPass = if (blur > 0) (longSide * BLUR_PASS * blur / 100f).roundToInt().coerceIn(1, MAX_BLUR_PASS) else 0
    private val glowPass = if (glow > 0) (longSide * GLOW_PASS).roundToInt().coerceIn(1, MAX_GLOW_PASS) else 0

    // RGB split: the red and blue channels slide away from the centre of the frame, up to splitMax pixels.
    private val splitMax = if (rgbSplit > 0) (longSide * SPLIT_REACH * rgbSplit / 100f).coerceIn(1f, MAX_SPLIT) else 0f
    private val frameCx = frame.frameWidth / 2f
    private val frameCy = frame.frameHeight / 2f
    private val splitK = splitMax / max(1f, 0.5f * sqrt(frameCx * frameCx * 4f + frameCy * frameCy * 4f))

    // The shift is worked out in the finished picture; this turns it into a shift in this bitmap.
    private val det = frame.affine.scaleX * frame.affine.scaleY - frame.affine.skewX * frame.affine.skewY
    private val invA = if (det != 0f) frame.affine.scaleY / det else 1f
    private val invB = if (det != 0f) -frame.affine.skewX / det else 0f
    private val invC = if (det != 0f) -frame.affine.skewY / det else 0f
    private val invD = if (det != 0f) frame.affine.scaleX / det else 1f
    private val splitReach = if (splitMax > 0f) ceil(splitMax * (abs(invC) + abs(invD))).toInt() + 1 else 0

    /** Rows needed above and below a band so that the band can be computed on its own. */
    val halo: Int = noiseRadius + maxOf(sharpRadius, textureRadius, 2 * blurPass, 2 * glowPass, splitReach)

    /** Whether any effect (not just colour edits) is on. */
    val hasEffects: Boolean = !effects.isNone

    /** Whether the colour edits alone do all the work, so cheaper row-by-row rendering will do. */
    val colorOnly: Boolean get() = !hasEffects

    val isIdentity: Boolean = color.isIdentity && !hasEffects

    /** Clarity and dehaze compare each pixel with the picture as a whole; see [analyse]. */
    val needsAnalysis: Boolean = clarity != 0 || dehaze > 0

    private val noiseWeights: FloatArray = noiseWeightTable(noise)
    private val chromaWeights: FloatArray = chromaWeightTable(noise)
    private val sharpGain = sharpness / 100f * SHARP_GAIN
    private val textureGain = texture / 100f * TEXTURE_GAIN
    private val clarityGain = clarity / 100f * CLARITY_GAIN
    private val needsLuma = sharpRadius > 0 || textureRadius > 0 || clarity != 0
    private val vignetteAmount = vignette / 100f
    private val vignetteStart = 0.15f + 0.75f * effects[EffectKind.VIGNETTE_MIDPOINT] / 100f
    private val vignetteEnd = vignetteStart + 0.1f + 0.9f * effects[EffectKind.VIGNETTE_FEATHER] / 100f
    private val grainAmount = grain / 100f * GRAIN_GAIN
    private val grainCell = max(1f, longSide * (0.0005f + 0.0035f * effects[EffectKind.GRAIN_SIZE] / 100f))
    private val glowAmount = glow / 100f * GLOW_GAIN
    private val fadeLift = fade / 100f * FADE_LIFT
    private val duotoneAmount = duotone / 100f
    private val duoHue = effects[EffectKind.DUOTONE_HUE].toFloat()
    private val duoShadow = hslToRgb(duoHue, 0.6f, 0.12f)
    private val duoLight = hslToRgb(duoHue + DUOTONE_SPREAD, 0.5f, 0.86f)

    /** Whether a pixel needs to know where it sits in the finished picture. */
    private val needsPosition = vignette != 0 || grain > 0 || blurPass > 0 || splitMax > 0f

    /** Working memory of one thread; reused from band to band. */
    class Scratch {
        internal var denoised = IntArray(0)
        internal var luma = FloatArray(0)
        internal var blurSharp = FloatArray(0)
        internal var blurTexture = FloatArray(0)
        internal var tmp = FloatArray(0)
        internal var column = FloatArray(0)
        internal var blurred = IntArray(0)
        internal var glowed = IntArray(0)
        internal var channelA = IntArray(0)
        internal var channelB = IntArray(0)
        internal var channelSums = IntArray(0)
        internal var columnSums = IntArray(0)
    }

    /**
     * Builds the clarity and dehaze maps of the whole picture. [readRows] copies [count] full rows,
     * the first being row [y], of the not yet edited bitmap into an array.
     */
    fun analyse(readRows: (y: Int, count: Int, into: IntArray) -> Unit): Analysis? =
        if (needsAnalysis) {
            AnalysisBuilder.build(width, frame.region, clarity != 0, dehaze > 0, color, readRows)
        } else {
            null
        }

    /**
     * Computes rows [y0] until [y1] of the finished bitmap.
     *
     * @param input the original pixels of rows y0 - [rowsAbove] until y1 + [rowsBelow], row after
     *  row. It is used as working space and is changed. [rowsAbove] and [rowsBelow] must be
     *  [halo] unless the picture ends sooner.
     * @param output receives the (y1 - y0) finished rows
     */
    fun processBand(
        y0: Int,
        y1: Int,
        rowsAbove: Int,
        rowsBelow: Int,
        input: IntArray,
        output: IntArray,
        analysis: Analysis?,
        scratch: Scratch,
    ) {
        val rows = rowsAbove + (y1 - y0) + rowsBelow
        val count = rows * width
        var current = input
        if (noiseRadius > 0) {
            if (scratch.denoised.size < count) scratch.denoised = IntArray(count)
            reduceNoise(input, scratch.denoised, rows)
            current = scratch.denoised
        }
        color.process(current, 0, count)

        if (needsLuma) prepareDetail(current, rows, scratch)
        if (blurPass > 0) {
            if (scratch.blurred.size < count) scratch.blurred = IntArray(count)
            blurPixels(current, scratch.blurred, rows, blurPass, scratch)
        }
        if (glowPass > 0) {
            if (scratch.glowed.size < count) scratch.glowed = IntArray(count)
            blurPixels(current, scratch.glowed, rows, glowPass, scratch)
        }
        val air = analysis?.airlight ?: AnalysisBuilder.DEFAULT_AIRLIGHT
        val matrix = frame.affine

        for (row in 0 until (y1 - y0)) {
            val bufferRow = rowsAbove + row
            val y = y0 + row
            for (x in 0 until width) {
                val index = bufferRow * width + x
                val p = current[index]
                var r = ((p shr 16) and 0xFF) * INV_255
                var g = ((p shr 8) and 0xFF) * INV_255
                var b = (p and 0xFF) * INV_255

                if (needsLuma) {
                    val l = LUMA_R * r + LUMA_G * g + LUMA_B * b
                    var delta = 0f
                    if (sharpRadius > 0) {
                        delta += sharpGain * softThreshold(l - scratch.blurSharp[index])
                    }
                    if (textureRadius > 0) {
                        delta += textureGain * (l - scratch.blurTexture[index]).coerceIn(-TEXTURE_LIMIT, TEXTURE_LIMIT)
                    }
                    if (clarity != 0 && analysis != null) {
                        val local = (l - analysis.base(x, y)).coerceIn(-CLARITY_LIMIT, CLARITY_LIMIT)
                        delta += clarityGain * (0.25f + 0.75f * 4f * l * (1f - l)) * local
                    }
                    r += delta
                    g += delta
                    b += delta
                }

                if (dehaze > 0 && analysis != null) {
                    val transmission = (1f - dehaze / 100f * DEHAZE_STRENGTH * analysis.haze(x, y)).coerceIn(MIN_TRANSMISSION, 1f)
                    r = (r.coerceIn(0f, 1f) - air[0]) / transmission + air[0]
                    g = (g.coerceIn(0f, 1f) - air[1]) / transmission + air[1]
                    b = (b.coerceIn(0f, 1f) - air[2]) / transmission + air[2]
                } else if (dehaze < 0) {
                    val veil = -dehaze / 100f * HAZE_VEIL
                    r = r.coerceIn(0f, 1f) * (1f - veil) + air[0] * veil
                    g = g.coerceIn(0f, 1f) * (1f - veil) + air[1] * veil
                    b = b.coerceIn(0f, 1f) * (1f - veil) + air[2] * veil
                }

                var fx = 0f
                var fy = 0f
                if (needsPosition) {
                    val px = x + 0.5f
                    val py = y + 0.5f
                    fx = matrix.mapX(px, py)
                    fy = matrix.mapY(px, py)
                }

                if (splitMax > 0f) {
                    val shiftX = ((fx - frameCx) * splitK).coerceIn(-splitMax, splitMax)
                    val shiftY = ((fy - frameCy) * splitK).coerceIn(-splitMax, splitMax)
                    val ox = (invA * shiftX + invB * shiftY).roundToInt()
                    val oy = (invC * shiftX + invD * shiftY).roundToInt()
                    val red = current[(bufferRow + oy).coerceIn(0, rows - 1) * width + (x + ox).coerceIn(0, width - 1)]
                    val blue = current[(bufferRow - oy).coerceIn(0, rows - 1) * width + (x - ox).coerceIn(0, width - 1)]
                    // Only the shift is added, so sharpening and the like are kept.
                    r += (((red shr 16) and 0xFF) - ((p shr 16) and 0xFF)) * INV_255
                    b += ((blue and 0xFF) - (p and 0xFF)) * INV_255
                }

                if (blurPass > 0) {
                    val nx = (fx / frame.frameWidth - 0.5f) * 2f
                    val ny = (fy / frame.frameHeight - 0.5f) * 2f
                    val w = smoothstep(BLUR_START, BLUR_END, sqrt(nx * nx + ny * ny) * HALF_SQRT2)
                    if (w > 0f) {
                        val q = scratch.blurred[index]
                        r += (((q shr 16) and 0xFF) * INV_255 - r) * w
                        g += (((q shr 8) and 0xFF) * INV_255 - g) * w
                        b += ((q and 0xFF) * INV_255 - b) * w
                    }
                }

                if (glowPass > 0) {
                    val q = scratch.glowed[index]
                    val gr = ((q shr 16) and 0xFF) * INV_255
                    val gg = ((q shr 8) and 0xFF) * INV_255
                    val gb = (q and 0xFF) * INV_255
                    // Only the bright parts bloom, then the light is added on top (screen).
                    val bright = smoothstep(GLOW_START, 1f, LUMA_R * gr + LUMA_G * gg + LUMA_B * gb)
                    val k = glowAmount * bright
                    r = 1f - (1f - r.coerceIn(0f, 1f)) * (1f - gr * k)
                    g = 1f - (1f - g.coerceIn(0f, 1f)) * (1f - gg * k)
                    b = 1f - (1f - b.coerceIn(0f, 1f)) * (1f - gb * k)
                }

                if (duotone > 0) {
                    val l = (LUMA_R * r + LUMA_G * g + LUMA_B * b).coerceIn(0f, 1f)
                    r += (duoShadow[0] + (duoLight[0] - duoShadow[0]) * l - r) * duotoneAmount
                    g += (duoShadow[1] + (duoLight[1] - duoShadow[1]) * l - g) * duotoneAmount
                    b += (duoShadow[2] + (duoLight[2] - duoShadow[2]) * l - b) * duotoneAmount
                }

                if (fade > 0) {
                    r = r.coerceIn(0f, 1f) * (1f - fadeLift) + fadeLift
                    g = g.coerceIn(0f, 1f) * (1f - fadeLift) + fadeLift
                    b = b.coerceIn(0f, 1f) * (1f - fadeLift) + fadeLift
                }

                if (vignette != 0 || grain > 0) {
                    if (vignette != 0) {
                        val nx = (fx / frame.frameWidth - 0.5f) * 2f
                        val ny = (fy / frame.frameHeight - 0.5f) * 2f
                        val distance = sqrt(nx * nx + ny * ny) * HALF_SQRT2
                        val w = smoothstep(vignetteStart, vignetteEnd, distance)
                        if (vignetteAmount < 0f) {
                            val scale = 1f + vignetteAmount * w * VIGNETTE_STRENGTH
                            r *= scale
                            g *= scale
                            b *= scale
                        } else {
                            val lift = vignetteAmount * w * VIGNETTE_STRENGTH
                            r += (1f - r.coerceIn(0f, 1f)) * lift
                            g += (1f - g.coerceIn(0f, 1f)) * lift
                            b += (1f - b.coerceIn(0f, 1f)) * lift
                        }
                    }
                    if (grain > 0) {
                        val l = (LUMA_R * r + LUMA_G * g + LUMA_B * b).coerceIn(0f, 1f)
                        val weight = 0.35f + 0.65f * 4f * l * (1f - l)
                        val n = valueNoise(fx / grainCell, fy / grainCell) * grainAmount * weight
                        r += n
                        g += n
                        b += n
                    }
                }

                output[row * width + x] = (p and ALPHA_MASK) or (to8(r) shl 16) or (to8(g) shl 8) or to8(b)
            }
        }
    }

    /** Processes a whole picture held in memory; handy for thumbnails and tests. */
    fun processAll(pixels: IntArray, height: Int): IntArray {
        require(pixels.size == width * height) { "Expected ${width * height} pixels" }
        val analysis = analyse { y, rows, into -> System.arraycopy(pixels, y * width, into, 0, rows * width) }
        val output = IntArray(pixels.size)
        processBand(0, height, 0, 0, pixels.copyOf(), output, analysis, Scratch())
        return output
    }

    // ---- noise reduction ----------------------------------------------------------------------

    /**
     * Averages each pixel with the neighbours that look like it (a sigma filter): flat areas lose
     * their speckle, strong edges stay because pixels across an edge get almost no weight.
     * Brightness and colour are averaged separately. Coloured blotches are what stands out most in
     * a noisy photo and the eye sees little colour detail, so colour is smoothed much harder.
     */
    private fun reduceNoise(src: IntArray, dst: IntArray, rows: Int) {
        val r = noiseRadius
        for (y in 0 until rows) {
            for (x in 0 until width) {
                val centre = src[y * width + x]
                val cr = (centre shr 16) and 0xFF
                val cg = (centre shr 8) and 0xFF
                val cb = centre and 0xFF
                var lumaW = 0f
                var lumaSum = 0f
                var chromaW = 0f
                var redSum = 0f
                var blueSum = 0f
                for (dy in -r..r) {
                    val row = (y + dy).coerceIn(0, rows - 1) * width
                    for (dx in -r..r) {
                        val q = src[row + (x + dx).coerceIn(0, width - 1)]
                        val qr = (q shr 16) and 0xFF
                        val qg = (q shr 8) and 0xFF
                        val qb = q and 0xFF
                        val d = (abs(qr - cr) + abs(qg - cg) + abs(qb - cb)) / 3
                        val luma = LUMA_R * qr + LUMA_G * qg + LUMA_B * qb
                        val w = noiseWeights[d]
                        lumaW += w
                        lumaSum += w * luma
                        val c = chromaWeights[d]
                        chromaW += c
                        redSum += c * (qr - luma)
                        blueSum += c * (qb - luma)
                    }
                }
                val luma = lumaSum / lumaW
                val red = luma + redSum / chromaW
                val blue = luma + blueSum / chromaW
                val green = (luma - LUMA_R * red - LUMA_B * blue) / LUMA_G
                dst[y * width + x] = (centre and ALPHA_MASK) or
                    ((red + 0.5f).toInt().coerceIn(0, 255) shl 16) or
                    ((green + 0.5f).toInt().coerceIn(0, 255) shl 8) or
                    (blue + 0.5f).toInt().coerceIn(0, 255)
            }
        }
    }

    private fun noiseWeightTable(amount: Int): FloatArray = gaussian(3f + 0.37f * amount)

    private fun chromaWeightTable(amount: Int): FloatArray = gaussian(8f + 0.9f * amount)

    private fun gaussian(sigma: Float) = FloatArray(256) { exp(-(it * it) / (2f * sigma * sigma)) }

    // ---- blur (edge blur and glow) --------------------------------------------------------------

    /**
     * Blurs [rows] rows of [src] into [dst]: per colour channel, two box passes of radius [pass].
     * Whole numbers are added up and divided once per pass, so a pixel gets the same value in
     * every band that holds its neighbours, whatever the order the rows were visited in.
     */
    private fun blurPixels(src: IntArray, dst: IntArray, rows: Int, pass: Int, scratch: Scratch) {
        val count = rows * width
        if (scratch.channelA.size < count) {
            scratch.channelA = IntArray(count)
            scratch.channelB = IntArray(count)
            scratch.channelSums = IntArray(count)
        }
        if (scratch.columnSums.size < width) scratch.columnSums = IntArray(width)
        val a = scratch.channelA
        val b = scratch.channelB
        for (shift in intArrayOf(16, 8, 0)) {
            for (i in 0 until count) a[i] = (src[i] ushr shift) and 0xFF
            boxMean(a, b, scratch, rows, pass)
            boxMean(b, a, scratch, rows, pass)
            if (shift == 16) {
                for (i in 0 until count) dst[i] = ALPHA_MASK or (a[i] shl 16)
            } else {
                for (i in 0 until count) dst[i] = dst[i] or (a[i] shl shift)
            }
        }
    }

    /** Mean of the (2r+1) x (2r+1) square around each value of [src], edges repeated; written to [dst]. */
    private fun boxMean(src: IntArray, dst: IntArray, scratch: Scratch, rows: Int, r: Int) {
        val sums = scratch.channelSums
        val column = scratch.columnSums
        val area = (2 * r + 1) * (2 * r + 1)
        val half = area / 2
        for (y in 0 until rows) {
            val o = y * width
            var sum = 0
            for (k in -r..r) sum += src[o + k.coerceIn(0, width - 1)]
            for (x in 0 until width) {
                sums[o + x] = sum
                sum += src[o + min(x + r + 1, width - 1)] - src[o + max(x - r, 0)]
            }
        }
        java.util.Arrays.fill(column, 0, width, 0)
        for (k in -r..r) {
            val o = k.coerceIn(0, rows - 1) * width
            for (x in 0 until width) column[x] += sums[o + x]
        }
        for (y in 0 until rows) {
            val o = y * width
            val enter = min(y + r + 1, rows - 1) * width
            val leave = max(y - r, 0) * width
            for (x in 0 until width) {
                dst[o + x] = (column[x] + half) / area
                column[x] += sums[enter + x] - sums[leave + x]
            }
        }
    }

    // ---- detail ---------------------------------------------------------------------------------

    private fun prepareDetail(pixels: IntArray, rows: Int, scratch: Scratch) {
        val count = rows * width
        if (scratch.luma.size < count) {
            scratch.luma = FloatArray(count)
            scratch.blurSharp = FloatArray(count)
            scratch.blurTexture = FloatArray(count)
            scratch.tmp = FloatArray(count)
        }
        if (scratch.column.size < width) scratch.column = FloatArray(width)
        for (i in 0 until count) {
            val p = pixels[i]
            scratch.luma[i] = LUMA_R * ((p shr 16) and 0xFF) * INV_255 +
                LUMA_G * ((p shr 8) and 0xFF) * INV_255 +
                LUMA_B * (p and 0xFF) * INV_255
        }
        if (sharpRadius > 0) boxBlur(scratch.luma, scratch.tmp, scratch.blurSharp, rows, sharpRadius)
        if (textureRadius > 0) boxBlur(scratch.luma, scratch.tmp, scratch.blurTexture, rows, textureRadius)
    }

    /**
     * Box blur of radius [r]. Each row is blurred on its own (running sum, same arithmetic whichever
     * band it is in); vertical sums are added up directly, so a row gives the same value in every
     * band that contains its neighbours.
     */
    private fun boxBlur(src: FloatArray, tmp: FloatArray, dst: FloatArray, rows: Int, r: Int) {
        val size = (2 * r + 1).toFloat()
        for (y in 0 until rows) {
            val o = y * width
            var sum = 0f
            for (k in -r..r) sum += src[o + k.coerceIn(0, width - 1)]
            for (x in 0 until width) {
                tmp[o + x] = sum / size
                sum += src[o + min(x + r + 1, width - 1)] - src[o + max(x - r, 0)]
            }
        }
        for (y in 0 until rows) {
            for (x in 0 until width) {
                var sum = 0f
                for (k in -r..r) sum += tmp[(y + k).coerceIn(0, rows - 1) * width + x]
                dst[y * width + x] = sum / size
            }
        }
    }

    /** Ignores tiny differences, so sharpening does not turn noise into texture. */
    private fun softThreshold(detail: Float): Float {
        val magnitude = abs(detail)
        if (magnitude <= SHARP_THRESHOLD) return 0f
        return if (detail > 0f) detail - SHARP_THRESHOLD else detail + SHARP_THRESHOLD
    }

    // ---- positions --------------------------------------------------------------------------------

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Smooth random value in -1..1 that is the same every time for the same position. */
    private fun valueNoise(x: Float, y: Float): Float {
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        val tx = x - ix
        val ty = y - iy
        val sx = tx * tx * (3f - 2f * tx)
        val sy = ty * ty * (3f - 2f * ty)
        val a = lattice(ix, iy)
        val b = lattice(ix + 1, iy)
        val c = lattice(ix, iy + 1)
        val d = lattice(ix + 1, iy + 1)
        val top = a + (b - a) * sx
        val bottom = c + (d - c) * sx
        return (top + (bottom - top) * sy) * NOISE_NORMALISE
    }

    private fun lattice(ix: Int, iy: Int): Float {
        var h = ix * 374761393 + iy * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFF) / 32767.5f - 1f
    }

    private fun to8(value: Float): Int = (value * 255f + 0.5f).toInt().coerceIn(0, 255)

    private companion object {
        const val ALPHA_MASK = 0xFF shl 24
        const val INV_255 = 1f / 255f
        const val LUMA_R = 0.2126f
        const val LUMA_G = 0.7152f
        const val LUMA_B = 0.0722f
        const val HALF_SQRT2 = 0.70710678f

        const val LARGE_PICTURE = 2400f
        const val SHARP_RADIUS = 0.0006f
        const val TEXTURE_RADIUS = 0.0018f
        const val SHARP_GAIN = 1.5f
        const val SHARP_THRESHOLD = 0.008f
        const val TEXTURE_GAIN = 1.2f
        const val TEXTURE_LIMIT = 0.15f
        const val CLARITY_GAIN = 0.8f
        const val CLARITY_LIMIT = 0.35f
        const val DEHAZE_STRENGTH = 0.85f
        const val MIN_TRANSMISSION = 0.25f
        const val HAZE_VEIL = 0.5f
        const val VIGNETTE_STRENGTH = 0.9f
        const val GRAIN_GAIN = 0.10f

        /** Smooth noise has a smaller spread than raw random values; this brings it back up. */
        const val NOISE_NORMALISE = 1.5f

        // Creative effects. Radii are fractions of the long side, so a preview and an export look alike.
        const val BLUR_PASS = 0.005f
        const val MAX_BLUR_PASS = 20
        const val BLUR_START = 0.3f
        const val BLUR_END = 1.0f
        const val GLOW_PASS = 0.004f
        const val MAX_GLOW_PASS = 16
        const val GLOW_START = 0.45f
        const val GLOW_GAIN = 0.9f
        const val SPLIT_REACH = 0.006f
        const val MAX_SPLIT = 40f
        const val FADE_LIFT = 0.22f
        const val DUOTONE_SPREAD = 40f
    }
}

/** Red, green and blue (0..1) of a colour given as hue in degrees, saturation and lightness. */
internal fun hslToRgb(hue: Float, saturation: Float, lightness: Float): FloatArray {
    val h = ((hue % 360f) + 360f) % 360f / 60f
    val c = (1f - abs(2f * lightness - 1f)) * saturation
    val x = c * (1f - abs(h % 2f - 1f))
    val m = lightness - c / 2f
    val (r, g, b) = when (h.toInt()) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return floatArrayOf(r + m, g + m, b + m)
}
