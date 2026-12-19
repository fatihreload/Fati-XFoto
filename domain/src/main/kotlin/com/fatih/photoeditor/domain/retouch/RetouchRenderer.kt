package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.geometry.PixelRect
import com.fatih.photoeditor.domain.model.Retouch
import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchTool
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Applies the retouching steps of a photo to its pixels. The same code runs on the small preview and
 * on the full-size photo at export; positions and sizes are fractions of the photo, so both give the
 * same picture. Only the part under each brush is read and written, in pieces of limited size.
 */
object RetouchRenderer {

    /** About how many pixels a piece may hold; tools use some 50 bytes per pixel. */
    const val DEFAULT_PIECE_PIXELS: Int = 1_200_000

    /**
     * Applies every step of [retouch] in order, in place. [checkCancelled] is called between pieces
     * and may throw to stop the work.
     */
    fun apply(
        surface: PixelSurface,
        retouch: Retouch,
        checkCancelled: () -> Unit = {},
        piecePixels: Int = DEFAULT_PIECE_PIXELS,
    ) {
        for (op in retouch.ops) applyOp(surface, op, checkCancelled, piecePixels)
    }

    fun applyOp(
        surface: PixelSurface,
        op: RetouchOp,
        checkCancelled: () -> Unit = {},
        piecePixels: Int = DEFAULT_PIECE_PIXELS,
    ) {
        val w = surface.width
        val h = surface.height
        val scale = max(w, h).toFloat()
        val strength = op.strength / 100f
        if (op.tool == RetouchTool.FACE) {
            for (face in op.faces) {
                checkCancelled()
                val mask = EllipseMask(face.cx * w, face.cy * h, face.rx * w, face.ry * h, w, h)
                runMask(surface, op, mask, scale, strength, 2f * face.rx * w, banded = true, piecePixels, checkCancelled)
            }
            return
        }
        val radiusPx = op.radius * scale
        for (piece in StrokeChunker.chunks(op.points, w, h, op.radius)) {
            checkCancelled()
            val xs = FloatArray(piece.size) { piece[it].x * w }
            val ys = FloatArray(piece.size) { piece[it].y * h }
            val mask = StrokeMask(xs, ys, radiusPx, w, h)
            runMask(
                surface, op, mask, scale, strength, 0f, banded = false, piecePixels, checkCancelled,
                centersX = xs, centersY = ys, brushRadius = radiusPx,
            )
        }
    }

    private fun haloFor(
        tool: RetouchTool,
        scale: Float,
        strength: Float,
        core: PixelRect,
        faceSize: Float,
        brushRadius: Float,
    ): Int = when (tool) {
        RetouchTool.SMOOTH -> SkinTools.smoothHalo(scale, strength)
        RetouchTool.WRINKLE -> SkinTools.wrinkleHalo(scale)
        RetouchTool.TEETH -> 1
        RetouchTool.EYES -> DetailTools.eyeHalo(scale)
        RetouchTool.ACNE -> AcneTool.halo(scale)
        RetouchTool.FACE -> SkinTools.faceHalo(scale, strength, faceSize)
        RetouchTool.CLONE, RetouchTool.DODGE, RetouchTool.BURN, RetouchTool.LIP_TINT, RetouchTool.BLUSH -> 1
        RetouchTool.BLEMISH, RetouchTool.HEAL, RetouchTool.ERASER -> PatchTools.healHalo(max(core.width, core.height))
        RetouchTool.SKIN_TONE -> SkinTools.chromaRadius(2f * brushRadius) + 2
        RetouchTool.HAIR -> SkinTools.smoothHalo(scale, strength)
        RetouchTool.BRIGHTEN -> 1
        RetouchTool.HIDE_FACE -> ShapeTools.mosaicBlock(scale, strength) + 1
        RetouchTool.SHRINK, RetouchTool.GROW -> ShapeTools.warpHalo(brushRadius)
        RetouchTool.PUSH -> ShapeTools.pushHalo(brushRadius)
        RetouchTool.TWIRL_CW, RetouchTool.TWIRL_CCW -> ShapeTools.twirlHalo(brushRadius)
        RetouchTool.RESTORE -> 1
    }

    /**
     * Runs the tool of [op] over the area of [mask]. With [banded] the area is cut into horizontal
     * bands (only the face pass needs it); every band reads the photo as it was before this step.
     */
    private fun runMask(
        surface: PixelSurface,
        op: RetouchOp,
        mask: RetouchMask,
        scale: Float,
        strength: Float,
        faceSize: Float,
        banded: Boolean,
        piecePixels: Int,
        checkCancelled: () -> Unit,
        centersX: FloatArray? = null,
        centersY: FloatArray? = null,
        brushRadius: Float = 0f,
    ) {
        val w = surface.width
        val h = surface.height
        val b = mask.bounds
        if (b.width <= 0 || b.height <= 0) return
        val halo = haloFor(op.tool, scale, strength, b, faceSize, brushRadius)
        val bufferWidth = min(w, b.right + halo) - max(0, b.left - halo)
        val minBand = max(halo, 16)
        val bandRows = if (!banded) b.height else max(minBand, piecePixels / max(1, bufferWidth) - 2 * halo)

        var carry: IntArray? = null
        var carryRows = 0
        var top = b.top
        while (top < b.bottom) {
            checkCancelled()
            val bottom = min(b.bottom, top + bandRows)
            val bufLeft = max(0, b.left - halo)
            val bufRight = min(w, b.right + halo)
            val bufTop = max(0, top - halo)
            val bufBottom = min(h, bottom + halo)
            val bw = bufRight - bufLeft
            val bh = bufBottom - bufTop

            val pixels = IntArray(bw * bh)
            surface.read(bufLeft, bufTop, bw, bh, pixels)

            // The band above has already written its rows; this band must see them as they were.
            val saved = carry
            if (saved != null) {
                val coreWidth = b.width
                for (row in max(bufTop, top - carryRows) until top) {
                    System.arraycopy(
                        saved, (row - (top - carryRows)) * coreWidth,
                        pixels, (row - bufTop) * bw + (b.left - bufLeft), coreWidth,
                    )
                }
            }
            if (banded && bottom < b.bottom) {
                val rows = min(halo, bottom - top)
                val keep = IntArray(rows * b.width)
                for (k in 0 until rows) {
                    System.arraycopy(
                        pixels, (bottom - rows + k - bufTop) * bw + (b.left - bufLeft),
                        keep, k * b.width, b.width,
                    )
                }
                carry = keep
                carryRows = rows
            }

            val core = PixelRect(b.left, top, b.right, bottom)
            val coverage = FloatArray(core.width * core.height)
            mask.fill(core, coverage)
            val cover = FloatArray(bw * bh)
            for (row in 0 until core.height) {
                System.arraycopy(
                    coverage, row * core.width,
                    cover, (top - bufTop + row) * bw + (b.left - bufLeft), core.width,
                )
            }

            val source = if (op.tool.usesSource) {
                sampleSource(surface, bufLeft, bufTop, bw, bh, op.offsetX * w, op.offsetY * h)
            } else {
                null
            }
            val centers = if (centersX != null && centersY != null) {
                FloatArray(centersX.size * 2).also {
                    for (k in centersX.indices) {
                        it[2 * k] = centersX[k] - bufLeft
                        it[2 * k + 1] = centersY[k] - bufTop
                    }
                }
            } else {
                null
            }
            val region = Region(bw, bh, pixels, cover, scale, strength, source, centers, brushRadius)
            when (op.tool) {
                RetouchTool.SMOOTH -> SkinTools.smooth(region)
                RetouchTool.WRINKLE -> SkinTools.wrinkle(region)
                RetouchTool.TEETH -> DetailTools.teeth(region)
                RetouchTool.EYES -> DetailTools.eyes(region)
                RetouchTool.ACNE -> AcneTool.apply(region)
                RetouchTool.FACE -> SkinTools.face(region, faceSize)
                RetouchTool.CLONE -> PatchTools.clone(region)
                RetouchTool.DODGE -> DetailTools.dodge(region)
                RetouchTool.BURN -> DetailTools.burn(region)
                RetouchTool.LIP_TINT -> DetailTools.lipTint(region)
                RetouchTool.BLUSH -> DetailTools.blush(region)
                RetouchTool.BLEMISH, RetouchTool.HEAL, RetouchTool.ERASER -> PatchTools.heal(region)
                RetouchTool.SKIN_TONE -> ColorTools.skinTone(region, 2f * brushRadius)
                RetouchTool.HAIR -> ColorTools.hair(region)
                RetouchTool.BRIGHTEN -> ColorTools.brighten(region)
                RetouchTool.HIDE_FACE -> ShapeTools.hideFace(region)
                RetouchTool.SHRINK -> ShapeTools.warp(region, shrink = true)
                RetouchTool.GROW -> ShapeTools.warp(region, shrink = false)
                RetouchTool.PUSH -> ShapeTools.push(region)
                RetouchTool.TWIRL_CW -> ShapeTools.twirl(region, clockwise = true)
                RetouchTool.TWIRL_CCW -> ShapeTools.twirl(region, clockwise = false)
                RetouchTool.RESTORE -> Unit
            }

            val result = IntArray(core.width * core.height)
            for (row in 0 until core.height) {
                System.arraycopy(
                    region.out, (top - bufTop + row) * bw + (b.left - bufLeft),
                    result, row * core.width, core.width,
                )
            }
            surface.write(core.left, core.top, core.width, core.height, result)
            top = bottom
        }
    }

    /**
     * The photo as seen through a window moved by ([dx], [dy]) pixels, lined up with the buffer at
     * ([left], [top]). Fractions of a pixel are blended; outside the photo the nearest edge is used.
     */
    private fun sampleSource(
        surface: PixelSurface,
        left: Int,
        top: Int,
        width: Int,
        height: Int,
        dx: Float,
        dy: Float,
    ): IntArray {
        val w = surface.width
        val h = surface.height
        val sl = (floor(left + dx).toInt() - 1).coerceIn(0, w - 1)
        val st = (floor(top + dy).toInt() - 1).coerceIn(0, h - 1)
        val sr = (ceil(left + width + dx).toInt() + 1).coerceIn(sl + 1, w)
        val sb = (ceil(top + height + dy).toInt() + 1).coerceIn(st + 1, h)
        val sw = sr - sl
        val sh = sb - st
        val area = IntArray(sw * sh)
        surface.read(sl, st, sw, sh, area)

        val out = IntArray(width * height)
        for (y in 0 until height) {
            val fy = top + y + dy
            val y0f = floor(fy)
            val ty = fy - y0f
            val y0 = (y0f.toInt()).coerceIn(st, sb - 1) - st
            val y1 = (y0f.toInt() + 1).coerceIn(st, sb - 1) - st
            for (x in 0 until width) {
                val fx = left + x + dx
                val x0f = floor(fx)
                val tx = fx - x0f
                val x0 = (x0f.toInt()).coerceIn(sl, sr - 1) - sl
                val x1 = (x0f.toInt() + 1).coerceIn(sl, sr - 1) - sl
                out[y * width + x] = blend(
                    area[y0 * sw + x0], area[y0 * sw + x1], area[y1 * sw + x0], area[y1 * sw + x1], tx, ty,
                )
            }
        }
        return out
    }

    private fun blend(a: Int, b: Int, c: Int, d: Int, tx: Float, ty: Float): Int {
        if (tx == 0f && ty == 0f) return a
        var result = 0
        for (shift in intArrayOf(24, 16, 8, 0)) {
            val top = ((a shr shift) and 0xFF) * (1f - tx) + ((b shr shift) and 0xFF) * tx
            val bottom = ((c shr shift) and 0xFF) * (1f - tx) + ((d shr shift) and 0xFF) * tx
            val v = RetouchMath.clamp255(top * (1f - ty) + bottom * ty)
            result = result or (v shl shift)
        }
        return result
    }
}
