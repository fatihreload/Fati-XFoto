package com.fatih.photoeditor.domain.export

object ExportFileName {

    private val unsafe = Regex("[^\\p{L}\\p{N}_-]+")
    private const val MAX_BASE_LENGTH = 40

    /**
     * Always a new name, so the original file is never overwritten. [tag] is the word between the name and the
     * time ("edit" for an edited photo); without one (null) the name is just the base and the time.
     */
    fun create(originalName: String?, timestamp: String, format: ExportFormat, tag: String? = "edit"): String {
        val base = originalName
            .orEmpty()
            .substringBeforeLast('.')
            .replace(unsafe, "_")
            .trim('_')
            .take(MAX_BASE_LENGTH)
            .ifEmpty { "photo" }
        val middle = tag?.let { "_$it" }.orEmpty()
        return "$base${middle}_$timestamp.${format.extension}"
    }
}
