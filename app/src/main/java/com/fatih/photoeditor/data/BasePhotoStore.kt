package com.fatih.photoeditor.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max

/**
 * Pictures that replaced the main photo of an edit (the "Ganti foto utama" choice of the AI Photo Lab).
 * A result is kept as a PNG in app-private storage and opened like any other photo, so the editor, the
 * saved edit and the export all keep working with one source file, and the original photo is never touched.
 *
 * Files are deleted only when the app starts, and only when no saved edit points at them any more.
 */
class BasePhotoStore(context: Context) {

    private val directory = File(context.filesDir, "ai_base_photos")

    /** Stores [bitmap] and returns where it is; the name starts from [nameHint] so lists show something readable. */
    fun save(bitmap: Bitmap, nameHint: String): Uri {
        directory.mkdirs()
        if (!directory.isDirectory) throw IOException("Cannot create ${directory.path}")
        val scale = minOf(1f, MAX_EDGE.toFloat() / max(bitmap.width, bitmap.height))
        val stored = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }
        val stem = nameHint.substringBeforeLast('.').filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(40)
        val id = UUID.randomUUID().toString().replace("-", "").take(ID_LENGTH)
        val target = File(directory, "AI-${stem.ifEmpty { "foto" }}-$id.png")
        val temporary = File(directory, "$id.tmp")
        try {
            temporary.outputStream().use { out ->
                if (!stored.compress(Bitmap.CompressFormat.PNG, 100, out)) throw IOException("Could not store the AI picture")
            }
            if (!temporary.renameTo(target)) throw IOException("Could not store the AI picture")
        } catch (error: Exception) {
            temporary.delete()
            target.delete()
            throw error
        } finally {
            if (stored !== bitmap) stored.recycle()
        }
        return Uri.fromFile(target)
    }

    /** Removes a picture that could not be used after all. */
    fun delete(uri: Uri) {
        val path = uri.path ?: return
        val file = File(path)
        if (file.parentFile == directory) file.delete()
    }

    /**
     * Deletes every stored picture that no saved edit uses ([keep] holds the uri strings of the saved edits)
     * and that is older than [GRACE_MILLIS]. The wait covers an edit that is open but has no saved parameters yet.
     */
    fun collectGarbage(keep: Set<String>, now: Long = System.currentTimeMillis()) {
        val files = directory.listFiles() ?: return
        val keptPaths = keep.mapNotNull { Uri.parse(it).takeIf { uri -> uri.scheme == "file" }?.path }.toSet()
        for (file in files) {
            if (file.path in keptPaths) continue
            if (now - file.lastModified() < GRACE_MILLIS) continue
            file.delete()
        }
    }

    private companion object {
        /** Long side limit, so a very large upscaled result cannot exhaust memory on export. */
        const val MAX_EDGE = 4096
        const val ID_LENGTH = 8
        const val GRACE_MILLIS = 7L * 24 * 60 * 60 * 1000
    }
}
