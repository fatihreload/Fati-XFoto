package com.fatih.photoeditor.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.data.LayerAssetStore
import com.fatih.photoeditor.data.LayerImportResult
import com.fatih.photoeditor.domain.layers.LayerGeometry
import com.fatih.photoeditor.domain.model.BlendMode
import com.fatih.photoeditor.domain.model.Layer
import com.fatih.photoeditor.domain.model.LayerMask
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.model.LayerTransform
import com.fatih.photoeditor.domain.model.Layers
import com.fatih.photoeditor.domain.model.MaskMode
import com.fatih.photoeditor.domain.model.MaskOp
import com.fatih.photoeditor.domain.model.MaskPoint
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The full-size picture gets the same layers as the preview, one at a time. */
@RunWith(AndroidJUnit4::class)
class LayerExporterTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var assets: LayerAssetStore
    private lateinit var exporter: LayerExporter
    private val scratch = mutableListOf<File>()

    private val grey = Color.rgb(128, 128, 128)

    @Before
    fun setUp() {
        File(context.filesDir, "layer_assets").deleteRecursively()
        assets = LayerAssetStore(context)
        exporter = LayerExporter(assets)
    }

    @After
    fun tearDown() {
        scratch.forEach { it.delete() }
        File(context.filesDir, "layer_assets").deleteRecursively()
    }

    private fun solid(w: Int, h: Int, color: Int): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.eraseColor(color) }

    private fun stored(w: Int, h: Int, color: Int): LayerSource.Image {
        val file = File(context.cacheDir, "layer-exporter-${scratch.size}.png").also { scratch += it }
        file.outputStream().use { solid(w, h, color).compress(Bitmap.CompressFormat.PNG, 100, it) }
        return (runBlocking { assets.import(Uri.fromFile(file)) } as LayerImportResult.Imported).source
    }

    private fun layers(vararg layers: Layer): Layers =
        layers.fold(Layers.None) { acc, layer -> acc.added(layer.source, layer.transform) }

    private fun channels(bitmap: Bitmap, x: Int, y: Int): IntArray {
        val p = bitmap.getPixel(x, y)
        return intArrayOf(Color.red(p), Color.green(p), Color.blue(p))
    }

    private fun assertColour(expected: IntArray, actual: IntArray, tolerance: Float = 3f) {
        for (i in 0..2) assertEquals("channel $i of ${actual.toList()}", expected[i].toFloat(), actual[i].toFloat(), tolerance)
    }

    private fun layer(source: LayerSource, transform: LayerTransform, opacity: Int = 100, blend: BlendMode = BlendMode.NORMAL, mask: LayerMask? = null) =
        Layer("L1", source, transform, opacity, blend, true, mask)

    @Test
    fun noLayersLeavesThePhotoAlone() {
        val photo = solid(300, 200, grey)
        assertTrue(runBlocking { exporter.apply(photo, Layers.None) }.isEmpty())
        assertColour(intArrayOf(128, 128, 128), channels(photo, 150, 100))
    }

    @Test
    fun aLayerHalfTheSizeLandsWhereItWasPlaced() {
        val photo = solid(600, 400, grey)
        val source = stored(120, 80, Color.rgb(255, 0, 0))
        val placed = LayerTransform.create(0.25f, 0.25f, 0.5f, 0f)
        val missing = runBlocking { exporter.apply(photo, layers(layer(source, placed))) }
        assertTrue(missing.isEmpty())
        assertColour(intArrayOf(255, 0, 0), channels(photo, 150, 100))
        assertColour(intArrayOf(128, 128, 128), channels(photo, 450, 300))
        assertColour(intArrayOf(128, 128, 128), channels(photo, 400, 100))
    }

    @Test
    fun opacityBlendAndMaskAreAppliedToTheFullPicture() {
        val photo = solid(300, 200, grey)
        val source = stored(300, 200, Color.rgb(255, 0, 0))
        val fit = LayerGeometry.fit(300, 200, 300, 200)
        val region = MaskOp.Region.create(
            MaskMode.REVEAL,
            listOf(MaskPoint(0f, 0f), MaskPoint(0.5f, 0f), MaskPoint(0.5f, 1f), MaskPoint(0f, 1f)),
            feather = 0f, invert = false,
        )
        val masked = layer(source, fit, opacity = 50, mask = LayerMask(hideAll = true, ops = listOf(region)))
        runBlocking { exporter.apply(photo, layers(masked)) }
        assertColour(intArrayOf(191, 64, 64), channels(photo, 75, 100))
        assertColour(intArrayOf(128, 128, 128), channels(photo, 225, 100))
    }

    @Test
    fun aCopyOfThePhotoMultipliedDarkensItAndTwoOfThemDarkenItMore() {
        val photo = solid(200, 100, Color.rgb(200, 200, 200))
        val copy = layer(LayerSource.BaseCopy, LayerTransform(), blend = BlendMode.MULTIPLY)
        runBlocking { exporter.apply(photo, layers(copy)) }
        assertColour(intArrayOf(157, 157, 157), channels(photo, 100, 50))

        // Each copy is of the photo as it was before any layer, not of the photo with the layer before it.
        val second = solid(200, 100, Color.rgb(200, 200, 200))
        runBlocking { exporter.apply(second, layers(copy, copy)) }
        val expected = 200 * 157 / 255
        assertColour(intArrayOf(expected, expected, expected), channels(second, 100, 50), tolerance = 4f)
    }

    @Test
    fun aMissingPictureIsReportedAndSkipped() {
        val photo = solid(100, 100, grey)
        val gone = LayerSource.Image("0123456789abcdef0123", 50, 50)
        val missing = runBlocking {
            exporter.apply(photo, layers(layer(gone, LayerGeometry.fit(100, 100, 50, 50))))
        }
        assertEquals(1, missing.size)
        assertColour(intArrayOf(128, 128, 128), channels(photo, 50, 50))
    }

    @Test
    fun theStripsOfARowSplitJoinWithoutASeam() {
        // A tall photo is composited in several strips at once; the layer must look the same across the joins.
        val photo = solid(300, 1200, grey)
        val source = stored(300, 1200, Color.rgb(0, 0, 255))
        runBlocking { exporter.apply(photo, layers(layer(source, LayerGeometry.fit(300, 1200, 300, 1200)))) }
        for (y in intArrayOf(0, 299, 300, 301, 599, 600, 601, 899, 900, 1199)) {
            assertColour(intArrayOf(0, 0, 255), channels(photo, 150, y))
        }
    }
}
