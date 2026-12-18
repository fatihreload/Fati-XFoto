package com.fatih.photoeditor

import android.content.Context
import com.fatih.photoeditor.data.BasePhotoStore
import com.fatih.photoeditor.data.EditSessionStore
import com.fatih.photoeditor.data.LayerAssetStore
import com.fatih.photoeditor.data.LutStore
import com.fatih.photoeditor.data.MediaRepository
import com.fatih.photoeditor.engine.DeviceMemory
import com.fatih.photoeditor.engine.LayerExporter
import com.fatih.photoeditor.engine.PhotoDecoder
import com.fatih.photoeditor.export.CollageExporter
import com.fatih.photoeditor.export.ImageExporter

/** Hand-written dependency injection: small, explicit and easy to follow. */
class AppContainer(context: Context) {
    val deviceMemory = DeviceMemory(context)
    val photoDecoder = PhotoDecoder(context, deviceMemory)
    val lutStore = LutStore(context)
    val layerAssets = LayerAssetStore(context)
    val basePhotos = BasePhotoStore(context)
    val imageExporter = ImageExporter(context, photoDecoder, deviceMemory, lutStore, LayerExporter(layerAssets))
    val collageExporter = CollageExporter(photoDecoder, imageExporter)
    val mediaRepository = MediaRepository(context)
    val sessionStore = EditSessionStore(context)

    /**
     * Deletes layer pictures that no saved edit uses any more. Run once at start: during editing an
     * undo may still lead back to a picture, so nothing is deleted then.
     */
    fun cleanUpLayerPictures() {
        val keep = sessionStore.recent().flatMap { it.state.layers.assetIds }.toSet()
        layerAssets.collectGarbage(keep)
        // Photos that replaced a main photo stay while a saved edit still points at them.
        basePhotos.collectGarbage(sessionStore.recent().map { it.uri }.toSet())
    }
}
