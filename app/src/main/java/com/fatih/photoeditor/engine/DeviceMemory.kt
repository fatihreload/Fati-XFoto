package com.fatih.photoeditor.engine

import android.app.ActivityManager
import android.content.Context
import com.fatih.photoeditor.domain.export.MemoryPlanner

/** Reads the device limits that decide how large bitmaps may be. */
class DeviceMemory(context: Context) {

    private val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

    /**
     * Long edge of the decoded preview. Adjustments keep this bitmap plus two processed
     * copies alive, so it is kept modest; exports always start from the original file.
     */
    fun previewMaxEdge(): Int =
        if (activityManager.isLowRamDevice || activityManager.memoryClass <= LOW_MEMORY_CLASS_MB) {
            LOW_RAM_PREVIEW_EDGE
        } else {
            PREVIEW_EDGE
        }

    /** How much decoded layer pictures the editor keeps between renders. */
    fun layerCacheBytes(): Long =
        if (activityManager.isLowRamDevice || activityManager.memoryClass <= LOW_MEMORY_CLASS_MB) {
            LOW_RAM_LAYER_CACHE
        } else {
            LAYER_CACHE
        }

    fun exportBudgetBytes(): Long {
        val info = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(info)
        return MemoryPlanner.exportBudget(info.availMem, info.threshold)
    }

    private companion object {
        const val LOW_MEMORY_CLASS_MB = 128
        const val LOW_RAM_PREVIEW_EDGE = 1600
        const val PREVIEW_EDGE = 2048
        const val LOW_RAM_LAYER_CACHE = 32L * 1024 * 1024
        const val LAYER_CACHE = 96L * 1024 * 1024
    }
}
