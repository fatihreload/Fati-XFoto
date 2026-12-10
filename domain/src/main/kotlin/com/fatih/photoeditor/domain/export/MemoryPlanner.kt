package com.fatih.photoeditor.domain.export

/** Keeps bitmap sizes inside what the device can actually hold. */
object MemoryPlanner {

    const val BYTES_PER_PIXEL = 4L
    const val MIN_BUDGET_BYTES = 48L * 1024 * 1024
    const val MAX_BUDGET_BYTES = 768L * 1024 * 1024
    private const val MAX_SAMPLE = 64

    /** Half of the memory that is free above the system's low-memory line. */
    fun exportBudget(availableBytes: Long, lowMemoryThresholdBytes: Long): Long =
        ((availableBytes - lowMemoryThresholdBytes) / 2)
            .coerceIn(MIN_BUDGET_BYTES, MAX_BUDGET_BYTES)

    /**
     * Smallest power-of-two sample size at which [bitmapCopies] bitmaps of the
     * decoded image fit in [budgetBytes]. 1 means full resolution.
     */
    fun exportSampleSize(width: Int, height: Int, bitmapCopies: Int, budgetBytes: Long): Int {
        var sample = 1
        while (sample < MAX_SAMPLE &&
            (width / sample).toLong() * (height / sample) * BYTES_PER_PIXEL * bitmapCopies >
            budgetBytes
        ) {
            sample *= 2
        }
        return sample
    }

    /**
     * Largest power-of-two sample size that still decodes at least [maxEdge] pixels
     * on the long side. The caller scales the rest of the way down during decode.
     */
    fun previewSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        val longEdge = maxOf(width, height)
        var sample = 1
        while (sample < MAX_SAMPLE && longEdge / (sample * 2) >= maxEdge) sample *= 2
        return sample
    }
}
