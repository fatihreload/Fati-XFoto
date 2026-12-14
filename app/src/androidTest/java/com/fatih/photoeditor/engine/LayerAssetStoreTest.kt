package com.fatih.photoeditor.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.data.LayerAssetStore
import com.fatih.photoeditor.data.LayerImportResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Pictures picked as layers: copied into the app, made upright, reduced, and cleaned up. */
@RunWith(AndroidJUnit4::class)
class LayerAssetStoreTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var store: LayerAssetStore
    private val scratch = mutableListOf<File>()

    @Before
    fun clean() {
        File(context.filesDir, "layer_assets").deleteRecursively()
        store = LayerAssetStore(context)
    }

    @After
    fun removeScratchFiles() {
        scratch.forEach { it.delete() }
        File(context.filesDir, "layer_assets").deleteRecursively()
    }

    private fun picture(
        width: Int,
        height: Int,
        color: Int = Color.rgb(200, 40, 40),
        png: Boolean = false,
        name: String = "layer-test-${scratch.size}.${if (png) "png" else "jpg"}",
    ): Uri {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        val file = File(context.cacheDir, name)
        file.outputStream().use {
            bitmap.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it)
        }
        bitmap.recycle()
        scratch += file
        return Uri.fromFile(file)
    }

    private fun imported(uri: Uri): LayerImportResult.Imported {
        val result = runBlocking { store.import(uri) }
        assertTrue("result $result", result is LayerImportResult.Imported)
        return result as LayerImportResult.Imported
    }

    @Test
    fun aSmallPictureKeepsItsSizeAndIsStoredInTheApp() {
        val source = imported(picture(200, 100)).source
        assertEquals(200, source.width)
        assertEquals(100, source.height)
        assertTrue(source.isValid)
        assertTrue(store.exists(source.assetId))
        assertEquals("jpg", store.file(source.assetId)!!.extension)
        assertTrue(store.file(source.assetId)!!.absolutePath.startsWith(context.filesDir.absolutePath))
    }

    @Test
    fun aLargePictureIsReducedToTheLimit() {
        val source = imported(picture(3000, 1500)).source
        assertEquals(LayerAssetStore.MAX_EDGE, source.width)
        assertEquals(1280f, source.height.toFloat(), 1f)
    }

    @Test
    fun aPictureWithTransparencyIsKeptAsPng() {
        val source = imported(picture(64, 64, color = Color.argb(128, 10, 200, 10), png = true)).source
        assertEquals("png", store.file(source.assetId)!!.extension)
        val image = store.decodeImage(source.assetId, 64)!!
        // Premultiplied storage may shift the colour a little, but half transparent stays half transparent.
        assertEquals(128f, (image.argb[0] ushr 24).toFloat(), 2f)
    }

    @Test
    fun theTurnOfAPhotoIsAppliedBeforeItIsStored() {
        val uri = picture(200, 100)
        ExifInterface(uri.path!!).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val source = imported(uri).source
        assertEquals(100, source.width)
        assertEquals(200, source.height)
    }

    @Test
    fun aFileThatIsNotAPictureIsUnsupported() {
        val file = File(context.cacheDir, "layer-test-text.jpg").apply { writeText("not a picture at all") }
        scratch += file
        assertEquals(LayerImportResult.Unsupported, runBlocking { store.import(Uri.fromFile(file)) })
    }

    @Test
    fun aFileThatIsGoneIsUnreadable() {
        val gone = File(context.cacheDir, "layer-test-gone.jpg")
        assertFalse(gone.exists())
        assertEquals(LayerImportResult.Unreadable, runBlocking { store.import(Uri.fromFile(gone)) })
    }

    @Test
    fun decodingGivesTheAskedSizeAndNeverEnlarges() {
        val source = imported(picture(400, 200)).source
        val small = store.decodeImage(source.assetId, 100)!!
        assertEquals(100, small.width)
        assertEquals(50, small.height)
        assertEquals(100 * 50, small.argb.size)
        val whole = store.decodeImage(source.assetId, 1000)!!
        assertEquals(400, whole.width)
        assertEquals(200, whole.height)
        val thumbnail = store.decodeThumbnail(source.assetId, 64)!!
        assertEquals(64, maxOf(thumbnail.width, thumbnail.height))
    }

    @Test
    fun aKeyThatIsNotOursOrNotThereGivesNothing() {
        assertNull(store.file("../../etc/passwd"))
        assertNull(store.file("short"))
        assertNull(store.decodeImage("../../etc/passwd", 100))
        assertFalse(store.exists("0123456789abcdef0123"))
        assertNull(store.decodeImage("0123456789abcdef0123", 100))
        assertNull(store.decodeThumbnail("0123456789abcdef0123", 100))
    }

    @Test
    fun cleaningKeepsWhatIsUsedAndWhatIsNew() {
        val used = imported(picture(50, 50)).source.assetId
        val unused = imported(picture(50, 50)).source.assetId
        val now = System.currentTimeMillis()

        // Both were just added: nothing is deleted yet, used or not.
        store.collectGarbage(keep = setOf(used), now = now)
        assertTrue(store.exists(used))
        assertTrue(store.exists(unused))

        // Half an hour later the one no saved edit uses goes.
        store.collectGarbage(keep = setOf(used), now = now + 30 * 60 * 1000L)
        assertTrue(store.exists(used))
        assertFalse(store.exists(unused))
        assertNotNull(store.decodeImage(used, 50))
    }

    @Test
    fun noStrayFilesAreLeftBehindByAnImport() {
        imported(picture(120, 80))
        val files = File(context.filesDir, "layer_assets").listFiles()!!.map { it.name }
        assertEquals(files.toString(), 1, files.size)
        assertFalse(files.any { it.endsWith(".tmp") })
    }
}
