package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import android.graphics.PointF
import android.media.FaceDetector
import com.fatih.photoeditor.domain.model.FaceRegion
import com.fatih.photoeditor.domain.model.RetouchOp
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Finds faces with the detector built into Android (android.media.FaceDetector). It works on the
 * device, needs no network and no key, and finds roughly frontal faces of a fair size; it can miss
 * faces that are turned away, tilted, small or partly hidden, and it can be wrong about what it
 * finds. A face is described as an ellipse so the retouching can stay inside it.
 */
object FaceFinder {

    /** The detector is quick and best on small pictures. */
    private const val MAX_EDGE = 640

    /** Half the face width, and the half height, as multiples of the distance between the eyes. */
    private const val HALF_WIDTH_PER_EYE_DISTANCE = 1.25f
    private const val HALF_HEIGHT_PER_EYE_DISTANCE = 1.7f

    /** The centre of the face sits below the middle of the eyes by this many eye distances. */
    private const val CENTRE_DROP_PER_EYE_DISTANCE = 0.55f

    fun find(source: Bitmap, maxFaces: Int = RetouchOp.MAX_FACES): List<FaceRegion> {
        val scale = MAX_EDGE.toFloat() / max(source.width, source.height)
        val width = if (scale < 1f) (source.width * scale).roundToInt() else source.width
        val height = if (scale < 1f) (source.height * scale).roundToInt() else source.height
        // The detector wants an even width and the 565 pixel format.
        val evenWidth = max(2, width and 1.inv())
        val scaled = if (evenWidth == source.width && height == source.height) {
            source
        } else {
            Bitmap.createScaledBitmap(source, evenWidth, max(1, height), true)
        }
        val input = scaled.copy(Bitmap.Config.RGB_565, false) ?: return emptyList()
        try {
            val detector = FaceDetector(input.width, input.height, maxFaces)
            val faces = arrayOfNulls<FaceDetector.Face>(maxFaces)
            val count = detector.findFaces(input, faces)
            val found = ArrayList<FaceRegion>()
            val middle = PointF()
            for (i in 0 until count) {
                val face = faces[i] ?: continue
                if (face.confidence() < FaceDetector.Face.CONFIDENCE_THRESHOLD) continue
                face.getMidPoint(middle)
                val eyes = face.eyesDistance()
                if (eyes <= 0f) continue
                val region = FaceRegion(
                    cx = middle.x / input.width,
                    cy = (middle.y + CENTRE_DROP_PER_EYE_DISTANCE * eyes) / input.height,
                    rx = HALF_WIDTH_PER_EYE_DISTANCE * eyes / input.width,
                    ry = HALF_HEIGHT_PER_EYE_DISTANCE * eyes / input.height,
                )
                found += clamped(region) ?: continue
            }
            return found
        } finally {
            input.recycle()
            if (scaled !== source) scaled.recycle()
        }
    }

    private fun clamped(r: FaceRegion): FaceRegion? {
        val region = FaceRegion(
            RetouchOp.round(r.cx.coerceIn(0f, 1f)),
            RetouchOp.round(r.cy.coerceIn(0f, 1f)),
            RetouchOp.round(r.rx.coerceIn(FaceRegion.MIN_HALF, FaceRegion.MAX_HALF)),
            RetouchOp.round(r.ry.coerceIn(FaceRegion.MIN_HALF, FaceRegion.MAX_HALF)),
        )
        return region.takeIf { it.isValid }
    }
}
