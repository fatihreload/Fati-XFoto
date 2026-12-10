package com.fatih.photoeditor.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

enum class GalleryAccess { FULL, PARTIAL, NONE }

object MediaPermissions {

    /** What to ask for before listing the device's photos. */
    fun readRequest(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun galleryAccess(context: Context): GalleryAccess {
        val full = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            granted(context, Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            granted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        return when {
            full -> GalleryAccess.FULL
            // Android 14 "select photos" option.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                granted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) ->
                GalleryAccess.PARTIAL
            else -> GalleryAccess.NONE
        }
    }

    /** Android 8 and 9 need a permission to save into the shared Pictures folder. */
    fun needsWritePermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            !granted(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
