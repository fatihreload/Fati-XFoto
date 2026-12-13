package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import com.fatih.photoeditor.domain.model.Retouch
import com.fatih.photoeditor.domain.retouch.RetouchRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * The preview picture with the retouching of the edit applied. The decoded [original] is never
 * changed; a retouched copy is made and kept. A new stroke is painted onto a copy of the copy, so
 * it costs one stroke; undo, redo and reset rebuild from the original.
 *
 * Used from one coroutine at a time (the render loop), so it needs no locking.
 */
class RetouchPreview(private val original: Bitmap) {

    private var cachedRetouch: Retouch = Retouch.None
    private var cachedBitmap: Bitmap? = null

    /** The latest retouched picture, or the original when none has been made. For reading only. */
    val latest: Bitmap get() = cachedBitmap ?: original

    /**
     * The picture with [retouch] applied: [original] itself when there is none. Cancelling the
     * calling coroutine stops the work and leaves the kept copy as it was.
     */
    suspend fun bitmapFor(retouch: Retouch): Bitmap {
        if (retouch.isNone) {
            cachedRetouch = Retouch.None
            cachedBitmap = null
            return original
        }
        val kept = cachedBitmap
        if (kept != null && cachedRetouch == retouch) return kept

        val job = currentCoroutineContext()[Job]
        val before = cachedRetouch.ops
        val extendsKept = kept != null && retouch.ops.size > before.size &&
            retouch.ops.subList(0, before.size) == before
        val base = if (extendsKept) kept!! else original
        val first = if (extendsKept) before.size else 0

        val result = withContext(Dispatchers.Default) {
            val target = base.copy(Bitmap.Config.ARGB_8888, true)
                ?: throw OutOfMemoryError("Cannot copy the preview")
            val surface = BitmapSurface(target)
            for (i in first until retouch.ops.size) {
                RetouchRenderer.applyOp(surface, retouch.ops[i], checkCancelled = { job?.ensureActive() })
            }
            target
        }
        cachedRetouch = retouch
        cachedBitmap = result
        return result
    }
}
