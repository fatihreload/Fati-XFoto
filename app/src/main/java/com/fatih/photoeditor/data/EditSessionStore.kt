package com.fatih.photoeditor.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.fatih.photoeditor.domain.session.EditSession
import com.fatih.photoeditor.domain.session.EditSessionCodec

/**
 * Keeps edit parameters in app-private storage, separate from the photos, so an
 * edit can be resumed later without ever modifying the original file.
 */
class EditSessionStore(private val context: Context) {

    private val preferences =
        context.getSharedPreferences("edit_sessions", Context.MODE_PRIVATE)

    fun find(uri: String): EditSession? =
        preferences.getString(uri, null)?.let { EditSessionCodec.decode(uri, it) }

    fun recent(): List<EditSession> =
        preferences.all
            .mapNotNull { (uri, value) ->
                (value as? String)?.let { EditSessionCodec.decode(uri, it) }
            }
            .sortedByDescending { it.updatedAtMillis }

    fun save(session: EditSession) {
        preferences.edit().putString(session.uri, EditSessionCodec.encode(session)).apply()
        recent().drop(MAX_SESSIONS).forEach { forget(it.uri) }
    }

    /** Drops the saved parameters but keeps read access (the photo may still be open). */
    fun remove(uri: String) {
        preferences.edit().remove(uri).apply()
    }

    /** Drops the saved parameters and gives up the read permission as well. */
    fun forget(uri: String) {
        remove(uri)
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                Uri.parse(uri),
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    /** Photo Picker access ends with the app unless it is persisted. */
    fun keepAccess(uri: Uri) {
        // Gallery URIs are covered by the media permission and reject this call.
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    private companion object {
        const val MAX_SESSIONS = 20
    }
}
