package com.fatih.photoeditor.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteOrder
import android.util.Base64

/** User-configurable provider settings. The API token is stored using Android Keystore-backed encryption. */
data class AiSettings(val endpoint: String = "https://ai-photo-lab-api.alfatih120114.workers.dev/api/photo", val apiKey: String = "")

class AiSettingsStore(private val context: Context) {
    private fun preferences() = EncryptedSharedPreferences.create(
        context, "ai_provider_secure", MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
    fun read(): AiSettings = try {
        val prefs = preferences()
        AiSettings(prefs.getString("endpoint", AiSettings().endpoint).orEmpty(), prefs.getString("key", "").orEmpty())
    } catch (_: Exception) { AiSettings() }
    fun save(settings: AiSettings): Boolean = try {
        preferences().edit().putString("endpoint", settings.endpoint.trim()).putString("key", settings.apiKey.trim()).commit()
    } catch (_: Exception) { false }
}

enum class AiOperation(val title: String, val remote: Boolean = true) {
    BACKGROUND_REMOVE("AI Background Removal"), OBJECT_REMOVE("AI Object Removal"), GENERATIVE_FILL("Generative Fill"),
    PORTRAIT("AI Portrait Enhancement"), UPSCALE("AI Image Upscaling"), BACKGROUND_REPLACE("Background Replacement"),
    RESTORE("AI Image Restoration"), OFFLINE_CUTOUT("Offline Background Removal", false)
}

class AiProvider(private val context: Context) {
    suspend fun process(bitmap: Bitmap, operation: AiOperation, prompt: String, settings: AiSettings): Bitmap = withContext(Dispatchers.IO) {
        require(bitmap.width > 0 && bitmap.height > 0)
        if (operation == AiOperation.OFFLINE_CUTOUT) return@withContext removeBackgroundOffline(bitmap)
        require(settings.endpoint.startsWith("https://") && settings.endpoint.endsWith("/api/photo")) { "Gunakan endpoint HTTPS AI Photo Lab yang berakhir dengan /api/photo." }
        require(settings.apiKey.isNotBlank()) { "Masukkan API Token Worker pada API SETTINGS." }
        val connection = (URL(settings.endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 20_000; readTimeout = 120_000; doOutput = true
            setRequestProperty("Accept", "image/png,image/jpeg,application/json")
            if (settings.apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${settings.apiKey}")
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            val maxUploadSide = if (operation == AiOperation.BACKGROUND_REMOVE) 2048f else 500f
            val uploadScale = minOf(1f, maxUploadSide / maxOf(bitmap.width, bitmap.height))
            val uploadBitmap = if (uploadScale < 1f) Bitmap.createScaledBitmap(
                bitmap, (bitmap.width * uploadScale).toInt().coerceAtLeast(1),
                (bitmap.height * uploadScale).toInt().coerceAtLeast(1), true,
            ) else bitmap
            val encoded = try {
                ByteArrayOutputStream().use { out ->
                    check(uploadBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)) { "Tidak dapat menyiapkan gambar untuk API." }
                    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                }
            } finally { if (uploadBitmap !== bitmap) uploadBitmap.recycle() }
            val body = JSONObject().put("operation", operation.name.lowercase()).put("prompt", prompt)
                .put("image", encoded).put("image_mime_type", "image/jpeg").toString()
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) {
                val error = connection.errorStream?.bufferedReader()?.use { it.readText() }?.take(500).orEmpty()
                throw IllegalStateException("AI API HTTP $code${if (error.isNotBlank()) ": $error" else ""}")
            }
            val bytes = connection.inputStream.use { it.readBytes() }
            val imageBytes = if (connection.contentType?.contains("json", true) == true) {
                val json = JSONObject(bytes.toString(Charsets.UTF_8))
                val data = json.optString("image_base64").ifBlank { json.optString("image") }
                require(data.isNotBlank()) { "Respons JSON tidak berisi image_base64 atau image." }
                Base64.decode(data.substringAfter("base64,"), Base64.DEFAULT)
            } else bytes
            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size) ?: error("Respons API bukan gambar yang dapat dibaca.")
        } finally { connection.disconnect() }
    }

    private suspend fun removeBackgroundOffline(source: Bitmap): Bitmap {
        val options = SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build()
        val segmenter = Segmentation.getClient(options)
        try {
            val mask = segmenter.process(InputImage.fromBitmap(source, 0)).await()
            val buffer = mask.buffer
            buffer.order(ByteOrder.nativeOrder())
            buffer.rewind()
            val maskWidth = mask.width; val maskHeight = mask.height
            val pixels = IntArray(source.width * source.height)
            source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
            for (y in 0 until source.height) for (x in 0 until source.width) {
                val mx = (x.toLong() * maskWidth / source.width).toInt().coerceIn(0, maskWidth - 1)
                val my = (y.toLong() * maskHeight / source.height).toInt().coerceIn(0, maskHeight - 1)
                val confidence = buffer.getFloat((my * maskWidth + mx) * 4).coerceIn(0f, 1f)
                val alpha = ((confidence - 0.12f) / 0.76f).coerceIn(0f, 1f)
                pixels[y * source.width + x] = (pixels[y * source.width + x] and 0x00ffffff) or ((alpha * 255).toInt() shl 24)
            }
            return Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).also { it.setPixels(pixels, 0, source.width, 0, 0, source.width, source.height) }
        } finally { segmenter.close() }
    }
}
