package com.fatih.photoeditor.domain.export

object ExportFileName {

    private val unsafe = Regex("[^\\p{L}\\p{N}_-]+")
    private const val MAX_BASE_LENGTH = 40

    /** Always a new name, so the original file is never overwritten. */
    fun create(originalName: String?, timestamp: String, format: ExportFormat): String {
        val base = originalName
            .orEmpty()
            .substringBeforeLast('.')
            .replace(unsafe, "_")
            .trim('_')
            .take(MAX_BASE_LENGTH)
            .ifEmpty { "photo" }
        return "${base}_edit_$timestamp.${format.extension}"
    }
}
