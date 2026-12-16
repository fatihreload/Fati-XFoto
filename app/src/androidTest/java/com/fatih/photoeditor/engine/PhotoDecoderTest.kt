package com.fatih.photoeditor.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.domain.model.Orientation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class PhotoDecoderTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun jpeg(width: Int, height: Int, exifTag: Int): File {
        val file = File.createTempFile("decoder", ".jpg", context.cacheDir)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.GREEN)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(file.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, exifTag.toString())
            saveAttributes()
        }
        return file
    }

    @Test
    fun exifRotationIsAppliedToTheDecodedPreview() = runBlocking {
        val file = jpeg(80, 40, ExifInterface.ORIENTATION_ROTATE_90)
        val decoder = PhotoDecoder(context, DeviceMemory(context))
        val photo = decoder.loadPreview(Uri.fromFile(file))
        assertEquals(Orientation.RotateRight, photo.info.exifOrientation)
        assertEquals(40, photo.info.width)
        assertEquals(80, photo.info.height)
        assertEquals(40, photo.preview.width)
        assertEquals(80, photo.preview.height)
        file.delete()
        Unit
    }

    @Test
    fun largePhotosAreDecodedNoLargerThanThePreviewBudget() = runBlocking {
        val file = jpeg(4000, 3000, ExifInterface.ORIENTATION_NORMAL)
        val decoder = PhotoDecoder(context, DeviceMemory(context))
        val photo = decoder.loadPreview(Uri.fromFile(file))
        assertEquals(4000, photo.info.rawWidth)
        assertTrue(maxOf(photo.preview.width, photo.preview.height) <= 2560)
        file.delete()
        Unit
    }

    @Test
    fun sourceInfoReadsTheSizeAndTurnWithoutDecodingPixels() {
        val file = jpeg(80, 40, ExifInterface.ORIENTATION_ROTATE_90)
        val info = PhotoDecoder(context, DeviceMemory(context)).sourceInfo(Uri.fromFile(file))
        assertEquals(80, info.rawWidth)
        assertEquals(40, info.rawHeight)
        assertEquals(40, info.width)
        assertEquals(80, info.height)
        file.delete()
    }

    @Test
    fun anUprightDecodeIsTurnedAndStaysNearTheNeededSize() {
        val file = jpeg(4000, 3000, ExifInterface.ORIENTATION_ROTATE_90)
        val decoder = PhotoDecoder(context, DeviceMemory(context))
        val uri = Uri.fromFile(file)
        val picture = decoder.decodeUpright(uri, decoder.sourceInfo(uri), neededLongSide = 500, exact = false)
        val longSide = maxOf(picture.width, picture.height)
        // Reduced by a power of two: at least what was asked for, less than twice as much.
        assertTrue("long side $longSide", longSide >= 500 && longSide < 1000)
        // The camera turned it upright: taller than wide.
        assertTrue(picture.height > picture.width)
        file.delete()
    }

    @Test
    fun anExactDecodeHitsTheNeededSize() {
        val file = jpeg(4000, 3000, ExifInterface.ORIENTATION_NORMAL)
        val decoder = PhotoDecoder(context, DeviceMemory(context))
        val uri = Uri.fromFile(file)
        val picture = decoder.decodeUpright(uri, decoder.sourceInfo(uri), neededLongSide = 500, exact = true)
        assertTrue("width ${picture.width}", kotlin.math.abs(picture.width - 500) <= 2)
        assertTrue("height ${picture.height}", kotlin.math.abs(picture.height - 375) <= 2)
        file.delete()
    }

    @Test
    fun aSmallPhotoIsNeverEnlarged() {
        val file = jpeg(80, 40, ExifInterface.ORIENTATION_NORMAL)
        val decoder = PhotoDecoder(context, DeviceMemory(context))
        val uri = Uri.fromFile(file)
        val picture = decoder.decodeUpright(uri, decoder.sourceInfo(uri), neededLongSide = 1000, exact = true)
        assertEquals(80, picture.width)
        assertEquals(40, picture.height)
        file.delete()
    }

    @Test(expected = UnsupportedImageException::class)
    fun aTextFileIsRejectedCleanly() {
        val file = File.createTempFile("not_an_image", ".jpg", context.cacheDir)
        file.writeText("hello")
        try {
            runBlocking { PhotoDecoder(context, DeviceMemory(context)).loadPreview(Uri.fromFile(file)) }
        } finally {
            file.delete()
        }
    }
}
