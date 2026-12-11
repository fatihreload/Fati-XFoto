package com.fatih.photoeditor

import android.content.Context
import com.fatih.photoeditor.data.EditSessionStore
import com.fatih.photoeditor.data.LutStore
import com.fatih.photoeditor.data.MediaRepository
import com.fatih.photoeditor.engine.DeviceMemory
import com.fatih.photoeditor.engine.PhotoDecoder
import com.fatih.photoeditor.export.ImageExporter

/** Hand-written dependency injection: small, explicit and easy to follow. */
class AppContainer(context: Context) {
    private val deviceMemory = DeviceMemory(context)
    val photoDecoder = PhotoDecoder(context, deviceMemory)
    val lutStore = LutStore(context)
    val imageExporter = ImageExporter(context, photoDecoder, deviceMemory, lutStore)
    val mediaRepository = MediaRepository(context)
    val sessionStore = EditSessionStore(context)
}
