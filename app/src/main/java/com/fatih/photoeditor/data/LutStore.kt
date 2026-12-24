package com.fatih.photoeditor.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.fatih.photoeditor.domain.lut.BuiltInLuts
import com.fatih.photoeditor.domain.lut.CubeParser
import com.fatih.photoeditor.domain.lut.Lut3D
import com.fatih.photoeditor.domain.lut.LutFormatException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** A look-up table the user can pick: either shipped with the app or imported from a file. */
data class LutInfo(
    val id: String,
    val name: String,
    val builtIn: Boolean,
    val category: LutCategory = LutCategory.of(id),
)

enum class LutCategory(val label: String) {
    CINEMA("Cinema"),
    FILM("Film"),
    COLOR("Warna"),
    MONO("B&W"),
    IPHONE("iPhone"),
    GCAM("GCam"),
    SAMSUNG("Samsung"),
    OTHER("Lainnya"),
    ;

    companion object {
        /** The group of a built-in look; imported ones start in [OTHER]. */
        fun of(id: String): LutCategory = when {
            id.startsWith("builtin:iphone-") -> IPHONE
            id.startsWith("builtin:gcam-") -> GCAM
            id.startsWith("builtin:samsung-") -> SAMSUNG
            else -> ofBasic(id)
        }

        private fun ofBasic(id: String): LutCategory = when (id) {
            "builtin:cinematic", "builtin:cool-matte", "builtin:teal-orange", "builtin:blockbuster", "builtin:noir-blue", "builtin:golden", "builtin:matrix", "builtin:bleach" -> CINEMA
            "builtin:warm-film", "builtin:faded", "builtin:portra", "builtin:gold200", "builtin:superia", "builtin:chrome", "builtin:cine800", "builtin:vintage70" -> FILM
            "builtin:punchy", "builtin:vibrant", "builtin:pastel", "builtin:sunset", "builtin:ocean", "builtin:forest", "builtin:sakura" -> COLOR
            "builtin:mono", "builtin:mono-contrast", "builtin:mono-soft", "builtin:mono-red", "builtin:mono-green", "builtin:sepia", "builtin:selenium" -> MONO
            else -> OTHER
        }
    }
}

sealed interface LutImportResult {
    data class Imported(val info: LutInfo) : LutImportResult

    /** Readable file, but not a usable `.cube` table; [reason] is shown to the user. */
    data class Invalid(val reason: String) : LutImportResult

    /** The file could not be opened or read. */
    data object Unreadable : LutImportResult

    data object TooLarge : LutImportResult
}

/**
 * Imported tables are copied into app-private storage and addressed by a hash of their
 * content, so an edit can refer to one by id without depending on the original file or
 * on a permission that may expire. Importing the same file twice reuses the first copy.
 */
class LutStore(private val context: Context) {

    private val directory = File(context.filesDir, "luts")
    private val names = context.getSharedPreferences("lut_names", Context.MODE_PRIVATE)
    private val categories = context.getSharedPreferences("lut_categories", Context.MODE_PRIVATE)

    fun setCategory(id: String, category: LutCategory) {
        if (BuiltInLuts.isBuiltIn(id) || !names.contains(id)) return
        categories.edit().putString(id, category.name).apply()
    }

    /** Parsing a big table takes a moment, so the last few are kept. */
    private val cache = object : LinkedHashMap<String, Lut3D>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Lut3D>?): Boolean =
            size > CACHE_SIZE
    }

    /** Imported tables whose file is still there, sorted by name. */
    fun imported(): List<LutInfo> =
        names.all.keys
            .filter { file(it).isFile }
            .map { id ->
                val saved = LutCategory.entries.firstOrNull { it.name == categories.getString(id, null) }
                LutInfo(id, names.getString(id, null) ?: id, builtIn = false, category = saved ?: LutCategory.OTHER)
            }
            .sortedBy { it.name.lowercase() }

    /** The table for [id], or null when it is unknown, deleted or damaged. */
    fun load(id: String): Lut3D? {
        if (BuiltInLuts.isBuiltIn(id)) return BuiltInLuts.lut(id)
        synchronized(cache) { cache[id]?.let { return it } }
        val file = file(id)
        if (!LutSelectionIds.isSafe(id) || !file.isFile) return null
        val lut = try {
            CubeParser.parse(file.readText(Charsets.UTF_8)).lut
        } catch (_: LutFormatException) {
            return null
        } catch (_: IOException) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        }
        synchronized(cache) { cache[id] = lut }
        return lut
    }

    suspend fun import(uri: Uri): LutImportResult = withContext(Dispatchers.IO) {
        try {
            val bytes = read(uri) ?: return@withContext LutImportResult.TooLarge
            val text = String(bytes, Charsets.UTF_8)
            val parsed = CubeParser.parse(text)
            val id = "u-" + sha256(bytes).take(HASH_LENGTH)
            val name = cleanName(
                parsed.title?.takeIf { it.isNotBlank() }
                    ?: displayName(uri)
                    ?: uri.lastPathSegment?.substringAfterLast('/')
                    ?: "",
            )
            directory.mkdirs()
            val target = file(id)
            if (!target.isFile) {
                val temporary = File(directory, "$id.tmp")
                temporary.writeBytes(bytes)
                if (!temporary.renameTo(target)) {
                    temporary.delete()
                    return@withContext LutImportResult.Unreadable
                }
            }
            if (!names.contains(id)) names.edit().putString(id, name).apply()
            LutImportResult.Imported(LutInfo(id, names.getString(id, name) ?: name, builtIn = false))
        } catch (e: LutFormatException) {
            LutImportResult.Invalid(e.message ?: "")
        } catch (_: IOException) {
            LutImportResult.Unreadable
        } catch (_: SecurityException) {
            LutImportResult.Unreadable
        } catch (_: OutOfMemoryError) {
            LutImportResult.TooLarge
        }
    }

    /** Deletes an imported table. Built-in looks cannot be removed. */
    fun remove(id: String) {
        if (BuiltInLuts.isBuiltIn(id) || !LutSelectionIds.isSafe(id)) return
        file(id).delete()
        names.edit().remove(id).apply()
        categories.edit().remove(id).apply()
        synchronized(cache) { cache.remove(id) }
    }

    /** Null when the file is bigger than [MAX_BYTES]. */
    private fun read(uri: Uri): ByteArray? {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("No stream")
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                if (out.size() + count > MAX_BYTES) return null
                out.write(buffer, 0, count)
            }
            return out.toByteArray()
        }
    }

    private fun displayName(uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: RuntimeException) {
        null
    }

    private fun cleanName(raw: String): String {
        val trimmed = raw.trim().removeSuffix(".cube").removeSuffix(".CUBE").trim()
        return trimmed.ifEmpty { "LUT" }.take(MAX_NAME)
    }

    private fun file(id: String) = File(directory, "$id.cube")

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private companion object {
        const val MAX_BYTES = 24 * 1024 * 1024
        const val BUFFER = 64 * 1024
        const val HASH_LENGTH = 24
        const val MAX_NAME = 40
        const val CACHE_SIZE = 3
    }
}

/** An id is used as a file name, so only ever accept the characters our own ids contain. */
private object LutSelectionIds {
    fun isSafe(id: String): Boolean =
        com.fatih.photoeditor.domain.model.LutSelection.isValidId(id) && '.' !in id && ':' !in id
}
