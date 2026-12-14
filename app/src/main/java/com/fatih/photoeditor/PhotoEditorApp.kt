package com.fatih.photoeditor

import android.app.Application

class PhotoEditorApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Off the main thread: it lists files and reads every saved edit.
        Thread({ runCatching { container.cleanUpLayerPictures() } }, "layer-picture-cleanup").start()
    }
}
