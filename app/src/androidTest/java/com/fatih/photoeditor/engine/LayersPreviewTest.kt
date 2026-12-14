package com.fatih.photoeditor.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.data.LayerAssetStore
import com.fatih.photoeditor.data.LayerImportResult
import com.fatih.photoeditor.domain.adjust.RenderSpec
import com.fatih.photoeditor.domain.layers.LayerGeometry
import com.fatih.photoeditor.domain.model.BlendMode
import com.fatih.photoeditor.domain.model.EditState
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The preview with layers laid on it: the layers' pictures, opacity, blending, masks and the missing ones. */
@RunWith(AndroidJUnit4::class)
class LayersPreviewTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var assets: LayerAssetStore
    private lateinit var preview: LayersPreview
    private val scratch = mutableListOf<File>()

    private val width = 80
    private val height = 60
    private val grey = Color.rgb(128, 128, 128)
    private val red = Color.rgb(255, 0, 0)
    private val identity = RenderSpec.of(EditState()) { null }

    @Before
    fun setUp() {
        File(context.filesDir, "layer_assets").deleteRecursively()
        assets = LayerAssetStore(context)
        preview = LayersPreview(assets, DeviceMemory(context))
    }

    @After
    fun tearDown() {
        scratch.forEach { it.delete() }
        File(context.filesDir, "layer_assets").deleteRecursively()
    }

    private fun solid(w: Int, h: Int, color: Int): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.eraseColor(color) }

    /** A red picture of the photo's own size, stored as a layer picture. */
    private fun redSource(): LayerSource.Image {
        val file = File(context.cacheDir, "layers-preview-red-${scratch.size}.png")
        file.outputStream().use { solid(width, height, red).compress(Bitmap.CompressFormat.PNG, 100, it) }
        scratch += file
        val result = runBlocking { assets.import(android.net.Uri.fromFile(file)) }
        return (result as LayerImportResult.Imported).source
    }

    private fun layersOf(vararg layers: Layer): Layers =
        layers.fold(Layers.None) { acc, layer ->
            acc.added(layer.source, layer.transform).let { added ->
                added.changed(added.items.last().id) { layer.copy(id = it.id) }
            }
        }

    private fun fullLayer(source: LayerSource, opacity: Int = 100, blend: BlendMode = BlendMode.NORMAL, mask: LayerMask? = null) =
        Layer(
            id = "L1",
            source = source,
            transform = when (source) {
                is LayerSource.Image -> LayerGeometry.fit(width, height, source.width, source.height)
                LayerSource.BaseCopy -> LayerTransform()
            },
            opacity = opacity,
            blend = blend,
            mask = mask,
        )

    private fun render(base: Bitmap, layers: Layers, overlayId: String? = null): LayersPreview.Result =
        runBlocking { preview.render(base, layers, identity, PreviewQuality.FULL, overlayId) }

    private fun channels(bitmap: Bitmap, x: Int = width / 2, y: Int = height / 2): IntArray {
        val p = bitmap.getPixel(x, y)
        return intArrayOf(Color.red(p), Color.green(p), Color.blue(p))
    }

    private fun assertColour(expected: IntArray, actual: IntArray, tolerance: Int = 3) {
        for (i in 0..2) assertEquals("channel $i of ${actual.toList()}", expected[i].toFloat(), actual[i].toFloat(), tolerance.toFloat())
    }

    @Test
    fun noLayersGivesTheBaseUnchanged() {
        val base = solid(width, height, grey)
        val result = render(base, Layers.None)
        assertColour(intArrayOf(128, 128, 128), channels(result.bitmap))
        assertTrue(result.missing.isEmpty())
    }

    @Test
    fun aFullLayerCoversThePhotoAndTheBaseIsLeftAlone() {
        val base = solid(width, height, grey)
        val layers = layersOf(fullLayer(redSource()))
        val result = render(base, layers)
        assertColour(intArrayOf(255, 0, 0), channels(result.bitmap))
        assertColour(intArrayOf(255, 0, 0), channels(result.bitmap, 1, 1))
        // The picture the editor keeps is never painted on.
        assertColour(intArrayOf(128, 128, 128), channels(base))
    }

    @Test
    fun opacityMixesTheLayerWithWhatIsBelow() {
        val base = solid(width, height, grey)
        val result = render(base, layersOf(fullLayer(redSource(), opacity = 50)))
        assertColour(intArrayOf(191, 64, 64), channels(result.bitmap))
    }

    @Test
    fun multiplyDarkensLikeThePhotoshopFormula() {
        val base = solid(width, height, grey)
        val result = render(base, layersOf(fullLayer(redSource(), blend = BlendMode.MULTIPLY)))
        assertColour(intArrayOf(128, 0, 0), channels(result.bitmap))
    }

    @Test
    fun aHiddenLayerOrOneAtZeroOpacityChangesNothing() {
        val base = solid(width, height, grey)
        val source = redSource()
        val hidden = layersOf(fullLayer(source).copy(visible = false))
        assertColour(intArrayOf(128, 128, 128), channels(render(base, hidden).bitmap))
        val faded = layersOf(fullLayer(source, opacity = 0))
        assertColour(intArrayOf(128, 128, 128), channels(render(base, faded).bitmap))
    }

    @Test
    fun aMaskThatHidesEverythingShowsTheBase() {
        val base = solid(width, height, grey)
        val layers = layersOf(fullLayer(redSource(), mask = LayerMask(hideAll = true)))
        assertColour(intArrayOf(128, 128, 128), channels(render(base, layers).bitmap))
    }

    @Test
    fun aRegionRevealedInAHiddenMaskShowsOnlyThatRegion() {
        val base = solid(width, height, grey)
        val region = MaskOp.Region.create(
            MaskMode.REVEAL,
            listOf(MaskPoint(0f, 0f), MaskPoint(0.5f, 0f), MaskPoint(0.5f, 1f), MaskPoint(0f, 1f)),
            feather = 0f,
            invert = false,
        )
        val layers = layersOf(fullLayer(redSource(), mask = LayerMask(hideAll = true, ops = listOf(region))))
        val result = render(base, layers)
        assertColour(intArrayOf(255, 0, 0), channels(result.bitmap, width / 4, height / 2))
        assertColour(intArrayOf(128, 128, 128), channels(result.bitmap, width * 3 / 4, height / 2))
    }

    @Test
    fun addingOneMoreStepToAMaskGivesTheSameAsBuildingItAllAtOnce() {
        val base = solid(width, height, grey)
        val source = redSource()
        val stroke = MaskOp.Stroke.create(
            MaskMode.REVEAL,
            listOf(MaskPoint(0.2f, 0.5f), MaskPoint(0.8f, 0.5f)),
            radius = 0.1f, hardness = 50, strength = 100,
        )
        val first = LayerMask(hideAll = true)
        val second = first.plus(stroke)
        // The first render keeps the mask; the second adds only the new step to it.
        render(base, layersOf(fullLayer(source, mask = first)))
        val incremental = render(base, layersOf(fullLayer(source, mask = second))).bitmap
        val incrementalPixels = IntArray(width * height).also { incremental.getPixels(it, 0, width, 0, 0, width, height) }

        val fresh = LayersPreview(assets, DeviceMemory(context))
        val whole = runBlocking {
            fresh.render(base, layersOf(fullLayer(source, mask = second)), identity, PreviewQuality.FULL)
        }.bitmap
        val wholePixels = IntArray(width * height).also { whole.getPixels(it, 0, width, 0, 0, width, height) }
        assertTrue(incrementalPixels.contentEquals(wholePixels))
    }

    @Test
    fun aLayerWhosePictureIsGoneIsLeftOutAndReported() {
        val base = solid(width, height, grey)
        val gone = LayerSource.Image("0123456789abcdef0123", width, height)
        val result = render(base, layersOf(fullLayer(gone)))
        assertColour(intArrayOf(128, 128, 128), channels(result.bitmap))
        assertEquals(1, result.missing.size)
    }

    @Test
    fun aCopyOfThePhotoLaidOnTopWithMultiplyDarkensIt() {
        val base = solid(width, height, Color.rgb(200, 200, 200))
        val result = render(base, layersOf(fullLayer(LayerSource.BaseCopy, blend = BlendMode.MULTIPLY)))
        // 200 * 200 / 255
        assertColour(intArrayOf(157, 157, 157), channels(result.bitmap))
    }

    @Test
    fun theMaskViewTintsWhatTheMaskHidesAndOnlyThat() {
        val base = solid(width, height, grey)
        val region = MaskOp.Region.create(
            MaskMode.HIDE,
            listOf(MaskPoint(0f, 0f), MaskPoint(0.5f, 0f), MaskPoint(0.5f, 1f), MaskPoint(0f, 1f)),
            feather = 0f,
            invert = false,
        )
        val layers = layersOf(fullLayer(redSource(), mask = LayerMask(ops = listOf(region))))
        val plain = render(base, layers).bitmap
        val plainPixels = IntArray(width * height).also { plain.getPixels(it, 0, width, 0, 0, width, height) }
        val tinted = render(base, layers, overlayId = "L1").bitmap
        // The hidden left half shows the grey base with a red tint over it; the shown right half is unchanged.
        val hiddenSide = channels(tinted, width / 4, height / 2)
        assertTrue("red grows in the hidden part ${hiddenSide.toList()}", hiddenSide[0] > 128 && hiddenSide[1] < 128)
        assertEquals(plainPixels[(height / 2) * width + width * 3 / 4], tinted.getPixel(width * 3 / 4, height / 2))
    }

    @Test
    fun theMaskViewOfALayerWithoutAMaskChangesNothing() {
        val base = solid(width, height, grey)
        val layers = layersOf(fullLayer(redSource()))
        assertColour(intArrayOf(255, 0, 0), channels(render(base, layers, overlayId = "L1").bitmap))
    }

    @Test
    fun theColourOfALayerPictureCanBeReadAtAPosition() {
        val base = solid(width, height, grey)
        val layer = fullLayer(redSource())
        val colour = runBlocking { preview.colorAt(base, layer, 0.5f, 0.5f) }
        assertNotNull(colour)
        assertEquals(255, Color.red(colour!!))
        assertEquals(0, Color.green(colour))
        val ofCopy = runBlocking { preview.colorAt(base, fullLayer(LayerSource.BaseCopy), 0.5f, 0.5f) }
        assertEquals(grey, ofCopy)
        val missing = runBlocking {
            preview.colorAt(base, fullLayer(LayerSource.Image("0123456789abcdef0123", 10, 10)), 0.5f, 0.5f)
        }
        assertNull(missing)
    }

    @Test
    fun whileDraggingTheCopyIsReducedButTheLayerLandsInTheSamePlace() {
        val base = solid(2000, 1500, grey)
        val bigRed = File(context.cacheDir, "layers-preview-big.png").also { scratch += it }
        bigRed.outputStream().use { solid(400, 300, red).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val source = (runBlocking { assets.import(android.net.Uri.fromFile(bigRed)) } as LayerImportResult.Imported).source
        val half = Layer("L1", source, LayerTransform.create(0.25f, 0.25f, 0.5f, 0f))
        val layers = layersOf(half)
        val live = runBlocking { preview.render(base, layers, identity, PreviewQuality.LIVE) }.bitmap
        assertTrue("reduced to at most 1024, was ${live.width}", maxOf(live.width, live.height) <= 1024)
        val x = { fraction: Float -> (fraction * live.width).toInt() }
        val y = { fraction: Float -> (fraction * live.height).toInt() }
        assertColour(intArrayOf(255, 0, 0), channels(live, x(0.25f), y(0.25f)))
        assertColour(intArrayOf(128, 128, 128), channels(live, x(0.75f), y(0.75f)))
        val full = runBlocking { preview.render(base, layers, identity, PreviewQuality.FULL) }.bitmap
        assertEquals(2000, full.width)
        assertColour(intArrayOf(255, 0, 0), channels(full, 500, 375))
        assertColour(intArrayOf(128, 128, 128), channels(full, 1500, 1125))
    }
}
