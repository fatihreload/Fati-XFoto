package com.fatih.photoeditor

import android.app.Application

class PhotoEditorApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
