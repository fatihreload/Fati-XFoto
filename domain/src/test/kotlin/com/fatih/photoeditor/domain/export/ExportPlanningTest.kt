package com.fatih.photoeditor.domain.export

import org.junit.Assert.assertEquals
import org.junit.Test

class ExportPlanningTest {

    private val mb = 1024L * 1024

    @Test
    fun fullResolutionWhenItFits() {
        assertEquals(1, MemoryPlanner.exportSampleSize(4000, 3000, 2, 200 * mb))
    }

    @Test
    fun hugePhotosAreSampledDown() {
        assertEquals(2, MemoryPlanner.exportSampleSize(8000, 6000, 2, 200 * mb))
        assertEquals(4, MemoryPlanner.exportSampleSize(8000, 6000, 2, 48 * mb))
    }

    @Test
    fun budgetIsClamped() {
        assertEquals(MemoryPlanner.MIN_BUDGET_BYTES, MemoryPlanner.exportBudget(10 * mb, 200 * mb))
        assertEquals(MemoryPlanner.MAX_BUDGET_BYTES, MemoryPlanner.exportBudget(8000 * mb, 200 * mb))
        assertEquals(300 * mb, MemoryPlanner.exportBudget(800 * mb, 200 * mb))
    }

    @Test
    fun previewSampleKeepsAtLeastTheRequestedEdge() {
        assertEquals(1, MemoryPlanner.previewSampleSize(1200, 900, 2048))
        assertEquals(1, MemoryPlanner.previewSampleSize(4000, 3000, 2048))
        assertEquals(2, MemoryPlanner.previewSampleSize(8000, 6000, 2048))
        assertEquals(4, MemoryPlanner.previewSampleSize(3000, 12000, 2048))
    }

    @Test
    fun fileNamesAreSafeAndNew() {
        assertEquals(
            "IMG_1234_edit_20261208.jpg",
            ExportFileName.create("IMG_1234.HEIC", "20261208", ExportFormat.JPEG),
        )
        assertEquals(
            "foto_liburan_1_edit_x.png",
            ExportFileName.create("foto liburan (1).jpg", "x", ExportFormat.PNG),
        )
        assertEquals("photo_edit_x.jpg", ExportFileName.create(null, "x", ExportFormat.JPEG))
        assertEquals("photo_edit_x.jpg", ExportFileName.create("../..", "x", ExportFormat.JPEG))
    }

    @Test
    fun aCollageNameHasNoEditTag() {
        assertEquals("Kolase_20261208_101500.jpg", ExportFileName.create("Kolase", "20261208_101500", ExportFormat.JPEG, tag = null))
        assertEquals("Kolase_foto_x.png", ExportFileName.create("Kolase", "x", ExportFormat.PNG, tag = "foto"))
    }

    @Test
    fun webpFormatHasCorrectMimeTypeAndExtension() {
        assertEquals("image/webp", ExportFormat.WEBP.mimeType)
        assertEquals("webp", ExportFormat.WEBP.extension)
        assertEquals(true, ExportFormat.WEBP.hasQuality)
    }

    @Test
    fun standardAndLargePresetsPreserveAspectRatioAndNeverUpscale() {
        val large = ExportSettings(resolution = ExportResolution.LARGE_4096)
            .outputDimensions(6000, 4000)
        assertEquals(OutputDimensions(4096, 2730), large)
        val small = ExportSettings(resolution = ExportResolution.STANDARD_2048)
            .outputDimensions(1600, 1200)
        assertEquals(OutputDimensions(1600, 1200), small)
    }

    @Test
    fun customResolutionUsesExactRequestedDimensions() {
        val settings = ExportSettings(
            resolution = ExportResolution.CUSTOM,
            customWidth = 3000,
            customHeight = 2000,
        )
        assertEquals(OutputDimensions(3000, 2000), settings.outputDimensions(6000, 4000))
    }

    @Test(expected = IllegalArgumentException::class)
    fun customResolutionRejectsExcessivePixelCount() {
        ExportSettings(resolution = ExportResolution.CUSTOM, customWidth = 12000, customHeight = 12000)
    }

    @Test(expected = IllegalArgumentException::class)
    fun customResolutionRejectsTooSmallDimensions() {
        ExportSettings(resolution = ExportResolution.CUSTOM, customWidth = 128)
    }

    @Test(expected = IllegalArgumentException::class)
    fun qualityOutOfRangeIsRejected() {
        ExportSettings(quality = 101)
    }
}
