package com.fatih.photoeditor.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class PhotoItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val albumId: Long,
    val albumName: String?,
)

data class Album(val id: Long, val name: String?, val cover: Uri, val count: Int)

/** Newest-first list of the device's JPEG, PNG and WebP photos. */
class MediaRepository(private val context: Context) {

    suspend fun loadPhotos(): List<PhotoItem> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
        )
        val photos = mutableListOf<PhotoItem>()
        context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.Images.Media.MIME_TYPE} IN (?, ?, ?)",
            arrayOf("image/jpeg", "image/png", "image/webp"),
            "${MediaStore.Images.Media.DATE_ADDED} DESC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                ensureActive()
                val id = cursor.getLong(0)
                photos += PhotoItem(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    name = cursor.getString(1).orEmpty(),
                    albumId = cursor.getLong(2),
                    albumName = cursor.getString(3),
                )
            }
        }
        photos
    }

    fun albumsOf(photos: List<PhotoItem>): List<Album> =
        photos.groupBy { it.albumId }
            .map { (id, items) -> Album(id, items.first().albumName, items.first().uri, items.size) }
}
