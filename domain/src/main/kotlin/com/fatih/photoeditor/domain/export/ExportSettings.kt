package com.fatih.photoeditor.domain.export

enum class ExportFormat(val mimeType: String, val extension: String, val hasQuality: Boolean) {
    JPEG("image/jpeg", "jpg", true),
    PNG("image/png", "png", false),
    WEBP("image/webp", "webp", true),
}

enum class ExportResolution(val label: String) {
    ORIGINAL("Original"),
    LARGE_4096("4096 px"),
    STANDARD_2048("2048 px"),
    CUSTOM("Custom"),
}

data class OutputDimensions(val width: Int, val height: Int)

data class ExportSettings(
    val format: ExportFormat = ExportFormat.JPEG,
    val quality: Int = DEFAULT_QUALITY,
    val resolution: ExportResolution = ExportResolution.ORIGINAL,
    val customWidth: Int = DEFAULT_CUSTOM_EDGE,
    val customHeight: Int = DEFAULT_CUSTOM_EDGE,
) {
    init {
        require(quality in MIN_QUALITY..MAX_QUALITY) { "quality out of range: $quality" }
        require(customWidth in MIN_CUSTOM_EDGE..MAX_CUSTOM_EDGE) { "custom width out of range" }
        require(customHeight in MIN_CUSTOM_EDGE..MAX_CUSTOM_EDGE) { "custom height out of range" }
        require(customWidth.toLong() * customHeight <= MAX_CUSTOM_PIXELS) { "custom image is too large" }
    }

    fun outputDimensions(sourceWidth: Int, sourceHeight: Int): OutputDimensions {
        require(sourceWidth > 0 && sourceHeight > 0)
        return when (resolution) {
            ExportResolution.ORIGINAL -> OutputDimensions(sourceWidth, sourceHeight)
            ExportResolution.CUSTOM -> OutputDimensions(customWidth, customHeight)
            ExportResolution.LARGE_4096 -> fitLongEdge(sourceWidth, sourceHeight, 4096)
            ExportResolution.STANDARD_2048 -> fitLongEdge(sourceWidth, sourceHeight, 2048)
        }
    }

    private fun fitLongEdge(width: Int, height: Int, maxEdge: Int): OutputDimensions {
        val scale = minOf(1f, maxEdge.toFloat() / maxOf(width, height))
        return OutputDimensions((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
    }

    companion object {
        const val MIN_QUALITY = 50
        const val MAX_QUALITY = 100
        const val DEFAULT_QUALITY = 95
        const val MIN_CUSTOM_EDGE = 256
        const val MAX_CUSTOM_EDGE = 12000
        const val DEFAULT_CUSTOM_EDGE = 2048
        const val MAX_CUSTOM_PIXELS = 80_000_000L
    }
}
