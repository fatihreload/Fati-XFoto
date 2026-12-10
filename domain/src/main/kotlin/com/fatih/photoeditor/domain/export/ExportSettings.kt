package com.fatih.photoeditor.domain.export

enum class ExportFormat(val mimeType: String, val extension: String, val hasQuality: Boolean) {
    JPEG("image/jpeg", "jpg", true),
    PNG("image/png", "png", false),
}

data class ExportSettings(
    val format: ExportFormat = ExportFormat.JPEG,
    val quality: Int = DEFAULT_QUALITY,
) {
    init {
        require(quality in MIN_QUALITY..MAX_QUALITY) { "quality out of range: $quality" }
    }

    companion object {
        const val MIN_QUALITY = 50
        const val MAX_QUALITY = 100
        const val DEFAULT_QUALITY = 95
    }
}
